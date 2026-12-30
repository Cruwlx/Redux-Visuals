package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.hit.HitColorRenderer;
import java.util.List;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.jspecify.annotations.Nullable;

public class HitColor extends Module {
    private static final String TARGET_ALL = "Все";
    private static final String TARGET_PLAYERS = "Игроки";

    private static final String ANIM_SMOOTH = "Плавная";
    private static final String ANIM_APPEAR = "Появление";
    private static final String ANIM_FADE = "Затухание";
    private static final String ANIM_PULSE = "Пульс";
    private static final String ANIM_NONE = "Нет";

    private static final String SHADER_OFF = "Выкл";
    private static final String SHADER_PLASMA = "Plasma";
    private static final String SHADER_AURORA = "Aurora";

    private static volatile @Nullable HitColor instance;

    private final GroupSetting colorGroup = addSetting(new GroupSetting("Цвет"));
    private final ColorSetting hitColor = addSetting(new ColorSetting(
            "Цвет удара",
            Color.rgba(255, 80, 105, 145)
    ));
    private final ModeSetting targetMode = addSetting(new ModeSetting(
            "Цели",
            TARGET_ALL,
            List.of(TARGET_ALL, TARGET_PLAYERS)
    ));
    private final ModeSetting animationMode = addSetting(new ModeSetting(
            "Анимация",
            ANIM_SMOOTH,
            List.of(ANIM_SMOOTH, ANIM_APPEAR, ANIM_FADE, ANIM_PULSE, ANIM_NONE)
    ));

    private final GroupSetting shaderGroup = addSetting(new GroupSetting("Шейдер"));
    private final ModeSetting shaderMode = addSetting(new ModeSetting(
            "Шейдер",
            SHADER_OFF,
            List.of(SHADER_OFF, SHADER_PLASMA, SHADER_AURORA)
    ));
    private final SliderSetting shaderSpeed = addSetting(new SliderSetting(
            "Скорость",
            1.0F,
            0.2F,
            3.0F,
            0.1F,
            "x"
    ).visible(() -> !shaderMode.is(SHADER_OFF)));

    public HitColor() {
        super("HitColor", "Цвет и шейдер при ударе с плавной анимацией", Category.COMBAT);
        instance = this;
    }

    public static boolean shouldApply(LivingEntityRenderState state) {
        HitColor mod = instance;
        if (mod == null || !mod.isEnabled() || !state.hasRedOverlay) {
            return false;
        }
        if (mod.targetMode.is(TARGET_PLAYERS)) {
            return state instanceof AvatarRenderState;
        }
        return true;
    }

    public static Color getHitColor() {
        HitColor mod = instance;
        return mod != null ? mod.hitColor.get() : Color.WHITE;
    }

    public static HitColorRenderer.ShaderMode getShaderMode() {
        HitColor mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return HitColorRenderer.ShaderMode.OFF;
        }
        String mode = mod.shaderMode.get();
        if (SHADER_PLASMA.equals(mode)) {
            return HitColorRenderer.ShaderMode.PLASMA;
        }
        if (SHADER_AURORA.equals(mode)) {
            return HitColorRenderer.ShaderMode.AURORA;
        }
        return HitColorRenderer.ShaderMode.OFF;
    }

    public static float getShaderSpeed() {
        HitColor mod = instance;
        return mod != null ? mod.shaderSpeed.floatValue() : 1.0F;
    }

    public static boolean isAdditive() {
        return true;
    }

    public static float computeAnimationAlpha(float progress) {
        HitColor mod = instance;
        if (mod == null) {
            return 1.0F;
        }
        float t = Math.clamp(progress, 0.0F, 1.0F);
        String mode = mod.animationMode.get();
        return switch (mode) {
            case ANIM_SMOOTH -> {
                if (t < 0.22F) {
                    yield smoothstep(t / 0.22F);
                }
                yield 1.0F - smoothstep((t - 0.22F) / 0.78F);
            }
            case ANIM_APPEAR -> {
                if (t < 0.35F) {
                    float p = t / 0.35F;
                    float inv = 1.0F - p;
                    yield 1.0F - inv * inv * inv;
                }
                if (t > 0.72F) {
                    yield 1.0F - smoothstep((t - 0.72F) / 0.28F);
                }
                yield 1.0F;
            }
            case ANIM_FADE -> 1.0F - (float) Math.pow(t, 1.35);
            case ANIM_PULSE -> {
                float fadeIn = smoothstep(Math.min(1.0F, t / 0.14F));
                float fadeOut = t > 0.60F ? (1.0F - smoothstep((t - 0.60F) / 0.40F)) : 1.0F;
                float wave = 0.50F + 0.50F * (0.5F - 0.5F * (float) Math.cos(t * Math.PI * 4.0));
                yield fadeIn * fadeOut * wave;
            }
            default -> 1.0F;
        };
    }

    private static float smoothstep(float x) {
        float t = Math.clamp(x, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
