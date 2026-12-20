package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.display.HudDragManager;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void redux$dragHudOnClick(MouseButtonEvent event, boolean isDoubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (HudDragManager.onMouseClicked(event.x(), event.y(), event.button())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void redux$releaseHudOnClose(CallbackInfo ci) {
        HudDragManager.release();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void redux$releaseHudOnRemoved(CallbackInfo ci) {
        HudDragManager.release();
    }
}
