package com.ion.redux.client.render.target;

import com.ion.redux.client.modules.visuals.TargetESP;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.hit.HitBlurStateAccessor;
import com.ion.redux.client.render.hit.RenderTypeAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class TargetNeonRenderer {
    private static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier MASK_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/target_neon_mask");
    private static final Identifier BLUR_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_blur");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_composite");

    private static final RenderPipeline MASK_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/target_neon_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.ENTITY)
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
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/target_neon_blur"))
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
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/target_neon_composite"))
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

    private static final PoseStack TEMP_POSE_STACK = new PoseStack();
    private static final Matrix4f SCRATCH_MV = new Matrix4f();
    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector3f SCRATCH_ROOT = new Vector3f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static final List<DrawPart> PARTS = new ArrayList<>();
    private static boolean capturingEntity;
    private static float activeRootX;
    private static float activeRootY;
    private static float activeRootZ;
    private static @Nullable StagedVertexBuffer stagedVertexBuffer;
    private static boolean renderedThisFrame;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private TargetNeonRenderer() {
    }

    public static void beginFrame() {
        PARTS.clear();
        capturingEntity = false;
        renderedThisFrame = false;
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.endFrame();
        }
    }

    public static void beginEntity(LivingEntityRenderState state, PoseStack poseStack) {
        if (!TargetESP.isNeonModeActive() || !((HitBlurStateAccessor) state).redux$isTargetNeon()) {
            capturingEntity = false;
            return;
        }
        poseStack.last().pose().getTranslation(SCRATCH_ROOT);
        activeRootX = SCRATCH_ROOT.x;
        activeRootY = SCRATCH_ROOT.y;
        activeRootZ = SCRATCH_ROOT.z;
        capturingEntity = true;
    }

    public static void endEntity() {
        capturingEntity = false;
    }

    public static <S> void onSubmitModel(
            Model<? super S> model,
            S state,
            PoseStack poseStack,
            RenderType originalRenderType,
            int lightCoords,
            @Nullable Object uvMapping
    ) {
        if (!capturingEntity || originalRenderType.isOutline() || uvMapping != null) {
            return;
        }
        Identifier texture = ((RenderTypeAccessor) (Object) originalRenderType).redux$primaryTexture();
        if (texture == null || texture.getPath().contains("glint")) {
            return;
        }
        StagedVertexBuffer buffer = ensureVertexBuffer();
        StagedVertexBuffer.Draw draw = buffer.appendDraw(DefaultVertexFormat.ENTITY, PrimitiveTopology.QUADS);
        VertexConsumer consumer = buffer.getVertexBuilder(draw);
        TEMP_POSE_STACK.last().set(poseStack.last());
        model.setupAnim(state);
        model.renderToBuffer(TEMP_POSE_STACK, consumer, lightCoords, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        PARTS.add(new DrawPart(draw, texture, activeRootX, activeRootY, activeRootZ));
    }

    public static void render(RenderTarget mainTarget, CameraRenderState camera) {
        if (renderedThisFrame || PARTS.isEmpty() || stagedVertexBuffer == null) {
            return;
        }
        renderedThisFrame = true;

        TargetESP mod = TargetESP.getInstance();
        if (mod == null || !TargetESP.isNeonModeActive()) {
            return;
        }
        float fadeAlpha = mod.currentFadeAlpha();
        if (fadeAlpha <= 0.004F) {
            return;
        }
        float masterAlpha = mod.neonOpacity() * ((mod.rawBaseColorArgb() >>> 24) / 255.0F);
        if (masterAlpha <= 0.002F) {
            return;
        }

        stagedVertexBuffer.upload();
        ensureTargets(mainTarget);
        if (maskTarget == null) {
            return;
        }

        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);
        float blurVal = mod.neonBlur();
        float bloomVal = mod.neonBloom();

        renderMaskPass(mainTarget, camera);
        TextureTarget bloomOut = SharedPostTargets.captureSilhouetteBloom(
                mainTarget, maskTarget, Math.max(bloomVal, 0.85F)
        );
        if (bloomOut == null) {
            return;
        }
        if (blurVal > 0.01F) {
            TextureTarget worldBlur = SharedPostTargets.captureWorldBlur(mainTarget, blurVal >= 0.55F, true);
            if (worldBlur != null) {
                renderBlurPass(mainTarget, worldBlur, bloomOut, blurVal * fadeAlpha, masterAlpha * fadeAlpha, timeSec);
            }
        }
        renderCompositePass(mainTarget, bloomOut, mod, masterAlpha, bloomVal, fadeAlpha, timeSec);
    }

    private static void renderMaskPass(RenderTarget mainTarget, CameraRenderState camera) {
        if (maskTarget == null || stagedVertexBuffer == null) {
            return;
        }
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        GpuSampler fallbackSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        SCRATCH_MV.set(camera.viewRotationMatrix);
        var layeringMod = LayeringTransform.VIEW_OFFSET_Z_LAYERING.getModifier();
        if (layeringMod != null) {
            layeringMod.accept(SCRATCH_MV);
        }

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "TargetESP Neon Mask",
                maskTarget.getColorTextureView(),
                Optional.of(ZERO_CLEAR),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);

            for (int i = 0; i < PARTS.size(); i++) {
                DrawPart part = PARTS.get(i);
                StagedVertexBuffer.ExecuteInfo info = stagedVertexBuffer.getExecuteInfo(part.draw);
                if (info == null || info.indexCount() <= 0 || info.indexBuffer() == null) {
                    continue;
                }
                AbstractTexture tex = textureManager.getTexture(part.texture);
                GpuTextureView texView = tex.getTextureView();
                if (texView == null) {
                    continue;
                }
                GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                        .writeTransform(SCRATCH_MV, ONE_COLOR, SCRATCH_ROOT.set(part.rx, part.ry, part.rz), IDENTITY_MAT);
                pass.setUniform("DynamicTransforms", dynamicTransforms);
                GpuSampler texSampler = tex.getSampler() != null ? tex.getSampler() : fallbackSampler;
                pass.setUniform("Sampler0", texView, texSampler);
                pass.setVertexBuffer(0, info.vertexBuffer().slice());
                pass.setIndexBuffer(info.indexBuffer(), info.indexType());
                pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
            }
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
                () -> "TargetESP Neon Blur",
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
            TargetESP mod,
            float masterAlpha,
            float bloomStrength,
            float fadeAlpha,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        int primary = 0xFF000000 | (mod.rawBaseColorArgb() & 0xFFFFFF);
        int secondary = mod.resolveNeonSecondaryArgb(primary);
        int headGlow = mod.resolveNeonHeadGlowArgb(secondary);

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
                0.0F
        ));
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(
                0.22F,
                2.0F,
                mod.neonOutlineWidth(),
                bloomStrength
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
                () -> "TargetESP Neon Composite",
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
            stagedVertexBuffer = new StagedVertexBuffer(() -> "Redux TargetESP Neon", 131072);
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
        maskTarget = new TextureTarget("target_neon_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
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
        PARTS.clear();
        capturingEntity = false;
        destroyTargets();
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.close();
            stagedVertexBuffer = null;
        }
    }

    private record DrawPart(StagedVertexBuffer.Draw draw, Identifier texture, float rx, float ry, float rz) {
    }
}
