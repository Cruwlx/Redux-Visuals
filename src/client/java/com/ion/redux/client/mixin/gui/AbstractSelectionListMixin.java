package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class AbstractSelectionListMixin extends AbstractWidget {
    protected AbstractSelectionListMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractListBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawGlassListBg(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float h = this.getHeight();
        Render2DUtils.blur(x, y, w, h)
                .radius(8.0F)
                .type(BlurType.KAWASE)
                .strength(3)
                .tint(Color.rgba(12, 14, 20, 128))
                .alpha(1.0F)
                .render(graphics);
    }

    @Inject(method = "extractListSeparators(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawHairlineSeparators(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
    }

    @Inject(
            method = "extractSelection(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/components/AbstractSelectionList$Entry;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$drawGlassSelection(GuiGraphicsExtractor graphics, @Coerce LayoutElement entry,
                                          int outlineColor, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        float x = entry.getX();
        float y = entry.getY();
        float w = entry.getWidth();
        float h = entry.getHeight();
        Color sync = MenuTheme.accent();
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, 5.0F, sync.withAlpha(42));
    }
}
