package com.ion.redux.client.gui.account;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.mixin.access.MinecraftAccessor;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.services.ProfileResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.jspecify.annotations.Nullable;

public final class AccountManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String[] NAME_PREFIXES = {
            "Kairo", "Vexen", "Nori", "Luma", "Soren", "Aiden", "Milo", "Riku",
            "Taro", "Zane", "Kyro", "Renji", "Elio", "Juno", "Oryn", "Koda",
            "Nico", "Cael", "Ares", "Velo", "Sora", "Dax", "Tova", "Fael"
    };

    private static final List<Account> ACCOUNTS = new ArrayList<>();
    private static @Nullable User originalUser;
    private static @Nullable Account originalAccount;
    private static boolean initialized;

    private AccountManager() {
    }

    private static Path filePath() {
        return ConfigManager.baseDir().resolve("accounts.json");
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        Minecraft mc = Minecraft.getInstance();
        User current = mc.getUser();
        if (current != null) {
            originalUser = current;
            String token = current.getAccessToken();
            boolean hasRealToken = token != null && !token.isEmpty() && !token.equals("0");
            originalAccount = new Account(
                    current.getName(),
                    current.getProfileId(),
                    hasRealToken ? Account.Type.ORIGINAL : Account.Type.OFFLINE,
                    System.currentTimeMillis()
            );
        }
        load();
        if (originalAccount != null && findByName(originalAccount.username()) == null) {
            ACCOUNTS.add(0, originalAccount);
            save();
        }
    }

    public static boolean isValidUsername(String name) {
        return name != null && VALID_NAME.matcher(name.trim()).matches();
    }

    public static String generateRandomName() {
        String base = NAME_PREFIXES[RANDOM.nextInt(NAME_PREFIXES.length)];
        int num = 10 + RANDOM.nextInt(989);
        return base + num;
    }

    public static List<Account> accounts() {
        init();
        return Collections.unmodifiableList(ACCOUNTS);
    }

    public static List<Account> recentOthers(int maxCount) {
        init();
        String activeName = activeUsername();
        List<Account> others = new ArrayList<>();
        for (Account acc : ACCOUNTS) {
            if (!acc.username().equalsIgnoreCase(activeName)) {
                others.add(acc);
            }
        }
        others.sort(Comparator.comparingLong(Account::lastUsed).reversed());
        return others.size() > maxCount ? others.subList(0, maxCount) : others;
    }

    public static String activeUsername() {
        Minecraft mc = Minecraft.getInstance();
        User user = mc.getUser();
        return user != null ? user.getName() : "Player";
    }

    public static UUID activeUuid() {
        Minecraft mc = Minecraft.getInstance();
        User user = mc.getUser();
        return user != null ? user.getProfileId() : Account.offlineUuid("Player");
    }

    public static Account activeAccount() {
        init();
        String name = activeUsername();
        Account found = findByName(name);
        if (found != null) {
            return found;
        }
        return Account.offline(name);
    }

    public static boolean isActive(Account account) {
        return account.username().equalsIgnoreCase(activeUsername());
    }

    public static @Nullable Account findByName(String name) {
        for (Account acc : ACCOUNTS) {
            if (acc.username().equalsIgnoreCase(name)) {
                return acc;
            }
        }
        return null;
    }

    public static @Nullable Account addOffline(String rawName) {
        init();
        String name = rawName == null ? "" : rawName.trim();
        if (!isValidUsername(name)) {
            return null;
        }
        Account existing = findByName(name);
        if (existing != null) {
            existing.touch();
            save();
            return existing;
        }
        Account acc = Account.offline(name);
        ACCOUNTS.add(0, acc);
        save();
        return acc;
    }

    public static boolean remove(Account account) {
        init();
        if (originalAccount != null && originalAccount.username().equalsIgnoreCase(account.username())) {
            return false;
        }
        boolean removed = ACCOUNTS.removeIf(a -> a.username().equalsIgnoreCase(account.username()));
        if (removed) {
            if (isActive(account) && originalAccount != null) {
                switchTo(originalAccount);
            }
            save();
        }
        return removed;
    }

    public static void switchTo(Account account) {
        init();
        Minecraft mc = Minecraft.getInstance();
        User newUser;
        if (originalUser != null && originalAccount != null
                && originalAccount.username().equalsIgnoreCase(account.username())) {
            newUser = originalUser;
        } else {
            newUser = new User(
                    account.username(),
                    account.uuid(),
                    "0",
                    Optional.empty(),
                    Optional.empty()
            );
        }

        MinecraftAccessor accessor = (MinecraftAccessor) mc;
        accessor.redux$setUser(newUser);
        GameProfile profile = new GameProfile(newUser.getProfileId(), newUser.getName());
        accessor.redux$setProfileFuture(CompletableFuture.completedFuture(new ProfileResult(profile)));

        account.touch();
        ACCOUNTS.sort(Comparator.comparingLong(Account::lastUsed).reversed());
        save();
    }

    public static void load() {
        Path path = filePath();
        if (!Files.exists(path)) {
            return;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("accounts") || !root.get("accounts").isJsonArray()) {
                return;
            }
            ACCOUNTS.clear();
            JsonArray arr = root.getAsJsonArray("accounts");
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject obj = el.getAsJsonObject();
                if (!obj.has("username")) {
                    continue;
                }
                String name = obj.get("username").getAsString().trim();
                if (!isValidUsername(name)) {
                    continue;
                }
                UUID uuid;
                if (obj.has("uuid")) {
                    try {
                        uuid = UUID.fromString(obj.get("uuid").getAsString());
                    } catch (IllegalArgumentException e) {
                        uuid = Account.offlineUuid(name);
                    }
                } else {
                    uuid = Account.offlineUuid(name);
                }
                Account.Type type = Account.Type.OFFLINE;
                if (obj.has("type") && "ORIGINAL".equalsIgnoreCase(obj.get("type").getAsString())) {
                    type = Account.Type.ORIGINAL;
                }
                long lastUsed = obj.has("lastUsed") ? obj.get("lastUsed").getAsLong() : 0L;
                if (findByName(name) == null) {
                    ACCOUNTS.add(new Account(name, uuid, type, lastUsed));
                }
            }
            ACCOUNTS.sort(Comparator.comparingLong(Account::lastUsed).reversed());
        } catch (IOException | RuntimeException ignored) {
        }
    }

    public static void save() {
        Path path = filePath();
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            JsonArray arr = new JsonArray();
            for (Account acc : ACCOUNTS) {
                JsonObject obj = new JsonObject();
                obj.addProperty("username", acc.username());
                obj.addProperty("uuid", acc.uuid().toString());
                obj.addProperty("type", acc.type().name());
                obj.addProperty("lastUsed", acc.lastUsed());
                arr.add(obj);
            }
            root.add("accounts", arr);
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }
}
