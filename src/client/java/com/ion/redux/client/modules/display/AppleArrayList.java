package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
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

public class AppleArrayList extends Module implements HudPreviewable {


    private static volatile AppleArrayList instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final SliderSetting rounding = addSetting(new SliderSetting("Скругление", 6.0F, 0.0F, 7.0F, 0.5F));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting showLine = addSetting(new BooleanSetting("Линия сбоку", true));
    private final BooleanSetting hideDisplay = addSetting(new BooleanSetting("Скрывать Display", false));

    private final Map<Module, Float> animProgress = new HashMap<>();
    private float bottomEdgeY = 8.0F;

    private record Entry(String name, Category category, float progress, float width) {}

    public AppleArrayList() {
        super("ArrayList", "Список активных модулей", Category.INTERFACE);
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

        boolean icons = showIcons.get();
        boolean line = showLine.get();
        float scale = scaleSetting.floatValue();
        float rowRadius = rounding.floatValue();

        List<Module> active = new ArrayList<>();
        for (Module mod : ModuleRegister.getModules()) {
            boolean show = mod.isEnabled() && !(hideDisplay.get() && mod.category() == Category.INTERFACE);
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

        List<Entry> entries = new ArrayList<>(active.size());
        for (Module mod : active) {
            float eased = AppleGlass.easeOutCubic(animProgress.getOrDefault(mod, 0.0F));
            String name = mod.name();
            entries.add(new Entry(name, mod.category(), eased, Math.round(rowWidth(name, icons, line))));
        }

        float rowH = 18.0F;
        float rowGap = 2.0F;
        float maxRowW = computeMaxWidth(entries);
        float totalH = computeTotalHeight(entries, rowH, rowGap);
        float scaledW = maxRowW * scale;
        float scaledH = totalH * scale;

        float defaultX = DisplayUtil.width() - scaledW - 8.0F;
        float[] pos = HudDragManager.begin(graphics, "arraylist", "ArrayList", defaultX, 8.0F, scaledW, scaledH, rowRadius * scale);
        try {
            boolean leftAlign = (pos[0] + scaledW * 0.5F) < (DisplayUtil.width() * 0.5F);
            float anchorX = leftAlign ? 0.0F : maxRowW;
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                renderEntries(graphics, entries, anchorX, 0.0F, rowH, rowGap, rowRadius,
                        icons, line, leftAlign, 1.0F);
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderEntries(GuiGraphicsExtractor graphics, List<Entry> entries,
                               float anchorX, float startY,
                               float rowH, float rowGap, float rowRadius,
                               boolean icons, boolean line, boolean leftAlign, float globalAlpha) {
        if (entries.isEmpty()) {
            return;
        }
        Color sync = AppleGlass.iconColor();
        float y = startY;
        for (Entry e : entries) {
            float a = e.progress() * globalAlpha;
            float chipW = e.width();
            float px = leftAlign
                    ? (anchorX - (1.0F - e.progress()) * 8.0F)
                    : (anchorX - chipW + (1.0F - e.progress()) * 8.0F);
            float cy = y + rowH * 0.5F;

            float bodyX = px;
            if (icons) {
                AppleGlass.drawCard(graphics, px, y, rowH, rowH, rowRadius, a, false);
                String glyph = switch (e.category()) {
                    case COMBAT -> AppleGlass.ICON_SPARKLES;
                    case PLAYER, WORLD, MISC -> AppleGlass.ICON_CUBE;
                    case INTERFACE -> AppleGlass.ICON_LAYERS;
                };
                AppleGlass.drawIcon(graphics, Fonts.ICONS2, glyph,
                        px + (rowH - AppleGlass.ICON_BOX) / 2, cy, sync.multiplyAlpha(a));
                bodyX += rowH + rowGap;
            }
            AppleGlass.drawCard(graphics, bodyX, y, chipW - (bodyX - px), rowH, rowRadius, a, false);
            float textX = bodyX + (leftAlign && line ? 10 : 6);
            AppleGlass.drawText(graphics, e.name(), textX, cy, AppleGlass.TEXT_BODY,
                    AppleGlass.textPrimary().multiplyAlpha(a));
            if (line) {
                float barX = leftAlign ? bodyX + 4 : px + chipW - 5.5F;
                Render2DUtils.drawRoundedRect(graphics, barX, cy - 3.0F, 1.5F, 6.0F, 0.75F,
                        sync.multiplyAlpha(a * 0.88F));
            }

            y += (rowH + rowGap) * e.progress();
        }
    }


    private static float computeMaxWidth(List<Entry> entries) {
        float maxW = 0.0F;
        for (Entry e : entries) {
            if (e.width() > maxW) {
                maxW = e.width();
            }
        }
        return maxW;
    }

    private static float computeTotalHeight(List<Entry> entries, float rowH, float rowGap) {
        float totalH = 0.0F;
        for (Entry e : entries) {
            totalH += (rowH + rowGap) * e.progress();
        }
        return Math.max(rowH, totalH - rowGap);
    }

    private static float rowWidth(String name, boolean icons, boolean line) {
        return 6.0F + (icons ? 20.0F : 0.0F)
                + AppleGlass.textWidth(name, AppleGlass.TEXT_BODY) + (line ? 10.0F : 6.0F);
    }

    @Override
    public float previewHeight() {
        return 58.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        boolean icons = showIcons.get();
        boolean line = showLine.get();
        float rowRadius = rounding.floatValue();

        List<Entry> sample = new ArrayList<>(4);
        sample.add(new Entry("AttackParticles", Category.COMBAT, 1.0F, Math.round(rowWidth("AttackParticles", icons, line))));
        sample.add(new Entry("Trails", Category.PLAYER, 1.0F, Math.round(rowWidth("Trails", icons, line))));
        sample.add(new Entry("Sprint", Category.PLAYER, 1.0F, Math.round(rowWidth("Sprint", icons, line))));
        if (!hideDisplay.get()) {
            sample.add(new Entry("HUD", Category.INTERFACE, 1.0F, Math.round(rowWidth("HUD", icons, line))));
        }
        sample.sort(Comparator.comparingDouble(Entry::width).reversed());

        float rowH = 18.0F;
        float rowGap = 2.0F;
        float maxRowW = computeMaxWidth(sample);
        float totalH = computeTotalHeight(sample, rowH, rowGap);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, maxRowW, totalH, 6.0F, 0.92F, () ->
                renderEntries(graphics, sample, maxRowW, 0.0F, rowH, rowGap,
                        rowRadius, icons, line, false, alpha));
    }
}
