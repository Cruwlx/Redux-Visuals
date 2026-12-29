package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.modules.settings.TextSetting;
import com.ion.redux.client.modules.settings.ActionSetting;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.modules.settings.SliderSetting;
import org.jspecify.annotations.Nullable;

public final class SettingComponentFactory {
    private SettingComponentFactory() {
    }

    public static @Nullable SettingComponent<?> create(Setting<?> setting) {
        if (setting instanceof TextSetting text) {
            return new TextSettingComponent(text);
        }
        if (setting instanceof ActionSetting action) {
            return new EditorSettingComponent(action);
        }
        if (setting instanceof BooleanSetting booleanSetting) {
            return new BooleanSettingComponent(booleanSetting);
        }
        if (setting instanceof ColorSetting colorSetting) {
            return new ColorSettingComponent(colorSetting);
        }
        if (setting instanceof SliderSetting sliderSetting) {
            return new SliderSettingComponent(sliderSetting);
        }
        if (setting instanceof ModeSetting modeSetting) {
            return new ModeSettingComponent(modeSetting);
        }
        if (setting instanceof MultiModeSetting multiModeSetting) {
            return new MultiModeSettingComponent(multiModeSetting);
        }
        if (setting instanceof GroupSetting groupSetting) {
            return new GroupSettingComponent(groupSetting);
        }
        return null;
    }
}
