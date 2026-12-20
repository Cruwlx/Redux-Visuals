package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.motion.MotionBlurRenderer;
import java.util.List;
import org.jspecify.annotations.Nullable;

public class MotionBlur extends Module {
    public static final String MODE_DIRECTIONAL = "Направленный";
    public static final String MODE_ACCUMULATION = "Накопление";

    private static volatile @Nullable MotionBlur instance;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_DIRECTIONAL,
            List.of(MODE_DIRECTIONAL, MODE_ACCUMULATION)
    ));
    private final SliderSetting strength = addSetting(new SliderSetting(
            "Сила",
            0.35F,
            0.05F,
            1.00F,
            0.05F
    ));
    private final SliderSetting smoothing = addSetting(new SliderSetting(
            "Сглаживание",
            0.40F,
            0.00F,
            0.90F,
            0.05F
    ).visible(() -> mode.is(MODE_DIRECTIONAL)));
    private final SliderSetting samples = addSetting(new SliderSetting(
            "Качество",
            5.0F,
            3.0F,
            9.0F,
            2.0F
    ).visible(() -> mode.is(MODE_DIRECTIONAL)));
    private final BooleanSetting blurHand = addSetting(new BooleanSetting(
            "Размывать руку",
            true
    ));

    public MotionBlur() {
        super("MotionBlur", "Плавное размытие камеры при вращении", Category.EFFECTS);
        instance = this;
    }

    @Override
    protected void onEnable() {
        MotionBlurRenderer.resetState();
    }

    @Override
    protected void onDisable() {
        MotionBlurRenderer.resetState();
    }

    public static @Nullable MotionBlur getInstance() {
        return instance;
    }

    public static boolean isActive() {
        MotionBlur mod = instance;
        return mod != null && mod.isEnabled();
    }

    public static boolean shouldBlurHand() {
        MotionBlur mod = instance;
        return mod != null && mod.isEnabled() && mod.blurHand.isEnabled();
    }

    public boolean isAccumulationMode() {
        return mode.is(MODE_ACCUMULATION);
    }

    public float strength() {
        return strength.floatValue();
    }

    public float smoothing() {
        return smoothing.floatValue();
    }

    public int samples() {
        return Math.round(samples.floatValue());
    }
}
