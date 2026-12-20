package com.ion.redux.client.clickgui;

import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;

public final class GuiTheme {
    public static final float WINDOW_WIDTH = 480.0F;
    public static final float WINDOW_HEIGHT = 300.0F;
    public static final Color WINDOW_COLOR = Color.rgba(0, 0, 0, 195);
    public static final float WINDOW_OPACITY = 1.0F;
    public static final Color SHADOW_COLOR = Color.rgba(0, 0, 0, 125);
    public static final float SHADOW_OPACITY = 1.0F;

    public static final Color SIDEBAR_COLOR = Color.rgba(0, 0, 0, 58);
    public static final float SIDEBAR_OPACITY = 1.0F;
    public static final Color TAB_PILL_COLOR = Color.rgba(255, 255, 255, 6);
    public static final float TAB_PILL_OPACITY = 1.0F;
    public static final Color SIDEBAR_SECTION_COLOR = Color.rgb(122, 126, 134);
    public static final Color TAB_TEXT_OFF_COLOR = Color.rgb(154, 158, 168);
    public static final Color TAB_TEXT_ON_COLOR = Color.rgb(245, 246, 250);
    public static final Color TAB_ICON_OFF_COLOR = Color.rgb(132, 136, 146);

    public static final float MODULE_OPACITY = 1.0F;
    public static final Color MODULE_OFF_COLOR = Color.rgb(0, 0, 0);
    public static final float MODULE_OFF_OPACITY = 0.12F;
    public static final Color MODULE_ON_COLOR = Color.rgb(0, 0, 0);
    public static final float MODULE_ON_OPACITY = 0.24F;
    public static final Color MODULE_HEADER_COLOR = Color.rgba(8, 8, 10, 82);
    public static final float MODULE_HEADER_OPACITY = 1.0F;
    public static final Color MODULE_TEXT_OFF_COLOR = Color.rgb(205, 208, 216);
    public static final Color MODULE_TEXT_ON_COLOR = Color.rgb(255, 255, 255);
    public static final Color DESCRIPTION_COLOR = Color.rgb(138, 142, 152);
    public static final float DESCRIPTION_OPACITY = 1.0F;
    public static final Color GEAR_COLOR = Color.rgb(138, 142, 152);
    public static final float GEAR_OPACITY = 1.0F;

    public static final Color SWITCH_OFF_COLOR = Color.rgb(44, 46, 52);
    public static final Color DEFAULT_SWITCH_ON_COLOR = Color.rgb(245, 248, 255);
    public static final float SWITCH_OPACITY = 1.0F;
    public static final Color KNOB_OFF_COLOR = Color.rgb(164, 168, 178);
    public static final Color KNOB_ON_COLOR = Color.rgb(255, 255, 255);
    public static final float KNOB_OPACITY = 1.0F;

    public static final Color DEFAULT_ACCENT_COLOR = Color.rgb(92, 118, 255);
    public static final boolean DEFAULT_TWO_COLOR_MODE = true;

    private static Color targetAccentColor = DEFAULT_ACCENT_COLOR;
    private static Color targetSwitchOnColor = DEFAULT_SWITCH_ON_COLOR;
    private static Color accentColor = DEFAULT_ACCENT_COLOR;
    private static Color switchOnColor = DEFAULT_SWITCH_ON_COLOR;
    private static boolean twoColorMode = DEFAULT_TWO_COLOR_MODE;

    public record ThemePreset(String name, String subtitle, Color accent, Color switchOn) {}

    public static final java.util.List<ThemePreset> PRESETS = java.util.List.of(
            new ThemePreset("Pastel Blue", "Стандартный пастельно-синий", Color.rgb(92, 118, 255), Color.rgb(245, 248, 255)),
            new ThemePreset("Lavender", "Мягкий фиолетовый неон", Color.rgb(142, 92, 255), Color.rgb(248, 242, 255)),
            new ThemePreset("Sky Cyan", "Холодный небесный акцент", Color.rgb(18, 168, 255), Color.rgb(235, 250, 255)),
            new ThemePreset("Mint", "Чистый мятный оттенок", Color.rgb(18, 208, 178), Color.rgb(234, 255, 250)),
            new ThemePreset("Rose", "Тёплый розовый акцент", Color.rgb(244, 48, 92), Color.rgb(255, 236, 242)),
            new ThemePreset("Peach", "Мягкий персиковый свет", Color.rgb(255, 128, 36), Color.rgb(255, 244, 230)),
            new ThemePreset("Lime", "Кислотный салатовый тон", Color.rgb(112, 210, 14), Color.rgb(240, 255, 214)),
            new ThemePreset("Monochrome", "Нейтральный белый стиль", Color.rgb(122, 130, 152), Color.rgb(255, 255, 255))
    );

    public static void update(float dt) {
        float t = Math.min(1.0F, Math.max(0.0F, dt) * 12.0F);
        accentColor = accentColor.lerp(targetAccentColor, t);
        Color effectiveTargetSecond = twoColorMode ? targetSwitchOnColor : targetAccentColor;
        switchOnColor = switchOnColor.lerp(effectiveTargetSecond, t);
    }

    public static Color accentColor() {
        return accentColor;
    }

    public static Color switchOnColor() {
        return twoColorMode ? switchOnColor : accentColor;
    }

    public static Color secondaryColor() {
        return twoColorMode ? switchOnColor : accentColor;
    }

    public static int resolveSecondaryArgb(ColorSetting setting, float skyBrightness) {
        int primaryArgb = setting.get().argb();
        int alpha = (primaryArgb >>> 24) & 0xFF;
        if (!twoColorMode) {
            return (alpha << 24) | (ColorMath.multiplyRgb(primaryArgb, skyBrightness) & 0xFFFFFF);
        }
        if (setting.isUseThemeColor()) {
            int secRgb = ColorMath.multiplyRgb(switchOnColor.argb(), skyBrightness) & 0xFFFFFF;
            return (alpha << 24) | secRgb;
        }
        int lighter = ColorMath.brighter(primaryArgb, 0.72F);
        int litRgb = ColorMath.multiplyRgb(lighter, skyBrightness) & 0xFFFFFF;
        return (alpha << 24) | litRgb;
    }

    public static Color targetAccentColor() {
        return targetAccentColor;
    }

    public static Color targetSwitchOnColor() {
        return targetSwitchOnColor;
    }

    public static boolean isTwoColorMode() {
        return twoColorMode;
    }

    public static void setTwoColorMode(boolean enabled) {
        twoColorMode = enabled;
        if (!enabled) {
            switchOnColor = accentColor;
        }
    }

    public static void applyPreset(ThemePreset preset) {
        targetAccentColor = preset.accent().withAlpha(255);
        targetSwitchOnColor = preset.switchOn().withAlpha(255);
    }

    public static void setCustomAccent(Color color) {
        Color opaque = color.withAlpha(255);
        for (ThemePreset preset : PRESETS) {
            if (preset.accent().argb() == opaque.argb()) {
                applyPreset(preset);
                return;
            }
        }
        targetAccentColor = opaque;
        targetSwitchOnColor = opaque.brighter(0.72F).withAlpha(255);
        accentColor = targetAccentColor;
        switchOnColor = twoColorMode ? targetSwitchOnColor : targetAccentColor;
    }

    public static void setCustomSecondary(Color color) {
        Color opaque = color.withAlpha(255);
        targetSwitchOnColor = opaque;
        if (twoColorMode) {
            switchOnColor = opaque;
        }
    }

    public static void setThemeColors(Color accent, Color switchOn) {
        targetAccentColor = accent.withAlpha(255);
        targetSwitchOnColor = switchOn.withAlpha(255);
        accentColor = targetAccentColor;
        switchOnColor = twoColorMode ? targetSwitchOnColor : targetAccentColor;
    }

    public static void resetTheme() {
        twoColorMode = DEFAULT_TWO_COLOR_MODE;
        targetAccentColor = DEFAULT_ACCENT_COLOR;
        targetSwitchOnColor = DEFAULT_SWITCH_ON_COLOR;
        accentColor = DEFAULT_ACCENT_COLOR;
        switchOnColor = DEFAULT_SWITCH_ON_COLOR;
    }
    public static final Color SLIDER_TRACK_COLOR = Color.rgba(255, 255, 255, 28);
    public static final float SLIDER_OPACITY = 1.0F;
    public static final Color SETTING_TEXT_COLOR = Color.rgb(195, 200, 210);
    public static final float SETTING_OPACITY = 1.0F;

    public static final Color SEARCH_BG_COLOR = Color.rgba(255, 255, 255, 6);
    public static final float SEARCH_OPACITY = 1.0F;
    public static final Color SEARCH_TEXT_COLOR = Color.rgb(245, 246, 250);
    public static final Color SCROLLBAR_COLOR = Color.rgba(255, 255, 255, 70);
    public static final float SCROLLBAR_OPACITY = 0.37F;

    private GuiTheme() {
    }
}
