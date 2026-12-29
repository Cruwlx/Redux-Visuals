package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.sky.SkyShaderRenderer;
import com.ion.redux.client.render.weather.WeatherMode;
import com.ion.redux.client.render.weather.WeatherWorldRenderer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public class Ambience extends Module {
    private static final String TIME_VANILLA = "Ванильное";
    private static final String TIME_CUSTOM = "Своё";
    private static final String TIME_DAY = "День";
    private static final String TIME_SUNSET = "Закат";
    private static final String TIME_NIGHT = "Ночь";
    private static final String TIME_MIDNIGHT = "Полночь";

    private static final String WEATHER_VANILLA = "Ванильная";
    private static final String WEATHER_WINTER = "Зима";

    private static final String SKY_SHADER_OFF = "Выкл";
    private static final String SKY_SHADER_PLASMA = "Plasma";
    private static final String SKY_SHADER_AURORA = "Aurora";

    private static final String WORLD_RECOLOR_OFF = "Выкл";
    private static final String WORLD_RECOLOR_ON = "Вкл";

    private static volatile @Nullable Ambience instance;
    private static boolean wasWorldRecolorActive;
    private static final ThreadLocal<Boolean> BYPASS_WEATHER_OVERRIDE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final GroupSetting fogGroup = addSetting(new GroupSetting("Туман"));
    private final ColorSetting fogColor = addSetting(new ColorSetting(
            "Цвет тумана",
            Color.rgba(127, 147, 255, 220)
    ));
    private final SliderSetting fogStart = addSetting(new SliderSetting("Начало", 8.0F, 0.0F, 128.0F, 1.0F));
    private final SliderSetting fogEnd = addSetting(new SliderSetting("Конец", 72.0F, 4.0F, 256.0F, 1.0F));
    private final SliderSetting fogDensity = addSetting(new SliderSetting("Плотность", 0.85F, 0.05F, 1.00F, 0.05F));
    private final SliderSetting fogSkyEnd = addSetting(new SliderSetting("Туман неба", 140.0F, 16.0F, 512.0F, 2.0F));

    private final GroupSetting skyShaderGroup = addSetting(new GroupSetting("SkyShader"));
    private final ModeSetting skyShaderMode = addSetting(new ModeSetting(
            "Шейдер",
            SKY_SHADER_OFF,
            List.of(SKY_SHADER_OFF, SKY_SHADER_PLASMA, SKY_SHADER_AURORA)
    ));
    private final ColorSetting skyShaderColor = addSetting(new ColorSetting(
            "Цвет неба",
            Color.rgb(127, 147, 255)
    ));

    private final GroupSetting timeGroup = addSetting(new GroupSetting("Время"));
    private final ModeSetting timeMode = addSetting(new ModeSetting(
            "Время суток",
            TIME_VANILLA,
            List.of(TIME_VANILLA, TIME_CUSTOM, TIME_DAY, TIME_SUNSET, TIME_NIGHT, TIME_MIDNIGHT)
    ));
    private final SliderSetting customTime = addSetting(new SliderSetting("Значение", 6000.0F, 0.0F, 24000.0F, 100.0F));

    private final GroupSetting weatherGroup = addSetting(new GroupSetting("Погода"));
    private final ModeSetting weatherMode = addSetting(new ModeSetting(
            "Погода",
            WEATHER_VANILLA,
            List.of(WEATHER_VANILLA, WEATHER_WINTER)
    ));

    private final GroupSetting worldRecolorGroup = addSetting(new GroupSetting("WorldRecolor"));
    private final ModeSetting worldRecolorMode = addSetting(new ModeSetting(
            "WorldRecolor",
            WORLD_RECOLOR_OFF,
            List.of(WORLD_RECOLOR_OFF, WORLD_RECOLOR_ON)
    ));
    private final ColorSetting worldRecolorColor = addSetting(new ColorSetting(
            "Цвет освещения",
            Color.rgba(127, 147, 255, 200)
    ));

    private long lastFogNanos;
    private boolean fogStateInitialized;
    private float curStart;
    private float curEnd;
    private float curSkyEnd;
    private float curR;
    private float curG;
    private float curB;
    private float curA;

    public Ambience() {
        super("Ambience", "Настройка тумана, времени суток и погоды", Category.WORLD);
        instance = this;
    }

    @Override
    protected void onEnable() {
        fogStateInitialized = false;
        lastFogNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        fogStateInitialized = false;
    }

    public static void applyFog(FogData fogData, FogType fogType) {
        Ambience mod = instance;
        if (mod == null || !mod.isEnabled() || fogType != FogType.ATMOSPHERIC) {
            if (mod != null) {
                mod.fogStateInitialized = false;
            }
            return;
        }
        mod.applyFogInternal(fogData);
    }

    private void applyFogInternal(FogData fogData) {
        long now = System.nanoTime();
        float dt = lastFogNanos == 0L ? 0.016F : Math.clamp((now - lastFogNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFogNanos = now;

        Color c1 = fogColor.get();
        float fogMix = twoColorWave();
        float targetR;
        float targetG;
        float targetB;
        if (fogMix > 0.0F) {
            int secArgb = GuiTheme.resolveSecondaryArgb(fogColor, 1.0F);
            float c1r = c1.red() / 255.0F;
            float c1g = c1.green() / 255.0F;
            float c1b = c1.blue() / 255.0F;
            float c2r = ((secArgb >> 16) & 0xFF) / 255.0F;
            float c2g = ((secArgb >> 8) & 0xFF) / 255.0F;
            float c2b = (secArgb & 0xFF) / 255.0F;
            targetR = c1r + (c2r - c1r) * fogMix;
            targetG = c1g + (c2g - c1g) * fogMix;
            targetB = c1b + (c2b - c1b) * fogMix;
        } else {
            targetR = c1.red() / 255.0F;
            targetG = c1.green() / 255.0F;
            targetB = c1.blue() / 255.0F;
        }
        float targetA = Math.clamp((c1.alpha() / 255.0F) * fogDensity.floatValue(), 0.0F, 1.0F);
        float targetStart = fogStart.floatValue();
        float targetEnd = Math.max(targetStart + 2.0F, fogEnd.floatValue());
        float targetSkyEnd = Math.min(512.0F, Math.max(targetEnd, fogSkyEnd.floatValue()));

        WeatherMode weather = WeatherMode.fromSettingName(weatherMode.get());
        if (weather == WeatherMode.WINTER) {
            float day = WeatherWorldRenderer.getDayFactor();
            float weatherDim = WeatherWorldRenderer.getWeatherBrightness();
            float rain = WeatherWorldRenderer.getRawRainSmoothed();
            float thunder = WeatherWorldRenderer.getRawThunderSmoothed();
            float gray = (0.14F + (0.84F - 0.14F) * day) * weatherDim;
            targetR = gray;
            targetG = gray;
            targetB = gray;
            targetA = Math.min(0.95F, (0.90F - 0.02F * day) + rain * 0.04F + thunder * 0.03F);
            targetStart = 10.0F - rain * 2.5F - thunder * 2.0F;
            targetEnd = 96.0F - rain * 22.0F - thunder * 16.0F;
            targetSkyEnd = 190.0F - rain * 36.0F - thunder * 22.0F;
        }

        if (!fogStateInitialized) {
            curStart = fogData.environmentalStart;
            curEnd = Math.max(curStart + 2.0F, fogData.environmentalEnd);
            curSkyEnd = Math.max(curEnd, fogData.skyEnd);
            curR = fogData.color.x;
            curG = fogData.color.y;
            curB = fogData.color.z;
            curA = fogData.color.w;
            fogStateInitialized = true;
        }

        float blend = 1.0F - (float) Math.exp(-8.5 * dt);
        curStart += (targetStart - curStart) * blend;
        curEnd += (targetEnd - curEnd) * blend;
        curSkyEnd += (targetSkyEnd - curSkyEnd) * blend;
        curR += (targetR - curR) * blend;
        curG += (targetG - curG) * blend;
        curB += (targetB - curB) * blend;
        curA += (targetA - curA) * blend;

        fogData.color.set(curR, curG, curB, curA);
        fogData.environmentalStart = curStart;
        fogData.environmentalEnd = Math.max(curStart + 2.0F, curEnd);
        float safeSkyEnd = Math.max(1.0F, curSkyEnd);
        fogData.skyEnd = safeSkyEnd;
        fogData.cloudEnd = Math.max(safeSkyEnd, fogData.cloudEnd);
        fogData.renderDistanceStart = Math.max(fogData.renderDistanceStart, curStart);
        fogData.renderDistanceEnd = Math.max(fogData.renderDistanceEnd, fogData.environmentalEnd);
    }

    public static SkyShaderRenderer.Mode getSkyShaderMode() {
        Ambience mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return SkyShaderRenderer.Mode.OFF;
        }
        String mode = mod.skyShaderMode.get();
        if (SKY_SHADER_PLASMA.equals(mode)) {
            return SkyShaderRenderer.Mode.PLASMA;
        }
        if (SKY_SHADER_AURORA.equals(mode)) {
            return SkyShaderRenderer.Mode.AURORA;
        }
        return SkyShaderRenderer.Mode.OFF;
    }

    private static float twoColorWave() {
        if (!GuiTheme.isTwoColorMode()) {
            return 0.0F;
        }
        double timeSec = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9;
        return 0.5F + 0.5F * (float) Math.sin(timeSec * 0.75);
    }

    public static float getWaveMix() {
        return twoColorWave();
    }

    public static Color getSyncColor() {
        Ambience mod = instance;
        Color c1;
        Color c2;
        if (mod != null && mod.isEnabled() && getSkyShaderMode() != SkyShaderRenderer.Mode.OFF) {
            c1 = mod.skyShaderColor.get().withAlpha(255);
            c2 = Color.of(GuiTheme.resolveSecondaryArgb(mod.skyShaderColor, 1.0F)).withAlpha(255);
        } else if (mod != null && mod.isEnabled() && isWorldRecolorActive()) {
            c1 = mod.worldRecolorColor.get().withAlpha(255);
            c2 = Color.of(GuiTheme.resolveSecondaryArgb(mod.worldRecolorColor, 1.0F)).withAlpha(255);
        } else if (mod != null && mod.isEnabled()) {
            c1 = mod.fogColor.get().withAlpha(255);
            c2 = Color.of(GuiTheme.resolveSecondaryArgb(mod.fogColor, 1.0F)).withAlpha(255);
        } else {
            c1 = GuiTheme.accentColor().withAlpha(255);
            c2 = (GuiTheme.isTwoColorMode() ? GuiTheme.secondaryColor() : c1).withAlpha(255);
        }
        float mix = twoColorWave();
        return mix > 0.0F ? c1.lerp(c2, mix) : c1;
    }

    public static Color getSkyShaderColor() {
        Ambience mod = instance;
        if (mod == null) {
            return Color.WHITE;
        }
        Color c1 = mod.skyShaderColor.get();
        float mix = twoColorWave();
        if (mix <= 0.0F) {
            return c1;
        }
        Color c2 = Color.of(GuiTheme.resolveSecondaryArgb(mod.skyShaderColor, 1.0F));
        return c1.lerp(c2, mix);
    }

    public static boolean isSkyShaderAdditive() {
        return true;
    }

    public static float getSkyBrightnessFactor() {
        return getSkyBrightnessFactor(0.0F);
    }

    public static float getSkyBrightnessFactor(float partialTicks) {
        Ambience mod = instance;
        if (mod != null && mod.isEnabled() && getSkyShaderMode() != SkyShaderRenderer.Mode.OFF) {
            Color skyCol = mod.skyShaderColor.get();
            float skyAlpha = skyCol.alpha() / 255.0F;
            float skyMax = Math.max(skyCol.red(), Math.max(skyCol.green(), skyCol.blue())) / 255.0F;
            float shaderScale = getSkyShaderMode() == SkyShaderRenderer.Mode.AURORA ? 0.72F : 0.78F;
            return Math.clamp(skyMax * skyAlpha * shaderScale, 0.35F, 0.85F);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.gameRenderer != null) {
            Vector3fc sky = mc.gameRenderer.mainCamera().attributeProbe()
                    .getValue(EnvironmentAttributes.SKY_COLOR, partialTicks);
            float lum = 0.2126F * sky.x() + 0.7152F * sky.y() + 0.0722F * sky.z();
            return Math.clamp(0.50F + lum * 0.42F, 0.50F, 0.86F);
        }
        return 0.78F;
    }

    public static boolean shouldOverrideTime() {
        Ambience mod = instance;
        return mod != null && mod.isEnabled() && !mod.timeMode.is(TIME_VANILLA);
    }

    public static long getTimeTicks() {
        Ambience mod = instance;
        if (mod == null) {
            return 0L;
        }
        String mode = mod.timeMode.get();
        return switch (mode) {
            case TIME_DAY -> 6000L;
            case TIME_SUNSET -> 12700L;
            case TIME_NIGHT -> 15000L;
            case TIME_MIDNIGHT -> 18000L;
            case TIME_CUSTOM -> Math.round(mod.customTime.floatValue());
            default -> 6000L;
        };
    }

    public static WeatherMode getWeatherMode() {
        Ambience mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return WeatherMode.NONE;
        }
        return WeatherMode.fromSettingName(mod.weatherMode.get());
    }

    public static boolean isShaderWeatherActive() {
        return getWeatherMode().isActive();
    }

    public static boolean shouldOverrideWeather() {
        if (Boolean.TRUE.equals(BYPASS_WEATHER_OVERRIDE.get())) {
            return false;
        }
        Ambience mod = instance;
        return mod != null && mod.isEnabled() && !mod.weatherMode.is(WEATHER_VANILLA);
    }

    public static float getRawRainLevel(ClientLevel level, float partialTick) {
        BYPASS_WEATHER_OVERRIDE.set(Boolean.TRUE);
        try {
            return Math.clamp(level.getRainLevel(partialTick), 0.0F, 1.0F);
        } finally {
            BYPASS_WEATHER_OVERRIDE.set(Boolean.FALSE);
        }
    }

    public static float getRawThunderLevel(ClientLevel level, float partialTick) {
        BYPASS_WEATHER_OVERRIDE.set(Boolean.TRUE);
        try {
            return Math.clamp(level.getThunderLevel(partialTick), 0.0F, 1.0F);
        } finally {
            BYPASS_WEATHER_OVERRIDE.set(Boolean.FALSE);
        }
    }

    public static float getRainLevel() {
        return 0.0F;
    }

    public static float getThunderLevel() {
        return 0.0F;
    }

    public static Biome.@Nullable Precipitation getPrecipitationOverride() {
        Ambience mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return null;
        }
        if (mod.weatherMode.is(WEATHER_WINTER)) {
            return Biome.Precipitation.NONE;
        }
        return null;
    }

    public static boolean isWorldRecolorActive() {
        Ambience mod = instance;
        return mod != null && mod.isEnabled() && mod.worldRecolorMode.is(WORLD_RECOLOR_ON);
    }

    public static boolean shouldForceLightmapUpdate() {
        boolean active = isWorldRecolorActive();
        if (active) {
            wasWorldRecolorActive = true;
            return true;
        }
        if (wasWorldRecolorActive) {
            wasWorldRecolorActive = false;
            return true;
        }
        return false;
    }

    public static void applyWorldRecolor(LightmapRenderState state) {
        Ambience mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.worldRecolorMode.is(WORLD_RECOLOR_ON)) {
            return;
        }
        Color c1 = mod.worldRecolorColor.get();
        float a = c1.alpha() / 255.0F;
        if (a <= 0.002F) {
            return;
        }
        float mix = twoColorWave();
        Color effective = mix > 0.0F
                ? c1.lerp(Color.of(GuiTheme.resolveSecondaryArgb(mod.worldRecolorColor, 1.0F)), mix)
                : c1;
        float tr = effective.red() / 255.0F;
        float tg = effective.green() / 255.0F;
        float tb = effective.blue() / 255.0F;

        state.skyLightColor = recolorVector(state.skyLightColor, tr, tg, tb, a, 0.0F);
        state.ambientColor = recolorVector(state.ambientColor, tr, tg, tb, a, 0.12F * a);
        state.blockLightTint = recolorVector(state.blockLightTint, tr, tg, tb, a, 0.0F);
    }

    private static Vector3fc recolorVector(Vector3fc src, float tr, float tg, float tb, float strength, float minMag) {
        float mag = Math.max(minMag, Math.max(src.x(), Math.max(src.y(), src.z())));
        float targetR = tr * mag;
        float targetG = tg * mag;
        float targetB = tb * mag;
        return new Vector3f(
                src.x() + (targetR - src.x()) * strength,
                src.y() + (targetG - src.y()) * strength,
                src.z() + (targetB - src.z()) * strength
        );
    }
}
