package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.SwingAnimations;
import com.ion.redux.client.modules.visuals.SwordSlash;
import com.ion.redux.client.modules.visuals.ViewModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsAndItemsRendererMixin {
    @ModifyVariable(method = "applyItemArmTransform", at = @At("HEAD"), argsOnly = true)
    private float redux$modifyEquipProgress(float equipProgress) {
        return (ViewModel.shouldDisableEquipAnim() || SwingAnimations.shouldDisableEquipAnim()) ? 0.0F : equipProgress;
    }

    @ModifyVariable(method = "renderPlayerArm", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float redux$modifyArmEquipProgress(float equipProgress) {
        return (ViewModel.shouldDisableEquipAnim() || SwingAnimations.shouldDisableEquipAnim()) ? 0.0F : equipProgress;
    }

    @Inject(
            method = "submitArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                    shift = At.Shift.AFTER
            )
    )
    private void redux$applyHandTranslation(
            PlayerRenderState playerRenderState,
            FirstPersonHandsAndItemsRenderState renderState,
            float partialTick,
            float xRot,
            InteractionHand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            CallbackInfo ci
    ) {
        ViewModel.applyTranslation(poseStack, hand);
    }

    @Inject(
            method = "submitArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
                    ordinal = 4,
                    shift = At.Shift.AFTER
            )
    )
    private void redux$applyItemStartPose(
            PlayerRenderState playerRenderState,
            FirstPersonHandsAndItemsRenderState renderState,
            float partialTick,
            float xRot,
            InteractionHand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            CallbackInfo ci
    ) {
        var avatarState = playerRenderState.avatarRenderState;
        if (avatarState == null) {
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? avatarState.mainArm : avatarState.mainArm.getOpposite();
        int armSign = arm == HumanoidArm.RIGHT ? 1 : -1;
        var currentSwing = avatarState.currentSwing;
        boolean swingingThisHand = currentSwing != null
                && currentSwing.hand() == hand
                && currentSwing.animation().type() == SwingAnimationType.WHACK;
        SwingAnimations.applyTransform(poseStack, hand, armSign, swingingThisHand ? swingProgress : 0.0F);
    }

    @Inject(
            method = "submitArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
            )
    )
    private void redux$applyItemRotationAndScale(
            PlayerRenderState playerRenderState,
            FirstPersonHandsAndItemsRenderState renderState,
            float partialTick,
            float xRot,
            InteractionHand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int lightCoords,
            CallbackInfo ci
    ) {
        ViewModel.applyRotationAndScale(poseStack, hand);
        var avatarState = playerRenderState.avatarRenderState;
        if (avatarState != null) {
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? avatarState.mainArm : avatarState.mainArm.getOpposite();
            SwordSlash.captureWeaponTip(hand, arm, item, poseStack.last().pose());
        }
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void redux$applyCustomSwing(
            float swingProgress,
            PoseStack poseStack,
            int armSign,
            HumanoidArm arm,
            CallbackInfo ci
    ) {
        if (SwingAnimations.isCustomSwingActive()) {
            ci.cancel();
        }
    }
}
