package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.mixin.render.BossHealthOverlayAccessor;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;

public class AppleBossbar extends Module implements HudPreviewable {
    private static volatile AppleBossbar instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final SliderSetting barWidth = addSetting(new SliderSetting("Ширина", 192.0F, 120.0F, 280.0F, 8.0F));
    private final BooleanSetting showIcon = addSetting(new BooleanSetting("Иконка", true));
    private final BooleanSetting showPercent = addSetting(new BooleanSetting("Проценты", true));

    private final Map<UUID, Float> smoothProgress = new HashMap<>();

    public AppleBossbar() {
        super("Bossbar", "Боссбар в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static boolean shouldHideVanilla() {
        AppleBossbar mod = instance;
        return mod != null && mod.isEnabled();
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) {
            return;
        }
        Map<UUID, LerpingBossEvent> events = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).redux$getEvents();
        boolean preview = (events == null || events.isEmpty()) && HudDragManager.isChatOpen();
        if ((events == null || events.isEmpty()) && !preview) {
            smoothProgress.clear();
            return;
        }

        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        float cardW = barWidth.floatValue();
        float rowH = 24.0F;
        float gap = AppleGlass.GAP_INNER;
        int count = preview ? 1 : Math.min(3, events.size());
        float totalH = count * rowH + (count - 1) * gap;
        float scale = scaleSetting.floatValue();
        float scaledW = cardW * scale;
        float scaledH = totalH * scale;
        float radius = AppleGlass.RADIUS_CARD;

        float defaultX = (DisplayUtil.width() - scaledW) * 0.5F;
        float defaultY = AppleDynamicIsland.getBottomEdgeY() + AppleGlass.GAP_OUTER;
        float[] pos = HudDragManager.begin(graphics, "bossbar", "Bossbar", defaultX, defaultY, scaledW, scaledH, radius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                Color sync = AppleGlass.iconColor();
                boolean icon = showIcon.get();
                boolean percent = showPercent.get();

                if (preview) {
                    renderBar(graphics, 0.0F, 0.0F, cardW, rowH, radius, "Wither", 0.68F, sync, icon, percent, 1.0F);
                } else {
                    float y = 0.0F;
                    List<LerpingBossEvent> list = new ArrayList<>(events.values());
                    for (int i = 0; i < count; i++) {
                        LerpingBossEvent boss = list.get(i);
                        UUID id = boss.getId();
                        float rawProgress = Math.clamp(boss.getProgress(), 0.0F, 1.0F);
                        float prev = smoothProgress.getOrDefault(id, rawProgress);
                        float progress = AppleGlass.lerp(prev, rawProgress, 9.0F, dt);
                        smoothProgress.put(id, progress);

                        renderBar(graphics, 0.0F, y, cardW, rowH, radius, trim(boss.getName().getString(), 28),
                                progress, sync, icon, percent, 1.0F);
                        y += rowH + gap;
                    }
                }
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderBar(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                           String title, float progress, Color sync, boolean icon, boolean percent, float alpha) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, alpha, false);

        float padX = AppleGlass.PAD_CARD;
        float titleY = y + 8.0F;
        float tx = x + padX;
        if (icon) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_CROWN, tx, titleY, sync.multiplyAlpha(alpha));
            tx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        }
        AppleGlass.drawText(graphics, title, tx, titleY, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
        if (percent) {
            AppleGlass.drawTextRight(graphics, Math.round(progress * 100.0F) + "%",
                    x + w - padX, titleY, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
        }

        AppleGlass.drawProgressBar(graphics, x + padX, y + 16.0F, w - padX * 2.0F, progress, sync, alpha);
    }

    private static String trim(String text, int maxLen) {
        if (text == null || text.isEmpty()) {
            return "Boss";
        }
        return text.length() <= maxLen ? text : text.substring(0, Math.max(1, maxLen - 3)) + "...";
    }

    @Override
    public float previewHeight() {
        return 42.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        float cardW = barWidth.floatValue();
        float rowH = 24.0F;
        boolean icon = showIcon.get();
        boolean percent = showPercent.get();
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, cardW, rowH, 6.0F, 0.92F, () ->
                renderBar(graphics, 0.0F, 0.0F, cardW, rowH, AppleGlass.RADIUS_CARD,
                        "Wither", 0.68F, AppleGlass.iconColor(), icon, percent, alpha));
    }
}
