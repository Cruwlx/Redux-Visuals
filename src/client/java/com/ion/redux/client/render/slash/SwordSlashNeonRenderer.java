package com.ion.redux.client.render.slash;

import com.ion.redux.client.modules.visuals.SwordSlash;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.color.ColorMath;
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
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class SwordSlashNeonRenderer {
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
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/sword_slash_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLUR_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/sword_slash_blur"))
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
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/sword_slash_composite"))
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

    private static final Matrix4f ACTIVE_VIEW_ROT = new Matrix4f();
    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static float[] quadPositions = new float[256 * 12];
    private static int[] quadColors = new int[256 * 4];
    private static int quadCount;
    private static float maxFadeAlpha;

    private static @Nullable StagedVertexBuffer stagedVertexBuffer;
    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private SwordSlashNeonRenderer() {
    }

    public static void beginHandPass(Matrix4f viewRotationMatrix) {
        ACTIVE_VIEW_ROT.set(viewRotationMatrix);
        quadCount = 0;
        maxFadeAlpha = 0.0F;
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.endFrame();
        }
    }

    public static Matrix4f activeViewRotation() {
        return ACTIVE_VIEW_ROT;
    }

    public static void registerFade(float fade) {
        if (fade > maxFadeAlpha) {
            maxFadeAlpha = Math.min(1.0F, fade);
        }
    }

    public static void addQuadView(
            float x1, float y1, float z1, int c1,
            float x2, float y2, float z2, int c2,
            float x3, float y3, float z3, int c3,
            float x4, float y4, float z4, int c4
    ) {
        int neededPos = (quadCount + 1) * 12;
        if (neededPos > quadPositions.length) {
            int newCap = Math.max(neededPos, quadPositions.length * 2);
            quadPositions = Arrays.copyOf(quadPositions, newCap);
            quadColors = Arrays.copyOf(quadColors, (newCap / 12) * 4);
        }
        int p = quadCount * 12;
        quadPositions[p] = x1;
        quadPositions[p + 1] = y1;
        quadPositions[p + 2] = z1;
        quadPositions[p + 3] = x2;
        quadPositions[p + 4] = y2;
        quadPositions[p + 5] = z2;
        quadPositions[p + 6] = x3;
        quadPositions[p + 7] = y3;
        quadPositions[p + 8] = z3;
        quadPositions[p + 9] = x4;
        quadPositions[p + 10] = y4;
        quadPositions[p + 11] = z4;

        int c = quadCount * 4;
        quadColors[c] = c1;
        quadColors[c + 1] = c2;
        quadColors[c + 2] = c3;
        quadColors[c + 3] = c4;
        quadCount++;
    }

    public static void finishHandPass(RenderTarget mainTarget) {
        SwordSlash mod = SwordSlash.getInstance();
        if (mod == null || !mod.isEnabled()) {
            quadCount = 0;
            maxFadeAlpha = 0.0F;
            return;
        }
        mod.buildRibbonGeometry();
        if (quadCount == 0 || maxFadeAlpha <= 0.005F) {
            return;
        }
        float masterAlpha = mod.resolveMasterAlpha();
        if (masterAlpha <= 0.005F) {
            return;
        }

        ensureTargets(mainTarget);
        if (maskTarget == null) {
            return;
        }

        StagedVertexBuffer buffer = ensureVertexBuffer();
        StagedVertexBuffer.Draw drawHandle = buffer.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS);
        VertexConsumer consumer = buffer.getVertexBuilder(drawHandle);
        for (int i = 0; i < quadCount; i++) {
            int p = i * 12;
            int c = i * 4;
            emitVertex(consumer, quadPositions[p], quadPositions[p + 1], quadPositions[p + 2], quadColors[c]);
            emitVertex(consumer, quadPositions[p + 3], quadPositions[p + 4], quadPositions[p + 5], quadColors[c + 1]);
            emitVertex(consumer, quadPositions[p + 6], quadPositions[p + 7], quadPositions[p + 8], quadColors[c + 2]);
            emitVertex(consumer, quadPositions[p + 9], quadPositions[p + 10], quadPositions[p + 11], quadColors[c + 3]);
        }
        float bloomVal = mod.bloomStrength();
        StagedVertexBuffer.Draw emissionDraw = null;
        if (bloomVal > 0.0F) {
            emissionDraw = buffer.appendDraw(DefaultVertexFormat.POSITION_TEX_COLOR, PrimitiveTopology.QUADS);
            VertexConsumer emission = buffer.getVertexBuilder(emissionDraw);
            for (int i = 0; i < quadCount; i++) {
                int p = i * 12;
                int c = i * 4;
                float startU = i / (float) quadCount;
                float endU = (i + 1) / (float) quadCount;
                emitBloomVertex(emission, p, c, startU, 9.0F, masterAlpha);
                emitBloomVertex(emission, p + 3, c + 1, startU, 11.0F, masterAlpha);
                emitBloomVertex(emission, p + 6, c + 2, endU, 11.0F, masterAlpha);
                emitBloomVertex(emission, p + 9, c + 3, endU, 9.0F, masterAlpha);
            }
        }
        buffer.upload();

        StagedVertexBuffer.ExecuteInfo info = buffer.getExecuteInfo(drawHandle);
        if (info == null || info.indexCount() == 0 || info.indexBuffer() == null) {
            return;
        }

        GpuBufferSlice maskTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, IDENTITY_MAT);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "SwordSlash Neon Mask",
                maskTarget.getColorTextureView(),
                Optional.of(ZERO_CLEAR)
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", maskTransforms);
            pass.setVertexBuffer(0, info.vertexBuffer().slice());
            pass.setIndexBuffer(info.indexBuffer(), info.indexType());
            pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
        }

        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);
        float blurVal = mod.blurStrength();

        TextureTarget bloomOut = SharedPostTargets.captureSilhouetteBloom(
                mainTarget, maskTarget, 0.85F
        );
        if (bloomOut == null) {
            return;
        }

        if (blurVal > 0.01F) {
            TextureTarget worldBlur = SharedPostTargets.captureWorldBlur(mainTarget, blurVal >= 0.55F, true);
            if (worldBlur != null) {
                renderBlurPass(mainTarget, worldBlur, bloomOut, blurVal, masterAlpha * maxFadeAlpha, timeSec);
            }
        }

        renderCompositePass(mainTarget, bloomOut, mod, masterAlpha, maxFadeAlpha, timeSec);
        if (emissionDraw != null) {
            StagedVertexBuffer.ExecuteInfo emissionInfo = buffer.getExecuteInfo(emissionDraw);
            if (emissionInfo != null && emissionInfo.indexCount() > 0 && emissionInfo.indexBuffer() != null) {
                ChinaHatBlurRenderer.renderHandBloom(mainTarget, emissionInfo, bloomVal);
            }
        }
    }

    private static void emitBloomVertex(VertexConsumer consumer, int position, int color, float u, float v,
                                        float opacity) {
        int argb = ColorMath.multiplyAlpha(quadColors[color], opacity);
        consumer.addVertex(quadPositions[position], quadPositions[position + 1], quadPositions[position + 2])
                .setUv(u, v)
                .setColor((argb >>> 16) & 0xFF, (argb >>> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    private static void emitVertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(
                (argb >>> 16) & 0xFF,
                (argb >>> 8) & 0xFF,
                argb & 0xFF,
                (argb >>> 24) & 0xFF
        );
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
                () -> "SwordSlash Neon Blur",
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

    private static void renderCompositePass(
            RenderTarget mainTarget,
            TextureTarget bloomOut,
            SwordSlash mod,
            float masterAlpha,
            float fadeAlpha,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        int primary = mod.resolvePrimaryArgb();
        int secondary = mod.resolveSecondaryArgb(primary);
        int headGlow = mod.resolveHeadGlowArgb(secondary);

        SCRATCH_COLOR.set(
                ((primary >> 16) & 0xFF) / 255.0F,
                ((primary >> 8) & 0xFF) / 255.0F,
                (primary & 0xFF) / 255.0F,
                masterAlpha
        );
        SCRATCH_MAT.identity();
        SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(
                ((secondary >> 16) & 0xFF) / 255.0F,
                ((secondary >> 8) & 0xFF) / 255.0F,
                (secondary & 0xFF) / 255.0F,
                mod.styleModeFloat()
        ));
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(
                0.22F,
                2.0F,
                mod.outlineWidth(),
                0.0F
        ));
        SCRATCH_MAT.setColumn(2, SCRATCH_COL.set(
                timeSec,
                ((headGlow >> 16) & 0xFF) / 255.0F,
                ((headGlow >> 8) & 0xFF) / 255.0F,
                (headGlow & 0xFF) / 255.0F
        ));
        SCRATCH_MAT.setColumn(3, SCRATCH_COL.set(0.0F, 0.0F, 0.0F, fadeAlpha));

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "SwordSlash Neon Composite",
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
            stagedVertexBuffer = new StagedVertexBuffer(() -> "Redux SwordSlash Neon", 131072);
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
        maskTarget = new TextureTarget("sword_slash_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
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
        quadCount = 0;
        maxFadeAlpha = 0.0F;
        destroyTargets();
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.close();
            stagedVertexBuffer = null;
        }
    }
}
