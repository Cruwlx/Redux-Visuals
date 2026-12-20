package com.ion.redux.client.mixin.entity;

import com.ion.redux.client.modules.visuals.SwingAnimations;
import com.ion.redux.client.modules.visuals.SwordSlash;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "getModifiedSwingDuration", at = @At("RETURN"), cancellable = true)
    private void redux$modifySwingDuration(SwingAnimation animation, CallbackInfoReturnable<Integer> cir) {
        if (((Object) this) instanceof LocalPlayer) {
            cir.setReturnValue(SwingAnimations.modifySwingDuration(cir.getReturnValue()));
        }
    }

    @Inject(
            method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z",
            at = @At("RETURN")
    )
    private void redux$onSwordSlashSwing(
            InteractionHand hand,
            SwingAnimation animation,
            boolean sendPacket,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (((Object) this) instanceof LocalPlayer
                && hand == InteractionHand.MAIN_HAND
                && Boolean.TRUE.equals(cir.getReturnValue())) {
            SwordSlash.onPlayerSwing();
        }
    }
}
