package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import org.jspecify.annotations.Nullable;

public class Zoom extends Module {
    private static volatile @Nullable Zoom instance;

    private final SliderSetting zoomLevel = addSetting(new SliderSetting(
            "Кратность",
            3.5F,
            1.5F,
            10.0F,
            0.5F,
            "x"
    ));

    private final SliderSetting smoothness = addSetting(new SliderSetting(
            "Плавность",
            0.18F,
            0.05F,
            0.60F,
            0.01F
    ));

    private final BooleanSetting scrollAdjust = addSetting(new BooleanSetting("Колёсико мыши", true));
    private final BooleanSetting scaleSensitivity = addSetting(new BooleanSetting("Снижать сенсу", true));
    private final BooleanSetting smoothCamera = addSetting(new BooleanSetting("Плавная камера", false));

    private float currentZoom = 1.0F;
    private float scrollBonus;
    private long lastUpdateNanos;

    public Zoom() {
        super("Zoom", "Плавное приближение камеры (как в OptiFine)", Category.OTHER);
        instance = this;
    }

    @Override
    protected void onEnable() {
        scrollBonus = 0.0F;
        lastUpdateNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        scrollBonus = 0.0F;
        lastUpdateNanos = System.nanoTime();
    }

    public static float applyFov(float baseFov) {
        Zoom mod = instance;
        if (mod == null) {
            return baseFov;
        }

        long now = System.nanoTime();
        float dt = mod.lastUpdateNanos == 0L ? 0.016F : Math.min(0.1F, (now - mod.lastUpdateNanos) / 1_000_000_000.0F);
        mod.lastUpdateNanos = now;

        float target = mod.isEnabled()
                ? Math.clamp(mod.zoomLevel.floatValue() + mod.scrollBonus, 1.25F, 16.0F)
                : 1.0F;

        float speed = 1.0F / Math.max(0.05F, mod.smoothness.floatValue());
        float alpha = 1.0F - (float) Math.exp(-speed * dt * 2.2F);
        mod.currentZoom += (target - mod.currentZoom) * alpha;

        if (!mod.isEnabled() && Math.abs(mod.currentZoom - 1.0F) < 0.002F) {
            mod.currentZoom = 1.0F;
        }

        if (mod.currentZoom <= 1.001F) {
            return baseFov;
        }
        return baseFov / mod.currentZoom;
    }

    public static boolean onScroll(double yOffset) {
        Zoom mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.scrollAdjust.isEnabled() || yOffset == 0.0) {
            return false;
        }
        float step = (float) Math.signum(yOffset) * 0.75F;
        float next = mod.zoomLevel.floatValue() + mod.scrollBonus + step;
        mod.scrollBonus = Math.clamp(next, 1.25F, 16.0F) - mod.zoomLevel.floatValue();
        return true;
    }

    public static double getSensitivityMultiplier() {
        Zoom mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.scaleSensitivity.isEnabled() || mod.currentZoom <= 1.05F) {
            return 1.0;
        }
        return 1.0 / Math.max(1.0, mod.currentZoom * 0.85);
    }

    public static boolean shouldUseSmoothCamera() {
        Zoom mod = instance;
        return mod != null && mod.isEnabled() && mod.smoothCamera.isEnabled();
    }
}
