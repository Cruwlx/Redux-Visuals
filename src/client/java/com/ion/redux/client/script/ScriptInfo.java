package com.ion.redux.client.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class ScriptInfo {
    private final String id;
    private final Path path;
    private String name;
    private String description;
    private String author;
    private boolean enabled;
    private boolean loaded;
    private @Nullable String error;
    private String code;
    private long lastModified;

    private final List<Setting<?>> settings = new ArrayList<>();
    private JsonObject savedSettings = new JsonObject();
    private int settingsVersion;

    public ScriptInfo(String id, Path path, String name, String description, String author, String code, long lastModified) {
        this.id = id;
        this.path = path;
        this.name = name;
        this.description = description;
        this.author = author;
        this.code = code;
        this.lastModified = lastModified;
    }

    public String id() {
        return id;
    }

    public Path path() {
        return path;
    }

    public String fileName() {
        return path.getFileName().toString();
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = (name == null || name.isBlank()) ? id : name.strip();
    }

    public String description() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description.strip();
    }

    public String author() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author == null ? "" : author.strip();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLoaded() {
        return loaded;
    }

    public void setLoaded(boolean loaded) {
        this.loaded = loaded;
    }

    public @Nullable String error() {
        return error;
    }

    public void setError(@Nullable String error) {
        this.error = error;
    }

    public String code() {
        return code;
    }

    public void setCode(String code) {
        this.code = code == null ? "" : code;
    }

    public long lastModified() {
        return lastModified;
    }

    public void setLastModified(long lastModified) {
        this.lastModified = lastModified;
    }

    public List<Setting<?>> settings() {
        return Collections.unmodifiableList(settings);
    }

    public boolean hasSettings() {
        return !settings.isEmpty();
    }

    public int settingsVersion() {
        return settingsVersion;
    }

    public void setSavedSettings(@Nullable JsonObject saved) {
        this.savedSettings = saved != null ? saved.deepCopy() : new JsonObject();
        applySavedValuesToCurrentSettings();
    }

    public void applySettingsSchema(@Nullable JsonArray schema) {
        // Capture current live values before rebuilding
        if (!settings.isEmpty()) {
            this.savedSettings = serializeSettingValues();
        }
        settings.clear();
        if (schema != null) {
            for (JsonElement el : schema) {
                if (!el.isJsonObject()) {
                    continue;
                }
                Setting<?> created = buildSetting(el.getAsJsonObject());
                if (created != null) {
                    settings.add(created);
                }
            }
        }
        applySavedValuesToCurrentSettings();
        settingsVersion++;
    }

    public JsonObject serializeSettingValues() {
        JsonObject obj = new JsonObject();
        for (Setting<?> setting : settings) {
            if (setting instanceof BooleanSetting bool) {
                obj.addProperty(setting.name(), bool.isEnabled());
            } else if (setting instanceof SliderSetting slider) {
                obj.addProperty(setting.name(), slider.floatValue());
            } else if (setting instanceof ModeSetting mode) {
                obj.addProperty(setting.name(), mode.get());
            } else if (setting instanceof MultiModeSetting multi) {
                JsonArray arr = new JsonArray();
                for (String val : multi.get()) {
                    arr.add(val);
                }
                obj.add(setting.name(), arr);
            } else if (setting instanceof ColorSetting color) {
                obj.addProperty(setting.name(), color.rawGet().toHex());
                obj.addProperty(setting.name() + "_theme", color.isUseThemeColor());
            }
        }
        return obj;
    }

    public JsonObject toRuntimeSettingsJson() {
        JsonObject obj = new JsonObject();
        for (Setting<?> setting : settings) {
            if (setting instanceof BooleanSetting bool) {
                obj.addProperty(setting.name(), bool.isEnabled());
            } else if (setting instanceof SliderSetting slider) {
                obj.addProperty(setting.name(), slider.floatValue());
            } else if (setting instanceof ModeSetting mode) {
                obj.addProperty(setting.name(), mode.get());
            } else if (setting instanceof MultiModeSetting multi) {
                JsonArray arr = new JsonArray();
                for (String val : multi.get()) {
                    arr.add(val);
                }
                obj.add(setting.name(), arr);
            } else if (setting instanceof ColorSetting color) {
                obj.addProperty(setting.name(), color.get().argb());
            }
        }
        return obj;
    }

    private void applySavedValuesToCurrentSettings() {
        if (savedSettings == null || savedSettings.isEmpty() || settings.isEmpty()) {
            return;
        }
        for (Setting<?> setting : settings) {
            if (!savedSettings.has(setting.name())) {
                continue;
            }
            JsonElement val = savedSettings.get(setting.name());
            try {
                if (setting instanceof BooleanSetting bool && val.isJsonPrimitive()) {
                    bool.set(val.getAsBoolean());
                } else if (setting instanceof SliderSetting slider && val.isJsonPrimitive()) {
                    slider.set(val.getAsFloat());
                } else if (setting instanceof ModeSetting mode && val.isJsonPrimitive()) {
                    mode.set(val.getAsString());
                } else if (setting instanceof MultiModeSetting multi && val.isJsonArray()) {
                    List<String> enabled = new ArrayList<>();
                    for (JsonElement el : val.getAsJsonArray()) {
                        if (el.isJsonPrimitive()) {
                            enabled.add(el.getAsString());
                        }
                    }
                    multi.setValues(enabled);
                } else if (setting instanceof ColorSetting color && val.isJsonPrimitive()) {
                    if (val.getAsJsonPrimitive().isString()) {
                        color.set(Color.hex(val.getAsString()));
                    } else if (val.getAsJsonPrimitive().isNumber()) {
                        color.set(Color.of(val.getAsInt()));
                    }
                    String themeKey = setting.name() + "_theme";
                    if (savedSettings.has(themeKey) && savedSettings.get(themeKey).isJsonPrimitive()) {
                        color.setUseThemeColor(savedSettings.get(themeKey).getAsBoolean());
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static @Nullable Setting<?> buildSetting(JsonObject obj) {
        if (!obj.has("type") || !obj.has("name")) {
            return null;
        }
        String type = obj.get("type").getAsString();
        String name = obj.get("name").getAsString().strip();
        if (name.isEmpty()) {
            return null;
        }
        try {
            return switch (type) {
                case "bool" -> new BooleanSetting(name, obj.has("default") && obj.get("default").getAsBoolean());
                case "slider" -> {
                    float min = obj.has("min") ? obj.get("min").getAsFloat() : 0.0F;
                    float max = obj.has("max") ? obj.get("max").getAsFloat() : min + 1.0F;
                    float def = obj.has("default") ? obj.get("default").getAsFloat() : min;
                    float step = obj.has("step") ? obj.get("step").getAsFloat() : 0.1F;
                    String suffix = obj.has("suffix") ? obj.get("suffix").getAsString() : "";
                    yield new SliderSetting(name, def, min, max, step, suffix);
                }
                case "mode" -> {
                    List<String> modes = new ArrayList<>();
                    if (obj.has("modes") && obj.get("modes").isJsonArray()) {
                        for (JsonElement el : obj.getAsJsonArray("modes")) {
                            if (el.isJsonPrimitive()) {
                                modes.add(el.getAsString());
                            }
                        }
                    }
                    if (modes.isEmpty()) {
                        yield null;
                    }
                    String def = obj.has("default") ? obj.get("default").getAsString() : modes.get(0);
                    yield new ModeSetting(name, def, modes);
                }
                case "multi" -> {
                    List<String> modes = new ArrayList<>();
                    if (obj.has("modes") && obj.get("modes").isJsonArray()) {
                        for (JsonElement el : obj.getAsJsonArray("modes")) {
                            if (el.isJsonPrimitive()) {
                                modes.add(el.getAsString());
                            }
                        }
                    }
                    if (modes.isEmpty()) {
                        yield null;
                    }
                    List<String> defaults = new ArrayList<>();
                    if (obj.has("defaults") && obj.get("defaults").isJsonArray()) {
                        for (JsonElement el : obj.getAsJsonArray("defaults")) {
                            if (el.isJsonPrimitive()) {
                                defaults.add(el.getAsString());
                            }
                        }
                    }
                    yield new MultiModeSetting(name, modes, defaults);
                }
                case "color" -> {
                    int argb = obj.has("default") ? obj.get("default").getAsInt() : 0xFF5C76FF;
                    boolean useTheme = !obj.has("use_theme") || obj.get("use_theme").getAsBoolean();
                    ColorSetting cs = new ColorSetting(name, Color.of(argb));
                    cs.setUseThemeColor(useTheme);
                    yield cs;
                }
                case "group" -> new GroupSetting(name);
                default -> null;
            };
        } catch (Exception e) {
            return null;
        }
    }

    public void parseHeaderMetadata() {
        String parsedName = null;
        String parsedDesc = null;
        String parsedAuthor = null;

        String[] lines = code.split("\\r?\\n");
        int limit = Math.min(lines.length, 32);
        for (int i = 0; i < limit; i++) {
            String trimmed = lines[i].strip();
            if (trimmed.startsWith("# @name ")) {
                parsedName = trimmed.substring(8).strip();
            } else if (trimmed.startsWith("# @desc ")) {
                parsedDesc = trimmed.substring(8).strip();
            } else if (trimmed.startsWith("# @description ")) {
                parsedDesc = trimmed.substring(15).strip();
            } else if (trimmed.startsWith("# @author ")) {
                parsedAuthor = trimmed.substring(10).strip();
            } else if (trimmed.startsWith("NAME") && trimmed.contains("=")) {
                String v = extractQuotedString(trimmed.substring(trimmed.indexOf('=') + 1));
                if (v != null && parsedName == null) {
                    parsedName = v;
                }
            } else if (trimmed.startsWith("DESCRIPTION") && trimmed.contains("=")) {
                String v = extractQuotedString(trimmed.substring(trimmed.indexOf('=') + 1));
                if (v != null && parsedDesc == null) {
                    parsedDesc = v;
                }
            } else if (trimmed.startsWith("AUTHOR") && trimmed.contains("=")) {
                String v = extractQuotedString(trimmed.substring(trimmed.indexOf('=') + 1));
                if (v != null && parsedAuthor == null) {
                    parsedAuthor = v;
                }
            }
        }

        if (parsedName != null && !parsedName.isBlank()) {
            this.name = parsedName;
        } else if (this.name == null || this.name.isBlank()) {
            this.name = id;
        }
        if (parsedDesc != null) {
            this.description = parsedDesc;
        }
        if (parsedAuthor != null) {
            this.author = parsedAuthor;
        }
    }

    private static @Nullable String extractQuotedString(String raw) {
        String s = raw.strip();
        if (s.length() >= 2) {
            char first = s.charAt(0);
            char last = s.charAt(s.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return s.substring(1, s.length() - 1);
            }
        }
        return null;
    }
}
