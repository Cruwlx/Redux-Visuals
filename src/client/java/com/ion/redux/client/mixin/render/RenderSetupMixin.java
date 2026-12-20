package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.hit.RenderSetupAccessor;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(RenderSetup.class)
public abstract class RenderSetupMixin implements RenderSetupAccessor {
    @Shadow
    @Final
    Map<String, Object> textures;

    @Override
    public Map<String, Object> redux$textures() {
        return textures;
    }
}
