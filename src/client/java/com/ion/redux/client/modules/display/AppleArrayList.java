package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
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
    public static final String MODE_SEPARATE = "Раздельно";
    public static final String MODE_TOGETHER = "Вместе";

    private static final Color GLASS_TL = Color.rgba(26, 28, 34, 80);
    private static final Color GLASS_BR = Color.rgba(16, 18, 22, 96);
    private static final Color RIM_TL = Color.rgba(242, 246, 255, 132);
    private static final Color RIM_TR = Color.rgba(224, 232, 248, 92);
    private static final Color RIM_BL = Color.rgba(224, 232, 248, 86);
    private static final Color RIM_BR = Color.rgba(216, 224, 242, 68);
    private static final float RIM_THICKNESS = 1.0F;

    private static volatile AppleArrayList instance;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_SEPARATE,
            List.of(MODE_SEPARATE, MODE_TOGETHER)
    ));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final SliderSetting rounding = addSetting(new SliderSetting("Скругление", 6.0F, 0.0F, 7.0F, 0.5F));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting showLine = addSetting(new BooleanSetting("Линия сбоку", true));
    private final BooleanSetting hideDisplay = addSetting(new BooleanSetting("Скрывать Display", false));

    private final Map<Module, Float> animProgress = new HashMap<>();
    private float bottomEdgeY = 8.0F;

    private record Entry(String name, Category category, float progress, float width) {}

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

        boolean icons = showIcons.get();
        boolean line = showLine.get();
        boolean merged = mode.is(MODE_TOGETHER);
        float scale = scaleSetting.floatValue();
        float rowRadius = rounding.floatValue();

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

        List<Entry> entries = new ArrayList<>(active.size());
        for (Module mod : active) {
            float eased = AppleGlass.easeOutCubic(animProgress.getOrDefault(mod, 0.0F));
            String name = mod.name();
            entries.add(new Entry(name, mod.category(), eased, Math.round(rowWidth(name, icons, line))));
        }

        float rowH = 14.0F;
        float rowGap = merged ? 0.0F : 2.0F;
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
                        icons, line, merged, leftAlign, 1.0F);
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
                               boolean icons, boolean line, boolean merged, boolean leftAlign, float globalAlpha) {
        if (entries.isEmpty()) {
            return;
        }
        Color sync = AppleGlass.iconColor();
        int count = entries.size();

        if (merged && count > 1) {
            float[] ys = new float[count];
            float[] hs = new float[count];
            float[] xs = new float[count];
            float[] ws = new float[count];
            int[] edgeY = new int[count + 1];

            float cursorY = startY;
            for (int i = 0; i < count; i++) {
                Entry e = entries.get(i);
                float nextY = cursorY + rowH * e.progress();
                ys[i] = Math.round(cursorY);
                int roundedNextY = Math.round(nextY);
                hs[i] = Math.max(0.0F, roundedNextY - ys[i]);
                ws[i] = Math.round(e.width());
                float rawX = leftAlign
                        ? (anchorX - (1.0F - e.progress()) * 8.0F)
                        : (anchorX - ws[i] + (1.0F - e.progress()) * 8.0F);
                xs[i] = Math.round(rawX);
                edgeY[i] = i == 0 ? (int) Math.floor(ys[i] - 3.0F) : (int) ys[i];
                cursorY = nextY;
            }
            edgeY[count] = (int) Math.ceil(ys[count - 1] + hs[count - 1] + 3.0F);
            float fullH = Math.max(1.0F, (ys[count - 1] + hs[count - 1]) - ys[0]);

            boolean normal = AppleStyle.isNormal();
            Color shadowClr = normal ? GuiTheme.SHADOW_COLOR : AppleGlass.SHADOW_SOFT;

            // Pass 1: drop shadows behind the entire merged silhouette
            for (int i = 0; i < count; i++) {
                Entry e = entries.get(i);
                float a = e.progress() * globalAlpha;
                if (a <= 0.01F || hs[i] <= 0.01F) {
                    continue;
                }
                float[] r = rowRadii(i, count, xs, ws, rowRadius, leftAlign);
                Render2DUtils.shadow(xs[i], ys[i] + 1.5F, ws[i], hs[i])
                        .radius(r[0], r[1], r[2], r[3])
                        .blur(8.0F)
                        .color(shadowClr.multiplyAlpha(a * 0.72F))
                        .render(graphics);
            }

            // Pass 2: seamless merged blur fill with rounded outer corners on every step
            int blurStrength = normal ? 4 : 2;
            for (int i = 0; i < count; i++) {
                Entry e = entries.get(i);
                float a = e.progress() * globalAlpha;
                if (a <= 0.01F || hs[i] <= 0.01F) {
                    continue;
                }
                float[] r = rowRadii(i, count, xs, ws, rowRadius, leftAlign);
                if (normal) {
                    Render2DUtils.blur(xs[i], ys[i], ws[i], hs[i])
                            .radius(r[0], r[1], r[2], r[3])
                            .type(BlurType.KAWASE)
                            .strength(blurStrength)
                            .tint(GuiTheme.WINDOW_COLOR)
                            .alpha(a)
                            .render(graphics);
                } else {
                    float t0 = Math.clamp((ys[i] - ys[0]) / fullH, 0.0F, 1.0F);
                    float t1 = Math.clamp((ys[i] + hs[i] - ys[0]) / fullH, 0.0F, 1.0F);
                    Color rowTop = GLASS_TL.lerp(GLASS_BR, t0);
                    Color rowBot = GLASS_TL.lerp(GLASS_BR, t1);
                    Render2DUtils.blur(xs[i], ys[i], ws[i], hs[i])
                            .radius(r[0], r[1], r[2], r[3])
                            .type(BlurType.KAWASE)
                            .strength(blurStrength)
                            .verticalGradient(rowTop, rowBot)
                            .alpha(a)
                            .render(graphics);
                }
            }

            // Pass 3: pixel-locked continuous Liquid Glass rim outline (zero corner gaps/artifacts)
            if (!normal) {
                for (int i = 0; i < count; i++) {
                    Entry e = entries.get(i);
                    float a = e.progress() * globalAlpha;
                    if (a <= 0.01F || hs[i] <= 0.01F) {
                        continue;
                    }
                    boolean first = i == 0;
                    boolean last = i == count - 1;
                    float[] r = rowRadii(i, count, xs, ws, rowRadius, leftAlign);
                    float topExt = first ? 0.0F : 10.0F;
                    float botExt = last ? 0.0F : 10.0F;
                    float t0 = Math.clamp((ys[i] - ys[0]) / fullH, 0.0F, 1.0F);
                    float t1 = Math.clamp((ys[i] + hs[i] - ys[0]) / fullH, 0.0F, 1.0F);
                    Color cTL = RIM_TL.lerp(RIM_BL, t0);
                    Color cTR = RIM_TR.lerp(RIM_BR, t0);
                    Color cBR = RIM_TR.lerp(RIM_BR, t1);
                    Color cBL = RIM_TL.lerp(RIM_BL, t1);

                    int sx0 = (int) xs[i] - 2;
                    int sx1 = (int) (xs[i] + ws[i]) + 2;
                    float prevStep = first ? 0.0F : (leftAlign
                            ? ((xs[i - 1] + ws[i - 1]) - (xs[i] + ws[i]))
                            : (xs[i] - xs[i - 1]));
                    // When the row above is wider, start this row's vertical edge 1px higher so
                    // it meets the shelf bottom right at the exact inner corner pixel (zero hole).
                    int sy0 = edgeY[i];
                    int sy0Step = (!first && prevStep >= 1.0F) ? (edgeY[i] - 1) : edgeY[i];
                    int sy1 = edgeY[i + 1];

                    float stepW = last ? 0.0F : (leftAlign
                            ? ((xs[i] + ws[i]) - (xs[i + 1] + ws[i + 1]))
                            : (xs[i + 1] - xs[i]));

                    if (!last && stepW >= 1.0F) {
                        int splitX = (int) (leftAlign ? (xs[i + 1] + ws[i + 1]) : xs[i + 1]);
                        if (leftAlign) {
                            renderScissoredOutline(graphics, sx0, sy0, splitX, sy1,
                                    xs[i], ys[i] - topExt, ws[i], hs[i] + topExt + botExt,
                                    r[0], r[1], 0.0F, 0.0F, cTL, cTR, cBR, cBL, a);
                            renderScissoredOutline(graphics, splitX, sy0Step, sx1, sy1,
                                    xs[i], ys[i] - topExt, ws[i], hs[i] + topExt,
                                    r[0], r[1], r[2], 0.0F, cTL, cTR, cBR, cBL, a);
                        } else {
                            renderScissoredOutline(graphics, sx0, sy0Step, splitX, sy1,
                                    xs[i], ys[i] - topExt, ws[i], hs[i] + topExt,
                                    r[0], r[1], 0.0F, r[3], cTL, cTR, cBR, cBL, a);
                            renderScissoredOutline(graphics, splitX, sy0, sx1, sy1,
                                    xs[i], ys[i] - topExt, ws[i], hs[i] + topExt + botExt,
                                    r[0], r[1], 0.0F, 0.0F, cTL, cTR, cBR, cBL, a);
                        }
                    } else {
                        renderScissoredOutline(graphics, sx0, sy0Step, sx1, sy1,
                                xs[i], ys[i] - topExt, ws[i], hs[i] + topExt + botExt,
                                r[0], r[1], r[2], r[3], cTL, cTR, cBR, cBL, a);
                    }
                }
            }

            // Pass 4: text, icons, and optional continuous vertical accent bar
            for (int i = 0; i < count; i++) {
                Entry e = entries.get(i);
                float a = e.progress() * globalAlpha;
                if (a <= 0.01F || hs[i] <= 0.01F) {
                    continue;
                }
                boolean first = i == 0;
                boolean last = i == count - 1;
                float px = xs[i];
                float y = ys[i];
                float drawH = hs[i];
                float cy = y + drawH * 0.5F;

                drawRowContent(graphics, e, px, cy, icons, line, leftAlign, sync, a);

                if (line) {
                    float barTop = first ? y + 3.0F : y;
                    float barBot = last ? y + drawH - 3.0F : y + drawH;
                    float barH = Math.max(0.0F, barBot - barTop);
                    float barRTop = first ? 0.75F : 0.0F;
                    float barRBot = last ? 0.75F : 0.0F;
                    float barX = leftAlign ? (px + 4.0F) : (px + ws[i] - 5.5F);
                    if (barH > 0.1F) {
                        Render2DUtils.rect(barX, barTop, 1.5F, barH)
                                .radius(barRTop, barRTop, barRBot, barRBot)
                                .color(sync.multiplyAlpha(a * 0.88F))
                                .render(graphics);
                    }
                }
            }
            return;
        }

        float y = startY;
        for (Entry e : entries) {
            float a = e.progress() * globalAlpha;
            float chipW = e.width();
            float px = leftAlign
                    ? (anchorX - (1.0F - e.progress()) * 8.0F)
                    : (anchorX - chipW + (1.0F - e.progress()) * 8.0F);
            float cy = y + rowH * 0.5F;

            AppleGlass.drawPill(graphics, px, y, chipW, rowH, rowRadius, a, false);
            drawRowContent(graphics, e, px, cy, icons, line, leftAlign, sync, a);

            if (line) {
                float barX = leftAlign ? (px + 4.0F) : (px + chipW - 5.5F);
                Render2DUtils.drawRoundedRect(graphics, barX, cy - 3.0F, 1.5F, 6.0F, 0.75F,
                        sync.multiplyAlpha(a * 0.88F));
            }

            y += (rowH + rowGap) * e.progress();
        }
    }

    private static float[] rowRadii(int i, int count, float[] xs, float[] ws, float rowRadius, boolean leftAlign) {
        boolean first = i == 0;
        boolean last = i == count - 1;
        float stepW = last ? 0.0F : Math.max(0.0F, leftAlign
                ? ((xs[i] + ws[i]) - (xs[i + 1] + ws[i + 1]))
                : (xs[i + 1] - xs[i]));
        float stepRadius = stepW >= 1.0F ? Math.min(rowRadius, stepW) : 0.0F;
        float tl = first ? rowRadius : 0.0F;
        float tr = first ? rowRadius : 0.0F;
        float br = last ? rowRadius : (leftAlign ? stepRadius : 0.0F);
        float bl = last ? rowRadius : (leftAlign ? 0.0F : stepRadius);
        return new float[]{tl, tr, br, bl};
    }

    private static void renderScissoredOutline(GuiGraphicsExtractor graphics,
                                               int sx0, int sy0, int sx1, int sy1,
                                               float x, float y, float w, float h,
                                               float tl, float tr, float br, float bl,
                                               Color cTL, Color cTR, Color cBR, Color cBL, float alpha) {
        if (sx1 <= sx0 || sy1 <= sy0) {
            return;
        }
        graphics.enableScissor(sx0, sy0, sx1, sy1);
        try {
            Render2DUtils.outline(x, y, w, h)
                    .radius(tl, tr, br, bl)
                    .thickness(RIM_THICKNESS)
                    .corners(cTL, cTR, cBR, cBL)
                    .alpha(alpha)
                    .render(graphics);
        } finally {
            graphics.disableScissor();
        }
    }

    private static void drawRowContent(GuiGraphicsExtractor graphics, Entry e, float px, float cy,
                                       boolean icons, boolean line, boolean leftAlign, Color sync, float alpha) {
        float cursorX = (leftAlign && line) ? (px + 10.0F) : (px + 6.0F);
        if (icons) {
            String iconGlyph = switch (e.category()) {
                case EFFECTS -> AppleGlass.ICON_SPARKLES;
                case DISPLAY -> AppleGlass.ICON_LAYERS;
                case OTHER -> AppleGlass.ICON_CUBE;
            };
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, iconGlyph, cursorX, cy, sync.multiplyAlpha(alpha));
            cursorX += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        }
        AppleGlass.drawText(graphics, e.name(), cursorX, cy, AppleGlass.TEXT_BODY,
                AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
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
        return 6.0F + (icons ? AppleGlass.ICON_BOX + AppleGlass.GAP_INNER : 0.0F)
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
        boolean merged = mode.is(MODE_TOGETHER);
        float rowRadius = rounding.floatValue();

        List<Entry> sample = new ArrayList<>(4);
        sample.add(new Entry("Particles", Category.EFFECTS, 1.0F, Math.round(rowWidth("Particles", icons, line))));
        sample.add(new Entry("Trails", Category.EFFECTS, 1.0F, Math.round(rowWidth("Trails", icons, line))));
        sample.add(new Entry("Sprint", Category.OTHER, 1.0F, Math.round(rowWidth("Sprint", icons, line))));
        if (!hideDisplay.get()) {
            sample.add(new Entry("HUD", Category.DISPLAY, 1.0F, Math.round(rowWidth("HUD", icons, line))));
        }
        sample.sort(Comparator.comparingDouble(Entry::width).reversed());

        float rowH = 14.0F;
        float rowGap = merged ? 0.0F : 2.0F;
        float maxRowW = computeMaxWidth(sample);
        float totalH = computeTotalHeight(sample, rowH, rowGap);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, maxRowW, totalH, 6.0F, 0.92F, () ->
                renderEntries(graphics, sample, maxRowW, 0.0F, rowH, rowGap,
                        rowRadius, icons, line, merged, false, alpha));
    }
}
