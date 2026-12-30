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
    private static final Identifier REFRACT_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_refract");
    private static final Identifier DETAIL_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_detail");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_composite");
    private static final Identifier MODES_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_chams_modes");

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

    private static final RenderPipeline REFRACT_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_refract"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(REFRACT_FSH)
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

    private static final RenderPipeline MODES_COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_modes"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(MODES_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline MODES_COMPOSITE_NORMAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_chams_modes_normal"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(MODES_FSH)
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
    private static final Vector3f SCRATCH_OFFSET = new Vector3f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static boolean redirectedThisPass;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private HandChamsRenderer() {
    }

    public static @Nullable GpuTextureView captureHandPass(RenderTarget mainTarget) {
        HandChams mod = HandChams.getInstance();
        boolean chamsActive = mod != null && HandChams.shouldApplyCurrentHand() && mod.resolveMasterAlpha() > 0.002F;
        if (!chamsActive && !HandTrail.isActive()) {
            return null;
        }
        ensureTargets(mainTarget);
        GpuTextureView maskView = maskTarget == null ? null : maskTarget.getColorTextureView();
        redirectedThisPass = maskView != null;
        return maskView;
    }

    public static void finishPass(RenderTarget mainTarget, CameraRenderState camera) {
        boolean shouldComposite = redirectedThisPass && maskTarget != null;
        redirectedThisPass = false;
        if (!shouldComposite) {
            if (camera.isFirstPerson) {
                HandTrailRenderer.reset();
            }
            return;
        }

        composite(mainTarget, camera, true);
    }

    static GpuTextureView thirdPersonMask(RenderTarget mainTarget) {
        ensureTargets(mainTarget);
        return maskTarget.getColorTextureView();
    }

    static void compositeThirdPerson(RenderTarget mainTarget, CameraRenderState camera) {
        SharedPostTargets.invalidateWorldBlur();
        composite(mainTarget, camera, false);
    }

    private static void composite(RenderTarget mainTarget, CameraRenderState camera, boolean firstPerson) {
        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);
        boolean trailActive = HandTrail.isActive();
        HandChams mod = HandChams.getInstance();
        boolean chamsActive = firstPerson
                ? mod != null && HandChams.shouldApplyCurrentHand() && mod.resolveMasterAlpha() > 0.002F
                : HandChams.affectsThirdPersonArms();
        int chamsMode = chamsActive ? mod.chamsModeIndex() : HandChams.MODE_INDEX_CLASSIC;
        boolean smokeMode = false;
        float bloomVal = chamsActive ? mod.bloomStrength() : 0.0F;
        float animTimeSec = chamsActive ? (timeSec * mod.animSpeed()) : timeSec;

        boolean needSdfField = chamsActive && (chamsMode > HandChams.MODE_INDEX_CLASSIC || bloomVal > 0.01F || smokeMode);
        float sdfCaptureStrength = (smokeMode || chamsMode > HandChams.MODE_INDEX_CLASSIC)
                ? Math.max(bloomVal, 0.85F)
                : bloomVal;
        TextureTarget bloomOut = needSdfField
                ? SharedPostTargets.captureSilhouetteBloom(mainTarget, maskTarget, sdfCaptureStrength)
                : null;

        if (trailActive) {
            HandTrailRenderer.render(mainTarget, maskTarget, bloomOut, camera, smokeMode, smokeMode ? animTimeSec : timeSec);
        }

        if (chamsActive) {
            float masterAlpha = mod.resolveMasterAlpha();
            float blurVal = mod.blurStrength();
            float detailMix = mod.detailMix();
            float fillStrength = mod.fillStrength() * mod.resolveFillAlpha();
            boolean outlineEnabled = mod.isOutlineEnabled();
            boolean normalBlend = mod.isNormalBlend();
            GpuTextureView sdfView = bloomOut != null ? bloomOut.getColorTextureView() : maskTarget.getColorTextureView();

            int primary = mod.resolvePrimaryArgb();
            int secondary = mod.resolveSecondaryArgb(primary);
            int headGlow = mod.resolveHeadGlowArgb(secondary);

            if (chamsMode == HandChams.MODE_INDEX_LIQUID_GLASS) {
                int glassLevels = blurVal < 0.35F ? 1 : (blurVal < 1.15F ? 2 : 3);
                TextureTarget glassBlur = SharedPostTargets.captureLiquidGlassBlur(mainTarget, glassLevels);
                if (glassBlur != null) {
                    renderBackdropPass(mainTarget, glassBlur, sdfView, blurVal, masterAlpha, smokeMode, animTimeSec, 0.0F);
                }
            } else if (blurVal > 0.01F) {
                TextureTarget worldBlur = SharedPostTargets.captureWorldBlur(mainTarget, blurVal >= 0.55F, true);
                if (worldBlur != null) {
                    if (chamsMode == HandChams.MODE_INDEX_ASCII) {
                        renderBackdropPass(mainTarget, worldBlur, sdfView, blurVal, masterAlpha, smokeMode, animTimeSec, 1.0F);
                    } else {
                        renderBlurPass(mainTarget, worldBlur, sdfView, blurVal, masterAlpha, smokeMode, animTimeSec);
                    }
                }
            }
            if (detailMix > 0.005F && chamsMode != HandChams.MODE_INDEX_ASCII) {
                // Cap overlay alpha so high Detail never fully erases Blur or Liquid Glass refraction beneath.
                renderDetailPass(mainTarget, sdfView, detailMix * 0.55F * masterAlpha, smokeMode, animTimeSec);
            }
            float effectiveFill = switch (chamsMode) {
                case HandChams.MODE_INDEX_SHADER -> 0.78F;
                case HandChams.MODE_INDEX_ASCII -> 0.85F;
                default -> fillStrength;
            };
            boolean hasCompositeContent = effectiveFill > 0.002F || bloomVal > 0.01F || outlineEnabled;
            if (hasCompositeContent) {
                RenderPipeline classicPipe = normalBlend ? COMPOSITE_NORMAL_PIPELINE : COMPOSITE_PIPELINE;
                RenderPipeline modePipe = normalBlend ? MODES_COMPOSITE_NORMAL_PIPELINE : MODES_COMPOSITE_PIPELINE;
                if (chamsMode == HandChams.MODE_INDEX_CLASSIC) {
                    renderCompositePass(
                            mainTarget, sdfView, classicPipe,
                            primary, secondary, headGlow,
                            mod.styleModeFloat(), masterAlpha,
                            effectiveFill, mod.outlineModeFloat(), mod.outlineWidth(), mod.outlineBrightness(),
                            bloomVal, animTimeSec
                    );
                } else {
                    renderModeCompositePass(
                            mainTarget, sdfView, modePipe,
                            chamsMode, normalBlend,
                            primary, secondary, headGlow,
                            mod.styleModeFloat(), masterAlpha,
                            effectiveFill, mod.outlineModeFloat(), mod.outlineWidth(), mod.outlineBrightness(),
                            bloomVal, blurVal, detailMix, animTimeSec
                    );
                }
            }
        } else if (firstPerson) {
            HandTrailRenderer.drawVanillaHandOverTrail(mainTarget, maskTarget);
        }
    }

    private static void renderBlurPass(
            RenderTarget mainTarget,
            TextureTarget blurOut,
            GpuTextureView sdfView,
            float blurStrength,
            float masterAlpha,
            boolean smokeMode,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        BLUR_MAT.identity();
        BLUR_MAT.setColumn(0, SCRATCH_COL.set(blurStrength, masterAlpha, smokeMode ? 1.0F : 0.0F, timeSec));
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

    private static void renderBackdropPass(
            RenderTarget mainTarget,
            TextureTarget blurOut,
            GpuTextureView sdfView,
            float blurStrength,
            float masterAlpha,
            boolean smokeMode,
            float timeSec,
            float backdropMode
    ) {
        if (maskTarget == null) {
            return;
        }
        SCRATCH_OFFSET.set(backdropMode, 0.0F, 0.0F);
        BLUR_MAT.identity();
        BLUR_MAT.setColumn(0, SCRATCH_COL.set(blurStrength, masterAlpha, smokeMode ? 1.0F : 0.0F, timeSec));
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, SCRATCH_OFFSET, BLUR_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandChams Backdrop",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(REFRACT_PIPELINE));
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
            boolean smokeMode,
            float timeSec
    ) {
        if (maskTarget == null) {
            return;
        }
        SCRATCH_COLOR.set(1.0F, 1.0F, 1.0F, detailAlpha);
        DETAIL_MAT.identity();
        DETAIL_MAT.setColumn(0, SCRATCH_COL.set(smokeMode ? 1.0F : 0.0F, timeSec, 0.0F, 0.0F));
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

    private static void renderModeCompositePass(
            RenderTarget mainTarget,
            GpuTextureView sdfView,
            RenderPipeline pipeline,
            int chamsMode,
            boolean normalBlend,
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
            float blurStrength,
            float detailMix,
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
        SCRATCH_OFFSET.set(chamsMode, blurStrength, detailMix);
        COMPOSITE_MAT.identity();
        COMPOSITE_MAT.setColumn(0, SCRATCH_COL.set(
                ((secondary >> 16) & 0xFF) / 255.0F,
                ((secondary >> 8) & 0xFF) / 255.0F,
                (secondary & 0xFF) / 255.0F,
                styleMode
        ));
        COMPOSITE_MAT.setColumn(1, SCRATCH_COL.set(
                fillStrength,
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
                outlineBrightness,
                normalBlend ? 1.0F : 0.0F,
                0.0F,
                1.0F
        ));

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, SCRATCH_OFFSET, COMPOSITE_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandChams Mode Composite",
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
        redirectedThisPass = false;
        destroyTargets();
        HandTrailRenderer.close();
    }
}
