package com.ion.redux.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class MarkerTextures {
    public static final List<String> OPTIONS = List.of("Маркер 1", "Маркер 2", "Маркер 3", "Маркер 4");
    private static final String DIRECTORY = "/assets/redux/textures/World_render/TargetESP/";
    private static final List<String> FILES = List.of("target.png", "target2.png", "target3.png", "target4.png");

    private MarkerTextures() {}

    public static List<String> withDefault(String label) {
        var choices = new ArrayList<String>(OPTIONS.size() + 1);
        choices.add(label);
        choices.addAll(OPTIONS);
        return choices;
    }

    public static @Nullable Identifier resolve(String selection) {
        int index = OPTIONS.indexOf(selection);
        if (index < 0) return null;
        return Render3DUtils.resolveAssetTexture("targetesp_marker_" + (index + 1), DIRECTORY + FILES.get(index));
    }
}
