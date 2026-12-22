package com.ion.redux.client.mixin.render;

import com.ion.redux.client.gui.MenuBackgroundRenderer;
import com.ion.redux.client.render.blur.BlurManager;
import com.ion.redux.client.render.blur.BlurPipelines;
import com.ion.redux.client.render.blur.GuiDrawAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @Shadow
    @Final
    private List<?> draws;

    @Shadow
    private void executeDrawRange(Supplier<String> name, RenderTarget target, GpuBufferSlice dynamicTransforms, int start, int end) {
    }

    @Unique
    private boolean redux$splittingRange;

    @Inject(method = "draw", at = @At("HEAD"))
    private void redux$processBlur(CallbackInfo ci) {
        if (MenuBackgroundRenderer.isInGamePause()) {
            BlurManager.process();
            MenuBackgroundRenderer.renderBeforeBlur();
        } else {
            MenuBackgroundRenderer.renderBeforeBlur();
            BlurManager.process();
        }
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void redux$finishBlur(CallbackInfo ci) {
        BlurManager.clearLiveBlurRequest();
    }

    @Inject(method = "executeDrawRange", at = @At("HEAD"), cancellable = true)
    private void redux$splitForLiveBlur(
            Supplier<String> name,
            RenderTarget target,
            GpuBufferSlice dynamicTransforms,
            int start,
            int end,
            CallbackInfo ci
    ) {
        if (redux$splittingRange || !BlurManager.hasLiveBlurRequest()) {
            return;
        }
        boolean hasProgressive = false;
        for (int i = start; i < end; i++) {
            if (draws.get(i) instanceof GuiDrawAccessor draw && draw.redux$pipeline() == BlurPipelines.PROGRESSIVE) {
                hasProgressive = true;
                break;
            }
        }
        if (!hasProgressive) {
            return;
        }
        ci.cancel();
        redux$splittingRange = true;
        try {
            int chunkStart = start;
            for (int i = start; i < end; i++) {
                if (draws.get(i) instanceof GuiDrawAccessor draw && draw.redux$pipeline() == BlurPipelines.PROGRESSIVE) {
                    if (i > chunkStart) {
                        executeDrawRange(name, target, dynamicTransforms, chunkStart, i);
                    }
                    BlurManager.captureLiveSnapshot(target);
                    chunkStart = i;
                }
            }
            if (chunkStart < end) {
                executeDrawRange(name, target, dynamicTransforms, chunkStart, end);
            }
        } finally {
            redux$splittingRange = false;
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void redux$closeBlur(CallbackInfo ci) {
        BlurManager.close();
    }
}
