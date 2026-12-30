package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Checkbox.class)
public abstract class CheckboxMixin extends AbstractButton {
    @Shadow
    private boolean selected;

    @Shadow
    @Final
    private MultiLineTextWidget textWidget;

    protected CheckboxMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractContents(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawGlassCheckbox(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        Font font = Minecraft.getInstance().font;
        float size = Checkbox.getBoxSize(font);
        float x = this.getX();
        float y = this.getY() + (this.getHeight() - size) * 0.5F;
        float r = 4.0F;
        Color sync = MenuTheme.accent();

        if (this.selected) {
            Render2DUtils.drawRoundedRect(graphics, x, y, size, size, r, sync.withAlpha(205).multiplyAlpha(this.alpha));
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.CHECK,
                    x + size * 0.5F, y + size * 0.5F, size * 0.58F,
                    Color.rgb(255, 255, 255).multiplyAlpha(this.alpha));
        } else {
            Color bg = this.isHoveredOrFocused() ? Color.rgba(34, 38, 50, 180) : Color.rgba(16, 18, 24, 152);
            Render2DUtils.drawRoundedRect(graphics, x, y, size, size, r, bg.multiplyAlpha(this.alpha));
        }

        String label = MenuTheme.sanitizeForMsdf(this.getMessage().getString());
        if (!label.isEmpty() && MenuTheme.canRenderWithMsdf(label) && this.getWidth() > size + 6.0F) {
            float fontSize = 7.4F;
            float textX = x + size + 5.0F;
            String trimmed = MenuTheme.trimWithDots(label, fontSize, Math.max(8.0F, this.getRight() - textX));
            Color textColor = this.active ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_DISABLED;
            Text.of(MenuTheme.FONT, trimmed, textX, y + size * 0.5F, fontSize)
                    .align(TextAlign.LEFT)
                    .verticalAlign(VerticalAlign.MIDDLE)
                    .color(textColor.multiplyAlpha(this.alpha))
                    .render(graphics);
        } else {
            this.textWidget.extractRenderState(graphics, mouseX, mouseY, delta);
        }
    }
}
