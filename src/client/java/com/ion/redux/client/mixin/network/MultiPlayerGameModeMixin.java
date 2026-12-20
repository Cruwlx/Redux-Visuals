package com.ion.redux.client.mixin.network;

import com.ion.redux.client.core.command.FakePlayerManager;
import com.ion.redux.client.modules.visuals.DestroyFX;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private @Nullable Direction destroyDirection;

    @Unique
    private @Nullable BlockState redux$pendingDestroyState;

    @Unique
    private @Nullable BlockPos redux$pendingDestroyPos;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void redux$captureDestroyedBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (minecraft.level != null) {
            redux$pendingDestroyPos = pos.immutable();
            redux$pendingDestroyState = minecraft.level.getBlockState(pos);
        } else {
            redux$pendingDestroyPos = null;
            redux$pendingDestroyState = null;
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void redux$onBlockDestroyed(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        BlockPos capturedPos = redux$pendingDestroyPos;
        BlockState capturedState = redux$pendingDestroyState;
        redux$pendingDestroyPos = null;
        redux$pendingDestroyState = null;
        if (cir.getReturnValueZ() && capturedPos != null && capturedState != null && capturedPos.equals(pos)) {
            DestroyFX.onBlockDestroyed(capturedPos, capturedState, destroyDirection);
        }
    }

    @Inject(
            method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"
            ),
            cancellable = true
    )
    private void redux$preventFakePlayerAttackPacket(Player player, Entity target, CallbackInfo ci) {
        if (FakePlayerManager.isFakePlayer(target)) {
            player.resetAttackStrengthTicker();
            ci.cancel();
        }
    }
}
