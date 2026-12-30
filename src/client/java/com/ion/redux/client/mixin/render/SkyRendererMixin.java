package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.Ambience;
import com.ion.redux.client.render.sky.SkyShaderRenderer;
import com.ion.redux.client.render.weather.WeatherWorldRenderer;
import com.ion.redux.client.render.worldshader.WorldShaderRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Shadow
    @Final
    private RenderTarget renderTarget;

    @Inject(method = "render", at = @At("HEAD"))
    private void redux$captureSkyForWorldShader(GpuBufferSlice fogBuffer, SkyRenderState state, CallbackInfo ci) {
        WorldShaderRenderer.captureSkyState(state);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void redux$renderSkyShaderTail(GpuBufferSlice fogBuffer, SkyRenderState state, CallbackInfo ci) {
        if (state.skybox == DimensionType.Skybox.NONE) {
            return;
        }
        if (WeatherWorldRenderer.isWeatherActiveOrFading()) {
            WeatherWorldRenderer.renderSky(renderTarget, fogBuffer, state);
        }
        SkyShaderRenderer.Mode mode = Ambience.getSkyShaderMode();
        if (mode != SkyShaderRenderer.Mode.OFF) {
            SkyShaderRenderer.render(renderTarget, fogBuffer, mode, Ambience.getSkyShaderColor());
        }
    }
}
