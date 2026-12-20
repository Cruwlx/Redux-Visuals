package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.UnfocusedFPS;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "getFramerateLimit()I", at = @At("RETURN"), cancellable = true)
    private void redux$limitUnfocusedFps(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(UnfocusedFPS.modifyLimit(this.minecraft, cir.getReturnValue()));
    }
}
