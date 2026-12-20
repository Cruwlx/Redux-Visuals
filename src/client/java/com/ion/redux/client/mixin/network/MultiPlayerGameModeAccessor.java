package com.ion.redux.client.mixin.network;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
    @Accessor("isDestroying")
    boolean redux$isDestroying();

    @Accessor("destroyBlockPos")
    @Nullable BlockPos redux$getDestroyBlockPos();

    @Accessor("destroyProgress")
    float redux$getDestroyProgress();

    @Accessor("destroyDirection")
    @Nullable Direction redux$getDestroyDirection();
}
