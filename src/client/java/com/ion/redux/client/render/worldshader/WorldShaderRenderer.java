package com.ion.redux.client.render.worldshader;

import com.ion.redux.client.modules.visuals.Ambience;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * Optimized multi-pass world post-shader pipeline for Ambience.
 * Performs half-res SSAO + contact shadows (with bilateral blur),
 * quarter/half-res volumetric sun/moon rays, 4-mip HDR bloom pyramid,
 * and a single full-resolution composite pass with lighting, water SSR,
 * atmospheric scattering, lens glare, ACES tone mapping, grading, and vignette.
 */
public final class WorldShaderRenderer {
    private static final int UNIFORM_BYTES = 368; // 23 * vec4 (std140)
    private static final int BLOOM_LEVELS = 4;

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier AO_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_ao");
    private static final Identifier AO_BLUR_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_ao_blur");
    private static final Identifier RAYS_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_rays");
    private static final Identifier BLOOM_SEED_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_bloom_seed");
    private static final Identifier BLOOM_MIP_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_bloom_mip");
    private static final Identifier COMPOSITE_FSH = Identifier.fromNamespaceAndPath("redux", "core/world_shader_composite");

    private static final ColorTargetState HDR_TARGET_STATE =
            new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL);

    private static final BindGroupLayout UNIFORM_LAYOUT = BindGroupLayout.builder()
            .withUniform("WorldShaderUniforms", UniformType.UNIFORM_BUFFER)
            .build();

    private static final BindGroupLayout EXTRA_SAMPLERS_LAYOUT = BindGroupLayout.builder()
            .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    private static final RenderPipeline AO_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_ao"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(AO_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline AO_BLUR_H_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_ao_blur_h"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(AO_BLUR_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline AO_BLUR_V_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_ao_blur_v"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(AO_BLUR_FSH)
                    .withShaderDefine("BLUR_VERTICAL")
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline RAYS_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_rays"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(RAYS_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(HDR_TARGET_STATE)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLOOM_SEED_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_bloom_seed"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(BLOOM_SEED_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(HDR_TARGET_STATE)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLOOM_DOWN_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_bloom_down"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(BLOOM_MIP_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(HDR_TARGET_STATE)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLOOM_UP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_bloom_up"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(BLOOM_MIP_FSH)
                    .withShaderDefine("BLOOM_UPSAMPLE")
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(HDR_TARGET_STATE)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/world_shader_composite"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(COMPOSITE_FSH)
                    .withBindGroupLayout(UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withBindGroupLayout(EXTRA_SAMPLERS_LAYOUT)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final long START_NANOS = System.nanoTime();
    private static final ByteBuffer UNIFORM_STAGING = ByteBuffer.allocateDirect(UNIFORM_BYTES).order(ByteOrder.nativeOrder());
    private static final WorldShaderPreset.Settings SETTINGS = new WorldShaderPreset.Settings();

    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Matrix4f INV_VIEW_PROJ = new Matrix4f();
    private static final Vector3f SUN_DIR = new Vector3f(0.35F, 0.78F, 0.15F).normalize();
    private static final Vector3f MOON_DIR = new Vector3f(-0.35F, -0.78F, -0.15F).normalize();
    private static final Vector3f ACTIVE_LIGHT_DIR = new Vector3f(0.35F, 0.78F, 0.15F).normalize();
    private static final Vector3f LIGHT_COLOR = new Vector3f(1.0F, 0.94F, 0.84F);
    private static final Vector3f SKY_COLOR = new Vector3f(0.42F, 0.62F, 0.92F);
    private static final Vector3f SUNRISE_COLOR = new Vector3f(1.0F, 0.56F, 0.28F);
    private static final Vector4f LIGHT_CLIP = new Vector4f();
    private static final Vector3f VIEW_FORWARD = new Vector3f();

    // Captured sky state from SkyRenderer
    private static boolean hasCapturedSky;
    private static float capturedSunAngle;
    private static float capturedMoonAngle;
    private static float capturedRainBrightness = 1.0F;
    private static float capturedStarBrightness;
    private static float capturedSunriseAlpha;
    private static int capturedDimType;

    // Fade-in smoothing for crisp zero-cost toggle off
    private static float fadeIn;
    private static long lastFrameNanos;
    private static boolean deferring3D;

    // GPU resources (allocated lazily only while enabled)
    private static @Nullable GpuBuffer uniformBuffer;
    private static @Nullable TextureTarget sceneCopy;
    private static @Nullable TextureTarget aoRaw;
    private static @Nullable TextureTarget aoTemp;
    private static @Nullable TextureTarget aoOut;
    private static @Nullable TextureTarget raysTarget;
    private static final @Nullable TextureTarget[] BLOOM_DOWN = new TextureTarget[BLOOM_LEVELS];
    private static final @Nullable TextureTarget[] BLOOM_UP = new TextureTarget[BLOOM_LEVELS - 1];

    private static int allocWidth;
    private static int allocHeight;
    private static int allocQuality = -1;

    private WorldShaderRenderer() {
    }

    public static void captureSkyState(SkyRenderState state) {
        if (state == null) {
            return;
        }
        hasCapturedSky = true;
        capturedSunAngle = state.sunAngle;
        capturedMoonAngle = state.moonAngle;
        capturedRainBrightness = Math.clamp(state.rainBrightness, 0.0F, 1.0F);
        capturedStarBrightness = Math.clamp(state.starBrightness, 0.0F, 1.0F);
        if (state.skyColor != null) {
            SKY_COLOR.set(state.skyColor.x(), state.skyColor.y(), state.skyColor.z());
        }
        if (state.sunriseAndSunsetColor != null) {
            SUNRISE_COLOR.set(
                    state.sunriseAndSunsetColor.x(),
                    state.sunriseAndSunsetColor.y(),
                    state.sunriseAndSunsetColor.z()
            );
            capturedSunriseAlpha = Math.clamp(state.sunriseAndSunsetColor.w(), 0.0F, 1.0F);
        } else {
            capturedSunriseAlpha = 0.0F;
        }
        if (state.skybox == DimensionType.Skybox.END) {
            capturedDimType = 2;
        } else if (state.skybox == DimensionType.Skybox.NONE) {
            capturedDimType = 1;
        } else {
            capturedDimType = 0;
        }
    }

    public static void beginFrame(@Nullable RenderTarget mainTarget, @Nullable CameraRenderState camera) {
        Ambience.fillWorldShaderSettings(SETTINGS);
        deferring3D = SETTINGS.enabled
                && SETTINGS.intensity > 0.002F
                && camera != null
                && camera.initialized
                && !camera.isPanoramicMode
                && mainTarget != null
                && mainTarget.width > 4
                && mainTarget.height > 4
                && mainTarget.getColorTexture() != null
                && mainTarget.getColorTextureView() != null
                && mainTarget.getDepthTextureView() != null
                && mainTarget.getColorTexture().getFormat() == GpuFormat.RGBA8_UNORM;
    }

    public static boolean isDeferring3D() {
        return deferring3D;
    }

    public static boolean render(RenderTarget mainTarget, CameraRenderState camera) {
        Ambience.fillWorldShaderSettings(SETTINGS);
        if (!SETTINGS.enabled || SETTINGS.intensity <= 0.002F) {
            fadeIn = 0.0F;
            lastFrameNanos = 0L;
            return false;
        }
        if (camera == null || !camera.initialized || camera.isPanoramicMode) {
            return false;
        }
        if (mainTarget.width <= 4 || mainTarget.height <= 4
                || mainTarget.getColorTexture() == null
                || mainTarget.getColorTextureView() == null
                || mainTarget.getDepthTextureView() == null) {
            return false;
        }
        // Only write to RGBA8 mainTarget with our RGBA8 composite pipeline
        if (mainTarget.getColorTexture().getFormat() != GpuFormat.RGBA8_UNORM) {
            return false;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.08F);
        lastFrameNanos = now;
        fadeIn = Math.min(1.0F, fadeIn + dt * 5.0F);
        float timeSec = (float) ((now - START_NANOS) / 1.0E9);

        WorldShaderPreset preset = SETTINGS.preset;
        WorldShaderPreset.Quality quality = SETTINGS.quality;

        ensureTargets(mainTarget, quality.id);
        if (sceneCopy == null) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        resolveAtmosphere(level);
        hasCapturedSky = false;

        int dimType = capturedDimType;
        if (level != null && !level.dimensionType().hasSkyLight() && dimType == 0) {
            dimType = 1;
        }

        float underwaterFlag = 0.0F;
        if (camera.fogType == FogType.WATER) {
            underwaterFlag = 1.0F;
        } else if (camera.fogType == FogType.LAVA) {
            underwaterFlag = 2.0F;
        } else if (camera.fogType == FogType.POWDER_SNOW) {
            underwaterFlag = 3.0F;
        }

        VIEW_PROJ.set(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        INV_VIEW_PROJ.set(VIEW_PROJ).invert();

        // Project active light direction into screen UV space
        VIEW_FORWARD.set(
                -camera.viewRotationMatrix.m02(),
                -camera.viewRotationMatrix.m12(),
                -camera.viewRotationMatrix.m22()
        );
        float forwardLen = VIEW_FORWARD.length();
        if (forwardLen > 1.0E-5F) {
            VIEW_FORWARD.div(forwardLen);
        } else {
            VIEW_FORWARD.set(0.0F, 0.0F, -1.0F);
        }

        float lightFacing = VIEW_FORWARD.dot(ACTIVE_LIGHT_DIR);
        LIGHT_CLIP.set(ACTIVE_LIGHT_DIR.x, ACTIVE_LIGHT_DIR.y, ACTIVE_LIGHT_DIR.z, 0.0F);
        VIEW_PROJ.transform(LIGHT_CLIP);
        float lightUvX = 0.5F;
        float lightUvY = 0.5F;
        float lightOnScreenVis = 0.0F;
        if (LIGHT_CLIP.w > 1.0E-4F) {
            float ndcX = LIGHT_CLIP.x / LIGHT_CLIP.w;
            float ndcY = LIGHT_CLIP.y / LIGHT_CLIP.w;
            lightUvX = ndcX * 0.5F + 0.5F;
            lightUvY = ndcY * 0.5F + 0.5F;
            // Smooth falloff as sun drifts past screen border
            float edgeDist = Math.max(Math.abs(ndcX) - 0.85F, Math.abs(ndcY) - 0.85F);
            float onScreen = 1.0F - smoothstep(0.0F, 1.35F, Math.max(0.0F, edgeDist));
            lightOnScreenVis = smoothstep(0.02F, 0.32F, lightFacing) * onScreen;
        }

        float dayFactor = resolveDayFactor();
        float sunHeightVis = smoothstep(-0.14F, 0.08F, ACTIVE_LIGHT_DIR.y);
        float rainClear = dimType == 0 ? capturedRainBrightness : 1.0F;

        boolean useAO = (SETTINGS.ssao || SETTINGS.contactShadows) && SETTINGS.shadowScale > 0.01F;
        boolean useRays = SETTINGS.sunRays && SETTINGS.rayScale > 0.01F
                && dimType == 0 && underwaterFlag < 0.5F
                && lightFacing > -0.10F && sunHeightVis > 0.01F && rainClear > 0.05F;
        boolean useBloom = SETTINGS.bloom && SETTINGS.glowScale > 0.01F;

        Vec3 camPos = camera.pos != null ? camera.pos : Vec3.ZERO;
        float master = Math.clamp(SETTINGS.intensity * fadeIn, 0.0F, 1.5F);
        float depthFar = Math.max(16.0F, camera.depthFar);

        GpuBuffer ubo = ensureUniformBuffer();
        uploadUniforms(
                ubo,
                camPos, timeSec, dayFactor,
                lightUvX, lightUvY, lightFacing, lightOnScreenVis,
                rainClear, dimType,
                mainTarget.width, mainTarget.height, quality.id, master,
                useAO, useRays, useBloom, underwaterFlag, depthFar,
                preset
        );

        // Copy main world color once (fast GPU blit)
        sceneCopy.copyColorFrom(mainTarget);

        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuTextureView sceneView = sceneCopy.getColorTextureView();
        GpuTextureView depthView = mainTarget.getDepthTextureView();

        // 1. Half-res SSAO + Directional Contact Shadows + Bilateral Smooth
        GpuTextureView aoResultView = sceneView;
        if (useAO && aoRaw != null && aoTemp != null && aoOut != null) {
            runPass("WorldShader AO", AO_PIPELINE, ubo, aoRaw, depthView, nearest, null, null);
            if (quality.id >= 1) {
                runPass("WorldShader AO Blur H", AO_BLUR_H_PIPELINE, ubo, aoTemp, aoRaw.getColorTextureView(), linear, null, null);
                runPass("WorldShader AO Blur V", AO_BLUR_V_PIPELINE, ubo, aoOut, aoTemp.getColorTextureView(), linear, null, null);
                aoResultView = aoOut.getColorTextureView();
            } else {
                aoResultView = aoRaw.getColorTextureView();
            }
        }

        // 2. Quarter/Half-res Volumetric Sun / Moon Rays
        GpuTextureView raysResultView = sceneView;
        if (useRays && raysTarget != null) {
            runPass("WorldShader Rays", RAYS_PIPELINE, ubo, raysTarget, sceneView, linear, depthView, nearest);
            raysResultView = raysTarget.getColorTextureView();
        }

        // 3. Multi-mip HDR Bloom Pyramid (Jimenez 13-tap downsample + 9-tap tent upsample)
        GpuTextureView bloomResultView = sceneView;
        if (useBloom && BLOOM_DOWN[0] != null) {
            int levels = quality.id == 0 ? 3 : BLOOM_LEVELS;
            runPass("WorldShader Bloom Seed", BLOOM_SEED_PIPELINE, ubo, BLOOM_DOWN[0], sceneView, linear, null, null);
            for (int i = 1; i < levels; i++) {
                TextureTarget src = BLOOM_DOWN[i - 1];
                TextureTarget dst = BLOOM_DOWN[i];
                if (src == null || dst == null) {
                    levels = i;
                    break;
                }
                runPass("WorldShader Bloom Down", BLOOM_DOWN_PIPELINE, ubo, dst, src.getColorTextureView(), linear, null, null);
            }
            GpuTextureView current = BLOOM_DOWN[levels - 1].getColorTextureView();
            for (int i = levels - 2; i >= 0; i--) {
                TextureTarget base = BLOOM_DOWN[i];
                TextureTarget dst = BLOOM_UP[i];
                if (base == null || dst == null) {
                    break;
                }
                runPass("WorldShader Bloom Up", BLOOM_UP_PIPELINE, ubo, dst, current, linear, base.getColorTextureView(), linear);
                current = dst.getColorTextureView();
            }
            bloomResultView = current;
        }

        // 4. Full-res Unified Composite Pass
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WorldShader Composite",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("WorldShaderUniforms", ubo);
            pass.setUniform("Sampler0", sceneView, linear);
            pass.setUniform("Sampler1", depthView, nearest);
            pass.setUniform("Sampler2", aoResultView, linear);
            pass.setUniform("Sampler3", raysResultView, linear);
            pass.setUniform("Sampler4", bloomResultView, linear);
            pass.draw(3, 1, 0, 0);
        }
        return true;
    }

    private static void runPass(
            String label,
            RenderPipeline pipeline,
            GpuBuffer ubo,
            TextureTarget target,
            GpuTextureView s0,
            GpuSampler samp0,
            @Nullable GpuTextureView s1,
            @Nullable GpuSampler samp1
    ) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> label,
                target.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("WorldShaderUniforms", ubo);
            pass.setUniform("Sampler0", s0, samp0);
            if (s1 != null && samp1 != null) {
                pass.setUniform("Sampler1", s1, samp1);
            }
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void resolveAtmosphere(@Nullable ClientLevel level) {
        if (hasCapturedSky) {
            // Exact match to SkyRenderer: rotateY(-90 deg) * rotateX(angle) * (0, 1, 0) = (-sin(angle), cos(angle), 0)
            SUN_DIR.set((float) -Math.sin(capturedSunAngle), (float) Math.cos(capturedSunAngle), 0.0F);
            MOON_DIR.set((float) -Math.sin(capturedMoonAngle), (float) Math.cos(capturedMoonAngle), 0.0F);
            if (SUN_DIR.lengthSquared() > 1.0E-4F) {
                SUN_DIR.normalize();
            }
            if (MOON_DIR.lengthSquared() > 1.0E-4F) {
                MOON_DIR.normalize();
            }
        } else if (level != null) {
            double rawTicks;
            if (Ambience.shouldOverrideTime()) {
                rawTicks = Ambience.getTimeTicks();
            } else {
                Optional<Holder<WorldClock>> clockOpt = level.dimensionType().defaultClock();
                if (clockOpt.isPresent()) {
                    ClockInstance clock = level.clockManager().getInstance(clockOpt.get());
                    rawTicks = clock.totalTicks() + clock.partialTick();
                } else {
                    rawTicks = 6000.0;
                }
            }
            double t = ((rawTicks % 24000.0) + 24000.0) % 24000.0;
            // Approximate MC sun angle: 0 at noon (6000), -pi/2 at sunrise (0), +pi/2 at sunset (12000)
            float angle = (float) (((t - 6000.0) / 24000.0) * (Math.PI * 2.0));
            SUN_DIR.set((float) -Math.sin(angle), (float) Math.cos(angle), 0.0F).normalize();
            MOON_DIR.set(-SUN_DIR.x, -SUN_DIR.y, 0.0F).normalize();
            capturedRainBrightness = 1.0F - Ambience.getRawRainLevel(level, 1.0F) * 0.72F
                    - Ambience.getRawThunderLevel(level, 1.0F) * 0.25F;
            capturedRainBrightness = Math.clamp(capturedRainBrightness, 0.05F, 1.0F);
            capturedDimType = level.dimensionType().hasSkyLight() ? 0 : 1;
            SKY_COLOR.set(0.45F, 0.65F, 0.94F);
            capturedSunriseAlpha = Math.max(0.0F, 1.0F - Math.abs(SUN_DIR.y) * 3.6F) * 0.75F;
            SUNRISE_COLOR.set(1.0F, 0.56F, 0.28F);
        }

        // Smooth handoff between sun (day/golden hour) and moon (night)
        float day = resolveDayFactor();
        if (SUN_DIR.y >= -0.10F) {
            ACTIVE_LIGHT_DIR.set(SUN_DIR);
            // Warm amber near horizon -> crisp sunlit warm-white at noon
            float lowSun = 1.0F - smoothstep(0.04F, 0.55F, Math.max(0.0F, SUN_DIR.y));
            float warmMix = Math.clamp(lowSun * 0.85F + capturedSunriseAlpha * 0.5F, 0.0F, 1.0F);
            float lr = lerp(1.00F, 1.00F, warmMix);
            float lg = lerp(0.95F, 0.66F, warmMix);
            float lb = lerp(0.84F, 0.36F, warmMix);
            // Soften during overcast rain
            float clear = capturedRainBrightness;
            LIGHT_COLOR.set(
                    lerp(0.76F, lr, clear),
                    lerp(0.80F, lg, clear),
                    lerp(0.86F, lb, clear)
            );
        } else {
            ACTIVE_LIGHT_DIR.set(MOON_DIR);
            float nightStrength = 1.0F - day;
            LIGHT_COLOR.set(
                    lerp(0.85F, 0.54F, nightStrength),
                    lerp(0.82F, 0.68F, nightStrength),
                    lerp(0.90F, 0.98F, nightStrength)
            );
        }
    }

    private static float resolveDayFactor() {
        return smoothstep(-0.18F, 0.24F, SUN_DIR.y);
    }

    private static void uploadUniforms(
            GpuBuffer ubo,
            Vec3 camPos,
            float timeSec,
            float dayFactor,
            float lightUvX,
            float lightUvY,
            float lightFacing,
            float lightOnScreenVis,
            float rainClear,
            int dimType,
            int width,
            int height,
            int qualityId,
            float master,
            boolean useAO,
            boolean useRays,
            boolean useBloom,
            float underwaterFlag,
            float depthFar,
            WorldShaderPreset preset
    ) {
        // Keep world position wrapped modulo 256 for crisp water wave precision at huge coordinates
        float wrappedX = (float) (camPos.x - Math.floor(camPos.x / 256.0) * 256.0);
        float wrappedY = (float) camPos.y;
        float wrappedZ = (float) (camPos.z - Math.floor(camPos.z / 256.0) * 256.0);

        UNIFORM_STAGING.clear();
        // 0..63: InvViewProj
        INV_VIEW_PROJ.get(0, UNIFORM_STAGING);
        // 64..127: ViewProj
        VIEW_PROJ.get(64, UNIFORM_STAGING);
        UNIFORM_STAGING.position(128);
        // 128..143: CameraPosAndTime
        UNIFORM_STAGING.putFloat(wrappedX).putFloat(wrappedY).putFloat(wrappedZ).putFloat(timeSec);
        // 144..159: LightDirAndDay
        UNIFORM_STAGING.putFloat(ACTIVE_LIGHT_DIR.x).putFloat(ACTIVE_LIGHT_DIR.y).putFloat(ACTIVE_LIGHT_DIR.z).putFloat(dayFactor);
        // 160..175: SunScreenAndVis
        UNIFORM_STAGING.putFloat(lightUvX).putFloat(lightUvY).putFloat(lightFacing).putFloat(lightOnScreenVis);
        // 176..191: SunColorAndRain
        UNIFORM_STAGING.putFloat(LIGHT_COLOR.x).putFloat(LIGHT_COLOR.y).putFloat(LIGHT_COLOR.z).putFloat(rainClear);
        // 192..207: FogColorAndDim
        UNIFORM_STAGING.putFloat(SKY_COLOR.x).putFloat(SKY_COLOR.y).putFloat(SKY_COLOR.z).putFloat((float) dimType);
        // 208..223: ResolutionAndQuality
        UNIFORM_STAGING.putFloat((float) width).putFloat((float) height).putFloat((float) qualityId).putFloat(master);
        // 224..239: EffectFlags0 (sunRays, bloom, ssao, contactShadows)
        UNIFORM_STAGING.putFloat(useRays ? 1.0F : 0.0F)
                .putFloat(useBloom ? 1.0F : 0.0F)
                .putFloat(useAO && SETTINGS.ssao ? 1.0F : 0.0F)
                .putFloat(useAO && SETTINGS.contactShadows && dimType == 0 ? 1.0F : 0.0F);
        // 240..255: EffectFlags1 (waterSSR, atmosphere, tonemap, lensFlare)
        UNIFORM_STAGING.putFloat(SETTINGS.waterSSR && dimType == 0 && underwaterFlag < 0.5F ? 1.0F : 0.0F)
                .putFloat(SETTINGS.atmosphere ? 1.0F : 0.0F)
                .putFloat(SETTINGS.tonemap ? 1.0F : 0.0F)
                .putFloat(SETTINGS.lensFlare && dimType == 0 && underwaterFlag < 0.5F ? 1.0F : 0.0F);
        // 256..271: EffectFlags2 (vignette, sharpen, underwaterFlag, depthFar)
        UNIFORM_STAGING.putFloat(SETTINGS.vignette ? 1.0F : 0.0F)
                .putFloat(SETTINGS.sharpen ? 1.0F : 0.0F)
                .putFloat(underwaterFlag)
                .putFloat(depthFar);
        // 272..287: TuneBloom
        UNIFORM_STAGING.putFloat(preset.bloomThreshold)
                .putFloat(preset.bloomKnee)
                .putFloat(preset.bloomStrength * SETTINGS.glowScale)
                .putFloat(preset.emissiveBoost);
        // 288..303: TuneRaysAO
        UNIFORM_STAGING.putFloat(preset.rayStrength * SETTINGS.rayScale)
                .putFloat(preset.rayDensity)
                .putFloat(preset.ssaoStrength * SETTINGS.shadowScale)
                .putFloat(preset.contactShadowStrength * SETTINGS.shadowScale);
        // 304..319: TuneAtmosphere
        UNIFORM_STAGING.putFloat(preset.fogScatter * SETTINGS.atmosphereScale)
                .putFloat(preset.fogHeightFalloff)
                .putFloat(preset.waterStrength)
                .putFloat(preset.sunWarmth);
        // 320..335: TuneGrade0
        UNIFORM_STAGING.putFloat(SETTINGS.exposure)
                .putFloat(preset.contrast)
                .putFloat(preset.saturation * SETTINGS.saturationScale)
                .putFloat(preset.vibrance);
        // 336..351: TuneGrade1
        UNIFORM_STAGING.putFloat(preset.vignette)
                .putFloat(preset.lensFlare)
                .putFloat(preset.sharpen)
                .putFloat(preset.chromaticScale * SETTINGS.chromaticScale * 5.0F);
        // 352..367: TuneColor
        UNIFORM_STAGING.putFloat(preset.shadowCoolness)
                .putFloat((float) preset.id)
                .putFloat(preset.rayDecay)
                .putFloat(preset.bloomSpread);

        UNIFORM_STAGING.position(UNIFORM_BYTES);
        UNIFORM_STAGING.flip();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(ubo.slice(), UNIFORM_STAGING);
    }

    private static GpuBuffer ensureUniformBuffer() {
        if (uniformBuffer == null || uniformBuffer.isClosed()) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "WorldShaderUniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_BYTES
            );
        }
        return uniformBuffer;
    }

    private static void ensureTargets(RenderTarget mainTarget, int qualityId) {
        if (sceneCopy != null
                && mainTarget.width == allocWidth
                && mainTarget.height == allocHeight
                && qualityId == allocQuality) {
            return;
        }
        destroyTargets();
        allocWidth = mainTarget.width;
        allocHeight = mainTarget.height;
        allocQuality = qualityId;

        sceneCopy = new TextureTarget("world_shader_scene", allocWidth, allocHeight, GpuFormat.RGBA8_UNORM, null);

        int halfW = Math.max(1, (allocWidth + 1) >> 1);
        int halfH = Math.max(1, (allocHeight + 1) >> 1);
        aoRaw = new TextureTarget("world_shader_ao_raw", halfW, halfH, GpuFormat.RGBA8_UNORM, null);
        aoTemp = new TextureTarget("world_shader_ao_tmp", halfW, halfH, GpuFormat.RGBA8_UNORM, null);
        aoOut = new TextureTarget("world_shader_ao_out", halfW, halfH, GpuFormat.RGBA8_UNORM, null);

        // Quarter-res rays on Low/Medium (16x fewer pixels!), half-res on High
        int rayShift = qualityId >= 2 ? 1 : 2;
        int rayW = Math.max(1, allocWidth >> rayShift);
        int rayH = Math.max(1, allocHeight >> rayShift);
        raysTarget = new TextureTarget("world_shader_rays", rayW, rayH, GpuFormat.RGBA16_FLOAT, null);

        int bw = allocWidth;
        int bh = allocHeight;
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            bw = Math.max(1, (bw + 1) >> 1);
            bh = Math.max(1, (bh + 1) >> 1);
            BLOOM_DOWN[i] = new TextureTarget("world_shader_bloom_d" + i, bw, bh, GpuFormat.RGBA16_FLOAT, null);
            if (i < BLOOM_LEVELS - 1) {
                BLOOM_UP[i] = new TextureTarget("world_shader_bloom_u" + i, bw, bh, GpuFormat.RGBA16_FLOAT, null);
            }
        }
    }

    private static void destroyTargets() {
        sceneCopy = closeTarget(sceneCopy);
        aoRaw = closeTarget(aoRaw);
        aoTemp = closeTarget(aoTemp);
        aoOut = closeTarget(aoOut);
        raysTarget = closeTarget(raysTarget);
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            BLOOM_DOWN[i] = closeTarget(BLOOM_DOWN[i]);
        }
        for (int i = 0; i < BLOOM_LEVELS - 1; i++) {
            BLOOM_UP[i] = closeTarget(BLOOM_UP[i]);
        }
        allocWidth = 0;
        allocHeight = 0;
        allocQuality = -1;
    }

    private static @Nullable TextureTarget closeTarget(@Nullable TextureTarget target) {
        if (target != null) {
            target.destroyBuffers();
        }
        return null;
    }

    public static void close() {
        destroyTargets();
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        hasCapturedSky = false;
        deferring3D = false;
        fadeIn = 0.0F;
        lastFrameNanos = 0L;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.clamp((x - edge0) / Math.max(edge1 - edge0, 1.0E-5F), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
