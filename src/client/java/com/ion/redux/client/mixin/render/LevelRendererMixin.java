package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.ChunkAnimator;
import com.ion.redux.client.modules.visuals.BlockOutline;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import com.ion.redux.client.modules.visuals.DestroyFX;
import com.ion.redux.client.modules.visuals.PlacementFX;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.box.BoxNeonRenderer;
import com.ion.redux.client.render.hit.HitBlurRenderer;
import com.ion.redux.client.render.weather.WeatherWorldRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectBidirectionalIterator;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.TransientBlockRenderState;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Redirect(method = "extractSectionDrawGroups",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getVisibility(JJ)F"))
    private float redux$chunkAge(SectionRenderDispatcher.RenderSection section, long now, long duration) {
        return ChunkAnimator.sectionAge(section, now, duration);
    }

    @Redirect(method = "extractSectionDrawGroups", at = @At(value = "NEW",
            target = "(IIIF)Lnet/minecraft/client/renderer/DynamicGpuData$ChunkSectionInfo;"))
    private DynamicGpuData.ChunkSectionInfo redux$raiseChunk(int x, int y, int z, float age) {
        return ChunkAnimator.sectionInfo(x, y, z, age);
    }

    @Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
    private void redux$replaceBlockOutline(PoseStack pose, SubmitNodeCollector collector, LevelRenderState state, CallbackInfo ci) {
        if (BlockOutline.replacesVanilla()) ci.cancel();
    }

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<TransientBlockRenderState> transientBlocks;

    @Shadow
    private void executeClassicTransparency(
            ChunkSectionsToRender sections,
            FeatureRenderDispatcher.PreparedFrame preparedFrame,
            RenderPass renderPass
    ) {
        throw new AssertionError();
    }

    @Unique
    private @Nullable ChunkSectionsToRender redux$deferredSections;

    @Unique
    private @Nullable FeatureRenderDispatcher.PreparedFrame redux$deferredFrame;

    @ModifyVariable(
            method = "render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 1
    )
    private boolean redux$hideVanillaCloudsForWeatherSky(boolean renderClouds) {
        return renderClouds && !WeatherWorldRenderer.isWeatherActiveOrFading();
    }

    @Inject(
            method = "render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V",
            at = @At("HEAD")
    )
    private void redux$beginHitBlurFrame(
            GraphicsResourceAllocator allocator,
            boolean renderBlockOutline,
            CameraRenderState camera,
            GpuBufferSlice fogBuffer,
            Vector4f fogColor,
            boolean renderClouds,
            boolean renderOutline,
            CallbackInfo ci
    ) {
        SharedPostTargets.beginFrame();
        HitBlurRenderer.beginFrame();
        ChinaHatBlurRenderer.beginFrame();
        BoxNeonRenderer.beginFrame();
        WeatherWorldRenderer.beginFrame();
        redux$deferredSections = null;
        redux$deferredFrame = null;
    }

    @Redirect(
            method = "lambda$addMainPass$0(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;ZLnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;ZZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"
            )
    )
    private void redux$deferClassicTransparencyForWeather(
            LevelRenderer self,
            ChunkSectionsToRender sections,
            FeatureRenderDispatcher.PreparedFrame preparedFrame,
            RenderPass renderPass
    ) {
        if (WeatherWorldRenderer.isWeatherActiveOrFading()) {
            // Defer classic transparency until right after solid pass closes, so deferred snow renders underneath 3D visuals/images.
            redux$deferredSections = sections;
            redux$deferredFrame = preparedFrame;
            return;
        }
        this.executeClassicTransparency(sections, preparedFrame, renderPass);
    }

    @Inject(
            method = "executeOit(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V",
            at = @At("HEAD")
    )
    private void redux$renderHitBlurBeforeOit(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame preparedFrame, CallbackInfo ci) {
        RenderTarget main = targets.main != null ? targets.main.get() : null;
        if (main != null && levelRenderState.cameraRenderState != null) {
            WeatherWorldRenderer.renderWorldAndParticles(main, levelRenderState.cameraRenderState);
            HitBlurRenderer.render(main, levelRenderState.cameraRenderState);
            ChinaHatBlurRenderer.render(main, levelRenderState.cameraRenderState);
            BoxNeonRenderer.render(main, levelRenderState.cameraRenderState);
        }
    }

    @Inject(
            method = "executeOutline(Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V",
            at = @At("HEAD")
    )
    private void redux$renderHitBlur(FeatureRenderDispatcher.PreparedFrame preparedFrame, CallbackInfo ci) {
        RenderTarget main = targets.main != null ? targets.main.get() : null;
        if (main != null && levelRenderState.cameraRenderState != null) {
            WeatherWorldRenderer.renderWorldAndParticles(main, levelRenderState.cameraRenderState);
            ChunkSectionsToRender sections = redux$deferredSections;
            FeatureRenderDispatcher.PreparedFrame frame = redux$deferredFrame;
            redux$deferredSections = null;
            redux$deferredFrame = null;
            if (sections != null && frame != null
                    && main.getColorTextureView() != null
                    && main.getDepthTextureView() != null) {
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                        () -> "ClassicTransparency",
                        main.getColorTextureView(),
                        Optional.empty(),
                        main.getDepthTextureView(),
                        OptionalDouble.empty()
                )) {
                    RenderSystem.bindDefaultUniforms(pass);
                    this.executeClassicTransparency(sections, frame, pass);
                }
            }
            HitBlurRenderer.render(main, levelRenderState.cameraRenderState);
            ChinaHatBlurRenderer.render(main, levelRenderState.cameraRenderState);
            BoxNeonRenderer.render(main, levelRenderState.cameraRenderState);
        }
    }

    @Inject(method = "addTransientBlock", at = @At("HEAD"), cancellable = true)
    private void redux$suppressAnimatingTransientBlock(long posLong, TransientBlockRenderState state, CallbackInfo ci) {
        if (PlacementFX.shouldHideBlock(posLong)) {
            ci.cancel();
        }
    }

    @Inject(method = "submitTransientBlocks", at = @At("HEAD"))
    private void redux$pruneAnimatingTransientBlocks(PoseStack poseStack, SubmitNodeCollector collector, LevelRenderState levelState, CallbackInfo ci) {
        if (!PlacementFX.hasHiddenBlocks() || transientBlocks.isEmpty()) {
            return;
        }
        ObjectBidirectionalIterator<Long2ObjectMap.Entry<TransientBlockRenderState>> it =
                transientBlocks.long2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            Long2ObjectMap.Entry<TransientBlockRenderState> entry = it.next();
            if (PlacementFX.shouldHideBlock(entry.getLongKey())) {
                it.remove();
            }
        }
    }

    @Inject(method = "removeTransientBlocksInSection", at = @At("TAIL"))
    private void redux$onSectionCompiledForPlacementFx(long sectionNode, long compileTaskStartTimeNs, CallbackInfo ci) {
        PlacementFX.onSectionCompiled(sectionNode, compileTaskStartTimeNs);
    }

    @Inject(method = "submitBlockDestroyAnimation", at = @At("HEAD"), cancellable = true)
    private void redux$replaceBlockCracks(PoseStack poseStack, SubmitNodeCollector collector, LevelRenderState levelState, CallbackInfo ci) {
        if (DestroyFX.shouldReplaceCracks()) {
            DestroyFX.recordExternalBreaks(levelState.blockBreakingRenderStates);
            ci.cancel();
        }
    }

    @Inject(method = "resetLevelRenderData", at = @At("HEAD"))
    private void redux$clearPlacementFxOnReset(CallbackInfo ci) {
        PlacementFX.clearAll();
        DestroyFX.clearAll();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void redux$closeHitBlur(CallbackInfo ci) {
        PlacementFX.clearAll();
        DestroyFX.clearAll();
        redux$deferredSections = null;
        redux$deferredFrame = null;
        HitBlurRenderer.close();
        ChinaHatBlurRenderer.close();
        BoxNeonRenderer.close();
        WeatherWorldRenderer.close();
        SharedPostTargets.close();
    }
}
