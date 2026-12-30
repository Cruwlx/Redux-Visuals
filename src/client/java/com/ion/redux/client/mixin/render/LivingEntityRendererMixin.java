package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.BabyBoy;
import com.ion.redux.client.modules.visuals.ChinaHat;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.ion.redux.client.modules.other.NoRender;
import com.ion.redux.client.modules.visuals.HitColor;
import com.ion.redux.client.modules.visuals.HitEffect;
import com.ion.redux.client.modules.visuals.KillEffect;
import com.ion.redux.client.render.hit.HitBlurRenderer;
import com.ion.redux.client.render.hit.HitBlurStateAccessor;
import com.ion.redux.client.render.hit.HitColorRenderer;
import com.ion.redux.client.render.hit.HitRenderStateAccessor;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionAccessor;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionData;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionGhost;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Unique
    private int redux$suctionPushDepth;

    @Unique
    private int redux$activeSuctionEntityId = -1;

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL")
    )
    private void redux$extractHitProgress(
            LivingEntity entity,
            LivingEntityRenderState state,
            float partialTick,
            CallbackInfo ci
    ) {
        state.scale *= BabyBoy.scale(entity);
        float progress;
        if (entity.hurtTime > 0) {
            float duration = Math.max(1.0F, entity.hurtDuration > 0 ? entity.hurtDuration : 10.0F);
            float remaining = Math.clamp((entity.hurtTime - partialTick) / duration, 0.0F, 1.0F);
            progress = 1.0F - remaining;
        } else if (entity.deathTime > 0) {
            progress = Math.clamp((entity.deathTime + partialTick) / 20.0F, 0.0F, 1.0F);
        } else {
            progress = 0.0F;
        }
        ((HitRenderStateAccessor) state).redux$setHitProgress(progress);
        ((HitBlurStateAccessor) state).redux$setHitBlurData(HitEffect.extractBlurData(entity, state));

        BlackHoleSuctionData suction = KillEffect.extractBlackHoleSuction(entity);
        ((BlackHoleSuctionAccessor) state).redux$setBlackHoleSuction(suction);
        if (suction != null) {
            state.deathTime = 0.0F;
        }

        if (entity instanceof Player && NoRender.shouldDisablePlayerFire()) {
            state.displayFireAnimation = false;
        }
    }

    @Redirect(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
    private <S> void redux$capturePlayerModel(SubmitNodeCollector collector, Model<? super S> model, S state,
                                       PoseStack poses, RenderType type, int light, int overlay, int tint,
                                       UvMapping uv, int outline) {
        if (model instanceof PlayerModel playerModel && state instanceof AvatarRenderState avatar) {
            ChinaHat.captureHead(playerModel, avatar, poses);
        }
        collector.submitModel(model, state, poses, type, light, overlay, tint, uv, outline);
    }

    @Inject(
            method = "getOverlayCoords(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void redux$suppressRedHitOverlay(
            LivingEntityRenderState state,
            float whiteOverlayProgress,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (HitColor.shouldApply(state) || ((BlackHoleSuctionAccessor) state).redux$blackHoleSuction() != null) {
            cir.setReturnValue(OverlayTexture.pack(OverlayTexture.u(whiteOverlayProgress), OverlayTexture.v(false)));
        }
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void redux$beginHitEntity(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState,
            CallbackInfo ci
    ) {
        BlackHoleSuctionData suction = ((BlackHoleSuctionAccessor) state).redux$blackHoleSuction();
        if (suction != null) {
            if (suction.isSwallowed()) {
                ci.cancel();
                return;
            }
            poseStack.pushPose();
            BlackHoleSuctionGhost.applySuctionTransform(poseStack, suction);
            redux$suctionPushDepth++;
            BlackHoleSuctionGhost.beginEntityCapture(suction.entityId(), poseStack);
            redux$activeSuctionEntityId = suction.entityId();
        }
        HitColorRenderer.beginEntity(state, collector);
        HitBlurRenderer.beginEntity(state, poseStack);
    }

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("RETURN")
    )
    private void redux$endHitEntity(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState cameraRenderState,
            CallbackInfo ci
    ) {
        HitColorRenderer.endEntity();
        HitBlurRenderer.endEntity();
        if (redux$activeSuctionEntityId != -1) {
            BlackHoleSuctionGhost.endEntityCapture();
            redux$activeSuctionEntityId = -1;
        }
        if (redux$suctionPushDepth > 0) {
            poseStack.popPose();
            redux$suctionPushDepth--;
        }
    }
}
