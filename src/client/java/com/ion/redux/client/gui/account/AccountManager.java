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
    private static final Pattern DEV_PLAYER_NAME = Pattern.compile("^Player\\d*$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String[] NAME_PREFIXES = {
            "Kairo", "Vexen", "Nori", "Luma", "Soren", "Aiden", "Milo", "Riku",
            "Taro", "Zane", "Kyro", "Renji", "Elio", "Juno", "Oryn", "Koda",
            "Nico", "Cael", "Ares", "Velo", "Sora", "Dax", "Tova", "Fael",
            "Arlo", "Eren", "Haro", "Iver", "Kael", "Lior", "Nero", "Orin",
            "Riven", "Sato", "Tenz", "Yori"
    };

    private static final String[] NAME_SUFFIXES = {
            "", "x", "k", "r", "v", "_", "mc", "gg", "pv"
    };

    private static final List<Account> ACCOUNTS = new ArrayList<>();
    private static final List<Account> TRASH = new ArrayList<>();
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
            boolean isOfflineUuid = current.getProfileId().version() == 3;
            boolean hasRealToken = !isOfflineUuid && token != null && !token.isEmpty() && !token.equals("0");
            originalAccount = new Account(
                    current.getName(),
                    current.getProfileId(),
                    hasRealToken ? Account.Type.ORIGINAL : Account.Type.OFFLINE,
                    System.currentTimeMillis()
            );
        }
        load();
        if (originalAccount != null
                && !isDevPlaceholder(originalAccount)
                && findByName(originalAccount.username()) == null) {
            ACCOUNTS.add(0, originalAccount);
            save();
        }
    }

    private static boolean isDevPlaceholder(Account account) {
        return account.type() != Account.Type.ORIGINAL
                && DEV_PLAYER_NAME.matcher(account.username()).matches();
    }

    public static boolean isValidUsername(String name) {
        return name != null && VALID_NAME.matcher(name.trim()).matches();
    }

    public static String generateRandomName() {
        for (int attempt = 0; attempt < 24; attempt++) {
            String base = NAME_PREFIXES[RANDOM.nextInt(NAME_PREFIXES.length)];
            String suffix = NAME_SUFFIXES[RANDOM.nextInt(NAME_SUFFIXES.length)];
            int num = 10 + RANDOM.nextInt(989);
            String candidate = base + suffix + num;
            if (candidate.length() > 16) {
                candidate = candidate.substring(0, 16);
            }
            if (isValidUsername(candidate) && findByName(candidate) == null) {
                return candidate;
            }
        }
        return NAME_PREFIXES[RANDOM.nextInt(NAME_PREFIXES.length)] + (1000 + RANDOM.nextInt(8999));
    }

    public static List<Account> accounts() {
        init();
        return Collections.unmodifiableList(ACCOUNTS);
    }

    public static List<Account> trash() {
        init();
        return Collections.unmodifiableList(TRASH);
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
        sortPinnedFirst();
        save();
        return acc;
    }

    public static void togglePin(Account account) {
        init();
        account.setPinned(!account.pinned());
        sortPinnedFirst();
        save();
    }

    public static @Nullable Account rename(Account account, String rawNewName) {
        init();
        String newName = rawNewName == null ? "" : rawNewName.trim();
        if (!isValidUsername(newName)) {
            return null;
        }
        int idx = -1;
        for (int i = 0; i < ACCOUNTS.size(); i++) {
            Account a = ACCOUNTS.get(i);
            if (a.username().equalsIgnoreCase(account.username())) {
                idx = i;
            } else if (a.username().equalsIgnoreCase(newName)) {
                return null;
            }
        }
        if (idx < 0) {
            return null;
        }
        boolean wasActive = isActive(account);
        UUID newUuid = account.type() == Account.Type.ORIGINAL
                ? account.uuid()
                : Account.offlineUuid(newName);
        Account renamed = new Account(newName, newUuid, account.type(), account.lastUsed(), account.pinned());
        ACCOUNTS.set(idx, renamed);
        if (wasActive) {
            switchTo(renamed);
        } else {
            save();
        }
        return renamed;
    }

    private static void sortPinnedFirst() {
        List<Account> pinned = new ArrayList<>();
        List<Account> rest = new ArrayList<>();
        for (Account a : ACCOUNTS) {
            if (a.pinned()) {
                pinned.add(a);
            } else {
                rest.add(a);
            }
        }
        ACCOUNTS.clear();
        ACCOUNTS.addAll(pinned);
        ACCOUNTS.addAll(rest);
    }

    public static boolean remove(Account account) {
        return moveToTrash(account);
    }

    public static boolean moveToTrash(Account account) {
        init();
        if (ACCOUNTS.size() <= 1) {
            return false;
        }
        boolean wasActive = isActive(account);
        Account matched = findByName(account.username());
        if (matched == null) {
            return false;
        }
        ACCOUNTS.remove(matched);
        TRASH.removeIf(a -> a.username().equalsIgnoreCase(matched.username()));
        TRASH.add(0, new Account(matched.username(), matched.uuid(), matched.type(), System.currentTimeMillis(), false));
        if (wasActive && !ACCOUNTS.isEmpty()) {
            switchTo(ACCOUNTS.get(0));
        }
        save();
        return true;
    }

    public static boolean restoreFromTrash(Account account) {
        init();
        Account matched = null;
        for (Account a : TRASH) {
            if (a.username().equalsIgnoreCase(account.username())) {
                matched = a;
                break;
            }
        }
        if (matched == null) {
            return false;
        }
        TRASH.remove(matched);
        if (findByName(matched.username()) == null) {
            ACCOUNTS.add(0, new Account(matched.username(), matched.uuid(), matched.type(), System.currentTimeMillis(), false));
            sortPinnedFirst();
        }
        save();
        return true;
    }

    public static boolean deleteForever(Account account) {
        init();
        boolean removed = TRASH.removeIf(a -> a.username().equalsIgnoreCase(account.username()));
        if (removed) {
            save();
        }
        return removed;
    }

    public static void emptyTrash() {
        init();
        if (TRASH.isEmpty()) {
            return;
        }
        TRASH.clear();
        save();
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
            TRASH.clear();
            JsonArray arr = root.getAsJsonArray("accounts");
            for (JsonElement el : arr) {
                Account acc = readAccount(el);
                if (acc != null && findByName(acc.username()) == null) {
                    ACCOUNTS.add(acc);
                }
            }
            if (root.has("trash") && root.get("trash").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("trash")) {
                    Account acc = readAccount(el);
                    if (acc != null && findByName(acc.username()) == null) {
                        TRASH.add(acc);
                    }
                }
            }
            ACCOUNTS.sort(Comparator.comparingLong(Account::lastUsed).reversed());
            sortPinnedFirst();
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static @Nullable Account readAccount(JsonElement el) {
        if (!el.isJsonObject()) {
            return null;
        }
        JsonObject obj = el.getAsJsonObject();
        if (!obj.has("username")) {
            return null;
        }
        String name = obj.get("username").getAsString().trim();
        if (!isValidUsername(name)) {
            return null;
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
        boolean pinned = obj.has("pinned") && obj.get("pinned").getAsBoolean();
        return new Account(name, uuid, type, lastUsed, pinned);
    }

    public static void save() {
        Path path = filePath();
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            JsonArray arr = new JsonArray();
            for (Account acc : ACCOUNTS) {
                arr.add(writeAccount(acc));
            }
            JsonArray trashArr = new JsonArray();
            for (Account acc : TRASH) {
                trashArr.add(writeAccount(acc));
            }
            root.add("accounts", arr);
            root.add("trash", trashArr);
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static JsonObject writeAccount(Account acc) {
        JsonObject obj = new JsonObject();
        obj.addProperty("username", acc.username());
        obj.addProperty("uuid", acc.uuid().toString());
        obj.addProperty("type", acc.type().name());
        obj.addProperty("lastUsed", acc.lastUsed());
        obj.addProperty("pinned", acc.pinned());
        return obj;
    }
}
