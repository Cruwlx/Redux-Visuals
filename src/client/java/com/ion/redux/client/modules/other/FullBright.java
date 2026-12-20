package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import java.util.List;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public class FullBright extends Module {
    private static final String MODE_GAMMA = "Гамма";
    private static final String MODE_NIGHT_VISION = "Ночное зрение";

    private static volatile @Nullable FullBright instance;
    private static boolean wasActive;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_GAMMA,
            List.of(MODE_GAMMA, MODE_NIGHT_VISION)
    ));

    private final SliderSetting strength = addSetting(new SliderSetting(
            "Яркость",
            1.00F,
            0.10F,
            1.00F,
            0.05F
    ));

    public FullBright() {
        super("FullBright", "Повышает яркость мира (чисто клиентская гамма)", Category.OTHER);
        instance = this;
    }

    public static boolean isActive() {
        FullBright mod = instance;
        return mod != null && mod.isEnabled();
    }

    public static boolean shouldForceLightmapUpdate() {
        boolean active = isActive();
        if (active) {
            wasActive = true;
            return true;
        }
        if (wasActive) {
            wasActive = false;
            return true;
        }
        return false;
    }

    public static void apply(LightmapRenderState state) {
        FullBright mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return;
        }

        float level = mod.strength.floatValue();
        if (mod.mode.is(MODE_NIGHT_VISION)) {
            state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, level);
            state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
        } else {
            state.brightness = Math.max(state.brightness, level);
            state.ambientColor = liftAmbient(state.ambientColor, level);
            state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, level * 0.65F);
            state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
        }
    }

    private static Vector3fc liftAmbient(Vector3fc src, float level) {
        float target = Math.max(0.0F, Math.min(1.0F, level));
        return new Vector3f(
                Math.max(src.x(), target),
                Math.max(src.y(), target),
                Math.max(src.z(), target)
        );
    }
}
