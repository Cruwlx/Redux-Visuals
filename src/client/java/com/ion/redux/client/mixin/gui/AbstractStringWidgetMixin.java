package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractStringWidget.class)
public abstract class AbstractStringWidgetMixin extends AbstractWidget {
    protected AbstractStringWidgetMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawCustomStringWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        if (!((Object) this instanceof StringWidget)) {
            return;
        }
        String raw = this.getMessage().getString();
        if (raw.contains("\n")) {
            return;
        }
        String label = MenuTheme.sanitizeForMsdf(raw);
        if (label.isEmpty() || !MenuTheme.canRenderWithMsdf(label)) {
            return;
        }
        ci.cancel();

        float fontSize = this.getHeight() >= 14 ? 8.6F : 7.4F;
        float maxW = Math.max(8.0F, this.getWidth() + 4.0F);
        String trimmed = MenuTheme.trimWithDots(label, fontSize, maxW);
        Color color = this.active ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_MUTED;

        Text.of(MenuTheme.FONT, trimmed,
                        this.getX() + this.getWidth() * 0.5F,
                        this.getY() + this.getHeight() * 0.5F,
                        fontSize)
                .align(TextAlign.CENTER)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color.multiplyAlpha(this.alpha))
                .render(graphics);
    }
}
