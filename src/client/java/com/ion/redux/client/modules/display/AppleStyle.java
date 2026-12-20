package com.ion.redux.client.modules.display;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import java.util.List;
import org.jspecify.annotations.Nullable;

public class AppleStyle extends Module {
    public static final String MODE_LIQUID_GLASS = "Liquid Glass";
    public static final String MODE_NORMAL = "Обычный";

    private static volatile @Nullable AppleStyle instance;

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            MODE_LIQUID_GLASS,
            List.of(MODE_LIQUID_GLASS, MODE_NORMAL)
    ));

    public AppleStyle() {
        super("Style", "Стиль фона HUD: Liquid Glass или обычный блюр как в GUI", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static boolean isNormal() {
        AppleStyle mod = instance;
        return mod != null && mod.isEnabled() && mod.style.is(MODE_NORMAL);
    }

    public static String currentMode() {
        AppleStyle mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return MODE_LIQUID_GLASS;
        }
        return mod.style.get();
    }
}
