package com.ion.redux.client.mixin.access;

import com.mojang.authlib.services.ProfileResult;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Mutable
    @Accessor("user")
    void redux$setUser(User user);

    @Mutable
    @Accessor("profileFuture")
    void redux$setProfileFuture(CompletableFuture<ProfileResult> future);
}
