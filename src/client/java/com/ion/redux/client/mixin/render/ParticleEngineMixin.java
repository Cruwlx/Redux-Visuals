package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.NoRender;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Inject(
            method = "extract(Lnet/minecraft/client/renderer/state/level/ParticlesRenderState;Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/Camera;F)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelAllParticles(
            ParticlesRenderState renderState,
            Frustum frustum,
            Camera camera,
            float partialTick,
            CallbackInfo ci
    ) {
        if (NoRender.shouldDisableParticles()) {
            ci.cancel();
        }
    }
}
