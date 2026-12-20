package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.display.AppleKeystrokes;
import com.ion.redux.client.modules.display.HudDragManager;
import com.ion.redux.client.modules.other.Zoom;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Options;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "onButton", at = @At("HEAD"))
    private void redux$trackHudDragButton(long window, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        int button = buttonInfo.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            HudDragManager.setLeftHeld(action == InputConstants.PRESS);
        }
        if (action == InputConstants.PRESS && Minecraft.getInstance().gui.screen() == null) {
            AppleKeystrokes.recordMouseClick(button);
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void redux$handleZoomScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (window == this.minecraft.getWindow().handle()
                && this.minecraft.gui.screen() == null
                && this.minecraft.player != null
                && Zoom.onScroll(yOffset)) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "turnPlayer(D)V",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Options;smoothCamera:Z",
                    opcode = Opcodes.GETFIELD
            )
    )
    private boolean redux$zoomSmoothCamera(Options options) {
        return options.smoothCamera || Zoom.shouldUseSmoothCamera();
    }

    @Redirect(
            method = "turnPlayer(D)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"
            )
    )
    private void redux$scaleZoomSensitivity(LocalPlayer player, double yawDelta, double pitchDelta) {
        double mult = Zoom.getSensitivityMultiplier();
        player.turn(yawDelta * mult, pitchDelta * mult);
    }
}
