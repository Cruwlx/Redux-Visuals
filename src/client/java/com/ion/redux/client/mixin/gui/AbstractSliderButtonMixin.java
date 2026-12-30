package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin extends AbstractWidget {
    @Shadow
    protected double value;

    @Unique
    private float redux$hover;
    @Unique
    private long redux$lastNanos = System.nanoTime();

    protected AbstractSliderButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawGlassSlider(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        long now = System.nanoTime();
        float dt = Math.clamp((now - redux$lastNanos) / 1.0E9F, 0.001F, 0.05F);
        redux$lastNanos = now;

        redux$hover = GuiTheme.updateHover(redux$hover, this.active && this.isHoveredOrFocused(), dt);

        float x = this.getX();
        float y = this.getY();
        float w = this.getWidth();
        float h = this.getHeight();
        float radius = Math.min(5.5F, Math.min(w, h) * 0.35F);
        float a = this.alpha;
        Color sync = MenuTheme.accent();

        Color bg = this.active
                ? Color.rgba(14, 16, 22, 154).lerp(Color.rgba(24, 28, 36, 176), redux$hover)
                : Color.rgba(12, 14, 18, 96);

        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, radius, bg.multiplyAlpha(a));

        float val = (float) Math.clamp(this.value, 0.0, 1.0);
        float fillW = Math.max(0.0F, (w - 2.0F) * val);
        if (fillW > 2.0F) {
            Color fillCol = this.active
                    ? sync.withAlpha(Math.round(52 + 28 * redux$hover))
                    : Color.rgba(140, 145, 155, 36);
            Render2DUtils.drawRoundedRect(graphics, x + 1.0F, y + 1.0F, fillW, h - 2.0F,
                    Math.min(radius - 0.5F, fillW * 0.5F), fillCol.multiplyAlpha(a));
        }

        float handleW = 3.0F + redux$hover * 1.2F;
        float handleH = Math.max(8.0F, h - 6.0F);
        float handleX = x + 3.0F + (w - 6.0F - handleW) * val;
        float handleY = y + (h - handleH) * 0.5F;
        Color handleColor = this.active
                ? Color.rgb(245, 247, 252).multiplyAlpha(a * (0.78F + 0.22F * redux$hover))
                : Color.rgb(130, 134, 142).multiplyAlpha(a);
        Render2DUtils.drawRoundedRect(graphics, handleX, handleY, handleW, handleH, handleW * 0.5F, handleColor);

        String label = MenuTheme.sanitizeForMsdf(this.getMessage().getString());
        if (!label.isEmpty() && MenuTheme.canRenderWithMsdf(label)) {
            float fontSize = Math.clamp(h * 0.38F, 6.2F, 7.6F);
            String trimmed = MenuTheme.trimWithDots(label, fontSize, Math.max(8.0F, w - 12.0F));
            Color textColor = this.active ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_DISABLED;
            Text.of(MenuTheme.FONT, trimmed, x + w * 0.5F, y + h * 0.5F, fontSize)
                    .align(TextAlign.CENTER)
                    .verticalAlign(VerticalAlign.MIDDLE)
                    .color(textColor.multiplyAlpha(a))
                    .render(graphics);
        } else {
            int textColor = this.active ? 0xFFF2F4F8 : 0xFF8C919C;
            int alphaInt = Math.clamp(Math.round(a * 255.0F), 0, 255);
            int argb = (alphaInt << 24) | (textColor & 0xFFFFFF);
            graphics.centeredText(
                    Minecraft.getInstance().font,
                    this.getMessage(),
                    this.getX() + this.getWidth() / 2,
                    this.getY() + (this.getHeight() - 8) / 2,
                    argb
            );
        }

        this.handleCursor(graphics);
    }
}
