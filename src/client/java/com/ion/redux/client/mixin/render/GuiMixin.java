package com.ion.redux.client.mixin.render;

import com.ion.redux.client.gui.MainMenuScreen;
import com.ion.redux.client.gui.MenuBackgroundRenderer;
import com.ion.redux.client.gui.ReduxPauseScreen;
import com.ion.redux.client.render.DisplayUtil;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private GuiRenderState guiRenderState;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen redux$replaceTitleScreen(Screen screen) {
        if (screen instanceof TitleScreen) {
            return new MainMenuScreen();
        }
        if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
            return new ReduxPauseScreen();
        }
        return screen;
    }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Hud;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void redux$extractDisplayAfterHud(DeltaTracker deltaTracker, boolean shouldRenderLevel, boolean resourcesLoaded, CallbackInfo ci) {
        if (!minecraft.isGameLoadFinished() || minecraft.gui.overlay() != null || MenuBackgroundRenderer.shouldRender(minecraft)) {
            return;
        }
        DisplayUtil.render(minecraft, guiRenderState);
    }
}
