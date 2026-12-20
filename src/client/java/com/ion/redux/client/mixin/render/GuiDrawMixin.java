package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.blur.GuiDrawAccessor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.client.gui.render.GuiRenderer$Draw")
public abstract class GuiDrawMixin implements GuiDrawAccessor {
    @Shadow
    public abstract RenderPipeline pipeline();

    @Override
    public RenderPipeline redux$pipeline() {
        return pipeline();
    }
}
