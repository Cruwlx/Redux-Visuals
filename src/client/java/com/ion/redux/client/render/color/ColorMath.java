package com.ion.redux.client.render.color;

public final class ColorMath {
    private ColorMath() {
    }

    public static int lerp(int from, int to, float progress) {
        if (progress <= 0.0F || from == to) {
            return from;
        }
        if (progress >= 1.0F) {
            return to;
        }
        int a = mix(from >>> 24, to >>> 24, progress);
        int r = mix(from >> 16 & 0xFF, to >> 16 & 0xFF, progress);
        int g = mix(from >> 8 & 0xFF, to >> 8 & 0xFF, progress);
        int b = mix(from & 0xFF, to & 0xFF, progress);
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static int bilerp(int topLeft, int topRight, int bottomRight, int bottomLeft, float x, float y) {
        return lerp(lerp(topLeft, topRight, x), lerp(bottomLeft, bottomRight, x), y);
    }

    public static int multiplyAlpha(int color, float factor) {
        if (factor >= 1.0F) {
            return color;
        }
        int a = Math.round((color >>> 24) * Math.clamp(factor, 0.0F, 1.0F));
        return a << 24 | color & 0xFFFFFF;
    }

    public static int multiplyRgb(int argb, float factor) {
        float f = Math.clamp(factor, 0.0F, 1.0F);
        if (f >= 0.999F) {
            return argb;
        }
        int a = argb >>> 24;
        int r = Math.round(((argb >> 16) & 0xFF) * f);
        int g = Math.round(((argb >> 8) & 0xFF) * f);
        int b = Math.round((argb & 0xFF) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int brighter(int argb, float amount) {
        if (amount <= 0.0F) {
            return argb;
        }
        float t = Math.min(1.0F, amount);
        int a = argb >>> 24;
        int r = mix(argb >> 16 & 0xFF, 255, t);
        int g = mix(argb >> 8 & 0xFF, 255, t);
        int b = mix(argb & 0xFF, 255, t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static int darker(int argb, float amount) {
        if (amount <= 0.0F) {
            return argb;
        }
        float t = Math.min(1.0F, amount);
        int a = argb >>> 24;
        int r = mix(argb >> 16 & 0xFF, 0, t);
        int g = mix(argb >> 8 & 0xFF, 0, t);
        int b = mix(argb & 0xFF, 0, t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static int hsbArgb(float hue, float saturation, float brightness) {
        float h = (hue - (float) Math.floor(hue)) * 6.0F;
        float s = Math.clamp(saturation, 0.0F, 1.0F);
        float b = Math.clamp(brightness, 0.0F, 1.0F);
        float f = h - (float) Math.floor(h);
        float p = b * (1.0F - s);
        float q = b * (1.0F - s * f);
        float t = b * (1.0F - s * (1.0F - f));
        float rf;
        float gf;
        float bf;
        switch ((int) h) {
            case 0 -> { rf = b; gf = t; bf = p; }
            case 1 -> { rf = q; gf = b; bf = p; }
            case 2 -> { rf = p; gf = b; bf = t; }
            case 3 -> { rf = p; gf = q; bf = b; }
            case 4 -> { rf = t; gf = p; bf = b; }
            default -> { rf = b; gf = p; bf = q; }
        }
        int r = Math.round(rf * 255.0F);
        int g = Math.round(gf * 255.0F);
        int bl = Math.round(bf * 255.0F);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static int resolveCompanionArgb(int primaryArgb, int themeSecondaryArgb, boolean useThemeColor,
                                           float hue, float saturation, float brightness, float skyBrightness) {
        int alpha = (primaryArgb >>> 24) & 0xFF;
        if (useThemeColor) {
            int shaded = multiplyRgb((alpha << 24) | (themeSecondaryArgb & 0xFFFFFF), skyBrightness);
            if (isNearRgb(primaryArgb, shaded)) {
                return darker(primaryArgb, 0.25F);
            }
            return shaded;
        }
        float shiftedHue = (hue + 0.085F) % 1.0F;
        float sat = Math.clamp(saturation * 1.08F, 0.22F, 1.0F);
        float bri = Math.clamp(brightness * 0.90F, 0.25F, 1.0F) * skyBrightness;
        int shifted = hsbArgb(shiftedHue, sat, bri);
        return (alpha << 24) | (shifted & 0xFFFFFF);
    }

    private static boolean isNearRgb(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        return dr + dg + db < 28;
    }

    private static int mix(int from, int to, float progress) {
        return Math.round(from + (to - from) * progress);
    }
}
