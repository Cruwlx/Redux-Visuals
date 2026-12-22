package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.display.AppleBossbar;
import com.ion.redux.client.modules.display.AppleHotbar;
import com.ion.redux.client.modules.display.ApplePotions;
import com.ion.redux.client.modules.display.AppleScoreboard;
import com.ion.redux.client.modules.display.CrossHair;
import com.ion.redux.client.modules.other.NoRender;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudMixin {
    @Inject(
            method = "extractVignette(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelVignette(GuiGraphicsExtractor graphics, Entity cameraEntity, CallbackInfo ci) {
        if (NoRender.shouldDisableVignette()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelScoreboard(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (NoRender.shouldDisableScoreboard() || AppleScoreboard.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractBossOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelBossBar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (NoRender.shouldDisableBossBar() || AppleBossbar.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractHotbarAndDecorations(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelHotbar(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (AppleHotbar.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractSelectedItemName(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelSelectedItemName(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (AppleHotbar.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelCrosshair(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (CrossHair.shouldHideVanilla()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "extractEffects(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (ApplePotions.shouldHideVanilla()) {
            ci.cancel();
        }
    }
}
