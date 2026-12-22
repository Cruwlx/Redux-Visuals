package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.clickgui.ClickGuiScreen;
import com.ion.redux.client.gui.MainMenuScreen;
import com.ion.redux.client.gui.ReduxMultiplayerScreen;
import com.ion.redux.client.gui.ReduxPauseScreen;
import com.ion.redux.client.gui.ReduxResourcePacksScreen;
import com.ion.redux.client.gui.ReduxSettingsScreen;
import com.ion.redux.client.gui.ReduxSingleplayerScreen;
import com.ion.redux.client.gui.ReduxWorldOptionsScreen;
import com.ion.redux.client.gui.account.AccountSwitcherScreen;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenStyleMixin {
    @Shadow
    public int width;

    @Shadow
    public int height;

    @Shadow
    protected Minecraft minecraft;

    @Unique
    private boolean redux$isCustomManaged() {
        Object self = this;
        return self instanceof MainMenuScreen
                || self instanceof ReduxPauseScreen
                || self instanceof AccountSwitcherScreen
                || self instanceof ReduxMultiplayerScreen
                || self instanceof ReduxSingleplayerScreen
                || self instanceof ReduxSettingsScreen
                || self instanceof ReduxWorldOptionsScreen
                || self instanceof ReduxResourcePacksScreen
                || self instanceof ClickGuiScreen
                || self instanceof ChatScreen;
    }

    @Inject(method = "extractPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V", at = @At("HEAD"), cancellable = true)
    private void redux$skipPanorama(GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
        if (!redux$isCustomManaged() && minecraft != null && minecraft.level == null) {
            ci.cancel();
        }
    }

    @Inject(method = "extractBlurredBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void redux$replaceBlurVeil(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (redux$isCustomManaged()) {
            return;
        }
        ci.cancel();
        if (minecraft != null && minecraft.level != null) {
            Render2DUtils.drawRect(graphics, 0.0F, 0.0F, width, height, Color.rgba(8, 10, 14, 142));
        }
    }

    @Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIII)V", at = @At("HEAD"), cancellable = true)
    private void redux$replaceMenuBg(GuiGraphicsExtractor graphics, int x, int y, int w, int h, CallbackInfo ci) {
        if (redux$isCustomManaged()) {
            return;
        }
        ci.cancel();
        if (minecraft != null && minecraft.level != null) {
            Render2DUtils.drawRect(graphics, x, y, w, h, Color.rgba(10, 12, 16, 128));
        }
    }

    @Inject(method = "extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void redux$replaceTransparentBg(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (redux$isCustomManaged()) {
            return;
        }
        ci.cancel();
        Render2DUtils.drawRect(graphics, 0.0F, 0.0F, width, height, Color.rgba(8, 10, 14, 138));
    }
}
