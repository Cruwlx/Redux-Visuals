package com.ion.redux.client.script;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ion.redux.client.ReduxClient;
import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.render.DisplayUtil;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ScriptManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Object EVENT_LISTENER = new ScriptEventListener();
    private static final int MAX_ENTITIES = 48;

    public static final String DEMO_SCRIPT_CODE = """
            # @name Demo Render
            # @desc Пример 2D, 3D и текста на Python
            # @author Redux

            import math

            def on_enable(ctx):
                ctx.chat("Demo Render включён")

            def on_render_2d(r2d, ctx):
                if not ctx.in_world:
                    return
                accent = ctx.accent
                r2d.blur(12, 12, 158, 42, radius=8, strength=4, tint=rgba(12, 14, 22, 130))
                r2d.rounded_outline(12, 12, 158, 42, radius=8, thickness=1.0, color=with_alpha(accent, 0.55))
                r2d.text_gradient("Python Script", 22, 19, size=9.0, c1=accent, c2=ctx.secondary)
                p = ctx.player
                r2d.text(f"FPS: {ctx.fps} | XYZ: {p.x:.1f} {p.y:.1f} {p.z:.1f}", 22, 34, size=6.8, color=0xFFE0E6F2)

                # Пример 3D -> 2D проекции текста над собой
                r2d.text_3d(
                    f"{p.name}",
                    p.x, p.y + 2.35, p.z,
                    size=7.0,
                    color=0xFFFFFFFF,
                    bg_color=rgba(10, 12, 18, 165),
                )

            def on_render_3d(r3d, ctx):
                if not ctx.in_world:
                    return
                p = ctx.player
                t = ctx.time
                r = 1.15 + math.sin(t * 3.0) * 0.12
                c = ctx.accent
                r3d.circle(p.x, p.y + 0.05, p.z, r, c, segments=48, width=2.0, additive=True)
                r3d.glow(
                    p.x + math.cos(t * 2.5) * r,
                    p.y + 0.6 + math.sin(t * 4.0) * 0.25,
                    p.z + math.sin(t * 2.5) * r,
                    size=0.45,
                    color=c,
                    additive=True,
                )
                r3d.text(f"{p.name} [PY]", p.x, p.y + 2.35, p.z, color=c, scale=0.95)
            """;

    public static final String TEMPLATE_SCRIPT_CODE = """
            # @name New Script
            # @desc Описание скрипта
            # @author User

            SETTINGS = [
                setting_slider("Радиус", 1.0, 0.4, 2.5, 0.1),
                setting_color("Цвет", rgba(127, 147, 255, 255)),
            ]

            def on_enable(ctx):
                ctx.chat("Скрипт запущен")

            def on_render_3d(r3d, ctx):
                if not ctx.in_world:
                    return
                p = ctx.player
                r = ctx.setting("Радиус", 1.0)
                c = ctx.setting("Цвет", ctx.accent)
                r3d.circle(p.x, p.y + 0.05, p.z, r, c, segments=32, width=1.8, additive=True)
            """;

    private static final Map<String, ScriptInfo> SCRIPTS = new LinkedHashMap<>();
    private static boolean initialized;
    private static boolean blockedByServer;
    private static PythonRuntime runtime;
    private static long startNanos = System.nanoTime();
    private static long lastRender2DNanos = System.nanoTime();
    private static long lastRender3DNanos = System.nanoTime();
    private static boolean runtimeReadyForProbe;

    private ScriptManager() {
    }

    public static Path scriptsDir() {
        return ConfigManager.baseDir().resolve("scripts");
    }

    public static boolean openScriptsFolder() {
        Path dir = scriptsDir();
        try {
            Files.createDirectories(dir);
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String abs = dir.toAbsolutePath().toString();
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", abs).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", abs).start();
            } else {
                new ProcessBuilder("xdg-open", abs).start();
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static Path statePath() {
        return scriptsDir().resolve("scripts_state.json");
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        startNanos = System.nanoTime();
        runtime = new PythonRuntime(scriptsDir());
        try {
            Files.createDirectories(scriptsDir());
            ensureDemoScript();
        } catch (IOException ignored) {
        }

        rescan();
        loadState();

        if (ReduxClient.getEventBus() != null) {
            ReduxClient.getEventBus().register(EVENT_LISTENER);
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (runtime != null) {
                runtime.stop();
            }
        }, "Redux-Python-Shutdown"));

        runtime.probeAsync();
        runtimeReadyForProbe = true;
    }

    public static boolean isPythonReady() {
        return runtime != null && runtime.isRunning();
    }

    public static @Nullable String pythonVersion() {
        return runtime != null ? runtime.pythonVersion() : null;
    }

    public static @Nullable String pythonError() {
        return runtime != null ? runtime.lastError() : null;
    }

    public static synchronized List<ScriptInfo> listScripts() {
        return new ArrayList<>(SCRIPTS.values());
    }

    public static synchronized @Nullable ScriptInfo getScript(String id) {
        return SCRIPTS.get(id);
    }

    public static boolean isBlockedByServer() {
        return blockedByServer;
    }

    public static synchronized void onServerBlocklistChanged(boolean blocked) {
        if (blockedByServer == blocked) {
            return;
        }
        blockedByServer = blocked;
        if (blocked) {
            for (ScriptInfo info : SCRIPTS.values()) {
                if (info.isLoaded()) {
                    unloadFromRuntime(info);
                }
            }
        } else if (runtime != null && runtime.isRunning()) {
            for (ScriptInfo info : SCRIPTS.values()) {
                if (info.isEnabled() && !info.isLoaded()) {
                    loadIntoRuntime(info);
                }
            }
        }
    }

    public static synchronized int activeCount() {
        if (blockedByServer) {
            return 0;
        }
        int count = 0;
        for (ScriptInfo info : SCRIPTS.values()) {
            if (info.isEnabled() && info.isLoaded()) {
                count++;
            }
        }
        return count;
    }

    private static void ensureDemoScript() throws IOException {
        try (Stream<Path> stream = Files.list(scriptsDir())) {
            boolean hasAnyPy = stream.anyMatch(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".py"));
            if (hasAnyPy) {
                return;
            }
        }
        Path demo = scriptsDir().resolve("demo_render.py");
        Files.writeString(demo, DEMO_SCRIPT_CODE, StandardCharsets.UTF_8);
    }

    public static synchronized void rescan() {
        Path dir = scriptsDir();
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
            return;
        }
        Set<String> seen = new HashSet<>();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".py"))
                    .forEach(files::add);
        } catch (IOException ignored) {
            return;
        }
        files.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

        for (Path p : files) {
            String fname = p.getFileName().toString();
            String id = fname.substring(0, fname.length() - 3);
            seen.add(id);
            try {
                String code = Files.readString(p, StandardCharsets.UTF_8);
                long mod = Files.getLastModifiedTime(p).toMillis();
                ScriptInfo existing = SCRIPTS.get(id);
                if (existing == null) {
                    ScriptInfo info = new ScriptInfo(id, p, id, "", "", code, mod);
                    info.parseHeaderMetadata();
                    SCRIPTS.put(id, info);
                    if (runtime != null && runtime.isRunning()) {
                        inspectScript(info);
                    }
                } else {
                    boolean changed = mod != existing.lastModified() || !code.equals(existing.code());
                    existing.setCode(code);
                    existing.setLastModified(mod);
                    existing.parseHeaderMetadata();
                    if (changed && existing.isEnabled()) {
                        loadIntoRuntime(existing);
                    } else if ((changed || !existing.hasSettings()) && runtime != null && runtime.isRunning() && !existing.isLoaded()) {
                        inspectScript(existing);
                    }
                }
            } catch (IOException ignored) {
            }
        }

        SCRIPTS.entrySet().removeIf(entry -> {
            if (!seen.contains(entry.getKey())) {
                ScriptInfo info = entry.getValue();
                if (info.isLoaded()) {
                    unloadFromRuntime(info);
                }
                return true;
            }
            return false;
        });
    }

    public static synchronized @Nullable ScriptInfo createScript(String rawName, String code) {
        String id = sanitizeId(rawName);
        if (id.isEmpty()) {
            id = nextAutoName();
        } else if (SCRIPTS.containsKey(id)) {
            int n = 2;
            while (SCRIPTS.containsKey(id + "_" + n)) {
                n++;
            }
            id = id + "_" + n;
        }

        Path path = scriptsDir().resolve(id + ".py");
        String content = (code == null || code.isEmpty()) ? TEMPLATE_SCRIPT_CODE : code;
        try {
            Files.createDirectories(scriptsDir());
            Files.writeString(path, content, StandardCharsets.UTF_8);
            long mod = Files.getLastModifiedTime(path).toMillis();
            ScriptInfo info = new ScriptInfo(id, path, id, "", "", content, mod);
            info.parseHeaderMetadata();
            SCRIPTS.put(id, info);
            saveState();
            return info;
        } catch (IOException e) {
            return null;
        }
    }

    public static synchronized @Nullable ScriptInfo createFromClipboard(String clipboardText) {
        if (clipboardText == null || clipboardText.isBlank()) {
            return null;
        }
        String suggestedName = extractNameFromCode(clipboardText);
        if (suggestedName == null || suggestedName.isBlank()) {
            suggestedName = nextAutoName();
        }
        return createScript(suggestedName, clipboardText);
    }

    public static synchronized boolean saveScript(String id, String code, boolean runAfterSave) {
        ScriptInfo info = SCRIPTS.get(id);
        if (info == null) {
            return false;
        }
        String safeCode = code == null ? "" : code;
        try {
            Files.writeString(info.path(), safeCode, StandardCharsets.UTF_8);
            info.setCode(safeCode);
            info.setLastModified(Files.getLastModifiedTime(info.path()).toMillis());
            info.parseHeaderMetadata();
            info.setError(null);
            if (runAfterSave || info.isEnabled()) {
                info.setEnabled(true);
                loadIntoRuntime(info);
            } else {
                inspectScript(info);
            }
            saveState();
            return true;
        } catch (IOException e) {
            info.setError("Ошибка сохранения: " + e.getMessage());
            return false;
        }
    }

    public static synchronized boolean deleteScript(String id) {
        ScriptInfo info = SCRIPTS.remove(id);
        if (info == null) {
            return false;
        }
        if (info.isLoaded()) {
            unloadFromRuntime(info);
        }
        try {
            Files.deleteIfExists(info.path());
        } catch (IOException ignored) {
        }
        saveState();
        return true;
    }

    public static synchronized void toggleScript(String id) {
        ScriptInfo info = SCRIPTS.get(id);
        if (info == null) {
            return;
        }
        setEnabled(id, !info.isEnabled());
    }

    public static synchronized void setEnabled(String id, boolean enabled) {
        if (enabled && blockedByServer) {
            return;
        }
        ScriptInfo info = SCRIPTS.get(id);
        if (info == null) {
            return;
        }
        if (enabled) {
            info.setEnabled(true);
            info.setError(null);
            loadIntoRuntime(info);
        } else {
            info.setEnabled(false);
            info.setError(null);
            unloadFromRuntime(info);
        }
        saveState();
    }

    public static synchronized void reloadScript(String id) {
        ScriptInfo info = SCRIPTS.get(id);
        if (info == null) {
            return;
        }
        try {
            String code = Files.readString(info.path(), StandardCharsets.UTF_8);
            info.setCode(code);
            info.setLastModified(Files.getLastModifiedTime(info.path()).toMillis());
            info.parseHeaderMetadata();
        } catch (IOException e) {
            info.setError("Не удалось прочитать файл: " + e.getMessage());
            return;
        }
        if (info.isEnabled()) {
            loadIntoRuntime(info);
        } else {
            inspectScript(info);
        }
    }

    public static synchronized void saveSettings() {
        saveState();
    }

    public static synchronized void inspectUnloadedIfNeeded() {
        if (runtime == null || !runtime.isRunning()) {
            return;
        }
        for (ScriptInfo info : SCRIPTS.values()) {
            if (!info.isLoaded() && info.settingsVersion() == 0) {
                inspectScript(info);
            }
        }
    }

    private static void inspectScript(ScriptInfo info) {
        if (runtime == null || !runtime.isRunning()) {
            return;
        }
        JsonObject req = new JsonObject();
        req.addProperty("op", "inspect");
        req.addProperty("code", info.code());
        JsonObject resp = runtime.send(req, 400L);
        if (resp == null || !resp.has("ok") || !resp.get("ok").getAsBoolean()) {
            return;
        }
        if (resp.has("name") && !resp.get("name").getAsString().isBlank()) {
            info.setName(resp.get("name").getAsString());
        }
        if (resp.has("description") && !resp.get("description").getAsString().isBlank()) {
            info.setDescription(resp.get("description").getAsString());
        }
        if (resp.has("author") && !resp.get("author").getAsString().isBlank()) {
            info.setAuthor(resp.get("author").getAsString());
        }
        if (resp.has("settings") && resp.get("settings").isJsonArray()) {
            info.applySettingsSchema(resp.getAsJsonArray("settings"));
        }
    }

    public static synchronized void retryRuntime() {
        if (runtime != null) {
            runtime.stop();
            runtime.probeAsync();
        }
    }

    private static void loadIntoRuntime(ScriptInfo info) {
        if (runtime == null || blockedByServer) {
            return;
        }
        if (!runtime.ensureStarted()) {
            info.setLoaded(false);
            info.setEnabled(false);
            info.setError(runtime.lastError() != null ? runtime.lastError() : "Python 3 не найден");
            sendScriptChat("§c" + info.name() + ": §f" + info.error());
            return;
        }
        JsonObject req = new JsonObject();
        req.addProperty("op", "load");
        req.addProperty("script_id", info.id());
        req.addProperty("filename", info.fileName());
        req.addProperty("code", info.code());
        req.add("state", buildState(0.016F, false));
        JsonObject resp = runtime.send(req, 1500L);
        if (resp == null) {
            info.setLoaded(false);
            info.setEnabled(false);
            info.setError("Таймаут загрузки скрипта");
            sendScriptChat("§c" + info.name() + ": §fТаймаут загрузки скрипта");
            return;
        }
        processActions(resp);
        if (resp.has("ok") && resp.get("ok").getAsBoolean()) {
            info.setLoaded(true);
            info.setError(null);
            if (resp.has("name") && !resp.get("name").getAsString().isBlank()) {
                info.setName(resp.get("name").getAsString());
            }
            if (resp.has("description") && !resp.get("description").getAsString().isBlank()) {
                info.setDescription(resp.get("description").getAsString());
            }
            if (resp.has("author") && !resp.get("author").getAsString().isBlank()) {
                info.setAuthor(resp.get("author").getAsString());
            }
            if (resp.has("settings") && resp.get("settings").isJsonArray()) {
                info.applySettingsSchema(resp.getAsJsonArray("settings"));
            }
        } else {
            String err = resp.has("error") ? resp.get("error").getAsString() : "Ошибка выполнения";
            info.setLoaded(false);
            info.setEnabled(false);
            info.setError(err);
            sendScriptChat("§c" + info.name() + ": §f" + err);
        }
    }

    private static void unloadFromRuntime(ScriptInfo info) {
        if (runtime == null || !runtime.isRunning()) {
            info.setLoaded(false);
            return;
        }
        JsonObject req = new JsonObject();
        req.addProperty("op", "unload");
        req.addProperty("script_id", info.id());
        req.add("state", buildState(0.016F, false));
        JsonObject resp = runtime.send(req, 500L);
        info.setLoaded(false);
        if (resp != null) {
            processActions(resp);
            handleErrors(resp);
        }
    }

    public static void onTick() {
        if (!initialized || runtime == null) {
            return;
        }
        if (!runtime.isRunning()) {
            return;
        }
        inspectUnloadedIfNeeded();
        if (activeCount() == 0) {
            return;
        }
        JsonObject req = new JsonObject();
        req.addProperty("op", "tick");
        req.add("state", buildState(0.05F, true));
        JsonObject resp = runtime.send(req, 12L);
        if (resp != null) {
            processActions(resp);
            handleErrors(resp);
        }
    }

    public static void onRender3D(EventRender3D event) {
        ScriptProjection.capture(event);
        if (!initialized || runtime == null || activeCount() == 0 || !runtime.isRunning()) {
            return;
        }
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastRender3DNanos) / 1.0E9F, 0.0005F, 0.1F);
        lastRender3DNanos = now;

        JsonObject req = new JsonObject();
        req.addProperty("op", "render_3d");
        req.addProperty("run_update", true);
        req.add("state", buildState(dt, true, event.partialTicks()));
        JsonObject resp = runtime.send(req, 10L);
        if (resp == null) {
            return;
        }
        processActions(resp);
        handleErrors(resp);
        if (resp.has("cmds") && resp.get("cmds").isJsonArray()) {
            ScriptRender3D.execute(event, resp.getAsJsonArray("cmds"));
        }
    }

    private static void onRender2D(EventDisplay event) {
        if (!initialized || runtime == null || activeCount() == 0 || !runtime.isRunning()) {
            return;
        }
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastRender2DNanos) / 1.0E9F, 0.0005F, 0.1F);
        lastRender2DNanos = now;

        Minecraft mc = Minecraft.getInstance();
        boolean inWorld = mc.level != null && mc.player != null;
        float pt = inWorld && mc.getDeltaTracker() != null
                ? mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isEntityFrozen(mc.player))
                : 1.0F;
        JsonObject req = new JsonObject();
        req.addProperty("op", "render_2d");
        // In-world on_update already runs inside render_3d with exact current-frame partialTicks (zero lag)
        req.addProperty("run_update", !inWorld);
        req.add("state", buildState(dt, true, pt));
        JsonObject resp = runtime.send(req, 10L);
        if (resp == null) {
            return;
        }
        processActions(resp);
        handleErrors(resp);
        if (resp.has("cmds") && resp.get("cmds").isJsonArray()) {
            ScriptRender2D.execute(event.graphics(), resp.getAsJsonArray("cmds"));
        }
    }

    private static void onAttack(EventAttack event) {
        if (!initialized || runtime == null || activeCount() == 0 || !runtime.isRunning()) {
            return;
        }
        JsonObject req = new JsonObject();
        req.addProperty("op", "attack");
        req.add("state", buildState(0.05F, false));
        JsonObject targetInfo = new JsonObject();
        targetInfo.addProperty("type", event.target().getType().toShortString());
        targetInfo.addProperty("is_player", event.target() instanceof Player);
        req.add("target", targetInfo);
        JsonObject hp = new JsonObject();
        hp.addProperty("x", event.hitPos().x);
        hp.addProperty("y", event.hitPos().y);
        hp.addProperty("z", event.hitPos().z);
        req.add("hit_pos", hp);

        JsonObject resp = runtime.send(req, 12L);
        if (resp != null) {
            processActions(resp);
            handleErrors(resp);
        }
    }

    private static JsonObject buildState(float dt, boolean includeEntities) {
        Minecraft mc = Minecraft.getInstance();
        float pt = ScriptProjection.isValid() ? ScriptProjection.partialTicks() : 1.0F;
        if (mc.level != null && mc.player != null && mc.getDeltaTracker() != null) {
            pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isEntityFrozen(mc.player));
        }
        return buildState(dt, includeEntities, pt);
    }

    private static JsonObject buildState(float dt, boolean includeEntities, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject state = new JsonObject();
        double elapsed = (System.nanoTime() - startNanos) / 1.0E9;
        state.addProperty("time", elapsed);
        state.addProperty("dt", dt);
        state.addProperty("partial_ticks", partialTicks);
        state.addProperty("fps", mc.getFps());
        state.addProperty("screen_w", DisplayUtil.width());
        state.addProperty("screen_h", DisplayUtil.height());
        state.addProperty("in_world", mc.level != null && mc.player != null);
        state.addProperty("gui_open", mc.gui.screen() != null);
        state.addProperty("server", resolveServer(mc));
        state.addProperty("accent", GuiTheme.accentColor().argb());
        state.addProperty("secondary", GuiTheme.secondaryColor().argb());

        LocalPlayer player = mc.player;
        if (player != null) {
            Vec3 interpPos = player.getPosition(partialTicks);
            JsonObject p = new JsonObject();
            p.addProperty("name", player.getName().getString());
            p.addProperty("x", interpPos.x);
            p.addProperty("y", interpPos.y);
            p.addProperty("z", interpPos.z);
            p.addProperty("tick_x", player.getX());
            p.addProperty("tick_y", player.getY());
            p.addProperty("tick_z", player.getZ());
            p.addProperty("vx", player.getDeltaMovement().x);
            p.addProperty("vy", player.getDeltaMovement().y);
            p.addProperty("vz", player.getDeltaMovement().z);
            p.addProperty("yaw", player.getViewYRot(partialTicks));
            p.addProperty("pitch", player.getViewXRot(partialTicks));
            p.addProperty("health", player.getHealth());
            p.addProperty("max_health", player.getMaxHealth());
            p.addProperty("hunger", player.getFoodData().getFoodLevel());
            p.addProperty("on_ground", player.onGround());
            p.addProperty("sprinting", player.isSprinting());
            p.addProperty("sneaking", player.isShiftKeyDown());
            p.addProperty("hurt_time", player.hurtTime);
            p.addProperty("item", player.getMainHandItem().getHoverName().getString());
            state.add("player", p);
        }

        if (ScriptProjection.isValid()) {
            JsonObject cam = new JsonObject();
            cam.addProperty("x", ScriptProjection.camX());
            cam.addProperty("y", ScriptProjection.camY());
            cam.addProperty("z", ScriptProjection.camZ());
            cam.addProperty("yaw", ScriptProjection.camYaw());
            cam.addProperty("pitch", ScriptProjection.camPitch());
            cam.addProperty("partial_ticks", ScriptProjection.partialTicks());
            cam.add("view_matrix", ScriptProjection.viewMatrixJson());
            cam.add("proj_matrix", ScriptProjection.projMatrixJson());
            state.add("camera", cam);
        }

        // FunTime-safe: entities list is intentionally NOT exposed to prevent ESP / TrueSight / HealthBar scripts
        state.add("entities", new JsonArray());

        JsonObject allScriptSettings = new JsonObject();
        for (ScriptInfo info : SCRIPTS.values()) {
            if (info.isEnabled() && info.hasSettings()) {
                allScriptSettings.add(info.id(), info.toRuntimeSettingsJson());
            }
        }
        state.add("settings", allScriptSettings);

        HitResult hr = mc.hitResult;
        if (hr != null) {
            JsonObject hit = new JsonObject();
            if (hr instanceof BlockHitResult bhr) {
                hit.addProperty("hit_type", "block");
                hit.addProperty("x", bhr.getBlockPos().getX());
                hit.addProperty("y", bhr.getBlockPos().getY());
                hit.addProperty("z", bhr.getBlockPos().getZ());
            } else {
                // Entity crosshair metadata stripped to prevent auto-attack / target-radar scripts
                hit.addProperty("hit_type", "none");
            }
            state.add("crosshair", hit);
        }
        return state;
    }

    private static JsonObject serializeEntity(Entity e, @Nullable Player player) {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", e.getId());
        obj.addProperty("name", e.getName().getString());
        obj.addProperty("type", e.getType().toShortString());
        obj.addProperty("x", e.getX());
        obj.addProperty("y", e.getY());
        obj.addProperty("z", e.getZ());
        obj.addProperty("w", e.getBbWidth());
        obj.addProperty("h", e.getBbHeight());
        obj.addProperty("is_player", e instanceof Player);
        if (e instanceof LivingEntity living) {
            obj.addProperty("health", living.getHealth());
            obj.addProperty("max_health", living.getMaxHealth());
        } else {
            obj.addProperty("health", 0.0);
            obj.addProperty("max_health", 0.0);
        }
        obj.addProperty("distance", player != null ? e.distanceTo(player) : 0.0);
        return obj;
    }

    private static void processActions(JsonObject resp) {
        if (!resp.has("actions") || !resp.get("actions").isJsonArray()) {
            return;
        }
        JsonArray actions = resp.getAsJsonArray("actions");
        for (int i = 0; i < actions.size(); i++) {
            JsonElement el = actions.get(i);
            if (!el.isJsonArray()) {
                continue;
            }
            JsonArray act = el.getAsJsonArray();
            if (act.size() < 2) {
                continue;
            }
            String type = act.get(0).getAsString();
            switch (type) {
                case "chat", "log", "notify" -> sendScriptChat(act.get(1).getAsString());
                case "sound" -> GuiSounds.focus();
                default -> {
                }
            }
        }
    }

    private static synchronized void handleErrors(JsonObject resp) {
        if (!resp.has("errors") || !resp.get("errors").isJsonObject()) {
            return;
        }
        JsonObject errors = resp.getAsJsonObject("errors");
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : errors.entrySet()) {
            String sid = entry.getKey();
            String err = entry.getValue().getAsString();
            ScriptInfo info = SCRIPTS.get(sid);
            if (info != null) {
                info.setLoaded(false);
                info.setEnabled(false);
                info.setError(err);
                sendScriptChat("§c" + info.name() + ": §f" + err);
                changed = true;
            }
        }
        if (changed) {
            saveState();
        }
    }

    private static void sendScriptChat(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("§d[Py] §f" + text));
        }
    }

    private static String resolveServer(Minecraft mc) {
        ServerData data = mc.getCurrentServer();
        if (data != null && data.ip != null && !data.ip.isBlank()) {
            return data.ip;
        }
        if (mc.isLocalServer() || mc.hasSingleplayerServer()) {
            return "Singleplayer";
        }
        return mc.level != null ? "Multiplayer" : "Menu";
    }

    private static synchronized void saveState() {
        try {
            Files.createDirectories(scriptsDir());
            JsonArray enabled = new JsonArray();
            JsonObject settingsMap = new JsonObject();
            for (ScriptInfo info : SCRIPTS.values()) {
                if (info.isEnabled()) {
                    enabled.add(info.id());
                }
                if (info.hasSettings()) {
                    settingsMap.add(info.id(), info.serializeSettingValues());
                }
            }
            JsonObject root = new JsonObject();
            root.add("enabled", enabled);
            root.add("settings", settingsMap);
            Files.writeString(statePath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static synchronized void loadState() {
        Path path = statePath();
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
            if (root.has("settings") && root.get("settings").isJsonObject()) {
                JsonObject settingsMap = root.getAsJsonObject("settings");
                for (Map.Entry<String, JsonElement> entry : settingsMap.entrySet()) {
                    if (!entry.getValue().isJsonObject()) {
                        continue;
                    }
                    ScriptInfo info = SCRIPTS.get(entry.getKey());
                    if (info != null) {
                        info.setSavedSettings(entry.getValue().getAsJsonObject());
                    }
                }
            }
            if (!root.has("enabled") || !root.get("enabled").isJsonArray()) {
                return;
            }
            for (JsonElement el : root.getAsJsonArray("enabled")) {
                if (!el.isJsonPrimitive()) {
                    continue;
                }
                String id = el.getAsString();
                ScriptInfo info = SCRIPTS.get(id);
                if (info != null) {
                    info.setEnabled(true);
                    loadIntoRuntime(info);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String nextAutoName() {
        int i = 1;
        while (SCRIPTS.containsKey("script_" + i)) {
            i++;
        }
        return "script_" + i;
    }

    private static @Nullable String extractNameFromCode(String code) {
        String[] lines = code.split("\\r?\\n");
        int limit = Math.min(lines.length, 24);
        for (int i = 0; i < limit; i++) {
            String t = lines[i].strip();
            if (t.startsWith("# @name ")) {
                String s = sanitizeId(t.substring(8));
                if (!s.isEmpty()) {
                    return s;
                }
            } else if (t.startsWith("NAME") && t.contains("=")) {
                String rhs = t.substring(t.indexOf('=') + 1).strip();
                if (rhs.length() >= 2 && (rhs.charAt(0) == '"' || rhs.charAt(0) == '\'')) {
                    String s = sanitizeId(rhs.substring(1, rhs.length() - 1));
                    if (!s.isEmpty()) {
                        return s;
                    }
                }
            }
        }
        return null;
    }

    public static String sanitizeId(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.strip().toLowerCase(Locale.ROOT);
        if (trimmed.endsWith(".py")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-'
                    || (ch >= 'а' && ch <= 'я') || ch == 'ё') {
                sb.append(ch);
            } else if (ch == ' ' && !sb.isEmpty() && sb.charAt(sb.length() - 1) != '_') {
                sb.append('_');
            }
        }
        return sb.toString();
    }

    public static boolean isRuntimeProbed() {
        return runtimeReadyForProbe;
    }

    private static final class ScriptEventListener {
        @EventTarget
        public void onDisplay(EventDisplay event) {
            ScriptManager.onRender2D(event);
        }

        @EventTarget
        public void onAttack(EventAttack event) {
            ScriptManager.onAttack(event);
        }
    }
}
