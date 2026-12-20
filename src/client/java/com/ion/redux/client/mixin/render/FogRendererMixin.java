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

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Shadow
    protected abstract FogType getFogType(Camera camera);

    @Inject(method = "setupFog", at = @At("RETURN"))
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
