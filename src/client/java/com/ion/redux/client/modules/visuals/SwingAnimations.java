package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.Nullable;

public class SwingAnimations extends Module {
    private static final String MODE_SAMURAI = "Самурай";
    private static final String MODE_STANCE = "Стойка";
    private static final String MODE_SMOOTH = "Smooth";
    private static final String MODE_360 = "360";

    private static volatile @Nullable SwingAnimations instance;

    private final ModeSetting animationMode = addSetting(new ModeSetting(
            "Мод",
            MODE_SAMURAI,
            List.of(MODE_SAMURAI, MODE_STANCE, MODE_SMOOTH, MODE_360)
    ));
    private final SliderSetting swingPower = addSetting(new SliderSetting("Сила", 5.0F, 1.0F, 10.0F, 0.05F)
            .visible(() -> !animationMode.is(MODE_360)));
    private final SliderSetting swingSpeed = addSetting(new SliderSetting("Скорость", 10.0F, 3.0F, 10.0F, 1.0F));
    private final SliderSetting scale = addSetting(new SliderSetting("Размер", 1.0F, 0.5F, 1.5F, 0.05F));

    public SwingAnimations() {
        super("SwingAnimations", "Анимации удара: Самурай, Стойка, Smooth, 360", Category.PLAYER);
        instance = this;
    }

    public static boolean shouldDisableEquipAnim() {
        SwingAnimations mod = instance;
        return mod != null && mod.isEnabled();
    }

    public static boolean isCustomSwingActive() {
        SwingAnimations mod = instance;
        return mod != null && mod.isEnabled();
    }

    public static int modifySwingDuration(int vanillaDuration) {
        SwingAnimations mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return vanillaDuration;
        }
        float speed = mod.swingSpeed.floatValue();
        if (speed >= 9.99F) {
            return vanillaDuration;
        }
        return Math.max(1, Math.round(vanillaDuration * (10.0F / speed)));
    }

    public static void applyTransform(PoseStack poseStack, InteractionHand hand, int armSign, float swingProgress) {
        if (hand != InteractionHand.MAIN_HAND) {
            return;
        }
        SwingAnimations mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return;
        }

        float anim = (float) Math.sin(swingProgress * (Math.PI / 2.0) * 2.0);
        float s = mod.scale.floatValue();
        float power = mod.swingPower.floatValue();
        String mode = mod.animationMode.get();

        poseStack.scale(s, s, s);
        if (MODE_SAMURAI.equals(mode)) {
            poseStack.translate(armSign * 0.4F, 0.1F, -0.5F);
            poseStack.rotateDegrees(Axis.YP, armSign * 90.0F);
            poseStack.rotateDegrees(Axis.ZP, armSign * -60.0F);
            poseStack.rotateDegrees(Axis.XP, -90.0F - (power * 10.0F) * anim);
        } else if (MODE_STANCE.equals(mode)) {
            poseStack.translate(armSign * 0.4F, 0.0F, -0.5F);
            poseStack.rotateDegrees(Axis.YP, armSign * 90.0F);
            poseStack.rotateDegrees(Axis.ZP, armSign * -30.0F);
            poseStack.rotateDegrees(Axis.XP, -90.0F - (power * 10.0F) * anim);
        } else if (MODE_SMOOTH.equals(mode)) {
            float u = (float) Math.sin(swingProgress * swingProgress * Math.PI);
            float z = (float) Math.sin(Math.sqrt(swingProgress) * Math.PI);
            poseStack.rotateDegrees(Axis.YP, armSign * (45.0F + u * -20.0F));
            poseStack.rotateDegrees(Axis.ZP, armSign * z * -20.0F);
            poseStack.rotateDegrees(Axis.XP, z * -(power * 16.0F));
            poseStack.rotateDegrees(Axis.YP, armSign * -45.0F);
        } else if (MODE_360.equals(mode)) {
            poseStack.rotateDegrees(Axis.XP, -swingProgress * 360.0F);
        }
    }
}
