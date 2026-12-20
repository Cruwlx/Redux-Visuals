package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import java.util.List;
import java.util.Set;
import net.minecraft.client.player.AbstractClientPlayer;
import org.jspecify.annotations.Nullable;

public class StaticFOV extends Module {
    private static final String OPT_MOVEMENT = "Движение";
    private static final String OPT_WATER = "Вода / лава";
    private static final String OPT_BOW = "Лук / прицел";

    private static volatile @Nullable StaticFOV instance;

    private final MultiModeSetting ignore = addSetting(new MultiModeSetting(
            "Игнорировать",
            List.of(OPT_MOVEMENT, OPT_WATER, OPT_BOW),
            Set.of(OPT_MOVEMENT, OPT_WATER)
    ));

    public StaticFOV() {
        super("StaticFOV", "Убирает динамическое изменение FOV при беге, скорости и в воде", Category.OTHER);
        instance = this;
    }

    public static float filterFovModifier(AbstractClientPlayer player, boolean firstPerson, float fovEffectScale, float original) {
        StaticFOV mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return original;
        }

        boolean usingItem = player.isUsingItem();
        if (usingItem && mod.ignore.isEnabled(OPT_BOW)) {
            return 1.0F;
        }
        if (!usingItem && mod.ignore.isEnabled(OPT_MOVEMENT)) {
            return 1.0F;
        }
        return original;
    }

    public static boolean shouldIgnoreFluidFov() {
        StaticFOV mod = instance;
        return mod != null && mod.isEnabled() && mod.ignore.isEnabled(OPT_WATER);
    }
}
