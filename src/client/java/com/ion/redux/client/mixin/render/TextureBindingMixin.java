package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.hit.TextureBindingAccessor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
public abstract class TextureBindingMixin implements TextureBindingAccessor {
    @Shadow
    public abstract Identifier location();

    @Override
    public Identifier redux$location() {
        return location();
    }
}
