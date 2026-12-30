package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget {
    @Unique
    private float redux$hover;
    @Unique
    private long redux$lastNanos = System.nanoTime();
    @Unique
    private @Nullable GuiGraphicsExtractor redux$graphics;

    protected AbstractButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractDefaultSprite(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawGlassButtonSprite(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        this.redux$graphics = graphics;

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

        Color fill;
        if (!this.active) {
            fill = Color.rgba(14, 16, 20, 96);
        } else {
            fill = Color.rgba(22, 25, 32, 148).lerp(Color.rgba(40, 45, 56, 184).lerp(sync.withAlpha(80), 0.20F), redux$hover);
        }

        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, radius, fill.multiplyAlpha(a));
    }

    @Inject(method = "extractDefaultLabel(Lnet/minecraft/client/gui/ActiveTextCollector;)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawCustomButtonLabel(ActiveTextCollector collector, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        GuiGraphicsExtractor g = this.redux$graphics;
        this.redux$graphics = null;
        if (g == null || this.getWidth() < 26) {
            return;
        }
        String raw = this.getMessage().getString();
        String label = MenuTheme.sanitizeForMsdf(raw);
        if (label.isEmpty() || !MenuTheme.canRenderWithMsdf(label)) {
            return;
        }
        ci.cancel();

        float fontSize = Math.clamp(this.getHeight() * 0.38F, 6.2F, 7.6F);
        float maxW = Math.max(8.0F, this.getWidth() - 10.0F);
        String trimmed = MenuTheme.trimWithDots(label, fontSize, maxW);
        Color color = this.active
                ? MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, Math.clamp(0.45F + 0.55F * redux$hover, 0.0F, 1.0F))
                : MenuTheme.TEXT_DISABLED;

        Text.of(MenuTheme.FONT, trimmed,
                        this.getX() + this.getWidth() * 0.5F,
                        this.getY() + this.getHeight() * 0.5F,
                        fontSize)
                .align(TextAlign.CENTER)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color.multiplyAlpha(this.alpha))
                .render(g);
    }
}
