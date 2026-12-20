package com.ion.redux.client.modules.settings;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.render.color.Color;

public final class ColorSetting extends Setting<Color> {
    private float hue;
    private float saturation;
    private float brightness;
    private float alpha;
    private boolean useThemeColor = true;
    private boolean themeModeAllowed = true;

    public ColorSetting(String name, Color defaultValue) {
        super(name, defaultValue);
        syncHsba(defaultValue, false);
    }

    public boolean isThemeModeAllowed() {
        return themeModeAllowed;
    }

    public ColorSetting setThemeModeAllowed(boolean themeModeAllowed) {
        this.themeModeAllowed = themeModeAllowed;
        if (!themeModeAllowed) {
            this.useThemeColor = false;
        }
        return this;
    }

    public boolean isUseThemeColor() {
        return themeModeAllowed && useThemeColor;
    }

    public void setUseThemeColor(boolean useThemeColor) {
        boolean next = themeModeAllowed && useThemeColor;
        if (this.useThemeColor != next) {
            this.useThemeColor = next;
            ConfigManager.markDirty();
        }
    }

    public Color rawGet() {
        return super.get();
    }

    @Override
    public Color get() {
        if (isUseThemeColor()) {
            return GuiTheme.accentColor().withAlpha(Math.round(alpha * 255.0F));
        }
        return super.get();
    }

    public float hue() {
        return hue;
    }

    public float saturation() {
        return saturation;
    }

    public float brightness() {
        return brightness;
    }

    public float alpha() {
        return alpha;
    }

    public Color opaqueColor() {
        return Color.hsb(hue, saturation, brightness);
    }

    public void setHsba(float hue, float saturation, float brightness, float alpha) {
        this.hue = clamp01(hue);
        this.saturation = clamp01(saturation);
        this.brightness = clamp01(brightness);
        this.alpha = clamp01(alpha);
        super.set(Color.hsba(this.hue, this.saturation, this.brightness, this.alpha));
    }

    public void setHsb(float hue, float saturation, float brightness) {
        setHsba(hue, saturation, brightness, this.alpha);
    }

    public void setHue(float hue) {
        setHsba(hue, this.saturation, this.brightness, this.alpha);
    }

    public void setAlpha(float alpha) {
        setHsba(this.hue, this.saturation, this.brightness, alpha);
    }

    @Override
    public void set(Color value) {
        super.set(value);
        syncHsba(value, true);
    }

    @Override
    public void reset() {
        super.set(defaultValue());
        syncHsba(defaultValue(), false);
        setUseThemeColor(themeModeAllowed);
    }

    private void syncHsba(Color color, boolean keepHueIfAchromatic) {
        int r = color.red();
        int g = color.green();
        int b = color.blue();
        this.alpha = clamp01(color.alpha() / 255.0F);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        this.brightness = max / 255.0F;
        this.saturation = max == 0 ? 0.0F : delta / max;
        if (delta == 0.0F) {
            if (!keepHueIfAchromatic) {
                this.hue = 0.0F;
            }
        } else {
            float rc = (max - r) / delta;
            float gc = (max - g) / delta;
            float bc = (max - b) / delta;
            float h;
            if (r == max) {
                h = bc - gc;
            } else if (g == max) {
                h = 2.0F + rc - bc;
            } else {
                h = 4.0F + gc - rc;
            }
            h /= 6.0F;
            if (h < 0.0F) {
                h += 1.0F;
            }
            this.hue = h;
        }
    }

    private static float clamp01(float value) {
        return Math.clamp(value, 0.0F, 1.0F);
    }
}
