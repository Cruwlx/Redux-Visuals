package com.ion.redux.client.render.weather;

import com.ion.redux.client.modules.visuals.Ambience;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class WeatherWorldRenderer {
    private static final int UNIFORM_BYTES = 256; // 16 * 16 bytes (std140)
    private static final int PARTICLE_COUNT = 4096;

    private static final Identifier SCREENQUAD_VSH = Identifier.withDefaultNamespace("core/screenquad");
    private static final Identifier WEATHER_SKY_ID = Identifier.fromNamespaceAndPath("redux", "core/weather_sky");
    private static final Identifier WEATHER_WORLD_FSH = Identifier.fromNamespaceAndPath("redux", "core/weather_world");
    private static final Identifier WEATHER_PRECIP_ID = Identifier.fromNamespaceAndPath("redux", "core/weather_precip");

    private static final BindGroupLayout WEATHER_UNIFORM_LAYOUT = BindGroupLayout.builder()
            .withUniform("WeatherUniforms", UniformType.UNIFORM_BUFFER)
            .build();

    private static final BindGroupLayout TRACK_SAMPLER_LAYOUT = BindGroupLayout.builder()
            .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    private static final RenderPipeline SKY_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/weather_sky"))
                    .withVertexShader(WEATHER_SKY_ID)
                    .withFragmentShader(WEATHER_SKY_ID)
                    .withBindGroupLayout(WEATHER_UNIFORM_LAYOUT)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline WORLD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/weather_world"))
                    .withVertexShader(SCREENQUAD_VSH)
                    .withFragmentShader(WEATHER_WORLD_FSH)
                    .withBindGroupLayout(WEATHER_UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
                    .withBindGroupLayout(TRACK_SAMPLER_LAYOUT)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline PRECIP_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/weather_precip"))
                    .withVertexShader(WEATHER_PRECIP_ID)
                    .withFragmentShader(WEATHER_PRECIP_ID)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(WEATHER_UNIFORM_LAYOUT)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final WeatherState STATE = new WeatherState();
    private static final ByteBuffer UNIFORM_STAGING = ByteBuffer.allocateDirect(UNIFORM_BYTES).order(ByteOrder.nativeOrder());
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Matrix4f INV_VIEW_PROJ = new Matrix4f();
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();

    private static @Nullable GpuBuffer uniformBuffer;
    private static @Nullable GpuBuffer skyCubeBuffer;
    private static @Nullable GpuBuffer particleBuffer;
    private static @Nullable TextureTarget workTarget;
    private static int workWidth;
    private static int workHeight;
    private static boolean renderedWorldThisFrame;
    private static boolean updatedThisFrame;

    private WeatherWorldRenderer() {
    }

    public static void beginFrame() {
        renderedWorldThisFrame = false;
        updatedThisFrame = false;
    }

    public static float getDayFactor() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            STATE.refreshAtmosphere(mc, mc.level);
        }
        return STATE.dayFactor();
    }

    public static float getRawRainSmoothed() {
        return STATE.rainLevel();
    }

    public static float getRawThunderSmoothed() {
        return STATE.thunderLevel();
    }

    public static float getWeatherBrightness() {
        return STATE.weatherBrightness();
    }

    public static boolean isWeatherActiveOrFading() {
        return Ambience.getWeatherMode().isActive() || STATE.intensity() > 0.002F;
    }

    private static void ensureUpdated() {
        if (!updatedThisFrame) {
            STATE.update(Ambience.getWeatherMode());
            updatedThisFrame = true;
        }
    }

    public static void renderSky(RenderTarget renderTarget, GpuBufferSlice fogBuffer, SkyRenderState skyState) {
        ensureUpdated();
        WeatherMode mode = STATE.displayMode();
        if (!mode.isActive() || STATE.intensity() <= 0.002F) {
            return;
        }
        STATE.updateSunFromSkyState(skyState.sunAngle, skyState.starBrightness);

        Minecraft mc = Minecraft.getInstance();
        Vec3 camPos = mc.gameRenderer != null && mc.gameRenderer.mainCamera() != null
                ? mc.gameRenderer.mainCamera().position()
                : Vec3.ZERO;

        GpuBuffer ubo = ensureUniformBuffer();
        uploadUniforms(ubo, VIEW_PROJ.identity(), INV_VIEW_PROJ.identity(), camPos.x, camPos.y, camPos.z, 1000.0F, false, false, false);

        GpuBuffer cube = ensureSkyCubeBuffer();
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(36);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(RenderSystem.getModelViewMatrixCopy(), ONE_COLOR, ZERO_OFFSET, IDENTITY_MAT);

        RenderSystem.setShaderFog(fogBuffer);
        GpuTextureView colorView = renderTarget.getColorTextureView();
        GpuTextureView depthView = renderTarget.getDepthTextureView();

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WeatherSky",
                colorView,
                Optional.empty(),
                depthView,
                OptionalDouble.empty()
        )) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(SKY_PIPELINE));
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("WeatherUniforms", ubo);
            pass.setVertexBuffer(0, cube.slice());
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            pass.drawIndexed(36, 1, 0, 0, 0);
        }
    }

    public static void renderWorldAndParticles(RenderTarget mainTarget, CameraRenderState camera) {
        if (renderedWorldThisFrame) {
            return;
        }
        renderedWorldThisFrame = true;

        ensureUpdated();
        WeatherMode mode = STATE.displayMode();
        if (!mode.isActive() || STATE.intensity() <= 0.002F) {
            return;
        }
        if (camera == null || !camera.initialized || camera.isPanoramicMode) {
            return;
        }
        if (mainTarget.width <= 0 || mainTarget.height <= 0
                || mainTarget.getColorTexture() == null
                || mainTarget.getDepthTextureView() == null) {
            return;
        }

        ensureWorkTarget(mainTarget);
        if (workTarget == null) {
            return;
        }

        Vec3 camPos = camera.pos != null ? camera.pos : Vec3.ZERO;
        STATE.ensureHeightmap(camPos.x, camPos.y, camPos.z);
        STATE.updateSnowTracks(camPos.x, camPos.z);
        GpuTextureView hmView = STATE.heightmapView();
        boolean hasHm = STATE.hasHeightmap() && hmView != null;
        GpuTextureView trackView = STATE.snowTrackView();
        boolean hasTracks = STATE.hasSnowTracks() && trackView != null;

        VIEW_PROJ.set(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        INV_VIEW_PROJ.set(VIEW_PROJ).invert();

        GpuBuffer ubo = ensureUniformBuffer();
        boolean snowMeshActive = false;
        if (mode == WeatherMode.WINTER && hasTracks && trackView != null) {
            uploadUniforms(ubo, VIEW_PROJ, INV_VIEW_PROJ, camPos.x, camPos.y, camPos.z, camera.depthFar, hasHm, hasTracks, true);
            snowMeshActive = SnowVolumeRenderer.render(mainTarget, camera, WEATHER_UNIFORM_LAYOUT, ubo, trackView, true);
        }
        uploadUniforms(ubo, VIEW_PROJ, INV_VIEW_PROJ, camPos.x, camPos.y, camPos.z, camera.depthFar, hasHm, hasTracks, snowMeshActive);

        // Pass 1: Deferred world surface weather shader (ground, trees, snow+tracks, petals, puddles, ripples, reflections, lightning)
        workTarget.copyColorFrom(mainTarget);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        GpuSampler repeatLinearSampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
        GpuSampler nearestSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuTextureView sampler2View = hasHm ? hmView : workTarget.getColorTextureView();
        GpuTextureView sampler3View = hasTracks ? trackView : workTarget.getColorTextureView();

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WeatherWorldSurface",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(WORLD_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("WeatherUniforms", ubo);
            pass.setUniform("Sampler0", workTarget.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", mainTarget.getDepthTextureView(), nearestSampler);
            pass.setUniform("Sampler2", sampler2View, nearestSampler);
            pass.setUniform("Sampler3", sampler3View, repeatLinearSampler);
            pass.draw(3, 1, 0, 0);
        }

        // Pass 2: 3D GPU depth-tested & heightmap-occluded precipitation / falling sakura petals / snowflakes / summer pollen
        if (hasHm) {
            renderPrecipitation(mainTarget, camera, ubo, hmView, nearestSampler);
        }
    }

    private static void renderPrecipitation(
            RenderTarget mainTarget,
            CameraRenderState camera,
            GpuBuffer ubo,
            GpuTextureView hmView,
            GpuSampler nearestSampler
    ) {
        GpuBuffer vbo = ensureParticleBuffer();
        int indexCount = PARTICLE_COUNT * 6;
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(indexCount);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(camera.viewRotationMatrix, ONE_COLOR, ZERO_OFFSET, IDENTITY_MAT);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WeatherPrecipitation",
                mainTarget.getColorTextureView(),
                Optional.empty(),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PRECIP_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("WeatherUniforms", ubo);
            pass.setUniform("Sampler0", hmView, nearestSampler);
            pass.setVertexBuffer(0, vbo.slice());
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            pass.drawIndexed(indexCount, 1, 0, 0, 0);
        }
    }

    private static void uploadUniforms(
            GpuBuffer ubo,
            Matrix4f viewProj,
            Matrix4f invViewProj,
            double camX,
            double camY,
            double camZ,
            float depthFar,
            boolean hasHeightmap,
            boolean hasSnowTracks,
            boolean snowMeshActive
    ) {
        WeatherMode mode = STATE.displayMode();
        float time = STATE.timeSeconds();
        float gust = (float) (Math.sin(time * 0.42) * 0.35 + Math.cos(time * 0.19) * 0.25);
        float rain = STATE.rainLevel();
        float thunder = STATE.thunderLevel();
        float windStrength = mode == WeatherMode.WINTER ? (0.72F + rain * 0.35F + thunder * 0.50F + gust * 0.35F) : 0.0F;
        float windAngle = 0.55F + (float) Math.sin(time * 0.13) * 0.22F;
        float windX = (float) Math.cos(windAngle);
        float windZ = (float) Math.sin(windAngle);

        Vector3f sun = STATE.sunDir();
        UNIFORM_STAGING.clear();
        // mat4 InvViewProj (offset 0..63)
        invViewProj.get(0, UNIFORM_STAGING);
        UNIFORM_STAGING.position(64);
        // CameraPosAndTime (64..79)
        UNIFORM_STAGING.putFloat((float) camX).putFloat((float) camY).putFloat((float) camZ).putFloat(time);
        // WeatherParams0 (80..95)
        UNIFORM_STAGING.putFloat((float) mode.id()).putFloat(STATE.intensity()).putFloat(0.0F).putFloat(windStrength);
        // WeatherParams1 (96..111)
        UNIFORM_STAGING.putFloat(sun.x).putFloat(sun.y).putFloat(sun.z).putFloat(0.0F);
        // HeightmapOrigin (112..127)
        UNIFORM_STAGING.putFloat((float) STATE.hmOriginX())
                .putFloat((float) STATE.hmOriginZ())
                .putFloat((float) STATE.hmBaseY())
                .putFloat((float) WeatherState.HEIGHTMAP_SIZE);
        // WeatherColorA / TrackParams (128..143)
        UNIFORM_STAGING.putFloat(SnowTrackField.WORLD_SPAN)
                .putFloat(hasSnowTracks ? 1.0F : 0.0F)
                .putFloat(SnowTrackField.TEXEL_UV_STEP)
                .putFloat(snowMeshActive ? 1.0F : 0.0F);
        // WeatherColorB / WeatherLightParams (144..159): x = rainLevel, y = thunderLevel, z = weatherDim, w = dayFactor
        UNIFORM_STAGING.putFloat(rain).putFloat(thunder).putFloat(STATE.weatherBrightness()).putFloat(STATE.dayFactor());
        // WindAndRain (160..175)
        UNIFORM_STAGING.putFloat(windX).putFloat(windZ).putFloat(windStrength * 0.25F).putFloat(hasHeightmap ? 1.0F : 0.0F);
        // DepthParams (176..191)
        UNIFORM_STAGING.putFloat(depthFar).putFloat(0.0F).putFloat(0.0F).putFloat(STATE.starBrightness());
        // mat4 ViewProj (192..255)
        viewProj.get(192, UNIFORM_STAGING);
        UNIFORM_STAGING.position(UNIFORM_BYTES);
        UNIFORM_STAGING.flip();

        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(ubo.slice(), UNIFORM_STAGING);
    }

    private static GpuBuffer ensureUniformBuffer() {
        if (uniformBuffer == null || uniformBuffer.isClosed()) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "WeatherUniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_BYTES
            );
        }
        return uniformBuffer;
    }

    private static GpuBuffer ensureSkyCubeBuffer() {
        if (skyCubeBuffer != null && !skyCubeBuffer.isClosed()) {
            return skyCubeBuffer;
        }
        int vertexSize = DefaultVertexFormat.POSITION.getVertexSize();
        try (ByteBufferBuilder allocator = ByteBufferBuilder.exactlySized(24 * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
            for (int face = 0; face < 6; face++) {
                Matrix4f rot = new Matrix4f();
                switch (face) {
                    case 1 -> rot.rotationX((float) (Math.PI * 0.5));
                    case 2 -> rot.rotationX((float) (-Math.PI * 0.5));
                    case 3 -> rot.rotationX((float) Math.PI);
                    case 4 -> rot.rotationZ((float) (Math.PI * 0.5));
                    case 5 -> rot.rotationZ((float) (-Math.PI * 0.5));
                    default -> {
                    }
                }
                builder.addVertex(rot, -10.0F, -10.0F, -10.0F);
                builder.addVertex(rot, -10.0F, -10.0F, 10.0F);
                builder.addVertex(rot, 10.0F, -10.0F, 10.0F);
                builder.addVertex(rot, 10.0F, -10.0F, -10.0F);
            }
            try (MeshData mesh = builder.buildOrThrow()) {
                skyCubeBuffer = RenderSystem.getDevice().createBuffer(
                        () -> "WeatherSky cube",
                        GpuBuffer.USAGE_VERTEX,
                        mesh.vertexBuffer()
                );
            }
        }
        return skyCubeBuffer;
    }

    private static GpuBuffer ensureParticleBuffer() {
        if (particleBuffer != null && !particleBuffer.isClosed()) {
            return particleBuffer;
        }
        int vertexSize = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
        int totalVerts = PARTICLE_COUNT * 4;
        Random rng = new Random(0x2026_1222L);

        try (ByteBufferBuilder allocator = ByteBufferBuilder.exactlySized(totalVerts * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int i = 0; i < PARTICLE_COUNT; i++) {
                float px = rng.nextFloat();
                float py = rng.nextFloat();
                float pz = rng.nextFloat();
                int r = rng.nextInt(256);
                int g = rng.nextInt(256);
                int b = rng.nextInt(256);
                int a = (i * 255) / PARTICLE_COUNT; // uniform stratification for clean density culling

                builder.addVertex(px, py, pz).setUv(0.0F, 0.0F).setColor(r, g, b, a);
                builder.addVertex(px, py, pz).setUv(1.0F, 0.0F).setColor(r, g, b, a);
                builder.addVertex(px, py, pz).setUv(1.0F, 1.0F).setColor(r, g, b, a);
                builder.addVertex(px, py, pz).setUv(0.0F, 1.0F).setColor(r, g, b, a);
            }
            try (MeshData mesh = builder.buildOrThrow()) {
                particleBuffer = RenderSystem.getDevice().createBuffer(
                        () -> "WeatherParticles static buffer",
                        GpuBuffer.USAGE_VERTEX,
                        mesh.vertexBuffer()
                );
            }
        }
        return particleBuffer;
    }

    private static void ensureWorkTarget(RenderTarget mainTarget) {
        if (workTarget != null && mainTarget.width == workWidth && mainTarget.height == workHeight) {
            return;
        }
        destroyWorkTarget();
        workWidth = mainTarget.width;
        workHeight = mainTarget.height;
        workTarget = new TextureTarget("weather_world_work", workWidth, workHeight, GpuFormat.RGBA8_UNORM, null);
    }

    private static void destroyWorkTarget() {
        if (workTarget != null) {
            workTarget.destroyBuffers();
            workTarget = null;
        }
        workWidth = 0;
        workHeight = 0;
    }

    public static void close() {
        SnowVolumeRenderer.close();
        STATE.close();
        destroyWorkTarget();
        if (uniformBuffer != null) {
            uniformBuffer.close();
            uniformBuffer = null;
        }
        if (skyCubeBuffer != null) {
            skyCubeBuffer.close();
            skyCubeBuffer = null;
        }
        if (particleBuffer != null) {
            particleBuffer.close();
            particleBuffer = null;
        }
    }
}
