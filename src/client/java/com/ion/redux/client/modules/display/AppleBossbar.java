package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.mixin.render.BossHealthOverlayAccessor;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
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

public class AppleBossbar extends Module {
    private static volatile AppleBossbar instance;

    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));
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

        float cardW = 192.0F;
        float rowH = 24.0F;
        float gap = AppleGlass.GAP_INNER;
        int count = preview ? 1 : Math.min(3, events.size());
        float totalH = count * rowH + (count - 1) * gap;
        float radius = AppleGlass.RADIUS_CARD;

        float defaultX = (DisplayUtil.width() - cardW) * 0.5F;
        float defaultY = AppleDynamicIsland.getBottomEdgeY() + AppleGlass.GAP_OUTER;
        float[] pos = HudDragManager.begin(graphics, "bossbar", "Bossbar", defaultX, defaultY, cardW, totalH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            Color sync = AppleGlass.iconColor();
            boolean frost = strongFrost.get();

            if (preview) {
                renderBar(graphics, x, y, cardW, rowH, radius, "Wither", 0.68F, sync, frost);
            } else {
                List<LerpingBossEvent> list = new ArrayList<>(events.values());
                for (int i = 0; i < count; i++) {
                    LerpingBossEvent boss = list.get(i);
                    UUID id = boss.getId();
                    float rawProgress = Math.clamp(boss.getProgress(), 0.0F, 1.0F);
                    float prev = smoothProgress.getOrDefault(id, rawProgress);
                    float progress = AppleGlass.lerp(prev, rawProgress, 9.0F, dt);
                    smoothProgress.put(id, progress);

                    renderBar(graphics, x, y, cardW, rowH, radius, trim(boss.getName().getString(), 28),
                            progress, sync, frost);
                    y += rowH + gap;
                }
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderBar(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                           String title, float progress, Color sync, boolean frost) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, 1.0F, frost);

        float padX = AppleGlass.PAD_CARD;
        float titleY = y + 8.0F;
        AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_CROWN, x + padX, titleY, sync);
        AppleGlass.drawText(graphics, title, x + padX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                titleY, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
        AppleGlass.drawTextRight(graphics, Math.round(progress * 100.0F) + "%",
                x + w - padX, titleY, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED);

        AppleGlass.drawProgressBar(graphics, x + padX, y + 16.0F, w - padX * 2.0F, progress, sync, 1.0F);
    }

    private static String trim(String text, int maxLen) {
        if (text == null || text.isEmpty()) {
            return "Boss";
        }
        return text.length() <= maxLen ? text : text.substring(0, Math.max(1, maxLen - 3)) + "...";
    }
}
