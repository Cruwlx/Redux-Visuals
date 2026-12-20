package com.ion.redux.client.render.box;

import com.ion.redux.client.render.blur.SharedPostTargets;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class BoxNeonRenderer {
    public static final int GROUP_HITBOX = 0;
    public static final int GROUP_DESTROY = 1;
    private static final int GROUP_COUNT = 2;

    private static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier MASK_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/chinahat_blur_mask");
    private static final Identifier BLUR_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_blur");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_composite");

    private static final RenderPipeline MASK_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/box_neon_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLUR_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/box_neon_blur"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(BLUR_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/box_neon_composite"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(COMPOSITE_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final Matrix4f SCRATCH_MV = new Matrix4f();
    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();
    private static final StagedVertexBuffer.Draw[] DRAW_SLOTS = new StagedVertexBuffer.Draw[GROUP_COUNT];

    private static final BoxGroup[] GROUPS = {new BoxGroup(64), new BoxGroup(16)};
    private static @Nullable StagedVertexBuffer stagedVertexBuffer;
    private static boolean renderedThisFrame;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private BoxNeonRenderer() {
    }

    public static void beginFrame() {
        for (int i = 0; i < GROUP_COUNT; i++) {
            GROUPS[i].reset();
        }
        renderedThisFrame = false;
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.endFrame();
        }
    }

    public static void configureGroup(
            int groupId,
            int primaryArgb,
            int secondaryArgb,
            int headGlowArgb,
            float masterAlpha,
            float blurStrength,
            float outlineWidth,
            float bloomStrength,
            float fadeMult
    ) {
        BoxGroup group = GROUPS[groupId];
        group.primaryArgb = primaryArgb;
        group.secondaryArgb = secondaryArgb;
        group.headGlowArgb = headGlowArgb;
        group.masterAlpha = Math.clamp(masterAlpha, 0.0F, 1.0F);
        group.blurStrength = Math.max(0.0F, blurStrength);
        group.outlineWidth = Math.max(0.75F, outlineWidth);
        group.bloomStrength = Math.max(0.0F, bloomStrength);
        group.fadeMult = Math.clamp(fadeMult, 0.0F, 1.0F);
    }

    public static void addBoxRel(int groupId, float x0, float y0, float z0, float x1, float y1, float z1) {
        GROUPS[groupId].addBox(x0, y0, z0, x1, y1, z1);
    }

    public static void render(RenderTarget mainTarget, CameraRenderState camera) {
        if (renderedThisFrame) {
            return;
        }
        boolean any = false;
        float maxBlur = 0.0F;
        for (int i = 0; i < GROUP_COUNT; i++) {
            BoxGroup g = GROUPS[i];
            if (g.boxCount > 0 && g.masterAlpha > 0.002F && g.fadeMult > 0.002F) {
                any = true;
                if (g.blurStrength > maxBlur) {
                    maxBlur = g.blurStrength;
                }
            }
        }
        if (!any) {
            return;
        }
        renderedThisFrame = true;

        ensureTargets(mainTarget);
        if (maskTarget == null) {
            return;
        }

        StagedVertexBuffer buffer = ensureVertexBuffer();
        Arrays.fill(DRAW_SLOTS, null);
        for (int i = 0; i < GROUP_COUNT; i++) {
            BoxGroup g = GROUPS[i];
            if (g.boxCount <= 0 || g.masterAlpha <= 0.002F || g.fadeMult <= 0.002F) {
                continue;
            }
            StagedVertexBuffer.Draw draw = buffer.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS);
            VertexConsumer consumer = buffer.getVertexBuilder(draw);
            float[] boxes = g.boxes;
            for (int b = 0; b < g.boxCount; b++) {
                int o = b * 6;
                emitBoxQuads(consumer, boxes[o], boxes[o + 1], boxes[o + 2], boxes[o + 3], boxes[o + 4], boxes[o + 5]);
            }
            DRAW_SLOTS[i] = draw;
        }
        buffer.upload();

        TextureTarget worldBlur = maxBlur > 0.01F
                ? SharedPostTargets.captureWorldBlur(mainTarget, maxBlur >= 0.55F, true)
                : null;

        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);
        SCRATCH_MV.set(camera.viewRotationMatrix);
        var layeringMod = LayeringTransform.VIEW_OFFSET_Z_LAYERING.getModifier();
        if (layeringMod != null) {
            layeringMod.accept(SCRATCH_MV);
        }

        for (int i = 0; i < GROUP_COUNT; i++) {
            StagedVertexBuffer.Draw draw = DRAW_SLOTS[i];
            if (draw == null) {
                continue;
            }
            BoxGroup g = GROUPS[i];
            renderMaskPass(mainTarget, buffer, draw);
            TextureTarget bloomOut = SharedPostTargets.captureSilhouetteBloom(
                    mainTarget, maskTarget, Math.max(g.bloomStrength, 0.85F)
            );
            if (bloomOut == null) {
                continue;
            }
            if (g.blurStrength > 0.01F && worldBlur != null) {
                renderBlurPass(mainTarget, worldBlur, bloomOut, g.blurStrength * g.fadeMult, g.masterAlpha * g.fadeMult, timeSec);
            }
            renderCompositePass(mainTarget, bloomOut, g, timeSec);
        }
    }

    private static void emitBoxQuads(VertexConsumer consumer, float x0, float y0, float z0, float x1, float y1, float z1) {
        consumer.addVertex(x0, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y0, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y0, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y0, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x0, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z0).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y1, z1).setColor(255, 255, 255, 255);
        consumer.addVertex(x1, y0, z1).setColor(255, 255, 255, 255);
    }

    private static void renderMaskPass(RenderTarget mainTarget, StagedVertexBuffer buffer, StagedVertexBuffer.Draw draw) {
        if (maskTarget == null) {
            return;
        }
        StagedVertexBuffer.ExecuteInfo info = buffer.getExecuteInfo(draw);
        if (info == null || info.indexCount() <= 0 || info.indexBuffer() == null) {
            return;
        }
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(SCRATCH_MV, ONE_COLOR, ZERO_OFFSET, IDENTITY_MAT);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "BoxNeon Mask",
                maskTarget.getColorTextureView(),
                Optional.of(ZERO_CLEAR),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setVertexBuffer(0, info.vertexBuffer().slice());
            pass.setIndexBuffer(info.indexBuffer(), info.indexType());
            pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
        }
    }

    private static void renderBlurPass(
            RenderTarget mainTarget,
            TextureTarget blurOut,
            TextureTarget bloomOut,
            float blurStrength,
            float masterAlpha,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        SCRATCH_MAT.identity();
        SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(blurStrength, masterAlpha, 1.0F, timeSec));
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "BoxNeon Blur",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(BLUR_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", blurOut.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", maskTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler2", bloomOut.getColorTextureView(), linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void renderCompositePass(RenderTarget mainTarget, TextureTarget bloomOut, BoxGroup g, float timeSec) {
        if (maskTarget == null) {
            return;
        }
        int primary = g.primaryArgb;
        int secondary = g.secondaryArgb;
        int headGlow = g.headGlowArgb;

        SCRATCH_COLOR.set(
                ((primary >> 16) & 0xFF) / 255.0F,
                ((primary >> 8) & 0xFF) / 255.0F,
                (primary & 0xFF) / 255.0F,
                g.masterAlpha
        );
        SCRATCH_MAT.identity();
        SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(
                ((secondary >> 16) & 0xFF) / 255.0F,
                ((secondary >> 8) & 0xFF) / 255.0F,
                (secondary & 0xFF) / 255.0F,
                0.0F
        ));
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(
                0.0F,
                2.0F,
                g.outlineWidth,
                g.bloomStrength
        ));
        SCRATCH_MAT.setColumn(2, SCRATCH_COL.set(
                timeSec,
                ((headGlow >> 16) & 0xFF) / 255.0F,
                ((headGlow >> 8) & 0xFF) / 255.0F,
                (headGlow & 0xFF) / 255.0F
        ));
        SCRATCH_MAT.setColumn(3, SCRATCH_COL.set(0.0F, 0.0F, 0.0F, g.fadeMult));

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "BoxNeon Composite",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", maskTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", bloomOut.getColorTextureView(), linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static StagedVertexBuffer ensureVertexBuffer() {
        if (stagedVertexBuffer == null) {
            stagedVertexBuffer = new StagedVertexBuffer(() -> "Redux BoxNeon", 65536);
        }
        return stagedVertexBuffer;
    }

    private static void ensureTargets(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && maskTarget != null) {
            return;
        }
        destroyTargets();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        maskTarget = new TextureTarget("box_neon_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
    }

    private static void destroyTargets() {
        maskTarget = closeTarget(maskTarget);
        baseWidth = 0;
        baseHeight = 0;
    }

    private static @Nullable TextureTarget closeTarget(@Nullable TextureTarget target) {
        if (target != null) {
            target.destroyBuffers();
        }
        return null;
    }

    public static void close() {
        for (int i = 0; i < GROUP_COUNT; i++) {
            GROUPS[i].reset();
        }
        destroyTargets();
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.close();
            stagedVertexBuffer = null;
        }
    }

    private static final class BoxGroup {
        float[] boxes;
        int boxCount;
        int primaryArgb = 0xFF7F93FF;
        int secondaryArgb = 0xFFB0BEFF;
        int headGlowArgb = 0xFFD0DAFF;
        float masterAlpha;
        float blurStrength;
        float outlineWidth = 1.8F;
        float bloomStrength = 1.0F;
        float fadeMult = 1.0F;

        BoxGroup(int initialBoxes) {
            this.boxes = new float[initialBoxes * 6];
        }

        void reset() {
            boxCount = 0;
            masterAlpha = 0.0F;
            fadeMult = 1.0F;
        }

        void addBox(float x0, float y0, float z0, float x1, float y1, float z1) {
            int offset = boxCount * 6;
            if (offset + 6 > boxes.length) {
                boxes = Arrays.copyOf(boxes, boxes.length << 1);
            }
            boxes[offset] = x0;
            boxes[offset + 1] = y0;
            boxes[offset + 2] = z0;
            boxes[offset + 3] = x1;
            boxes[offset + 4] = y1;
            boxes[offset + 5] = z1;
            boxCount++;
        }
    }
}
