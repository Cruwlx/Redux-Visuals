package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.Animations;
import com.ion.redux.client.modules.visuals.BabyBoy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class PlayerAnimationMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void redux$animatePlayer(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        var model = (HumanoidModel<?>) (Object) this;
        var player = Minecraft.getInstance().player;
        if (player != null && avatar.id == player.getId() && BabyBoy.scale(player) < 1) {
            model.head.xScale *= 1.26F;
            model.head.yScale *= 1.26F;
            model.head.zScale *= 1.26F;
        }
        Animations.apply(model, avatar);
    }
}
