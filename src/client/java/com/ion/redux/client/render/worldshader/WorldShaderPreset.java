package com.ion.redux.client.render.worldshader;

public enum WorldShaderPreset {
    REALISM(
            0, "Реализм",
            0.55F, 0.42F, 0.48F, 0.34F, 0.58F, 0.92F,
            0.56F, 0.88F, 0.93F,
            0.78F, 0.68F,
            0.46F, 0.45F, 0.72F,
            1.04F, 1.07F, 0.34F,
            0.34F, 0.38F, 0.24F, 0.16F,
            0.84F
    ),
    GOLDEN_HOUR(
            1, "Золотой час",
            0.95F, 0.38F, 0.42F, 0.38F, 0.74F, 1.15F,
            0.86F, 0.94F, 0.945F,
            0.72F, 0.74F,
            0.76F, 0.38F, 0.80F,
            1.06F, 1.12F, 0.42F,
            0.40F, 0.62F, 0.16F, 0.22F,
            0.92F
    ),
    CINEMA(
            2, "Кино",
            0.64F, 0.72F, 0.56F, 0.28F, 0.46F, 0.80F,
            0.62F, 0.86F, 0.925F,
            0.92F, 0.82F,
            0.52F, 0.48F, 0.76F,
            1.14F, 0.96F, 0.22F,
            0.48F, 0.55F, 0.20F, 0.30F,
            0.80F
    ),
    VIVID(
            3, "Яркий",
            0.52F, 0.46F, 0.40F, 0.40F, 0.82F, 1.38F,
            0.72F, 0.92F, 0.935F,
            0.66F, 0.58F,
            0.54F, 0.52F, 0.88F,
            1.08F, 1.24F, 0.56F,
            0.28F, 0.50F, 0.26F, 0.24F,
            0.94F
    ),
    CLEAN(
            4, "Чистый",
            0.26F, 0.22F, 0.68F, 0.26F, 0.30F, 0.62F,
            0.28F, 0.82F, 0.915F,
            0.52F, 0.42F,
            0.22F, 0.65F, 0.52F,
            1.02F, 1.04F, 0.18F,
            0.14F, 0.16F, 0.42F, 0.04F,
            0.68F
    );

    public final int id;
    public final String displayName;
    public final float sunWarmth;
    public final float shadowCoolness;
    public final float bloomThreshold;
    public final float bloomKnee;
    public final float bloomStrength;
    public final float emissiveBoost;
    public final float rayStrength;
    public final float rayDensity;
    public final float rayDecay;
    public final float ssaoStrength;
    public final float contactShadowStrength;
    public final float fogScatter;
    public final float fogHeightFalloff;
    public final float waterStrength;
    public final float contrast;
    public final float saturation;
    public final float vibrance;
    public final float vignette;
    public final float lensFlare;
    public final float sharpen;
    public final float chromaticScale;
    public final float bloomSpread;

    WorldShaderPreset(
            int id,
            String displayName,
            float sunWarmth,
            float shadowCoolness,
            float bloomThreshold,
            float bloomKnee,
            float bloomStrength,
            float emissiveBoost,
            float rayStrength,
            float rayDensity,
            float rayDecay,
            float ssaoStrength,
            float contactShadowStrength,
            float fogScatter,
            float fogHeightFalloff,
            float waterStrength,
            float contrast,
            float saturation,
            float vibrance,
            float vignette,
            float lensFlare,
            float sharpen,
            float chromaticScale,
            float bloomSpread
    ) {
        this.id = id;
        this.displayName = displayName;
        this.sunWarmth = sunWarmth;
        this.shadowCoolness = shadowCoolness;
        this.bloomThreshold = bloomThreshold;
        this.bloomKnee = bloomKnee;
        this.bloomStrength = bloomStrength;
        this.emissiveBoost = emissiveBoost;
        this.rayStrength = rayStrength;
        this.rayDensity = rayDensity;
        this.rayDecay = rayDecay;
        this.ssaoStrength = ssaoStrength;
        this.contactShadowStrength = contactShadowStrength;
        this.fogScatter = fogScatter;
        this.fogHeightFalloff = fogHeightFalloff;
        this.waterStrength = waterStrength;
        this.contrast = contrast;
        this.saturation = saturation;
        this.vibrance = vibrance;
        this.vignette = vignette;
        this.lensFlare = lensFlare;
        this.sharpen = sharpen;
        this.chromaticScale = chromaticScale;
        this.bloomSpread = bloomSpread;
    }

    public static WorldShaderPreset fromName(String name) {
        if (name != null) {
            for (WorldShaderPreset preset : values()) {
                if (preset.displayName.equalsIgnoreCase(name)) {
                    return preset;
                }
            }
        }
        return REALISM;
    }

    public enum Quality {
        LOW(0, "Низкое"),
        MEDIUM(1, "Среднее"),
        HIGH(2, "Высокое");

        public final int id;
        public final String displayName;

        Quality(int id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public static Quality fromName(String name) {
            if (name != null) {
                for (Quality q : values()) {
                    if (q.displayName.equalsIgnoreCase(name)) {
                        return q;
                    }
                }
            }
            return MEDIUM;
        }
    }

    public static final class Settings {
        public boolean enabled;
        public WorldShaderPreset preset = REALISM;
        public Quality quality = Quality.MEDIUM;
        public boolean sunRays = true;
        public boolean bloom = true;
        public boolean ssao = true;
        public boolean contactShadows = true;
        public boolean waterSSR = true;
        public boolean atmosphere = true;
        public boolean tonemap = true;
        public boolean lensFlare = true;
        public boolean vignette = true;
        public boolean sharpen = true;
        public float intensity = 1.0F;
        public float glowScale = 0.72F;
        public float rayScale = 0.68F;
        public float shadowScale = 0.65F;
        public float exposure = 1.05F;
        public float atmosphereScale = 0.55F;
        public float saturationScale = 1.16F;
        public float chromaticScale = 0.18F;
    }
}
