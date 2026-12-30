package com.ion.redux.client.render.hand;

import com.ion.redux.client.modules.visuals.HandTrail;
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

public final class HandTrailRenderer {
    private static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier UPDATE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_trail_update");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_trail_composite");
    private static final Identifier PASSTHROUGH_FSH = Identifier.fromNamespaceAndPath("redux", "core/hand_passthrough");

    private static final RenderPipeline UPDATE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_trail_update"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(UPDATE_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_trail_composite"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(COMPOSITE_FSH)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline PASSTHROUGH_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hand_passthrough"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(PASSTHROUGH_FSH)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget trailA;
    private static @Nullable TextureTarget trailB;
    private static boolean ping;
    private static boolean needClear = true;
    private static boolean hasPrevCam;
    private static float lastYaw;
    private static float lastPitch;
    private static float smoothShiftX;
    private static float smoothShiftY;
    private static long lastFrameNanos;

    private HandTrailRenderer() {
    }

    public static void render(
            RenderTarget mainTarget,
            TextureTarget handMask,
            @Nullable TextureTarget sdfField,
            CameraRenderState camera,
            boolean smokeSync,
            float timeSec
    ) {
        HandTrail mod = HandTrail.getInstance();
        if (mod == null || !mod.isEnabled()) {
            needClear = true;
            hasPrevCam = false;
            return;
        }
        float masterAlpha = mod.resolveMasterAlpha();
        if (masterAlpha <= 0.002F) {
            return;
        }

        ensureTargets(mainTarget);
        if (trailA == null || trailB == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        float yaw = camera.yRot;
        float pitch = camera.xRot;
        float rawShiftX = 0.0F;
        float rawShiftY = 0.0F;
        if (hasPrevCam) {
            float dYaw = wrapDegrees(yaw - lastYaw);
            float dPitch = pitch - lastPitch;
            float phys = mod.physicsStrength();
            rawShiftX = Math.clamp(dYaw * 0.0055F * phys, -0.075F, 0.075F);
            rawShiftY = Math.clamp(-dPitch * 0.0065F * phys, -0.075F, 0.075F);
        }
        hasPrevCam = true;
        lastYaw = yaw;
        lastPitch = pitch;

        float inertiaSmooth = Math.min(1.0F, dt * 16.0F);
        smoothShiftX += (rawShiftX - smoothShiftX) * inertiaSmooth;
        smoothShiftY += (rawShiftY - smoothShiftY) * inertiaSmooth;

        TextureTarget prevTarget = ping ? trailB : trailA;
        TextureTarget currTarget = ping ? trailA : trailB;
        ping = !ping;

        if (needClear) {
            clearTarget(prevTarget);
            clearTarget(currTarget);
            needClear = false;
        }

        float len = Math.max(0.20F, mod.trailLength());
        float decayRate = 4.6F / (0.45F + len * 1.15F);
        float decay = (float) Math.exp(-decayRate * dt);
        float fireVal = mod.fireStrength();
        float smokeFlag = (smokeSync && sdfField != null) ? 1.0F : 0.0F;
        var sdfView = sdfField != null ? sdfField.getColorTextureView() : handMask.getColorTextureView();

        SCRATCH_MAT.identity();
        SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(smoothShiftX, smoothShiftY, dt, decay));
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(fireVal, timeSec, 0.65F, smokeFlag));
        GpuBufferSlice updateUniforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandTrail Update",
                currTarget.getColorTextureView(),
                Optional.of(ZERO_CLEAR)
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(UPDATE_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", updateUniforms);
            pass.setUniform("Sampler0", prevTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", handMask.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler2", sdfView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }

        int primary = mod.resolvePrimaryArgb();
        int secondary = mod.resolveSecondaryArgb(primary);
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
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(mod.bloomStrength(), timeSec, smokeFlag, 0.0F));
        GpuBufferSlice compUniforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, SCRATCH_MAT);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandTrail Composite",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", compUniforms);
            pass.setUniform("Sampler0", currTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", handMask.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler2", sdfView, linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void drawVanillaHandOverTrail(RenderTarget mainTarget, TextureTarget handMask) {
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandTrail Hand Overlay",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PASSTHROUGH_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("Sampler0", handMask.getColorTextureView(), linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void clearTarget(TextureTarget target) {
        try (RenderPass ignored = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HandTrail Clear",
                target.getColorTextureView(),
                Optional.of(ZERO_CLEAR)
        )) {
        }
    }

    private static float wrapDegrees(float value) {
        float v = value % 360.0F;
        if (v >= 180.0F) {
            v -= 360.0F;
        }
        if (v < -180.0F) {
            v += 360.0F;
        }
        return v;
    }

    private static void ensureTargets(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && trailA != null && trailB != null) {
            return;
        }
        destroyTargets();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        trailA = new TextureTarget("hand_trail_a", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
        trailB = new TextureTarget("hand_trail_b", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
        needClear = true;
    }

    private static void destroyTargets() {
        trailA = closeTarget(trailA);
        trailB = closeTarget(trailB);
        baseWidth = 0;
        baseHeight = 0;
        needClear = true;
    }

    private static @Nullable TextureTarget closeTarget(@Nullable TextureTarget target) {
        if (target != null) {
            target.destroyBuffers();
        }
        return null;
    }

    public static void reset() {
        needClear = true;
        hasPrevCam = false;
        smoothShiftX = 0.0F;
        smoothShiftY = 0.0F;
        lastFrameNanos = 0L;
    }

    public static void close() {
        reset();
        destroyTargets();
    }
}
