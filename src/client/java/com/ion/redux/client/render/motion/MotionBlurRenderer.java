package com.ion.redux.client.render.motion;

import com.ion.redux.client.modules.visuals.MotionBlur;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class MotionBlurRenderer {
    private static final float REF_SHUTTER_BASE = 1.0F / 120.0F;
    private static final float MAX_BLUR_ANGLE_RAD = 0.085F;
    private static final float MAX_UV_SHIFT = 0.026F;
    private static final float TELEPORT_ANGLE_RAD = (float) Math.toRadians(110.0);
    private static final float MAX_OMEGA_RAD_S = 18.0F;
    private static final float MIN_OMEGA_EPS = 0.18F;
    private static final float MIN_BLUR_ANGLE_RAD = 0.0028F;

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier MOTION_BLUR_FSH = Identifier.fromNamespaceAndPath("redux", "core/motion_blur");

    private static final RenderPipeline DIRECTIONAL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/motion_blur_directional"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(MOTION_BLUR_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline ACCUM_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/motion_blur_accum"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(MOTION_BLUR_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                            BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();

    private static final Quaternionf PREV_VIEW_QUAT = new Quaternionf();
    private static final Quaternionf CURR_VIEW_QUAT = new Quaternionf();
    private static final Quaternionf DELTA_QUAT = new Quaternionf();
    private static final Quaternionf BLUR_QUAT = new Quaternionf();
    private static final Vector3f RAW_OMEGA = new Vector3f();
    private static final Vector3f SMOOTH_OMEGA = new Vector3f();
    private static final Vector3f BLUR_AXIS = new Vector3f();
    private static final Matrix4f BLUR_MAT = new Matrix4f();
    private static final Matrix4f PARAMS_MAT = new Matrix4f();
    private static final Vector4f PARAM_COL0 = new Vector4f();
    private static final Vector4f PARAM_COL1 = new Vector4f();

    private static boolean hasPrevPose;
    private static boolean hasAccumFrame;
    private static boolean lastAccumMode;
    private static long lastFrameNanos;
    private static float smoothDt = 1.0F / 60.0F;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget workTarget;

    private MotionBlurRenderer() {
    }

    public static void resetState() {
        hasPrevPose = false;
        hasAccumFrame = false;
        lastFrameNanos = 0L;
        smoothDt = 1.0F / 60.0F;
        SMOOTH_OMEGA.zero();
    }

    public static void render(RenderTarget mainTarget, @Nullable CameraRenderState camera, boolean afterHandPass) {
        MotionBlur mod = MotionBlur.getInstance();
        if (mod == null || !mod.isEnabled() || camera == null || !camera.initialized || camera.isPanoramicMode) {
            resetState();
            return;
        }
        if (MotionBlur.shouldBlurHand() != afterHandPass) {
            return;
        }
        if (mainTarget.width <= 0 || mainTarget.height <= 0 || mainTarget.getColorTexture() == null) {
            return;
        }

        ensureTarget(mainTarget);
        if (workTarget == null) {
            return;
        }

        long now = System.nanoTime();
        float rawDt = lastFrameNanos > 0L ? (now - lastFrameNanos) / 1.0E9F : (1.0F / 60.0F);
        lastFrameNanos = now;
        rawDt = Math.clamp(rawDt, 1.0F / 240.0F, 0.08F);
        smoothDt += (rawDt - smoothDt) * 0.2F;

        boolean accumMode = mod.isAccumulationMode();
        if (accumMode != lastAccumMode) {
            hasAccumFrame = false;
            lastAccumMode = accumMode;
        }

        if (accumMode) {
            renderAccumulation(mainTarget, mod, smoothDt);
        } else {
            renderDirectional(mainTarget, camera, mod, smoothDt);
        }
    }

    private static void renderDirectional(RenderTarget mainTarget, CameraRenderState camera, MotionBlur mod, float dt) {
        CURR_VIEW_QUAT.setFromUnnormalized(camera.viewRotationMatrix).normalize();

        if (!hasPrevPose) {
            PREV_VIEW_QUAT.set(CURR_VIEW_QUAT);
            SMOOTH_OMEGA.zero();
            hasPrevPose = true;
            return;
        }

        DELTA_QUAT.set(PREV_VIEW_QUAT).mul(-CURR_VIEW_QUAT.x, -CURR_VIEW_QUAT.y, -CURR_VIEW_QUAT.z, CURR_VIEW_QUAT.w);
        if (DELTA_QUAT.w < 0.0F) {
            DELTA_QUAT.set(-DELTA_QUAT.x, -DELTA_QUAT.y, -DELTA_QUAT.z, -DELTA_QUAT.w);
        }
        PREV_VIEW_QUAT.set(CURR_VIEW_QUAT);

        float halfAngle = (float) Math.acos(Math.clamp(DELTA_QUAT.w, -1.0F, 1.0F));
        float angle = halfAngle * 2.0F;
        if (angle > TELEPORT_ANGLE_RAD) {
            SMOOTH_OMEGA.zero();
            return;
        }

        float sinHalf = (float) Math.sin(halfAngle);
        if (angle > 1.0E-5F && sinHalf > 1.0E-5F) {
            float rawOmegaMag = Math.min(angle / dt, MAX_OMEGA_RAD_S);
            float scale = rawOmegaMag / sinHalf;
            RAW_OMEGA.set(DELTA_QUAT.x * scale, DELTA_QUAT.y * scale, DELTA_QUAT.z * scale);
        } else {
            RAW_OMEGA.zero();
        }

        float smooth = mod.smoothing();
        float alpha = smooth <= 0.001F ? 1.0F : 1.0F - (float) Math.pow(smooth, dt * 60.0F);
        SMOOTH_OMEGA.lerp(RAW_OMEGA, alpha);

        float omegaLen = SMOOTH_OMEGA.length();
        if (omegaLen < MIN_OMEGA_EPS) {
            SMOOTH_OMEGA.zero();
            return;
        }

        float strength = mod.strength();
        float blurAngle = Math.min(omegaLen * REF_SHUTTER_BASE * strength, MAX_BLUR_ANGLE_RAD);
        if (blurAngle < MIN_BLUR_ANGLE_RAD) {
            return;
        }

        if (workTarget == null) {
            return;
        }
        workTarget.copyColorFrom(mainTarget);

        BLUR_AXIS.set(SMOOTH_OMEGA).div(omegaLen);
        BLUR_QUAT.fromAxisAngleRad(BLUR_AXIS.x, BLUR_AXIS.y, BLUR_AXIS.z, blurAngle);
        BLUR_MAT.rotation(BLUR_QUAT);

        float projScaleX = Math.max(Math.abs(camera.projectionMatrix.m00()), 0.1F);
        float projScaleY = Math.max(Math.abs(camera.projectionMatrix.m11()), 0.1F);
        float maxUvShift = MAX_UV_SHIFT * (0.45F + 0.55F * strength);

        PARAM_COL0.set(0.0F, strength, projScaleX, projScaleY);
        PARAM_COL1.set(mod.samples(), maxUvShift, 0.0F, 0.0F);
        PARAMS_MAT.identity().setColumn(0, PARAM_COL0).setColumn(1, PARAM_COL1);

        executePass(DIRECTIONAL_PIPELINE, mainTarget, workTarget.getColorTextureView(), "MotionBlur Directional");
    }

    private static void renderAccumulation(RenderTarget mainTarget, MotionBlur mod, float dt) {
        if (workTarget == null) {
            return;
        }

        if (!hasAccumFrame) {
            workTarget.copyColorFrom(mainTarget);
            hasAccumFrame = true;
            return;
        }

        float strength = mod.strength();
        float baseBlend = Math.clamp(0.08F + strength * 0.48F, 0.0F, 0.58F);
        float blendFactor = (float) Math.pow(baseBlend, dt * 60.0F);

        BLUR_MAT.identity();
        PARAM_COL0.set(1.0F, strength, 1.0F, 1.0F);
        PARAM_COL1.set(1.0F, MAX_UV_SHIFT, blendFactor, 0.0F);
        PARAMS_MAT.identity().setColumn(0, PARAM_COL0).setColumn(1, PARAM_COL1);

        executePass(ACCUM_PIPELINE, mainTarget, workTarget.getColorTextureView(), "MotionBlur Accumulation");
        workTarget.copyColorFrom(mainTarget);
    }

    private static void executePass(RenderPipeline pipeline, RenderTarget mainTarget, GpuTextureView sourceView, String label) {
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(BLUR_MAT, ONE_COLOR, ZERO_OFFSET, PARAMS_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> label,
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", sourceView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void ensureTarget(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && workTarget != null) {
            return;
        }
        destroyTarget();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        workTarget = new TextureTarget("motion_blur_work", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
        hasAccumFrame = false;
    }

    private static void destroyTarget() {
        if (workTarget != null) {
            workTarget.destroyBuffers();
            workTarget = null;
        }
        baseWidth = 0;
        baseHeight = 0;
        hasAccumFrame = false;
    }

    public static void close() {
        resetState();
        destroyTarget();
    }
}
