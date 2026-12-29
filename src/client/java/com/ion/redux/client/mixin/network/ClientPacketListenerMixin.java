package com.ion.redux.client.mixin.network;

import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.other.AutoRespawn;
import com.ion.redux.client.modules.other.DeathCords;
import com.ion.redux.client.modules.visuals.DamageNumbers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.ion.redux.client.core.command.CommandManager;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Shadow
    private ClientLevel level;

    @Redirect(method = "handleDamageEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;handleDamageEvent(Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void redux$trackDamage(Entity entity, DamageSource source) {
        DamageNumbers numbers = ModuleRegister.get(DamageNumbers.class);
        if (numbers != null && numbers.isEnabled()) numbers.onDamagePacket(level, entity, source);
        entity.handleDamageEvent(source);
    }

    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void redux$trackHealth(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        DamageNumbers numbers = ModuleRegister.get(DamageNumbers.class);
        if (numbers != null && numbers.isEnabled()) numbers.onEntityData(level, level.getEntity(packet.id()));
    }

    @Redirect(method = "handlePlayerCombatKill", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;shouldShowDeathScreen()Z"))
    private boolean redux$handleDeath(LocalPlayer player) {
        DeathCords coordinates = ModuleRegister.get(DeathCords.class);
        if (coordinates != null) coordinates.record(player);
        AutoRespawn respawn = ModuleRegister.get(AutoRespawn.class);
        return player.shouldShowDeathScreen() && (respawn == null || !respawn.shouldRespawn(player));
    }

    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void redux$time(net.minecraft.network.protocol.game.ClientboundSetTimePacket packet, CallbackInfo ci) {
        com.ion.redux.client.modules.display.AppleWatermark.trackTime(packet.gameTime());
    }

    @Inject(method = "sendChat(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private void redux$interceptDotCommands(String message, CallbackInfo ci) {
        if (CommandManager.handleChat(message)) {
            ci.cancel();
        }
    }
}
