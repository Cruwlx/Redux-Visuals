package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.gui.MenuBackgroundRenderer;

import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EditBox.class)
public abstract class EditBoxMixin extends AbstractWidget {
    protected EditBoxMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Redirect(
            method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
            )
    )
    private void redux$drawGlassEditBox(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
                                        int x, int y, int width, int height) {
        if (MenuBackgroundRenderer.usesVanillaMenu()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        float radius = Math.min(5.5F, Math.min(width, height) * 0.35F);
        boolean focused = this.isFocused();
        Color fill = focused ? Color.rgba(18, 22, 30, 186) : Color.rgba(12, 14, 20, 150);
        Render2DUtils.drawRoundedRect(graphics, x, y, width, height, radius, fill.multiplyAlpha(this.alpha));
    }
}
