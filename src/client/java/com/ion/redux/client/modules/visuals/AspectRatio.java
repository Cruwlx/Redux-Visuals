package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import java.util.List;
import org.jspecify.annotations.Nullable;

public class AspectRatio extends Module {
    private static final String MODE_4_3 = "4:3";
    private static final String MODE_5_4 = "5:4";
    private static final String MODE_16_10 = "16:10";
    private static final String MODE_16_9 = "16:9";
    private static final String MODE_21_9 = "21:9";
    private static final String MODE_1_1 = "1:1";
    private static final String MODE_CUSTOM = "Кастом";

    private static volatile @Nullable AspectRatio instance;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_4_3,
            List.of(MODE_4_3, MODE_5_4, MODE_16_10, MODE_16_9, MODE_21_9, MODE_1_1, MODE_CUSTOM)
    ));

    private final SliderSetting customRatio = addSetting(new SliderSetting(
            "Соотношение",
            1.33F,
            0.50F,
            3.00F,
            0.01F
    ).visible(() -> mode.is(MODE_CUSTOM)));

    private final BooleanSetting affectHands = addSetting(new BooleanSetting(
            "Влиять на руки",
            false
    ));

    public AspectRatio() {
        super("Aspect Ratio", "Изменяет соотношение сторон экрана (растяг)", Category.EFFECTS);
        instance = this;
    }

    public static boolean isActive() {
        AspectRatio mod = instance;
        return mod != null && mod.isEnabled();
    }

    public static boolean shouldAffectHands() {
        AspectRatio mod = instance;
        return mod != null && mod.isEnabled() && mod.affectHands.isEnabled();
    }

    public static float getEffectiveAspect(float defaultAspect) {
        AspectRatio mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return defaultAspect;
        }
        return switch (mod.mode.get()) {
            case MODE_4_3 -> 4.0F / 3.0F;
            case MODE_5_4 -> 5.0F / 4.0F;
            case MODE_16_10 -> 16.0F / 10.0F;
            case MODE_16_9 -> 16.0F / 9.0F;
            case MODE_21_9 -> 21.0F / 9.0F;
            case MODE_1_1 -> 1.0F;
            default -> mod.customRatio.floatValue();
        };
    }

    public static float adjustWidth(float width, float height) {
        if (height <= 0.0F || !isActive()) {
            return width;
        }
        return height * getEffectiveAspect(width / height);
    }

    public static float adjustHandWidth(float width, float height) {
        if (height <= 0.0F || !shouldAffectHands()) {
            return width;
        }
        return height * getEffectiveAspect(width / height);
    }
}
