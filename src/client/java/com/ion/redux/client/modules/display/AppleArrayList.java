package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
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
    private static final String TITLE = "ArrayList";
    private static final String STYLE_LIST = "Список";
    private static final String STYLE_SINGLE_LINE = "Одна строка";
    private static final float ROW_HEIGHT = AppleWatermark.ROW1_H;
    private static final float ROW_GAP = 2.0F;
    private static final float TEXT_SIZE = AppleGlass.TEXT_BODY;
    private static final float TEXT_PADDING = AppleWatermark.SINGLE_LINE_PADDING;
    private static final float EDGE_MARGIN = MenuTheme.SPACE_2;

    private static volatile AppleArrayList instance;

    private final ModeSetting style = addSetting(new ModeSetting("Стиль", STYLE_LIST, List.of(STYLE_LIST, STYLE_SINGLE_LINE)));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting showLine = addSetting(new BooleanSetting("Линия сбоку", true)
            .visible(() -> style.is(STYLE_LIST)));
    private final BooleanSetting hideDisplay = addSetting(new BooleanSetting("Скрывать Display", false));

    private final Map<Module, Float> animProgress = new HashMap<>();
    private float bottomEdgeY = EDGE_MARGIN;

    private record Entry(String name, Category category, float progress, float textWidth) {
        Entry(String name, Category category, float progress) {
            this(name, category, progress, AppleGlass.textWidth(name, TEXT_SIZE));
        }
    }

    private record Layout(boolean singleLine, boolean icons, boolean sideLine, float width, float height) {}

    public AppleArrayList() {
        super(TITLE, "Список активных модулей", Category.INTERFACE);
        instance = this;
        setEnabled(true);
    }

    public static float getBottomEdgeY() {
        AppleArrayList mod = instance;
        return mod == null || !mod.isEnabled() ? EDGE_MARGIN : mod.bottomEdgeY;
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) return;

        float dt = AppleGlass.beginFrame();
        List<Entry> entries = new ArrayList<>();
        for (Module mod : ModuleRegister.getModules()) {
            boolean show = mod.isEnabled() && !(hideDisplay.get() && mod.category() == Category.INTERFACE);
            float prev = animProgress.getOrDefault(mod, show ? 1.0F : 0.0F);
            float next = AppleGlass.lerp(prev, show ? 1.0F : 0.0F, show ? 13.0F : 15.0F, dt);
            if (next < 0.01F && !show) next = 0.0F;
            animProgress.put(mod, next);
            if (next > 0.01F) entries.add(new Entry(mod.name(), mod.category(), AppleGlass.easeOutCubic(next)));
        }

        if (entries.isEmpty()) {
            bottomEdgeY = EDGE_MARGIN;
            return;
        }

        entries.sort(Comparator.comparingDouble(Entry::textWidth).reversed());
        Layout layout = layout(entries);
        float screenWidth = DisplayUtil.width();
        float scale = scaleSetting.floatValue();
        float scaledW = layout.width() * scale;
        float scaledH = layout.height() * scale;

        GuiGraphicsExtractor graphics = event.graphics();
        float defaultX = screenWidth - scaledW - EDGE_MARGIN;
        float[] pos = HudDragManager.begin(graphics, "arraylist", TITLE, defaultX, EDGE_MARGIN,
                scaledW, scaledH, AppleGlass.RADIUS_SMALL * scale);
        try {
            boolean left = pos[0] + scaledW * 0.5F < screenWidth * 0.5F;
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                render(graphics, entries, layout, left, 1.0F);
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private Layout layout(List<Entry> entries) {
        boolean singleLine = style.is(STYLE_SINGLE_LINE);
        boolean icons = showIcons.get();
        boolean line = !singleLine && showLine.get();
        float width = 0;
        float height = ROW_HEIGHT;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            float rowWidth = singleLine
                    ? singleLineWidth(entry, icons)
                    : entry.textWidth() + bodyPadding(line) + iconCardWidth(icons);
            width = Math.max(width, rowWidth);
            if (i < entries.size() - 1) height += (ROW_HEIGHT + ROW_GAP) * entry.progress();
        }
        return new Layout(singleLine, icons, line, width, height);
    }

    private static void render(GuiGraphicsExtractor graphics, List<Entry> entries, Layout layout,
                               boolean left, float alpha) {
        if (layout.singleLine()) {
            renderSingleLine(graphics, entries, layout, left, alpha);
            return;
        }

        Color accent = AppleGlass.iconColor();
        float y = 0;
        for (Entry entry : entries) {
            float opacity = entry.progress() * alpha;
            float bodyWidth = entry.textWidth() + bodyPadding(layout.sideLine());
            float iconWidth = iconCardWidth(layout.icons());
            float slide = (1 - entry.progress()) * MenuTheme.SPACE_2;
            float rowX = left ? -slide : layout.width() - bodyWidth - iconWidth + slide;
            float bodyX = left ? rowX + iconWidth : rowX;
            float cy = y + ROW_HEIGHT * 0.5F;

            AppleGlass.drawCard(graphics, bodyX, y, bodyWidth, ROW_HEIGHT, AppleGlass.RADIUS_SMALL, opacity, false);
            float padding = TEXT_PADDING + (layout.sideLine() ? MenuTheme.SPACE_1 : 0);
            Color ink = Color.WHITE.multiplyAlpha(opacity);
            if (left) {
                AppleGlass.drawText(graphics, entry.name(), bodyX + padding, cy, TEXT_SIZE, ink);
            } else {
                AppleGlass.drawTextRight(graphics, entry.name(), bodyX + bodyWidth - padding, cy, TEXT_SIZE, ink);
            }

            if (layout.icons()) {
                float iconX = left ? rowX : bodyX + bodyWidth + ROW_GAP;
                AppleGlass.drawCard(graphics, iconX, y, ROW_HEIGHT, ROW_HEIGHT, AppleGlass.RADIUS_SMALL, opacity, false);
                drawIcon(graphics, entry, iconX + (ROW_HEIGHT - AppleGlass.ICON_BOX) * 0.5F, cy, accent.multiplyAlpha(opacity));
            }
            if (layout.sideLine()) {
                float barX = left ? bodyX + TEXT_PADDING : bodyX + bodyWidth - TEXT_PADDING - 1.5F;
                Render2DUtils.drawRoundedRect(graphics, barX, cy - 3.0F, 1.5F, 6.0F, 0.75F,
                        accent.multiplyAlpha(opacity * 0.88F));
            }
            y += (ROW_HEIGHT + ROW_GAP) * entry.progress();
        }
    }

    private static void renderSingleLine(GuiGraphicsExtractor graphics, List<Entry> entries, Layout layout,
                                         boolean left, float alpha) {
        float y = 0;
        float iconWidth = inlineIconWidth(layout.icons());
        Color accent = AppleGlass.iconColor();
        for (Entry entry : entries) {
            float opacity = alpha * entry.progress();
            float width = singleLineWidth(entry, layout.icons());
            float slide = (1 - entry.progress()) * MenuTheme.SPACE_2;
            float x = left ? -slide : layout.width() - width + slide;
            float cy = y + ROW_HEIGHT * 0.5F;
            float contentX = x + TEXT_PADDING;
            AppleGlass.drawCard(graphics, x, y, width, ROW_HEIGHT, AppleGlass.RADIUS_SMALL, opacity, false);

            float textX = left ? contentX + iconWidth : contentX;
            AppleGlass.drawText(graphics, entry.name(), textX, cy, TEXT_SIZE,
                    Color.WHITE.multiplyAlpha(opacity));
            if (layout.icons()) {
                float separatorX = left ? contentX + AppleGlass.ICON_BOX : textX + entry.textWidth();
                float iconX = left ? contentX : separatorX + MenuTheme.SPACE_2;
                Render2DUtils.drawCircle(graphics, separatorX + MenuTheme.SPACE_1, cy, 1.0F,
                        AppleGlass.textMuted().multiplyAlpha(opacity));
                drawIcon(graphics, entry, iconX, cy, accent.multiplyAlpha(opacity));
            }
            y += (ROW_HEIGHT + ROW_GAP) * entry.progress();
        }
    }

    private static float singleLineWidth(Entry entry, boolean icons) {
        return entry.textWidth() + 2 * TEXT_PADDING + inlineIconWidth(icons);
    }

    private static void drawIcon(GuiGraphicsExtractor graphics, Entry entry, float x, float y, Color color) {
        String glyph = switch (entry.category()) {
            case COMBAT -> MenuIcons.SPARKLES;
            case PLAYER, WORLD, MISC -> MenuIcons.CUBE;
            case INTERFACE -> MenuIcons.LAYERS_LINE;
        };
        AppleGlass.drawIcon(graphics, Fonts.ICONS2, glyph, x, y, color);
    }

    private static float bodyPadding(boolean line) {
        return 2 * TEXT_PADDING + (line ? MenuTheme.SPACE_1 : 0);
    }

    private static float iconCardWidth(boolean icons) {
        return icons ? ROW_HEIGHT + ROW_GAP : 0;
    }

    private static float inlineIconWidth(boolean icons) {
        return icons ? AppleGlass.ICON_BOX + MenuTheme.SPACE_2 : 0;
    }

    @Override
    public float previewHeight() {
        return 58.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        List<Entry> sample = new ArrayList<>(4);
        sample.add(new Entry("AttackParticles", Category.COMBAT, 1.0F));
        sample.add(new Entry("Trails", Category.PLAYER, 1.0F));
        sample.add(new Entry("Sprint", Category.PLAYER, 1.0F));
        if (!hideDisplay.get()) sample.add(new Entry("HUD", Category.INTERFACE, 1.0F));
        sample.sort(Comparator.comparingDouble(Entry::textWidth).reversed());

        Layout layout = layout(sample);
        float[] bounds = HudDragManager.getBounds("arraylist");
        boolean left = bounds != null && bounds[0] + bounds[2] * 0.5F < DisplayUtil.width() * 0.5F;
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, layout.width(), layout.height(), 6.0F, 0.92F, () ->
                render(graphics, sample, layout, left, alpha));
    }
}
