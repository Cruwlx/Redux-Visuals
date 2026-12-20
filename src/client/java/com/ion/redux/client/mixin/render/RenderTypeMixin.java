package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.hit.RenderSetupAccessor;
import com.ion.redux.client.render.hit.RenderTypeAccessor;
import com.ion.redux.client.render.hit.TextureBindingAccessor;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(RenderType.class)
public abstract class RenderTypeMixin implements RenderTypeAccessor {
    @Shadow
    @Final
    private RenderSetup state;

    @Override
    public @Nullable Identifier redux$primaryTexture() {
        Object binding = ((RenderSetupAccessor) (Object) state).redux$textures().get("Sampler0");
        if (binding instanceof TextureBindingAccessor accessor) {
            return accessor.redux$location();
        }
        return null;
    }
}
