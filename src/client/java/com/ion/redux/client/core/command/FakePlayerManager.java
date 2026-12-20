package com.ion.redux.client.core.command;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class FakePlayerManager {
    private static final List<RemotePlayer> FAKE_PLAYERS = new ArrayList<>();
    private static int nextEntityId = -10000;
    private static @Nullable ClientLevel lastLevel;

    private FakePlayerManager() {
    }

    public static @Nullable RemotePlayer add(String rawName) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            return null;
        }
        String name = (rawName == null || rawName.isBlank()) ? "FakePlayer" : rawName.strip();
        if (name.length() > 16) {
            name = name.substring(0, 16);
        }

        removeByName(name);

        GameProfile profile = new GameProfile(UUID.randomUUID(), name, player.getGameProfile().properties());
        RemotePlayer fake = new RemotePlayer(level, profile);
        fake.setId(nextEntityId--);
        fake.setPos(player.getX(), player.getY(), player.getZ());
        fake.xo = player.getX();
        fake.yo = player.getY();
        fake.zo = player.getZ();
        fake.setYRot(player.getYRot());
        fake.setXRot(player.getXRot());
        fake.yRotO = player.getYRot();
        fake.xRotO = player.getXRot();
        fake.setYHeadRot(player.getYHeadRot());
        fake.yHeadRotO = player.getYHeadRot();
        fake.setYBodyRot(player.yBodyRot);
        fake.yBodyRotO = player.yBodyRot;
        fake.setHealth(fake.getMaxHealth());
        fake.setAbsorptionAmount(0.0F);

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            fake.setItemSlot(slot, player.getItemBySlot(slot).copy());
        }

        level.addEntity(fake);
        FAKE_PLAYERS.add(fake);
        lastLevel = level;
        return fake;
    }

    public static int delete(@Nullable String name) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (name == null || name.isBlank()) {
            int count = FAKE_PLAYERS.size();
            for (RemotePlayer fake : FAKE_PLAYERS) {
                if (level != null) {
                    level.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
                }
            }
            FAKE_PLAYERS.clear();
            return count;
        }
        return removeByName(name.strip()) ? 1 : 0;
    }

    private static boolean removeByName(String name) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Iterator<RemotePlayer> it = FAKE_PLAYERS.iterator();
        boolean removed = false;
        while (it.hasNext()) {
            RemotePlayer fake = it.next();
            if (fake.getName().getString().equalsIgnoreCase(name)) {
                if (level != null) {
                    level.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
                }
                it.remove();
                removed = true;
            }
        }
        return removed;
    }

    public static List<String> getNames() {
        List<String> names = new ArrayList<>(FAKE_PLAYERS.size());
        for (RemotePlayer fake : FAKE_PLAYERS) {
            names.add(fake.getName().getString());
        }
        return names;
    }

    public static boolean isFakePlayer(@Nullable Entity entity) {
        if (!(entity instanceof Player) || FAKE_PLAYERS.isEmpty()) {
            return false;
        }
        for (RemotePlayer fake : FAKE_PLAYERS) {
            if (fake == entity) {
                return true;
            }
        }
        return false;
    }

    public static void onAttack(Entity entity) {
        if (!(entity instanceof RemotePlayer fake) || !isFakePlayer(fake)) {
            return;
        }
        fake.hurtDuration = 10;
        fake.hurtTime = 10;
        fake.setHealth(fake.getMaxHealth());
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            mc.level.playLocalSound(
                    fake.getX(), fake.getY(), fake.getZ(),
                    SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS,
                    0.9F, 1.0F, false
            );
        }
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            FAKE_PLAYERS.clear();
            lastLevel = null;
            return;
        }
        if (mc.level != lastLevel) {
            FAKE_PLAYERS.clear();
            lastLevel = mc.level;
            return;
        }
        Iterator<RemotePlayer> it = FAKE_PLAYERS.iterator();
        while (it.hasNext()) {
            RemotePlayer fake = it.next();
            if (fake.isRemoved()) {
                it.remove();
            } else {
                fake.setHealth(fake.getMaxHealth());
            }
        }
    }
}
