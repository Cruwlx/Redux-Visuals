package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractScrollArea.class)
public abstract class AbstractScrollAreaMixin {
    @Shadow
    protected abstract boolean scrollable();

    @Shadow
    protected abstract int scrollBarX();

    @Shadow
    public abstract int scrollBarY();

    @Shadow
    protected abstract int scrollerHeight();

    @Shadow
    private boolean scrolling;

    @Inject(method = "extractScrollbar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V", at = @At("HEAD"), cancellable = true)
    private void redux$drawGlassScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) return;
        ci.cancel();
        if (!this.scrollable()) {
            return;
        }
        float x = this.scrollBarX() + 1.5F;
        float y = this.scrollBarY() + 1.0F;
        float w = 3.0F;
        float h = Math.max(10.0F, this.scrollerHeight() - 2.0F);
        boolean active = this.scrolling || (mouseX >= this.scrollBarX() - 2 && mouseX <= this.scrollBarX() + 8
                && mouseY >= this.scrollBarY() && mouseY <= this.scrollBarY() + this.scrollerHeight());
        Color color = active ? MenuTheme.accent().withAlpha(185) : Color.rgba(255, 255, 255, 76);
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, w * 0.5F, color);
    }
}
