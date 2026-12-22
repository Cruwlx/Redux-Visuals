package com.ion.redux.client.core.liteapi;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.script.ScriptManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LiteApiClient {
    public static final String CLIENT_ID = "redux";
    public static final String METHOD_CHECK_FEATURES = "checkFeatures";

    private static final Logger LOGGER = LoggerFactory.getLogger("Redux-LiteAPI");
    private static final long MIN_REQUEST_INTERVAL_NANOS = 10_500_000_000L;
    private static final long JOIN_PROBE_WINDOW_NANOS = 15_000_000_000L;
    private static final long RETRY_PROBE_INTERVAL_NANOS = 1_000_000_000L;

    private static boolean initialized;
    private static boolean connected;
    private static boolean needsInitialCheck;
    private static boolean awaitingResponse;
    private static boolean channelDetected;
    private static long joinNanos;
    private static long nextProbeNanos;
    private static long lastRequestNanos;

    private static @Nullable UUID pendingRequestId;
    private static @Nullable String lastError;
    private static final Set<String> BLOCKED_IDS = new LinkedHashSet<>();
    private static final Set<Module> BLOCKED_MODULES = new LinkedHashSet<>();
    private static final Map<String, List<Module>> FEATURE_TO_MODULES = new HashMap<>();

    private LiteApiClient() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        rebuildFeatureIndex();

        PayloadTypeRegistry.serverboundPlay().register(FeatureControlPayload.TYPE, FeatureControlPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FeatureControlPayload.TYPE, FeatureControlPayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(FeatureControlPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleIncomingJson(payload.json()))
        );

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            connected = true;
            channelDetected = false;
            needsInitialCheck = true;
            awaitingResponse = false;
            pendingRequestId = null;
            lastError = null;
            joinNanos = System.nanoTime();
            nextProbeNanos = joinNanos;
            clearRestrictions();

            trySendCheckFeatures(false);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            connected = false;
            channelDetected = false;
            needsInitialCheck = false;
            awaitingResponse = false;
            pendingRequestId = null;
            lastError = null;
            clearRestrictions();
        });
    }

    public static void tick() {
        if (!initialized || !connected || !needsInitialCheck || awaitingResponse) {
            return;
        }
        long now = System.nanoTime();
        if (now - joinNanos > JOIN_PROBE_WINDOW_NANOS) {
            needsInitialCheck = false;
            return;
        }
        if (now >= nextProbeNanos) {
            nextProbeNanos = now + RETRY_PROBE_INTERVAL_NANOS;
            trySendCheckFeatures(false);
        }
    }

    public static boolean requestManualCheck() {
        return trySendCheckFeatures(true);
    }

    private static boolean trySendCheckFeatures(boolean manual) {
        if (!connected) {
            lastError = "Не подключён к серверу";
            return false;
        }
        if (!ClientPlayNetworking.canSend(FeatureControlPayload.TYPE)) {
            if (manual) {
                lastError = "Сервер не поддерживает канал " + FeatureControlPayload.CHANNEL_ID;
            }
            return false;
        }
        channelDetected = true;

        long now = System.nanoTime();
        if (lastRequestNanos != 0L && now - lastRequestNanos < MIN_REQUEST_INTERVAL_NANOS) {
            if (manual) {
                long waitSec = Math.max(1L, (MIN_REQUEST_INTERVAL_NANOS - (now - lastRequestNanos) + 999_999_999L) / 1_000_000_000L);
                lastError = "Лимит запросов: подожди " + waitSec + " с";
            }
            return false;
        }

        rebuildFeatureIndex();
        UUID requestId = UUID.randomUUID();
        JsonObject root = new JsonObject();
        root.addProperty("id", requestId.toString());
        root.addProperty("method", METHOD_CHECK_FEATURES);

        JsonObject payload = new JsonObject();
        payload.addProperty("client", CLIENT_ID);
        JsonArray features = new JsonArray();
        for (String featureId : collectAllFeatureIds()) {
            features.add(featureId);
        }
        payload.add("features", features);
        root.add("payload", payload);

        pendingRequestId = requestId;
        awaitingResponse = true;
        needsInitialCheck = false;
        lastRequestNanos = now;
        lastError = null;

        String json = root.toString();
        ClientPlayNetworking.send(new FeatureControlPayload(json));
        LOGGER.info("[LiteAPI] Sent checkFeatures (id={}, features={})", requestId, features.size());
        return true;
    }

    static void handleIncomingJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            LOGGER.warn("[LiteAPI] Ignored empty or oversized payload");
            return;
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(rawJson);
            if (!parsed.isJsonObject()) {
                LOGGER.warn("[LiteAPI] Ignored non-object JSON payload");
                return;
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            LOGGER.warn("[LiteAPI] Failed to parse JSON payload: {}", e.getMessage());
            return;
        }

        // Ignore unexpected push events without id/ok on feature-control channel
        if (!root.has("id") || !root.get("id").isJsonPrimitive() || !root.has("ok") || !root.get("ok").isJsonPrimitive()) {
            LOGGER.debug("[LiteAPI] Ignored non-response message on feature-control channel");
            return;
        }

        UUID responseId;
        try {
            responseId = UUID.fromString(root.get("id").getAsString());
        } catch (IllegalArgumentException e) {
            LOGGER.warn("[LiteAPI] Ignored response with invalid UUID");
            return;
        }

        if (pendingRequestId == null || !pendingRequestId.equals(responseId)) {
            LOGGER.debug("[LiteAPI] Ignored unmatched response id={}", responseId);
            return;
        }

        pendingRequestId = null;
        awaitingResponse = false;

        boolean ok = root.get("ok").getAsBoolean();
        if (!ok) {
            String error = root.has("error") && root.get("error").isJsonPrimitive()
                    ? root.get("error").getAsString()
                    : "UNKNOWN";
            String message = root.has("message") && root.get("message").isJsonPrimitive()
                    ? root.get("message").getAsString()
                    : "";
            lastError = message.isEmpty() ? error : (error + ": " + message);
            LOGGER.warn("[LiteAPI] checkFeatures failed: {}", lastError);
            return;
        }

        if (!root.has("payload") || !root.get("payload").isJsonObject()) {
            LOGGER.warn("[LiteAPI] Missing payload object in ok response");
            return;
        }
        JsonObject payload = root.getAsJsonObject("payload");
        if (!payload.has("blocklist") || !payload.get("blocklist").isJsonArray()) {
            applyBlocklist(List.of());
            return;
        }

        List<String> blocked = new ArrayList<>();
        for (JsonElement el : payload.getAsJsonArray("blocklist")) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                blocked.add(el.getAsString());
            }
        }
        lastError = null;
        applyBlocklist(blocked);
        LOGGER.info("[LiteAPI] Received blocklist: {} (hidden modules: {})", blocked, BLOCKED_MODULES.size());
    }

    public static void applyBlocklist(List<String> rawIds) {
        rebuildFeatureIndex();
        Set<String> nextIds = new LinkedHashSet<>();
        Set<Module> nextModules = new LinkedHashSet<>();

        for (String raw : rawIds) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String normalized = normalizeId(raw);
            String compact = compactId(raw);
            nextIds.add(normalized);
            nextIds.add(compact);

            List<Module> byNorm = FEATURE_TO_MODULES.get(normalized);
            if (byNorm != null) {
                nextModules.addAll(byNorm);
            }
            List<Module> byCompact = FEATURE_TO_MODULES.get(compact);
            if (byCompact != null) {
                nextModules.addAll(byCompact);
            }
        }

        // Unblock modules that are no longer restricted
        for (Module module : BLOCKED_MODULES) {
            if (!nextModules.contains(module)) {
                module.setBlockedByServer(false);
            }
        }
        // Block newly restricted modules
        for (Module module : nextModules) {
            if (!BLOCKED_MODULES.contains(module)) {
                module.setBlockedByServer(true);
            }
        }

        BLOCKED_IDS.clear();
        BLOCKED_IDS.addAll(nextIds);
        BLOCKED_MODULES.clear();
        BLOCKED_MODULES.addAll(nextModules);

        ScriptManager.onServerBlocklistChanged(isFeatureBlocked("scripts"));
    }

    public static void clearRestrictions() {
        if (BLOCKED_MODULES.isEmpty() && BLOCKED_IDS.isEmpty()) {
            return;
        }
        for (Module module : BLOCKED_MODULES) {
            module.setBlockedByServer(false);
        }
        BLOCKED_MODULES.clear();
        BLOCKED_IDS.clear();
        ScriptManager.onServerBlocklistChanged(false);
    }

    public static boolean isModuleBlocked(Module module) {
        return BLOCKED_MODULES.contains(module);
    }

    public static boolean isFeatureBlocked(String featureId) {
        if (BLOCKED_IDS.isEmpty()) {
            return false;
        }
        return BLOCKED_IDS.contains(normalizeId(featureId)) || BLOCKED_IDS.contains(compactId(featureId));
    }

    public static boolean isConnected() {
        return connected;
    }

    public static boolean isChannelDetected() {
        return channelDetected;
    }

    public static boolean isAwaitingResponse() {
        return awaitingResponse;
    }

    public static @Nullable String lastError() {
        return lastError;
    }

    public static List<String> blockedModuleNames() {
        if (BLOCKED_MODULES.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>(BLOCKED_MODULES.size());
        for (Module m : BLOCKED_MODULES) {
            names.add(m.name());
        }
        return names;
    }

    public static Set<String> blockedIds() {
        return Collections.unmodifiableSet(BLOCKED_IDS);
    }

    public static String moduleFeatureId(Module module) {
        return normalizeId(module.name());
    }

    private static List<String> collectAllFeatureIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (Module module : ModuleRegister.getModules()) {
            ids.add(normalizeId(module.name()));
        }
        ids.add("scripts");
        return new ArrayList<>(ids);
    }

    private static void rebuildFeatureIndex() {
        FEATURE_TO_MODULES.clear();
        for (Module module : ModuleRegister.getModules()) {
            String norm = normalizeId(module.name());
            String compact = compactId(module.name());
            FEATURE_TO_MODULES.computeIfAbsent(norm, k -> new ArrayList<>()).add(module);
            if (!compact.equals(norm)) {
                FEATURE_TO_MODULES.computeIfAbsent(compact, k -> new ArrayList<>()).add(module);
            }
        }
    }

    public static String normalizeId(String raw) {
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        String slug = lower.replaceAll("[^a-z0-9]+", "_");
        return slug.replaceAll("^_+|_+$", "");
    }

    private static String compactId(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }
}
