package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.SliderSetting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;

public final class Animations extends Module {
    private final SliderSetting strength = addSetting(new SliderSetting("Интенсивность", 0.75F, 0.1F, 1, 0.05F));

    public Animations() {
        super("Animations", "Плавная походка, бег и взмах рук у игроков", Category.PLAYER);
    }

    public static void apply(HumanoidModel<?> model, AvatarRenderState state) {
        Animations module = ModuleRegister.get(Animations.class);
        if (module == null || !module.isEnabled() || state.isPassenger || state.isFallFlying
                || state.isVisuallySwimming || state.isAutoSpinAttack) return;
        float blend = module.strength.floatValue();
        float speed = Math.clamp(state.walkAnimationSpeed, 0, 1);
        float run = Math.clamp((speed - 0.35F) / 0.55F, 0, 1);
        float phase = state.walkAnimationPos * 0.6662F;
        float stride = (float) Math.cos(phase) * speed;
        float torso = (float) Math.sin(phase) * speed * blend;
        model.body.yRot += stride * 0.16F * blend;
        model.body.zRot += torso * 0.08F;
        model.body.xRot += run * 0.15F * blend;
        model.head.yRot -= stride * 0.08F * blend;
        model.rightLeg.xRot += Math.max(0, -stride) * (0.24F + run * 0.2F) * blend;
        model.leftLeg.xRot += Math.max(0, stride) * (0.24F + run * 0.2F) * blend;
        if (!state.isUsingItem) {
            model.rightArm.xRot -= run * 0.28F * blend;
            model.leftArm.xRot -= run * 0.28F * blend;
        }
        if (state.swingAnimation > 0) {
            float swing = (float) Math.sin(state.swingAnimation * Math.PI);
            var arm = model.getArm(state.mainArm);
            float side = state.mainArm == HumanoidArm.RIGHT ? -1 : 1;
            arm.xRot -= swing * 0.45F * blend;
            arm.yRot += side * swing * 0.28F * blend;
            model.body.yRot -= side * swing * 0.22F * blend;
        }
    }
}
