package com.ion.redux.client.mixin.world;

import com.ion.redux.client.modules.visuals.Ambience;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientClockManager.ClientClockInstance.class)
public abstract class ClientClockInstanceMixin {
    @Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
    private void redux$overrideTimeTicks(CallbackInfoReturnable<Long> cir) {
        if (Ambience.shouldOverrideTime()) {
            cir.setReturnValue(Ambience.getTimeTicks());
        }
    }

    @Inject(method = "partialTick", at = @At("HEAD"), cancellable = true)
    private void redux$overridePartialTick(CallbackInfoReturnable<Float> cir) {
        if (Ambience.shouldOverrideTime()) {
            cir.setReturnValue(0.0F);
        }
    }
}
