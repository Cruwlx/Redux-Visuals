package com.ion.redux.client.render.text.font;

import com.ion.redux.client.render.text.TextLayout;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;

public final class Fonts {
    private static final String NAMESPACE = "redux";
    private static final String DIRECTORY = "fonts/";
    private static final Map<String, MsdfFont> REGISTRY = new LinkedHashMap<>();

    public static final MsdfFont MEDIUM = register("medium");
    public static final MsdfFont MANROPE_MEDIUM = register("manrope-medium");
    public static final MsdfFont ICONS = register("icons");
    public static final MsdfFont ICONS2 = register("icons2");
    public static final MsdfFont ICONS3 = register("icons3");
    public static final MsdfFont REDUX_ICON = register("redux_icon");
    public static final MsdfFont DESIGN_ICONS = register("design_icons");

    private static MsdfFont defaultFont = MEDIUM;

    private Fonts() {
    }

    public static void init() {
    }

    public static MsdfFont register(String name) {
        return register(name, DIRECTORY + name);
    }

    public static MsdfFont register(String name, String path) {
        return REGISTRY.computeIfAbsent(name, key -> new MsdfFont(key, id(path + ".json"), id(path + ".png")));
    }

    public static MsdfFont get(String name) {
        MsdfFont font = REGISTRY.get(name);
        if (font == null) {
            throw new IllegalArgumentException("Unknown font: " + name);
        }
        return font;
    }

    public static boolean has(String name) {
        return REGISTRY.containsKey(name);
    }

    public static Collection<MsdfFont> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static MsdfFont defaultFont() {
        return defaultFont;
    }

    public static void defaultFont(MsdfFont font) {
        defaultFont = font;
    }

    public static void reload() {
        REGISTRY.values().forEach(MsdfFont::reload);
        TextLayout.clear();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }
}
