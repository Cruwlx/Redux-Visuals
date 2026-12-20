package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.DestroyFX;
import com.ion.redux.client.modules.visuals.PlacementFX;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.box.BoxNeonRenderer;
import com.ion.redux.client.render.hit.HitBlurRenderer;
import com.ion.redux.client.render.target.TargetNeonRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectBidirectionalIterator;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.TransientBlockRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<TransientBlockRenderState> transientBlocks;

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
        TargetNeonRenderer.beginFrame();
        BoxNeonRenderer.beginFrame();
    }

    @Inject(
            method = "executeOit(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V",
            at = @At("HEAD")
    )
    private void redux$renderHitBlurBeforeOit(ChunkSectionsToRender sections, FeatureRenderDispatcher.PreparedFrame preparedFrame, CallbackInfo ci) {
        RenderTarget main = targets.main != null ? targets.main.get() : null;
        if (main != null && levelRenderState.cameraRenderState != null) {
            HitBlurRenderer.render(main, levelRenderState.cameraRenderState);
            TargetNeonRenderer.render(main, levelRenderState.cameraRenderState);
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
            HitBlurRenderer.render(main, levelRenderState.cameraRenderState);
            TargetNeonRenderer.render(main, levelRenderState.cameraRenderState);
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
        HitBlurRenderer.close();
        TargetNeonRenderer.close();
        ChinaHatBlurRenderer.close();
        BoxNeonRenderer.close();
        SharedPostTargets.close();
    }
}
