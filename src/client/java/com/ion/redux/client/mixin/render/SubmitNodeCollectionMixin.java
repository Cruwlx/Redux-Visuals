package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.hit.HitBlurRenderer;
import com.ion.redux.client.render.hit.HitColorRenderer;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionGhost;
import com.ion.redux.client.render.target.TargetNeonRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    @Shadow
    @Final
    public SimpleFeatureRenderPhase afterTerrain;

    @Inject(method = "submitCustomGeometry", at = @At("HEAD"), cancellable = true)
    private void redux$routeCustomGeometryAfterTerrain(
            PoseStack poseStack,
            RenderType renderType,
            SubmitNodeCollector.CustomGeometryRenderer renderer,
            CallbackInfo ci
    ) {
        if (Render3DUtils.isSubmittingAfterTerrain()) {
            this.afterTerrain.submit(new CustomFeatureRenderer.Submit(poseStack.last().copy(), renderType, renderer));
            ci.cancel();
        }
    }

    @Inject(method = "submitModel", at = @At("TAIL"))
    private <S> void redux$onSubmitModel(
            Model<? super S> model,
            S state,
            PoseStack poseStack,
            RenderType renderType,
            int lightCoords,
            int overlayCoords,
            int tintedColor,
            @Nullable UvMapping uvMapping,
            int outlineColor,
            CallbackInfo ci
    ) {
        HitColorRenderer.onSubmitModel(model, state, poseStack, renderType, lightCoords, uvMapping);
        HitBlurRenderer.onSubmitModel(model, state, poseStack, renderType, lightCoords, uvMapping);
        TargetNeonRenderer.onSubmitModel(model, state, poseStack, renderType, lightCoords, uvMapping);
        BlackHoleSuctionGhost.onSubmitModel(model, state, poseStack, renderType, uvMapping);
    }
}
