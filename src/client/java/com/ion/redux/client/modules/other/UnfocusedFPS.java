package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.SliderSetting;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

public class UnfocusedFPS extends Module {
    private static volatile @Nullable UnfocusedFPS instance;

    private final SliderSetting limit = addSetting(new SliderSetting(
            "Лимит FPS",
            30.0F,
            5.0F,
            120.0F,
            5.0F
    ));

    public UnfocusedFPS() {
        super("UnfocusedFPS", "Снижает FPS, когда окно игры не активно", Category.OTHER);
        instance = this;
    }

    public static int modifyLimit(Minecraft mc, int original) {
        UnfocusedFPS mod = instance;
        if (mod == null || !mod.isEnabled() || mc == null || mc.isWindowActive()) {
            return original;
        }
        return Math.min(original, Math.round(mod.limit.floatValue()));
    }
}
