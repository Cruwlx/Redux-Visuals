package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleArrayList extends Module {
    private static volatile AppleArrayList instance;

    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting hideDisplay = addSetting(new BooleanSetting("Скрывать Display", false));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    private final Map<Module, Float> animProgress = new HashMap<>();
    private float bottomEdgeY = 8.0F;

    public AppleArrayList() {
        super("ArrayList", "Список активных модулей в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static float getBottomEdgeY() {
        AppleArrayList mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return 8.0F;
        }
        return mod.bottomEdgeY;
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        float rowH = 14.0F;
        float rowGap = 2.0F;
        float rowRadius = AppleGlass.RADIUS_SMALL;
        boolean icons = showIcons.get();
        boolean frost = strongFrost.get();

        List<Module> active = new ArrayList<>();
        for (Module mod : ModuleRegister.getModules()) {
            boolean show = mod.isEnabled() && !(hideDisplay.get() && mod.category() == Category.DISPLAY);
            float prev = animProgress.getOrDefault(mod, show ? 1.0F : 0.0F);
            float next = AppleGlass.lerp(prev, show ? 1.0F : 0.0F, show ? 13.0F : 15.0F, dt);
            if (next < 0.01F && !show) {
                next = 0.0F;
            }
            animProgress.put(mod, next);
            if (next > 0.01F) {
                active.add(mod);
            }
        }

        active.sort(Comparator.comparingDouble((Module m) -> AppleGlass.textWidth(m.name(), AppleGlass.TEXT_BODY)).reversed());
        if (active.isEmpty()) {
            bottomEdgeY = 8.0F;
            return;
        }

        float maxRowW = 0.0F;
        float totalH = 0.0F;
        for (Module mod : active) {
            float eased = AppleGlass.easeOutCubic(animProgress.getOrDefault(mod, 0.0F));
            float rowW = rowWidth(mod.name(), icons);
            if (rowW > maxRowW) {
                maxRowW = rowW;
            }
            totalH += (rowH + rowGap) * eased;
        }
        totalH = Math.max(rowH, totalH - rowGap);

        float defaultX = DisplayUtil.width() - maxRowW - 8.0F;
        float[] pos = HudDragManager.begin(graphics, "arraylist", "ArrayList", defaultX, 8.0F, maxRowW, totalH, rowRadius);
        try {
            float rightX = pos[0] + maxRowW;
            float y = pos[1];
            Color sync = AppleGlass.iconColor();

            for (Module mod : active) {
                float eased = AppleGlass.easeOutCubic(animProgress.getOrDefault(mod, 0.0F));
                String name = mod.name();
                float chipW = rowWidth(name, icons);
                float px = rightX - chipW + (1.0F - eased) * 8.0F;
                float cy = y + rowH * 0.5F;

                AppleGlass.drawPill(graphics, px, y, chipW, rowH, rowRadius, eased, frost);

                float cursorX = px + 6.0F;
                if (icons) {
                    String iconGlyph = switch (mod.category()) {
                        case EFFECTS -> AppleGlass.ICON_SPARKLES;
                        case DISPLAY -> AppleGlass.ICON_LAYERS;
                        case OTHER -> AppleGlass.ICON_CUBE;
                    };
                    AppleGlass.drawIcon(graphics, Fonts.ICONS2, iconGlyph, cursorX, cy, sync.multiplyAlpha(eased));
                    cursorX += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
                }

                AppleGlass.drawText(graphics, name, cursorX, cy, AppleGlass.TEXT_BODY,
                        AppleGlass.TEXT_PRIMARY.multiplyAlpha(eased));

                Render2DUtils.drawRoundedRect(graphics, px + chipW - 5.5F, cy - 3.0F, 1.5F, 6.0F, 0.75F,
                        sync.multiplyAlpha(eased * 0.88F));

                y += (rowH + rowGap) * eased;
            }
            bottomEdgeY = pos[1] + totalH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static float rowWidth(String name, boolean icons) {
        return 6.0F + (icons ? AppleGlass.ICON_BOX + AppleGlass.GAP_INNER : 0.0F)
                + AppleGlass.textWidth(name, AppleGlass.TEXT_BODY) + 10.0F;
    }
}
