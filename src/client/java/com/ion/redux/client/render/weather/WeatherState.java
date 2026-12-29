package com.ion.redux.client.render.weather;

import com.ion.redux.client.modules.visuals.Ambience;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class WeatherState {
    public static final int HEIGHTMAP_SIZE = 96;
    private static final int HEIGHTMAP_HALF = HEIGHTMAP_SIZE / 2;
    private static final int HEIGHTMAP_REBUILD_DIST = 6;
    private static final long HEIGHTMAP_REFRESH_NANOS = 450_000_000L;

    private final BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();

    private WeatherMode activeMode = WeatherMode.NONE;
    private WeatherMode displayMode = WeatherMode.NONE;
    private float intensity;
    private long lastFrameNanos;
    private final long startNanos = System.nanoTime();

    // Sun direction & real world lighting/weather levels updated every frame
    private final Vector3f sunDir = new Vector3f(0.32F, 0.72F, 0.61F).normalize();
    private float starBrightness;
    private float dayFactor = 1.0F;
    private boolean hasClockDay;
    private float rainLevel;
    private float thunderLevel;

    // Heightmap texture: R = motionBlockingY - baseY + 128, G = noLeavesY - baseY + 128, B = surfaceClass, A = openFlag
    private @Nullable DynamicTexture heightmapTexture;
    private @Nullable NativeImage heightmapImage;
    private int hmOriginX = Integer.MIN_VALUE;
    private int hmOriginZ = Integer.MIN_VALUE;
    private int hmBaseY;
    private long lastHeightmapUpdateNanos;
    private @Nullable ClientLevel lastLevel;
    private boolean hasHeightmap;

    private final SnowTrackField snowTracks = new SnowTrackField();
    private float lastDt = 0.016F;
    private boolean wasWinter;

    public float update(WeatherMode targetMode) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.08F);
        lastFrameNanos = now;
        lastDt = dt;

        activeMode = targetMode;
        if (targetMode.isActive()) {
            if (displayMode != targetMode) {
                if (intensity <= 0.02F) {
                    displayMode = targetMode;
                    intensity = 0.02F;
                } else {
                    // Fade out old mode smoothly before snapping to new mode
                    intensity = Math.max(0.0F, intensity - dt * 3.8F);
                    if (intensity <= 0.02F) {
                        displayMode = targetMode;
                    }
                }
            } else {
                intensity = Math.min(1.0F, intensity + dt * 2.2F);
            }
        } else {
            intensity = Math.max(0.0F, intensity - dt * 3.0F);
            if (intensity <= 0.001F) {
                intensity = 0.0F;
                displayMode = WeatherMode.NONE;
            }
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != null) {
            refreshAtmosphere(mc, level);
            float targetRain = Ambience.getRawRainLevel(level, 1.0F);
            float targetThunder = Ambience.getRawThunderLevel(level, 1.0F);
            float weatherBlend = 1.0F - (float) Math.exp(-3.5 * dt);
            rainLevel += (targetRain - rainLevel) * weatherBlend;
            thunderLevel += (targetThunder - thunderLevel) * weatherBlend;
        } else {
            rainLevel = 0.0F;
            thunderLevel = 0.0F;
            dayFactor = 1.0F;
            hasClockDay = false;
        }

        return dt;
    }

    public void refreshAtmosphere(Minecraft mc, ClientLevel level) {
        if (!level.dimensionType().hasSkyLight()) {
            dayFactor = 0.0F;
            starBrightness = 0.0F;
            hasClockDay = true;
            return;
        }

        double rawTicks;
        boolean clockOk = false;
        if (Ambience.shouldOverrideTime()) {
            rawTicks = Ambience.getTimeTicks();
            clockOk = true;
        } else {
            Optional<Holder<WorldClock>> clockOpt = level.dimensionType().defaultClock();
            if (clockOpt.isPresent()) {
                ClockInstance clock = level.clockManager().getInstance(clockOpt.get());
                rawTicks = clock.totalTicks() + clock.partialTick();
                clockOk = true;
            } else {
                rawTicks = 6000.0;
            }
        }

        if (clockOk) {
            double t = ((rawTicks % 24000.0) + 24000.0) % 24000.0;
            double phase = (t / 24000.0) * (Math.PI * 2.0);
            float sunSin = (float) Math.sin(phase);
            float sunCos = (float) Math.cos(phase);
            sunDir.set(sunCos, sunSin, 0.22F).normalize();

            float tickDay = tickToDayFactor(t);
            float finalDay = tickDay;
            float starVal = Math.clamp((1.0F - tickDay) * 0.5F, 0.0F, 0.5F);

            // Cross-check EnvironmentAttributes when not overridden by Ambience time
            if (!Ambience.shouldOverrideTime()
                    && mc.gameRenderer != null
                    && mc.gameRenderer.mainCamera() != null
                    && mc.gameRenderer.mainCamera().isInitialized()) {
                EnvironmentAttributeProbe probe = mc.gameRenderer.mainCamera().attributeProbe();
                float skyLight = probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F);
                float stars = probe.getValue(EnvironmentAttributes.STAR_BRIGHTNESS, 1.0F);
                if (skyLight > 0.05F) {
                    float skyU = Math.clamp((skyLight - 0.28F) / 0.62F, 0.0F, 1.0F);
                    float skyDay = skyU * skyU * (3.0F - 2.0F * skyU);
                    finalDay = Math.min(finalDay, skyDay);
                }
                float starU = Math.clamp((stars - 0.06F) / 0.30F, 0.0F, 1.0F);
                float starDay = 1.0F - starU * starU * (3.0F - 2.0F * starU);
                finalDay = Math.min(finalDay, starDay);
                starVal = Math.max(starVal, stars);
            }

            dayFactor = Math.clamp(finalDay, 0.0F, 1.0F);
            starBrightness = starVal;
            hasClockDay = true;
        } else {
            hasClockDay = false;
        }
    }

    private static float tickToDayFactor(double t) {
        if (t >= 1000.0 && t <= 11200.0) {
            return 1.0F;
        }
        if (t >= 13000.0 && t <= 22800.0) {
            return 0.0F;
        }
        if (t > 11200.0 && t < 13000.0) {
            float u = (float) ((t - 11200.0) / 1800.0);
            return 1.0F - u * u * (3.0F - 2.0F * u);
        }
        double dt = t >= 22800.0 ? (t - 22800.0) : (t + 1200.0);
        float u = (float) Math.clamp(dt / 2200.0, 0.0, 1.0);
        return u * u * (3.0F - 2.0F * u);
    }

    public void updateSunFromSkyState(float sunAngle, float starBrightness) {
        if (hasClockDay) {
            return;
        }
        // Fallback when dimension has no default clock
        float sx = -(float) Math.sin(sunAngle);
        float sy = (float) Math.cos(sunAngle);
        float sz = 0.22F;
        sunDir.set(sx, sy, sz).normalize();
        this.starBrightness = starBrightness;
        float sunU = Math.clamp((sunDir.y + 0.18F) / 0.42F, 0.0F, 1.0F);
        float sunSmooth = sunU * sunU * (3.0F - 2.0F * sunU);
        float starU = Math.clamp((starBrightness - 0.06F) / 0.30F, 0.0F, 1.0F);
        float starDark = 1.0F - starU * starU * (3.0F - 2.0F * starU);
        dayFactor = sunSmooth * starDark;
    }

    public void ensureHeightmap(double camX, double camY, double camZ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !displayMode.isActive()) {
            return;
        }

        long now = System.nanoTime();
        int playerBx = (int) Math.floor(camX);
        int playerBy = (int) Math.floor(camY);
        int playerBz = (int) Math.floor(camZ);
        int desiredOriginX = playerBx - HEIGHTMAP_HALF;
        int desiredOriginZ = playerBz - HEIGHTMAP_HALF;

        boolean movedFar = Math.abs(desiredOriginX - hmOriginX) >= HEIGHTMAP_REBUILD_DIST
                || Math.abs(desiredOriginZ - hmOriginZ) >= HEIGHTMAP_REBUILD_DIST
                || Math.abs(playerBy - hmBaseY) >= 24;
        boolean levelChanged = level != lastLevel;
        boolean stale = now - lastHeightmapUpdateNanos >= HEIGHTMAP_REFRESH_NANOS;

        if (!levelChanged && hasHeightmap && !movedFar && !stale) {
            return;
        }

        if (heightmapImage == null || heightmapTexture == null) {
            heightmapImage = new NativeImage(HEIGHTMAP_SIZE, HEIGHTMAP_SIZE, false);
            heightmapTexture = new DynamicTexture(() -> "redux_weather_heightmap", heightmapImage);
        }

        lastLevel = level;
        hmOriginX = desiredOriginX;
        hmOriginZ = desiredOriginZ;
        hmBaseY = playerBy;
        lastHeightmapUpdateNanos = now;

        NativeImage img = heightmapImage;
        for (int z = 0; z < HEIGHTMAP_SIZE; z++) {
            int wz = hmOriginZ + z;
            for (int x = 0; x < HEIGHTMAP_SIZE; x++) {
                int wx = hmOriginX + x;
                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz);
                int solidY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);

                int r = Math.clamp((topY - hmBaseY) + 128, 0, 255);
                int g = Math.clamp((solidY - hmBaseY) + 128, 0, 255);

                int surfaceClass = 0;
                int fracTopByte = 255;
                if (topY > level.getMinY() && topY <= level.getMaxY() + 1) {
                    scratchPos.set(wx, topY - 1, wz);
                    BlockState state = level.getBlockState(scratchPos);
                    if (!state.getFluidState().isEmpty()) {
                        surfaceClass = 255;
                        // Match vanilla fluid surface height (slightly below 1.0)
                        fracTopByte = Math.clamp((int) (state.getFluidState().getOwnHeight() * 255.0F + 0.5F), 32, 240);
                    } else if (state.is(BlockTags.ICE)) {
                        surfaceClass = 255;
                        fracTopByte = 255;
                    } else {
                        if (state.is(BlockTags.LEAVES)) {
                            surfaceClass = 195;
                        } else if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS)) {
                            surfaceClass = 140;
                        } else if (state.is(BlockTags.GRASS_BLOCKS)
                                || state.is(BlockTags.DIRT)
                                || state.is(BlockTags.SAND)
                                || state.is(BlockTags.MUD)) {
                            surfaceClass = 85;
                        }
                        VoxelShape shape = state.getShape(level, scratchPos);
                        if (!shape.isEmpty()) {
                            double maxY = Math.max(0.0, Math.min(1.0, shape.max(Direction.Axis.Y)));
                            fracTopByte = Math.clamp((int) (maxY * 255.0 + 0.5), 0, 255);
                        }
                    }
                }
                // R = integer block top Y, G = no-leaves solid Y, B = material class, A = exact sub-block top fraction
                int argb = (fracTopByte << 24) | (r << 16) | (g << 8) | surfaceClass;
                img.setPixel(x, z, argb);
            }
        }
        heightmapTexture.upload();
        hasHeightmap = true;
    }

    public @Nullable GpuTextureView heightmapView() {
        return heightmapTexture != null ? heightmapTexture.getTextureView() : null;
    }

    public void updateSnowTracks(double camX, double camZ) {
        boolean winterNow = displayMode == WeatherMode.WINTER && intensity > 0.02F;
        if (!winterNow && wasWinter) {
            snowTracks.reset();
        }
        wasWinter = winterNow;
        if (winterNow) {
            snowTracks.update(camX, camZ, lastDt, true);
        }
    }

    public @Nullable GpuTextureView snowTrackView() {
        return snowTracks.textureView();
    }

    public boolean hasSnowTracks() {
        return displayMode == WeatherMode.WINTER && snowTracks.isReady();
    }

    public WeatherMode activeMode() {
        return activeMode;
    }

    public WeatherMode displayMode() {
        return displayMode;
    }

    public float intensity() {
        return intensity;
    }

    public float timeSeconds() {
        return (float) ((System.nanoTime() - startNanos) / 1.0E9);
    }

    public float dayFactor() {
        return dayFactor;
    }

    public float rainLevel() {
        return rainLevel;
    }

    public float thunderLevel() {
        return thunderLevel;
    }

    public float weatherBrightness() {
        float rainDim = 1.0F - rainLevel * 0.28F;
        float thunderDim = 1.0F - thunderLevel * 0.30F;
        return Math.clamp(rainDim * thunderDim, 0.50F, 1.0F);
    }

    public Vector3f sunDir() {
        return sunDir;
    }

    public float starBrightness() {
        return starBrightness;
    }

    public int hmOriginX() {
        return hmOriginX;
    }

    public int hmOriginZ() {
        return hmOriginZ;
    }

    public int hmBaseY() {
        return hmBaseY;
    }

    public boolean hasHeightmap() {
        return hasHeightmap && heightmapTexture != null;
    }

    public void close() {
        snowTracks.close();
        wasWinter = false;
        if (heightmapTexture != null) {
            heightmapTexture.close();
            heightmapTexture = null;
        }
        if (heightmapImage != null) {
            heightmapImage.close();
            heightmapImage = null;
        }
        hmOriginX = Integer.MIN_VALUE;
        hmOriginZ = Integer.MIN_VALUE;
        lastLevel = null;
        hasHeightmap = false;
    }
}
