package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.gui.DesignIcon;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.jspecify.annotations.Nullable;

public class ApplePotions extends Module implements HudPreviewable {
    public static final String STYLE_CARD = "Карточка";
    public static final String STYLE_COMPACT = "Компакт";
    public static final String STYLE_ICONS = "Иконки";

    private static final Color COLOR_HARMFUL = Color.rgb(229, 72, 77);
    private static final String[] ROMAN = {"", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final int LOW_DURATION_TICKS = 200; // 10 seconds

    private static volatile @Nullable ApplePotions instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showHeader = addSetting(new BooleanSetting("Заголовок", true));
    private final BooleanSetting showBar = addSetting(new BooleanSetting("Полоса времени", true));
    private final BooleanSetting markHarmful = addSetting(new BooleanSetting("Отмечать негативные", true));
    private final BooleanSetting onlyWithIcon = addSetting(new BooleanSetting("Только с иконкой", false));

    private final Map<Holder<MobEffect>, Integer> maxDurations = new HashMap<>();
    private final Map<Holder<MobEffect>, Float> animProgress = new HashMap<>();
    private final Map<Holder<MobEffect>, PotionEntry> cachedEntries = new HashMap<>();
    private final Map<Holder<MobEffect>, Float> scrollTimers = new HashMap<>();
    private final Map<Holder<MobEffect>, Float> scrollOffsets = new HashMap<>();

    private static final float MAX_CARD_WIDTH = 112.0F;
    private static final float MAX_COMPACT_WIDTH = 118.0F;

    private record PotionEntry(
            Holder<MobEffect> effect,
            String name,
            String durationText,
            int durationTicks,
            boolean infinite,
            boolean harmful,
            float ratio,
            float anim
    ) {}

    public ApplePotions() {
        super("Potions", "Активные эффекты зелий (скрывает ванильные иконки)", Category.INTERFACE);
        instance = this;
        setEnabled(true);
    }

    public static boolean shouldHideVanilla() {
        ApplePotions mod = instance;
        return mod != null && mod.isEnabled();
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        Collection<MobEffectInstance> active = mc.player.getActiveEffects();
        Set<Holder<MobEffect>> liveKeys = new HashSet<>();
        boolean filterIcon = onlyWithIcon.get();

        for (MobEffectInstance inst : active) {
            if (filterIcon && !inst.showIcon()) {
                continue;
            }
            Holder<MobEffect> holder = inst.getEffect();
            liveKeys.add(holder);

            boolean infinite = inst.isInfiniteDuration();
            int dur = Math.max(0, inst.getDuration());
            if (!infinite) {
                int prevMax = maxDurations.getOrDefault(holder, dur);
                if (dur > prevMax || prevMax <= 0) {
                    maxDurations.put(holder, dur);
                }
            }
            int maxDur = infinite ? 1 : Math.max(1, maxDurations.getOrDefault(holder, dur));
            float ratio = infinite ? 1.0F : Math.clamp(dur / (float) maxDur, 0.0F, 1.0F);
            boolean harmful = holder.value().getCategory() == MobEffectCategory.HARMFUL;
            String displayName = formatEffectName(holder.value(), inst.getAmplifier());
            String timeText = infinite ? "Inf" : formatDuration(dur);

            float prevAnim = animProgress.getOrDefault(holder, 0.0F);
            float nextAnim = AppleGlass.lerp(prevAnim, 1.0F, 12.0F, dt);
            animProgress.put(holder, nextAnim);
            cachedEntries.put(holder, new PotionEntry(holder, displayName, timeText, dur, infinite, harmful, ratio, AppleGlass.easeOutCubic(nextAnim)));
        }

        // Fade out expired effects cleanly
        List<Holder<MobEffect>> toRemove = new ArrayList<>();
        for (Map.Entry<Holder<MobEffect>, Float> e : animProgress.entrySet()) {
            Holder<MobEffect> holder = e.getKey();
            if (liveKeys.contains(holder)) {
                continue;
            }
            float next = AppleGlass.lerp(e.getValue(), 0.0F, 14.0F, dt);
            if (next < 0.02F) {
                toRemove.add(holder);
            } else {
                e.setValue(next);
                PotionEntry old = cachedEntries.get(holder);
                if (old != null) {
                    cachedEntries.put(holder, new PotionEntry(
                            old.effect(), old.name(), old.durationText(), old.durationTicks(),
                            old.infinite(), old.harmful(), old.ratio(), AppleGlass.easeOutCubic(next)
                    ));
                }
            }
        }
        for (Holder<MobEffect> holder : toRemove) {
            animProgress.remove(holder);
            maxDurations.remove(holder);
            cachedEntries.remove(holder);
            scrollTimers.remove(holder);
            scrollOffsets.remove(holder);
        }

        List<PotionEntry> entries = new ArrayList<>(cachedEntries.values());
        entries.sort(Comparator
                .comparing((PotionEntry p) -> !p.infinite())
                .thenComparing(Comparator.comparingInt(PotionEntry::durationTicks).reversed())
                .thenComparing(PotionEntry::name, String.CASE_INSENSITIVE_ORDER));

        boolean preview = entries.isEmpty() && HudDragManager.isChatOpen();
        if (preview) {
            entries = createSampleEntries();
        }
        if (entries.isEmpty()) {
            return;
        }

        String style = STYLE_CARD;
        boolean header = showHeader.get();
        boolean bar = showBar.get();
        boolean harmfulTint = markHarmful.get();
        float[] bounds = computeBounds(style, entries, header, bar);
        float scale = scaleSetting.floatValue() * AppleGlass.hudScale();
        float scaledW = bounds[0] * scale;
        float scaledH = bounds[1] * scale;
        float radius = style.equals(STYLE_COMPACT) || style.equals(STYLE_ICONS) ? AppleGlass.RADIUS_CONTROL : 5.0F;

        float defaultY = (DisplayUtil.height() - 262 * AppleGlass.hudScale()) / 2;
        defaultY = Math.clamp(defaultY, 8.0F, Math.max(8.0F, DisplayUtil.height() - scaledH - 8.0F));
        float[] pos = HudDragManager.begin(graphics, "potions", "Potions", Math.max(8, Math.min(DisplayUtil.width() / 2 + 203 * AppleGlass.hudScale(), DisplayUtil.width() - scaledW - 8)), defaultY, scaledW, scaledH, radius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                renderStyle(graphics, style, entries, bounds[0], bounds[1], header, bar, harmfulTint, 1.0F, dt);
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static List<PotionEntry> createSampleEntries() {
        List<PotionEntry> sample = new ArrayList<>(3);
        sample.add(new PotionEntry(MobEffects.SPEED, "Speed II", "01:45", 2100, false, false, 0.72F, 1.0F));
        sample.add(new PotionEntry(MobEffects.STRENGTH, "Strength II", "02:18", 2760, false, false, 0.85F, 1.0F));
        sample.add(new PotionEntry(MobEffects.FIRE_RESISTANCE, "Fire Resistance", "06:12", 7440, false, false, 0.94F, 1.0F));
        return sample;
    }

    private static String formatEffectName(MobEffect effect, int amplifier) {
        String name = effect.getDisplayName().getString();
        if (amplifier <= 0) {
            return name;
        }
        String suffix = amplifier < ROMAN.length ? ROMAN[amplifier] : String.valueOf(amplifier + 1);
        return name + " " + suffix;
    }

    private static String formatDuration(int ticks) {
        int totalSeconds = Math.max(0, ticks / 20);
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds);
    }

    private static Color timeColor(PotionEntry e, float alpha) {
        if (!e.infinite() && e.durationTicks() <= LOW_DURATION_TICKS) {
            return COLOR_HARMFUL.multiplyAlpha(alpha);
        }
        return AppleGlass.textSecondary().multiplyAlpha(alpha);
    }

    private static Color accentFor(PotionEntry e, boolean harmfulTint, Color sync) {
        return (harmfulTint && e.harmful()) ? COLOR_HARMFUL : sync;
    }

    private static float[] computeBounds(String style, List<PotionEntry> entries, boolean header, boolean bar) {
        return switch (style) {
            case STYLE_COMPACT -> computeCompactBounds(entries, bar);
            case STYLE_ICONS -> computeIconsBounds(entries, bar);
            default -> computeCardBounds(entries, header, bar);
        };
    }

    private void renderStyle(GuiGraphicsExtractor graphics, String style, List<PotionEntry> entries,
                             float width, float height, boolean header, boolean bar, boolean harmfulTint, float alpha, float dt) {
        switch (style) {
            case STYLE_COMPACT -> renderCompact(graphics, entries, bar, harmfulTint, alpha, dt);
            case STYLE_ICONS -> renderIcons(graphics, entries, bar, harmfulTint, alpha);
            default -> renderCard(graphics, entries, width, height, header, bar, harmfulTint, alpha, dt);
        }
    }

    // --- 0. Card (single Apple Liquid Glass panel with header, divider, rows, sprites, timers) ---

    private static float labelWidth(PotionEntry entry) {
        return 23.5f + Math.min(98, AppleGlass.textWidth(entry.name(), 6.5f));
    }

    private static float timerWidth(PotionEntry entry, boolean ring) {
        return 13 + AppleGlass.textWidth(entry.durationText(), 6.5f) + (ring ? 9 : 0);
    }

    private static float[] computeCardBounds(List<PotionEntry> entries, boolean header, boolean bar) {
        float width = 48, height = header ? 20 : 0;
        for (PotionEntry entry : entries) {
            width = Math.max(width, labelWidth(entry) + 2 + timerWidth(entry, bar));
            height += 16 * entry.anim();
        }
        return new float[]{width, Math.max(18, height - 2)};
    }

    private void renderCard(GuiGraphicsExtractor g, List<PotionEntry> entries, float cardW, float cardH,
                            boolean header, boolean bar, boolean harmfulTint, float alpha, float dt) {
        Color accent = AppleGlass.iconColor();
        float y = 0;
        if (header) {
            AppleGlass.drawCard(g, 0, 0, 24 + AppleGlass.textWidth("Potions", 6.5f), 18, 5, alpha, false);
            DesignIcon.FLASK.draw(g, 10.5f, 9, 7, accent.multiplyAlpha(alpha));
            AppleGlass.drawText(g, "Potions", 17, 9, 6.5f, AppleGlass.textPrimary().multiplyAlpha(alpha));
            y = 20;
        }
        for (PotionEntry e : entries) {
            float a = e.anim() * alpha;
            float w = labelWidth(e), badge = timerWidth(e, bar);
            AppleGlass.drawCard(g, 0, y, w, 14, 5, a, false);
            AppleGlass.drawCard(g, w + 2, y, badge, 14, 5, a, false);
            drawScrollingName(g, e.effect(), e.name(), 17, y, w - 6, 14, y + 7, 6.5f,
                    AppleGlass.textPrimary().multiplyAlpha(a), dt);
            AppleGlass.drawText(g, e.durationText(), w + 8.5f, y + 7, 6.5f, AppleGlass.textSecondary().multiplyAlpha(a));
            if (bar) AppleGlass.timerRing(g, w + badge - 7.5f, y + 7, 1 - e.ratio(), accentFor(e, harmfulTint, accent), a);
            y += 16 * e.anim();
        }
        Render2DUtils.nextStratum(g);
        y = header ? 20 : 0;
        for (PotionEntry e : entries) {
            drawEffectSprite(g, e.effect(), 6.5f, y + 3.5f, 7, e.anim() * alpha);
            y += 16 * e.anim();
        }
    }

    private static float compactPillWidth(PotionEntry e) {
        float raw = 8.0F + 14.0F + AppleGlass.textWidth(e.name(), AppleGlass.TEXT_BODY)
                + 10.0F + AppleGlass.textWidth(e.durationText(), AppleGlass.TEXT_LABEL) + 8.0F;
        return Math.min(MAX_COMPACT_WIDTH, raw);
    }

    private static float[] computeCompactBounds(List<PotionEntry> entries, boolean bar) {
        float rowH = 18.0F;
        float rowGap = 3.0F;
        float maxW = 64.0F;
        float totalH = 0.0F;
        for (PotionEntry e : entries) {
            maxW = Math.max(maxW, compactPillWidth(e));
            totalH += (rowH + rowGap) * e.anim();
        }
        return new float[]{Math.round(maxW), Math.max(rowH, Math.round(totalH - rowGap))};
    }

    private void renderCompact(GuiGraphicsExtractor graphics, List<PotionEntry> entries,
                               boolean bar, boolean harmfulTint, float alpha, float dt) {
        Color sync = AppleGlass.iconColor();
        float rowH = 18.0F;
        float rowGap = 3.0F;

        float ry = 0.0F;
        for (PotionEntry e : entries) {
            float a = e.anim() * alpha;
            if (a > 0.02F) {
                float pw = compactPillWidth(e);
                float slideX = -(1.0F - e.anim()) * 6.0F;
                Color accent = accentFor(e, harmfulTint, sync);

                AppleGlass.drawCard(graphics, slideX, ry, pw, rowH, AppleGlass.RADIUS_CONTROL, a, false);
                Render2DUtils.drawRoundedRect(graphics, slideX + 3.5F, ry + 4.5F, 1.5F, rowH - 9.0F, 0.75F,
                        accent.multiplyAlpha(0.9F * a));

                float cy = ry + rowH * 0.5F;
                float textX = slideX + 22.0F;
                float clipRight = slideX + pw - 8.0F - AppleGlass.textWidth(e.durationText(), AppleGlass.TEXT_LABEL) - 6.0F;
                drawScrollingName(graphics, e.effect(), e.name(), textX, ry, clipRight, rowH, cy, AppleGlass.TEXT_BODY,
                        AppleGlass.textPrimary().multiplyAlpha(a), dt);
                AppleGlass.drawTextRight(graphics, e.durationText(), slideX + pw - 8.0F, cy,
                        AppleGlass.TEXT_LABEL, timeColor(e, a));

                if (bar) {
                    float barX = slideX + 22.0F;
                    float barW = pw - 30.0F;
                    Render2DUtils.drawRoundedRect(graphics, barX, ry + rowH - 3.0F, barW, 1.5F, 0.75F,
                            com.ion.redux.client.clickgui.GuiTheme.trackBg().multiplyAlpha(a));
                    if (e.ratio() > 0.01F) {
                        Render2DUtils.drawRoundedRect(graphics, barX, ry + rowH - 3.0F, barW * e.ratio(), 1.5F, 0.75F,
                                accent.multiplyAlpha(a));
                    }
                }
            }
            ry += (rowH + rowGap) * e.anim();
        }

        Render2DUtils.nextStratum(graphics);
        ry = 0.0F;
        for (PotionEntry e : entries) {
            float a = e.anim() * alpha;
            if (a > 0.02F) {
                float slideX = -(1.0F - e.anim()) * 6.0F;
                drawEffectSprite(graphics, e.effect(), slideX + 8.0F, ry + (rowH - 11.0F) * 0.5F, 11.0F, a);
            }
            ry += (rowH + rowGap) * e.anim();
        }
    }

    private void drawScrollingName(GuiGraphicsExtractor graphics, Holder<MobEffect> key, String text,
                                   float textX, float clipTopY, float clipRightX, float clipH,
                                   float textCenterY, float fontSize, Color color, float dt) {
        float availableWidth = Math.max(10.0F, clipRightX - textX);
        float fullWidth = AppleGlass.textWidth(text, fontSize);
        float overflow = Math.max(0.0F, fullWidth - availableWidth);

        float targetScroll = 0.0F;
        if (overflow > 1.0F) {
            float timer = scrollTimers.getOrDefault(key, 0.0F) + dt;
            scrollTimers.put(key, timer);
            float travelTime = Math.max(0.65F, overflow / 24.0F);
            float pauseStart = 0.35F;
            float pauseEnd = 0.55F;
            float cycle = pauseStart + travelTime + pauseEnd + travelTime;
            float t = timer % cycle;
            if (t <= pauseStart) {
                targetScroll = 0.0F;
            } else if (t <= pauseStart + travelTime) {
                float p = (t - pauseStart) / travelTime;
                targetScroll = overflow * smoothStep(p);
            } else if (t <= pauseStart + travelTime + pauseEnd) {
                targetScroll = overflow;
            } else {
                float p = (t - pauseStart - travelTime - pauseEnd) / travelTime;
                targetScroll = overflow * (1.0F - smoothStep(p));
            }
        } else {
            scrollTimers.remove(key);
        }

        float offset = scrollOffsets.getOrDefault(key, 0.0F);
        offset += (targetScroll - offset) * Math.min(1.0F, dt * 12.0F);
        if (overflow <= 1.0F && offset < 0.05F) {
            offset = 0.0F;
            scrollOffsets.remove(key);
        } else {
            scrollOffsets.put(key, offset);
        }

        int dx0 = (int) Math.floor(textX);
        int dy0 = (int) Math.floor(clipTopY);
        int dx1 = (int) Math.ceil(clipRightX);
        int dy1 = (int) Math.ceil(clipTopY + clipH);
        if (dx1 > dx0 && dy1 > dy0) {
            graphics.enableScissor(dx0, dy0, dx1, dy1);
            try {
                AppleGlass.drawText(graphics, text, textX - offset, textCenterY, fontSize, color);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private static float smoothStep(float t) {
        float c = Math.clamp(t, 0.0F, 1.0F);
        return c * c * (3.0F - 2.0F * c);
    }

    // --- 2. Icons (horizontal strip of rounded badges with sprite + timer + thin progress bar) ---

    private static float[] computeIconsBounds(List<PotionEntry> entries, boolean bar) {
        float tileW = 28.0F;
        float tileH = bar ? 32.0F : 28.0F;
        float gap = 4.0F;
        float totalW = 0.0F;
        for (PotionEntry e : entries) {
            totalW += (tileW + gap) * e.anim();
        }
        return new float[]{Math.max(tileW, Math.round(totalW - gap)), tileH};
    }

    private void renderIcons(GuiGraphicsExtractor graphics, List<PotionEntry> entries,
                             boolean bar, boolean harmfulTint, float alpha) {
        Color sync = AppleGlass.iconColor();
        float tileW = 28.0F;
        float tileH = bar ? 32.0F : 28.0F;
        float gap = 4.0F;

        float rx = 0.0F;
        for (PotionEntry e : entries) {
            float a = e.anim() * alpha;
            if (a > 0.02F) {
                Color accent = accentFor(e, harmfulTint, sync);
                AppleGlass.drawCard(graphics, rx, 0.0F, tileW, tileH, AppleGlass.RADIUS_CONTROL, a, false);
                AppleGlass.drawTextCentered(graphics, e.durationText(), rx + tileW * 0.5F, 22.5F,
                        AppleGlass.TEXT_MICRO, timeColor(e, a));
                if (bar) {
                    AppleGlass.drawProgressBar(graphics, rx + 4.0F, tileH - 5.0F, tileW - 8.0F, 2.0F, e.ratio(), accent, a);
                }
            }
            rx += (tileW + gap) * e.anim();
        }

        Render2DUtils.nextStratum(graphics);
        rx = 0.0F;
        for (PotionEntry e : entries) {
            float a = e.anim() * alpha;
            if (a > 0.02F) {
                drawEffectSprite(graphics, e.effect(), rx + (tileW - 13.0F) * 0.5F, 4.0F, 13.0F, a);
            }
            rx += (tileW + gap) * e.anim();
        }
    }

    static void drawEffectSprite(GuiGraphicsExtractor graphics, Holder<MobEffect> effect,
                                         float x, float y, float size, float alpha) {
        Identifier sprite = Hud.getMobEffectSprite(effect);
        float spriteScale = size / 18.0F;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y);
            graphics.pose().scale(spriteScale, spriteScale);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, 0, 0, 18, 18, ARGB.white(Math.clamp(alpha, 0.0F, 1.0F)));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Override
    public float previewHeight() {
        return 66.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        List<PotionEntry> sample = createSampleEntries();
        String style = STYLE_CARD;
        boolean header = showHeader.get();
        boolean bar = showBar.get();
        boolean harmfulTint = markHarmful.get();
        float[] bounds = computeBounds(style, sample, header, bar);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, bounds[0], bounds[1], 6.0F, 0.92F, () ->
                renderStyle(graphics, style, sample, bounds[0], bounds[1], header, bar, harmfulTint, alpha, dt));
    }
}
