package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.FreeLook;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import com.ion.redux.client.modules.other.StaticFOV;
import com.ion.redux.client.modules.other.Zoom;
import com.ion.redux.client.modules.visuals.AspectRatio;
import net.minecraft.client.Camera;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @ModifyArgs(method = "alignWithEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    private void redux$freeLook(Args args) {
        args.set(0, FreeLook.yaw(args.get(0)));
        args.set(1, FreeLook.pitch(args.get(1)));
    }

    @Shadow
    protected abstract void setupPerspective(float zNear, float zFar, float fov, float width, float height);

    @Redirect(
            method = "update(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;setupPerspective(FFFFF)V"
            )
    )
    private void redux$applyAspectRatio(Camera self, float zNear, float zFar, float fov, float width, float height) {
        this.setupPerspective(zNear, zFar, fov, AspectRatio.adjustWidth(width, height), height);
    }

    @Redirect(
            method = "createProjectionMatrixForCulling()Lorg/joml/Matrix4f;",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Matrix4f;perspective(FFFFZ)Lorg/joml/Matrix4f;",
                    remap = false
            )
    )
    private Matrix4f redux$applyCullingAspectRatio(Matrix4f matrix, float fovy, float aspect, float zNear, float zFar, boolean zZeroToOne) {
        return matrix.perspective(fovy, AspectRatio.getEffectiveAspect(aspect), zNear, zFar, zZeroToOne);
    }

    @Redirect(
            method = "tickFov()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;getFieldOfViewModifier(ZF)F"
            )
    )
    private float redux$filterFovModifier(AbstractClientPlayer player, boolean firstPerson, float fovEffectScale) {
        float original = player.getFieldOfViewModifier(firstPerson, fovEffectScale);
        return StaticFOV.filterFovModifier(player, firstPerson, fovEffectScale, original);
    }

    @Redirect(
            method = "modifyFovBasedOnDeathOrFluid(FF)F",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;getFluidInCamera()Lnet/minecraft/world/level/material/FogType;"
            )
    )
    private FogType redux$ignoreFluidFov(Camera self) {
        if (StaticFOV.shouldIgnoreFluidFov()) {
            return FogType.NONE;
        }
        return self.getFluidInCamera();
    }

    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void redux$applyZoomFov(float partialTick, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Zoom.applyFov(cir.getReturnValue()));
    }
}
