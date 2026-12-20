package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.FullBright;
import com.ion.redux.client.modules.visuals.Ambience;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapRenderStateExtractorMixin {
    @Shadow
    private boolean needsUpdate;

    @Inject(method = "extract", at = @At("HEAD"))
    private void redux$forceLightmapUpdate(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        boolean ambienceUpdate = Ambience.shouldForceLightmapUpdate();
        boolean fullBrightUpdate = FullBright.shouldForceLightmapUpdate();
        if (ambienceUpdate || fullBrightUpdate) {
            this.needsUpdate = true;
        }
    }

    @Inject(method = "extract", at = @At("TAIL"))
    private void redux$applyWorldRecolor(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        if (state.needsUpdate) {
            Ambience.applyWorldRecolor(state);
            FullBright.apply(state);
        }
    }
}
