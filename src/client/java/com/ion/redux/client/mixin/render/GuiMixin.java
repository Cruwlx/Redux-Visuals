package com.ion.redux.client.mixin.render;

import com.ion.redux.client.gui.MainMenuScreen;
import com.ion.redux.client.gui.ReduxPauseScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public abstract class GuiMixin {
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
}
