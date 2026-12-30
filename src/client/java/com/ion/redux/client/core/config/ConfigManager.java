package com.ion.redux.client.core.config;

import com.ion.redux.client.modules.settings.TextSetting;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.display.HudDragManager;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long AUTOSAVE_DEBOUNCE_NANOS = 450_000_000L;
    private static final String DEFAULT_CONFIG = "default";
    private static final String PENA_CONFIG = "pena";

    private static boolean initialized;
    private static boolean loading;
    private static boolean dirty;
    private static long lastDirtyNanos;
    private static String activeConfig = DEFAULT_CONFIG;

    private ConfigManager() {
    }

    public static Path baseDir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("redux");
    }

    public static Path configsDir() {
        return baseDir().resolve("configs");
    }

    public static Path configPath(String name) {
        return configsDir().resolve(sanitizeName(name) + ".json");
    }

    private static Path activeMetaPath() {
        return baseDir().resolve("active_config.txt");
    }

    public static String activeConfig() {
        return activeConfig;
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            Files.createDirectories(configsDir());
            migrateLegacyConfig();
            ensurePenaPreset();
            activeConfig = readActiveConfigName();
            if (!Files.exists(configPath(activeConfig))) {
                if (Files.exists(configPath(DEFAULT_CONFIG))) {
                    activeConfig = DEFAULT_CONFIG;
                } else {
                    saveAs(activeConfig);
                }
            }
            loadConfig(activeConfig);
        } catch (IOException ignored) {
        }
        Runtime.getRuntime().addShutdownHook(new Thread(ConfigManager::flush, "Redux-ConfigAutosave"));
    }

    private static void migrateLegacyConfig() throws IOException {
        Path legacy = baseDir().resolve("config.json");
        Path defaultPath = configPath(DEFAULT_CONFIG);
        if (Files.exists(legacy) && !Files.exists(defaultPath)) {
            Files.copy(legacy, defaultPath);
        }
    }

    private static void ensurePenaPreset() {
        Path penaPath = configPath(PENA_CONFIG);
        if (Files.exists(penaPath)) {
            return;
        }
        try {
            Files.createDirectories(penaPath.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("themeAccent", GuiTheme.targetAccentColor().toHex());
            root.addProperty("themeSwitch", GuiTheme.targetSwitchOnColor().toHex());
            root.addProperty("themeTwoColors", GuiTheme.isTwoColorMode());
            root.add("hudPositions", HudDragManager.savePositions());
            root.add("modules", buildCurrentModulesJson());
            Files.writeString(penaPath, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static List<String> listConfigs() {
        List<String> names = new ArrayList<>();
        Path dir = configsDir();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(name -> name.endsWith(".json"))
                        .map(name -> name.substring(0, name.length() - 5))
                        .forEach(names::add);
            } catch (IOException ignored) {
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        if (names.remove(DEFAULT_CONFIG)) {
            names.add(0, DEFAULT_CONFIG);
        }
        return names;
    }

    public static void markDirty() {
        if (!initialized || loading) {
            return;
        }
        dirty = true;
        lastDirtyNanos = System.nanoTime();
    }

    public static void tick() {
        if (dirty && System.nanoTime() - lastDirtyNanos >= AUTOSAVE_DEBOUNCE_NANOS) {
            save();
        }
    }

    public static void flush() {
        if (dirty) {
            save();
        }
    }

    public static synchronized boolean loadConfig(String name) {
        String clean = sanitizeName(name);
        if (clean.isEmpty()) {
            return false;
        }
        Path path = configPath(clean);
        if (!Files.exists(path)) {
            return false;
        }
        loading = true;
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                return false;
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonObject modulesJson = root.has("modules") && root.get("modules").isJsonObject()
                    ? root.getAsJsonObject("modules")
                    : root;

            for (Module module : ModuleRegister.getModules()) {
                if (!modulesJson.has(module.name()) || !modulesJson.get(module.name()).isJsonObject()) {
                    continue;
                }
                JsonObject modObj = modulesJson.getAsJsonObject(module.name());

                module.setHoldBind(modObj.has("holdBind") && modObj.get("holdBind").isJsonPrimitive()
                        && modObj.get("holdBind").getAsBoolean());
                if (modObj.has("keyCode") && modObj.get("keyCode").isJsonPrimitive()) {
                    module.setKeyCode(modObj.get("keyCode").getAsInt());
                }

                if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                    JsonObject settingsObj = modObj.getAsJsonObject("settings");
                    for (Setting<?> setting : module.settings()) {
                        if (!settingsObj.has(setting.name())) {
                            continue;
                        }
                        JsonElement val = settingsObj.get(setting.name());
                        if (setting instanceof BooleanSetting bool && val.isJsonPrimitive()) {
                            bool.set(val.getAsBoolean());
                        } else if (setting instanceof SliderSetting slider && val.isJsonPrimitive()) {
                            slider.set(val.getAsFloat());
                        } else if (setting instanceof TextSetting text && val.isJsonPrimitive() && val.getAsJsonPrimitive().isString()) {
                            text.set(val.getAsString());
                        } else if (setting instanceof ModeSetting mode && val.isJsonPrimitive()) {
                            String value = val.getAsString();
                            if (module.name().equals("TargetESP") && setting.name().equals("Режим")
                                    && value.equalsIgnoreCase("Призраки")) {
                                value = "Маркер";
                            }
                            if (module.name().equals("Trails") && setting.name().equals("Режим")
                                    && value.equalsIgnoreCase("Test")) {
                                value = "Классика";
                            }
                            if (mode.modes().contains("Bloom") && (value.equalsIgnoreCase("Smoke Glow")
                                    || value.equalsIgnoreCase("Неон") || value.equalsIgnoreCase("World Glow")
                                    || value.equalsIgnoreCase("world_glow"))) {
                                value = "Bloom";
                            }
                            mode.set(value);
                        } else if (setting instanceof MultiModeSetting multi && val.isJsonArray()) {
                            List<String> enabled = new ArrayList<>();
                            for (JsonElement el : val.getAsJsonArray()) {
                                if (el.isJsonPrimitive()) {
                                    enabled.add(el.getAsString());
                                }
                            }
                            multi.setValues(enabled);
                        } else if (setting instanceof ColorSetting color && val.isJsonPrimitive()) {
                            try {
                                if (val.getAsJsonPrimitive().isString()) {
                                    color.set(Color.hex(val.getAsString()));
                                } else if (val.getAsJsonPrimitive().isNumber()) {
                                    color.set(Color.of(val.getAsInt()));
                                }
                                String themeKey = setting.name() + "_theme";
                                if (settingsObj.has(themeKey) && settingsObj.get(themeKey).isJsonPrimitive()) {
                                    color.setUseThemeColor(settingsObj.get(themeKey).getAsBoolean());
                                } else {
                                    color.setUseThemeColor(false);
                                }
                            } catch (IllegalArgumentException ignored) {
                            }
                        }
                    }
                }

                if (modObj.has("enabled") && modObj.get("enabled").isJsonPrimitive()) {
                    module.setEnabled(modObj.get("enabled").getAsBoolean());
                }
            }

            if (root.has("themeTwoColors") && root.get("themeTwoColors").isJsonPrimitive()) {
                GuiTheme.setTwoColorMode(root.get("themeTwoColors").getAsBoolean());
            } else {
                GuiTheme.setTwoColorMode(GuiTheme.DEFAULT_TWO_COLOR_MODE);
            }

            if (root.has("themeAccent") && root.get("themeAccent").isJsonPrimitive()) {
                try {
                    Color accent = Color.hex(root.get("themeAccent").getAsString());
                    if (root.has("themeSwitch") && root.get("themeSwitch").isJsonPrimitive()) {
                        Color sw = Color.hex(root.get("themeSwitch").getAsString());
                        GuiTheme.setThemeColors(accent, sw);
                    } else {
                        GuiTheme.setCustomAccent(accent);
                    }
                } catch (IllegalArgumentException ignored) {
                    GuiTheme.resetTheme();
                }
            } else {
                GuiTheme.resetTheme();
            }

            if (root.has("hudPositions") && root.get("hudPositions").isJsonObject()) {
                HudDragManager.loadPositions(root.getAsJsonObject("hudPositions"));
            }

            activeConfig = clean;
            writeActiveConfigName(clean);
            dirty = false;
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            loading = false;
        }
    }

    public static synchronized void save() {
        saveAs(activeConfig);
    }

    public static synchronized boolean saveAs(String name) {
        String clean = sanitizeName(name);
        if (clean.isEmpty()) {
            return false;
        }
        Path path = configPath(clean);
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("themeAccent", GuiTheme.targetAccentColor().toHex());
            root.addProperty("themeSwitch", GuiTheme.targetSwitchOnColor().toHex());
            root.addProperty("themeTwoColors", GuiTheme.isTwoColorMode());
            root.add("hudPositions", HudDragManager.savePositions());
            root.add("modules", buildCurrentModulesJson());
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
            activeConfig = clean;
            writeActiveConfigName(clean);
            dirty = false;
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    public static synchronized boolean deleteConfig(String name) {
        String clean = sanitizeName(name);
        if (clean.isEmpty() || DEFAULT_CONFIG.equals(clean)) {
            return false;
        }
        try {
            boolean deleted = Files.deleteIfExists(configPath(clean));
            if (deleted && clean.equals(activeConfig)) {
                activeConfig = DEFAULT_CONFIG;
                writeActiveConfigName(DEFAULT_CONFIG);
                if (Files.exists(configPath(DEFAULT_CONFIG))) {
                    loadConfig(DEFAULT_CONFIG);
                }
            }
            return deleted;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static JsonObject buildCurrentModulesJson() {
        JsonObject modulesJson = new JsonObject();
        for (Module module : ModuleRegister.getModules()) {
            JsonObject modObj = new JsonObject();
            modObj.addProperty("enabled", module.isConfigEnabled());
            modObj.addProperty("holdBind", module.holdBind());
            modObj.addProperty("keyCode", module.keyCode());

            JsonObject settingsObj = new JsonObject();
            for (Setting<?> setting : module.settings()) {
                if (setting instanceof BooleanSetting bool) {
                    settingsObj.addProperty(setting.name(), bool.isEnabled());
                } else if (setting instanceof SliderSetting slider) {
                    settingsObj.addProperty(setting.name(), slider.floatValue());
                } else if (setting instanceof TextSetting text) {
                    settingsObj.addProperty(setting.name(), text.get());
                } else if (setting instanceof ModeSetting mode) {
                    settingsObj.addProperty(setting.name(), mode.get());
                } else if (setting instanceof MultiModeSetting multi) {
                    JsonArray arr = new JsonArray();
                    for (String val : multi.get()) {
                        arr.add(val);
                    }
                    settingsObj.add(setting.name(), arr);
                } else if (setting instanceof ColorSetting color) {
                    settingsObj.addProperty(setting.name(), color.rawGet().toHex());
                    settingsObj.addProperty(setting.name() + "_theme", color.isUseThemeColor());
                }
            }
            modObj.add("settings", settingsObj);
            modulesJson.add(module.name(), modObj);
        }
        return modulesJson;
    }

    private static String readActiveConfigName() {
        Path meta = activeMetaPath();
        if (Files.exists(meta)) {
            try {
                String clean = sanitizeName(Files.readString(meta, StandardCharsets.UTF_8));
                if (!clean.isEmpty()) {
                    return clean;
                }
            } catch (IOException ignored) {
            }
        }
        return DEFAULT_CONFIG;
    }

    private static void writeActiveConfigName(String name) {
        try {
            Files.createDirectories(baseDir());
            Files.writeString(activeMetaPath(), name, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static String sanitizeName(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.strip().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-'
                    || (ch >= 'а' && ch <= 'я') || ch == 'ё') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
