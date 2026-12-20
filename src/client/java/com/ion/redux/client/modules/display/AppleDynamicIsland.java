package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class AppleDynamicIsland extends Module {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static volatile AppleDynamicIsland instance;

    private final BooleanSetting showEvents = addSetting(new BooleanSetting("События", true));
    private final BooleanSetting showSpeed = addSetting(new BooleanSetting("Скорость", true));
    private final BooleanSetting showCoords = addSetting(new BooleanSetting("Координаты", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    private float smoothW = 120.0F;
    private float smoothH = 20.0F;
    private float bottomEdgeY = 28.0F;
    private int lastSlot = -1;
    private String lastItemName = "";
    private long itemSwitchNanos;
    private float smoothBps;
    private float smoothHpRatio = 1.0F;

    public AppleDynamicIsland() {
        super("DynamicIsland", "Dynamic Island в стиле Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static float getBottomEdgeY() {
        AppleDynamicIsland mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return 8.0F;
        }
        return mod.bottomEdgeY;
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        int currentSlot = mc.player.getInventory().getSelectedSlot();
        if (currentSlot != lastSlot) {
            lastSlot = currentSlot;
            ItemStack stack = mc.player.getMainHandItem();
            if (!stack.isEmpty()) {
                lastItemName = stack.getHoverName().getString();
                itemSwitchNanos = System.nanoTime();
            } else {
                lastItemName = "";
            }
        }

        double dx = mc.player.getX() - mc.player.xo;
        double dz = mc.player.getZ() - mc.player.zo;
        float bps = (float) (Math.hypot(dx, dz) * 20.0);
        smoothBps = AppleGlass.lerp(smoothBps, bps, 8.0F, dt);

        boolean survivalLike = !mc.player.isCreative() && !mc.player.isSpectator();
        float playerHp = mc.player.getHealth();
        boolean lowHp = showEvents.get() && survivalLike && playerHp > 0.0F && playerHp <= 8.0F;
        LivingEntity target = showEvents.get() ? AppleTargetHUD.getActiveTarget() : null;
        boolean itemToast = showEvents.get() && !lastItemName.isEmpty()
                && (System.nanoTime() - itemSwitchNanos) < 1_750_000_000L;

        float padX = AppleGlass.PAD_CARD;
        float iconBox = AppleGlass.ICON_BOX;
        float iconGap = AppleGlass.GAP_INNER;
        float divGap = 6.0F;
        String timeStr = LocalTime.now().format(TIME_FMT);
        String coordStr = String.format(Locale.ROOT, "%d, %d, %d",
                mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
        String speedStr = String.format(Locale.ROOT, "%.1f bps", smoothBps);

        float targetW;
        float targetH = 20.0F;
        String mode;
        if (lowHp) {
            mode = "LOW_HP";
            targetW = 104.0F;
        } else if (target != null) {
            mode = "COMBAT";
            String name = trimName(target.getName().getString(), 14);
            targetW = Math.max(120.0F, padX + iconBox + iconGap + AppleGlass.textWidth(name, AppleGlass.TEXT_BODY) + 8.0F + 28.0F + padX);
        } else if (itemToast) {
            mode = "ITEM";
            String label = trimName(lastItemName, 20);
            targetW = Math.max(88.0F, padX + 8.0F + AppleGlass.textWidth(label, AppleGlass.TEXT_BODY) + padX);
        } else {
            mode = "IDLE";
            float w = padX + iconBox + iconGap + AppleGlass.textWidth(timeStr, AppleGlass.TEXT_BODY);
            if (showCoords.get()) {
                w += divGap * 2.0F + iconBox + iconGap + AppleGlass.textWidth(coordStr, AppleGlass.TEXT_BODY);
            }
            if (showSpeed.get()) {
                w += divGap * 2.0F + AppleGlass.textWidth(speedStr, AppleGlass.TEXT_LABEL);
            }
            targetW = w + padX;
        }

        smoothW = AppleGlass.lerp(smoothW, targetW, 12.0F, dt);
        smoothH = AppleGlass.lerp(smoothH, targetH, 12.0F, dt);
        float radius = 10.0F;

        float defaultX = (DisplayUtil.width() - smoothW) * 0.5F;
        float defaultY = 8.0F;
        float[] pos = HudDragManager.begin(graphics, "island", "Dynamic Island", defaultX, defaultY, smoothW, smoothH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            float cy = y + smoothH * 0.5F;
            bottomEdgeY = y + smoothH;
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawIsland(graphics, x, y, smoothW, smoothH, radius, 1.0F, strongFrost.get());

            switch (mode) {
                case "LOW_HP" -> renderLowHp(graphics, x, cy, smoothW, playerHp, sync);
                case "COMBAT" -> renderCombat(graphics, x, cy, smoothW, target, dt, sync);
                case "ITEM" -> renderItemToast(graphics, x, cy, smoothW, sync);
                default -> renderIdle(graphics, x, cy, timeStr, coordStr, speedStr, sync);
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderIdle(GuiGraphicsExtractor graphics, float x, float cy,
                            String timeStr, String coordStr, String speedStr, Color sync) {
        int hour = LocalTime.now().getHour();
        boolean isDay = hour >= 6 && hour < 20;
        String dayIcon = isDay ? AppleGlass.ICON_SUN : AppleGlass.ICON_MOON;

        float cx = x + AppleGlass.PAD_CARD;
        AppleGlass.drawIcon(graphics, Fonts.ICONS3, dayIcon, cx, cy, sync);
        cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        AppleGlass.drawText(graphics, timeStr, cx, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
        cx += AppleGlass.textWidth(timeStr, AppleGlass.TEXT_BODY);

        if (showCoords.get()) {
            cx += 6.0F;
            AppleGlass.drawDividerV(graphics, cx, cy, 8.0F, 1.0F);
            cx += 6.0F;
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_PIN, cx, cy, sync);
            cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            AppleGlass.drawText(graphics, coordStr, cx, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_SECONDARY);
            cx += AppleGlass.textWidth(coordStr, AppleGlass.TEXT_BODY);
        }

        if (showSpeed.get()) {
            cx += 6.0F;
            AppleGlass.drawDividerV(graphics, cx, cy, 8.0F, 1.0F);
            cx += 6.0F;
            AppleGlass.drawText(graphics, speedStr, cx, cy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED);
        }
    }

    private void renderLowHp(GuiGraphicsExtractor graphics, float x, float cy, float w, float hp, Color sync) {
        float cx = x + AppleGlass.PAD_CARD;
        AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_HEART_PULSE, cx, cy, sync);
        AppleGlass.drawText(graphics, "Low HP", cx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER, cy,
                AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
        AppleGlass.drawTextRight(graphics, AppleGlass.formatHp(Math.max(0.0F, hp)) + " HP",
                x + w - AppleGlass.PAD_CARD, cy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
    }

    private void renderCombat(GuiGraphicsExtractor graphics, float x, float cy, float w, LivingEntity target, float dt, Color sync) {
        float maxHp = Math.max(1.0F, target.getMaxHealth());
        float hpRatio = Math.clamp(target.getHealth() / maxHp, 0.0F, 1.0F);
        smoothHpRatio = AppleGlass.lerp(smoothHpRatio, hpRatio, 10.0F, dt);

        float cx = x + AppleGlass.PAD_CARD;
        AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SWORD, cx, cy, sync);
        AppleGlass.drawText(graphics, trimName(target.getName().getString(), 14),
                cx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);

        float barW = 28.0F;
        AppleGlass.drawProgressBar(graphics, x + w - AppleGlass.PAD_CARD - barW, cy - AppleGlass.BAR_HEIGHT * 0.5F,
                barW, smoothHpRatio, sync, 1.0F);
    }

    private void renderItemToast(GuiGraphicsExtractor graphics, float x, float cy, float w, Color sync) {
        float ageSec = (System.nanoTime() - itemSwitchNanos) / 1.0E9F;
        float fade = ageSec > 1.4F ? Math.clamp((1.75F - ageSec) / 0.35F, 0.0F, 1.0F) : 1.0F;
        Render2DUtils.drawCircle(graphics, x + AppleGlass.PAD_CARD + 2.0F, cy, 2.0F, sync.multiplyAlpha(fade));
        AppleGlass.drawText(graphics, trimName(lastItemName, 20), x + AppleGlass.PAD_CARD + 8.0F, cy,
                AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(fade));
    }

    private static String trimName(String text, int maxLen) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, Math.max(1, maxLen - 3)) + "...";
    }
}
