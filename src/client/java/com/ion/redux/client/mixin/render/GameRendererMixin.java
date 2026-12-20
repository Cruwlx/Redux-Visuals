package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.NoRender;
import com.ion.redux.client.modules.visuals.AspectRatio;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.hand.HandChamsRenderer;
import com.ion.redux.client.render.motion.MotionBlurRenderer;
import com.ion.redux.client.render.slash.SwordSlashNeonRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private GameRenderState gameRenderState;

    @Shadow
    @Final
    private RenderTarget mainRenderTarget;

    @Inject(method = "extract(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("HEAD"))
    private void redux$beginExtract(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        DisplayBatcher.recycle();
    }

    @Inject(method = "extract(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("TAIL"))
    private void redux$extractDisplay(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        if (minecraft.isGameLoadFinished()) {
            DisplayUtil.render(minecraft, gameRenderState);
        }
    }

    @Inject(
            method = "bobHurt(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$cancelHurtCam(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        if (NoRender.shouldDisableHurtCam()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V",
            at = @At("HEAD")
    )
    private void redux$beginHandChams(CameraRenderState camera, PlayerRenderState player, GpuTextureView depthView, CallbackInfo ci) {
        SharedPostTargets.invalidateWorldBlur();
        HandChamsRenderer.beginPass(mainRenderTarget);
        SwordSlashNeonRenderer.beginHandPass(camera.viewRotationMatrix);
    }

    @Redirect(
            method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"
            )
    )
    private RenderPass redux$redirectHandPass(
            CommandEncoder encoder,
            Supplier<String> label,
            GpuTextureView colorView,
            Optional<Vector4fc> clearColor,
            GpuTextureView depthView,
            OptionalDouble clearDepth
    ) {
        SwordSlashNeonRenderer.finishHandPass(mainRenderTarget);

        GpuTextureView maskView = HandChamsRenderer.acquireRedirectTarget();
        if (maskView != null) {
            return encoder.createRenderPass(label, maskView, Optional.of(HandChamsRenderer.ZERO_CLEAR), depthView, clearDepth);
        }
        return encoder.createRenderPass(label, colorView, clearColor, depthView, clearDepth);
    }

    @Inject(
            method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V",
            at = @At("TAIL")
    )
    private void redux$finishHandChams(CameraRenderState camera, PlayerRenderState player, GpuTextureView depthView, CallbackInfo ci) {
        HandChamsRenderer.finishPass(mainRenderTarget, camera);
    }

    @Inject(
            method = "renderLevel()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"
            )
    )
    private void redux$renderMotionBlurBeforeHand(CallbackInfo ci) {
        MotionBlurRenderer.render(mainRenderTarget, gameRenderState.levelRenderState.cameraRenderState, false);
    }

    @Inject(
            method = "render()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V",
                    shift = At.Shift.AFTER
            )
    )
    private void redux$renderMotionBlurAfterPost(CallbackInfo ci) {
        MotionBlurRenderer.render(mainRenderTarget, gameRenderState.levelRenderState.cameraRenderState, true);
    }

    @Redirect(
            method = "render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"
            )
    )
    private void redux$applyHandAspectRatio(Projection projection, float zNear, float zFar, float fov, float width, float height) {
        projection.setupPerspective(zNear, zFar, fov, AspectRatio.adjustHandWidth(width, height), height);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void redux$closeHandChams(CallbackInfo ci) {
        HandChamsRenderer.close();
        SwordSlashNeonRenderer.close();
        MotionBlurRenderer.close();
        SharedPostTargets.close();
    }
}
