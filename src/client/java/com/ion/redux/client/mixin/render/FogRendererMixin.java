package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.Ambience;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FogRendererMixin {
    @Shadow
    protected abstract FogType getFogType(Camera camera);

    // Run before Sodium's default-priority RETURN hook caches FogParameters for chunk terrain (and before Iris captures FogData.color).
    @Inject(method = "setupFog", at = @At("RETURN"), order = 500)
    private void redux$applyCustomFog(
            Camera camera,
            int renderDistance,
            DeltaTracker deltaTracker,
            float bossFog,
            ClientLevel level,
            CallbackInfoReturnable<FogData> cir
    ) {
        FogData data = cir.getReturnValue();
        if (data != null) {
            Ambience.applyFog(data, getFogType(camera));
        }
    }
}
