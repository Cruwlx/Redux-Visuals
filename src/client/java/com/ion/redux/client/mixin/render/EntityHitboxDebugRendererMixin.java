package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.CustomHitbox;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.util.debug.DebugValueAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityHitboxDebugRenderer.class)
public abstract class EntityHitboxDebugRendererMixin {
    @Inject(method = "emitGizmos", at = @At("HEAD"), cancellable = true)
    private void redux$cancelVanillaHitboxes(
            double camX,
            double camY,
            double camZ,
            DebugValueAccess debugValueAccess,
            Frustum frustum,
            float partialTick,
            CallbackInfo ci
    ) {
        if (CustomHitbox.shouldReplaceVanilla()) {
            ci.cancel();
        }
    }
}
