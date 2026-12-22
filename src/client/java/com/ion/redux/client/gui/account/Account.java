package com.ion.redux.client.gui.account;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class Account {
    public enum Type {
        OFFLINE("Offline"),
        ORIGINAL("Original");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final String username;
    private final UUID uuid;
    private final Type type;
    private long lastUsed;
    private boolean pinned;

    public Account(String username, UUID uuid, Type type, long lastUsed) {
        this(username, uuid, type, lastUsed, false);
    }

    public Account(String username, UUID uuid, Type type, long lastUsed, boolean pinned) {
        this.username = username;
        this.uuid = uuid;
        this.type = type;
        this.lastUsed = lastUsed;
        this.pinned = pinned;
    }

    public static Account offline(String username) {
        return new Account(username, offlineUuid(username), Type.OFFLINE, System.currentTimeMillis());
    }

    public static UUID offlineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
    }

    public String username() {
        return username;
    }

    public UUID uuid() {
        return uuid;
    }

    public Type type() {
        return type;
    }

    public long lastUsed() {
        return lastUsed;
    }

    public void touch() {
        this.lastUsed = System.currentTimeMillis();
    }

    public boolean pinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    public GameProfile toGameProfile() {
        return new GameProfile(uuid, username);
    }

    public String shortUuid() {
        String s = uuid.toString();
        return s.substring(0, 8) + "...";
    }
}
