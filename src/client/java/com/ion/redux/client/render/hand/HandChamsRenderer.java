package com.ion.redux.client.render.hand;

import com.ion.redux.client.modules.visuals.HandChams;
import com.ion.redux.client.modules.visuals.HandTrail;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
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
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class HandChamsRenderer {
    public static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier BLUR_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_blur");
    private static final Identifier DETAIL_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_detail");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_composite");

    private static final RenderPipeline BLUR_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_blur"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(BLUR_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline DETAIL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_detail"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(DETAIL_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_composite"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(COMPOSITE_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_NORMAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_composite_normal"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(COMPOSITE_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final Matrix4f BLUR_MAT = new Matrix4f();
    private static final Matrix4f DETAIL_MAT = new Matrix4f();
    private static final Matrix4f COMPOSITE_MAT = new Matrix4f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static boolean activeForPass;
    private static boolean redirectedThisPass;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private HandChamsRenderer() {
    }

    public static void beginPass(RenderTarget mainTarget) {
        redirectedThisPass = false;
        activeForPass = HandChams.shouldApplyCurrentHand() || HandTrail.isActive();
        if (!activeForPass) {
            return;
        }
        ensureTargets(mainTarget);
        if (maskTarget == null) {
            activeForPass = false;
        }
    }

    public static @Nullable GpuTextureView acquireRedirectTarget() {
        if (!activeForPass || maskTarget == null) {
            return null;
        }
        redirectedThisPass = true;
        return maskTarget.getColorTextureView();
    }

    public static void finishPass(RenderTarget mainTarget, CameraRenderState camera) {
        boolean shouldComposite = activeForPass && redirectedThisPass && maskTarget != null;
        activeForPass = false;
        redirectedThisPass = false;
        if (!shouldComposite) {
            return;
        }

        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);
        boolean trailActive = HandTrail.isActive();
        HandChams mod = HandChams.getInstance();
        boolean chamsActive = HandChams.shouldApplyCurrentHand() && mod != null && mod.resolveMasterAlpha() > 0.002F;
        boolean neonMode = chamsActive && mod.isNeonOutline();
        float bloomVal = chamsActive ? mod.bloomStrength() : 0.0F;
        float animTimeSec = chamsActive ? (timeSec * mod.animSpeed()) : timeSec;

        boolean needSdfField = (chamsActive && (bloomVal > 0.01F || neonMode)) || (trailActive && neonMode);
        TextureTarget bloomOut = needSdfField
                ? SharedPostTargets.captureSilhouetteBloom(mainTarget, maskTarget, Math.max(bloomVal, neonMode ? 0.85F : 0.0F))
                : null;

        if (trailActive) {
            HandTrailRenderer.render(mainTarget, maskTarget, bloomOut, camera, neonMode, timeSec);
        }

        if (chamsActive) {
            float masterAlpha = mod.resolveMasterAlpha();
            float blurVal = mod.blurStrength();
            float detailMix = mod.detailMix();
            float fillStrength = mod.fillStrength();
            boolean outlineEnabled = mod.isOutlineEnabled();
            GpuTextureView sdfView = bloomOut != null ? bloomOut.getColorTextureView() : maskTarget.getColorTextureView();

            if (blurVal > 0.01F) {
                TextureTarget worldBlur = SharedPostTargets.captureWorldBlur(mainTarget, blurVal >= 0.55F, true);
                if (worldBlur != null) {
                    renderBlurPass(mainTarget, worldBlur, sdfView, blurVal, masterAlpha, neonMode, animTimeSec);
                }
            }
            if (detailMix > 0.005F) {
                renderDetailPass(mainTarget, sdfView, detailMix * masterAlpha, neonMode, animTimeSec);
            }
            boolean hasCompositeContent = fillStrength > 0.002F || bloomVal > 0.01F || outlineEnabled;
            if (hasCompositeContent) {
                RenderPipeline pipe = mod.isNormalBlend() ? COMPOSITE_NORMAL_PIPELINE : COMPOSITE_PIPELINE;
                if (mod.hasCustomOutlineColor()) {
                    if (fillStrength > 0.002F || bloomVal > 0.01F) {
                        int primary = mod.resolvePrimaryArgb();
                        int secondary = mod.resolveSecondaryArgb(primary);
                        int headGlow = mod.resolveHeadGlowArgb(secondary);
                        renderCompositePass(
                                mainTarget, sdfView, pipe,
                                primary, secondary, headGlow,
                                mod.styleModeFloat(), masterAlpha,
                                fillStrength, 0.0F, mod.outlineWidth(), 0.0F,
                                bloomVal, animTimeSec
                        );
                    }
                    int outArgb = mod.resolveOutlineArgb();
                    renderCompositePass(
                            mainTarget, sdfView, pipe,
                            outArgb, outArgb, outArgb,
                            1.0F, masterAlpha,
                            0.0F, mod.outlineModeFloat(), mod.outlineWidth(), mod.outlineBrightness(),
                            0.0F, animTimeSec
                    );
                } else {
                    int primary = mod.resolvePrimaryArgb();
                    int secondary = mod.resolveSecondaryArgb(primary);
                    int headGlow = mod.resolveHeadGlowArgb(secondary);
                    renderCompositePass(
                            mainTarget, sdfView, pipe,
                            primary, secondary, headGlow,
                            mod.styleModeFloat(), masterAlpha,
                            fillStrength, mod.outlineModeFloat(), mod.outlineWidth(), mod.outlineBrightness(),
                            bloomVal, animTimeSec
                    );
                }
            }
        } else if (trailActive) {
            HandTrailRenderer.drawVanillaHandOverTrail(mainTarget, maskTarget);
        }
    }

    private static void renderBlurPass(
            RenderTarget mainTarget,
            TextureTarget blurOut,
            GpuTextureView sdfView,
            float blurStrength,
            float masterAlpha,
            boolean neonMode,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        BLUR_MAT.identity();
        BLUR_MAT.setColumn(0, SCRATCH_COL.set(blurStrength, masterAlpha, neonMode ? 1.0F : 0.0F, timeSec));
        BLUR_MAT.setColumn(3, SCRATCH_COL.set(1.0F, 0.0F, 0.0F, 1.0F));
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, BLUR_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandChams Blur",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(BLUR_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", blurOut.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", maskTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler2", sdfView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void renderDetailPass(
            RenderTarget mainTarget,
            GpuTextureView sdfView,
            float detailAlpha,
            boolean neonMode,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        SCRATCH_COLOR.set(1.0F, 1.0F, 1.0F, detailAlpha);
        DETAIL_MAT.identity();
        DETAIL_MAT.setColumn(0, SCRATCH_COL.set(neonMode ? 1.0F : 0.0F, timeSec, 0.0F, 0.0F));
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, DETAIL_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandChams Detail",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(DETAIL_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", maskTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", sdfView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void renderCompositePass(
            RenderTarget mainTarget,
            GpuTextureView sdfView,
            RenderPipeline pipeline,
            int primary,
            int secondary,
            int headGlow,
            float styleMode,
            float masterAlpha,
            float fillStrength,
            float outlineMode,
            float outlineWidth,
            float outlineBrightness,
            float bloomStrength,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }

        SCRATCH_COLOR.set(
                ((primary >> 16) & 0xFF) / 255.0F,
                ((primary >> 8) & 0xFF) / 255.0F,
                (primary & 0xFF) / 255.0F,
                masterAlpha
        );
        COMPOSITE_MAT.identity();
        COMPOSITE_MAT.setColumn(0, SCRATCH_COL.set(
                ((secondary >> 16) & 0xFF) / 255.0F,
                ((secondary >> 8) & 0xFF) / 255.0F,
                (secondary & 0xFF) / 255.0F,
                styleMode
        ));
        COMPOSITE_MAT.setColumn(1, SCRATCH_COL.set(
                0.0F,
                outlineMode,
                outlineWidth,
                bloomStrength
        ));
        COMPOSITE_MAT.setColumn(2, SCRATCH_COL.set(
                timeSec,
                ((headGlow >> 16) & 0xFF) / 255.0F,
                ((headGlow >> 8) & 0xFF) / 255.0F,
                (headGlow & 0xFF) / 255.0F
        ));
        COMPOSITE_MAT.setColumn(3, SCRATCH_COL.set(
                fillStrength,
                outlineBrightness,
                1.0F,
                1.0F
        ));

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, COMPOSITE_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandChams Composite",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", maskTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", sdfView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void ensureTargets(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && maskTarget != null) {
            return;
        }
        destroyTargets();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        maskTarget = new TextureTarget("hand_chams_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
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
        activeForPass = false;
        redirectedThisPass = false;
        destroyTargets();
        HandTrailRenderer.close();
    }
}
