package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class AppleDynamicIsland extends Module implements HudPreviewable {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static volatile AppleDynamicIsland instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showIcon = addSetting(new BooleanSetting("Иконка", true));
    private final BooleanSetting showTime = addSetting(new BooleanSetting("Время", true));
    private final BooleanSetting showLowHp = addSetting(new BooleanSetting("Событие Low HP", true));
    private final BooleanSetting showCombat = addSetting(new BooleanSetting("Событие боя", true));
    private final BooleanSetting showItemToast = addSetting(new BooleanSetting("Событие предмета", true));

    private float smoothW = 64.0F;
    private float smoothH = 20.0F;
    private float bottomEdgeY = 28.0F;
    private int lastSlot = -1;
    private String lastItemName = "";
    private long itemSwitchNanos;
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

        boolean survivalLike = !mc.player.isCreative() && !mc.player.isSpectator();
        float playerHp = mc.player.getHealth();
        boolean lowHp = showLowHp.get() && survivalLike && playerHp > 0.0F && playerHp <= 8.0F;
        LivingEntity target = showCombat.get() ? AppleTargetHUD.getActiveTarget() : null;
        boolean itemToast = showItemToast.get() && !lastItemName.isEmpty()
                && (System.nanoTime() - itemSwitchNanos) < 1_750_000_000L;

        float padX = AppleGlass.PAD_CARD;
        float iconBox = AppleGlass.ICON_BOX;
        float iconGap = AppleGlass.GAP_INNER;
        String timeStr = LocalTime.now().format(TIME_FMT);
        boolean icon = showIcon.get();
        boolean time = showTime.get();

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
            if (!icon && !time) {
                bottomEdgeY = 8.0F;
                return;
            }
            mode = "IDLE";
            targetW = padX + (icon ? iconBox : 0.0F) + (icon && time ? iconGap : 0.0F)
                    + (time ? AppleGlass.textWidth(timeStr, AppleGlass.TEXT_BODY) : 0.0F) + padX;
        }

        smoothW = AppleGlass.lerp(smoothW, targetW, 12.0F, dt);
        smoothH = AppleGlass.lerp(smoothH, targetH, 12.0F, dt);
        float radius = 10.0F;
        float scale = scaleSetting.floatValue();
        float scaledW = smoothW * scale;
        float scaledH = smoothH * scale;

        float defaultX = (DisplayUtil.width() - scaledW) * 0.5F;
        float defaultY = 8.0F;
        float[] pos = HudDragManager.begin(graphics, "island", "Dynamic Island", defaultX, defaultY, scaledW, scaledH, radius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                float cy = smoothH * 0.5F;
                Color sync = AppleGlass.iconColor();
                AppleGlass.drawIsland(graphics, 0.0F, 0.0F, smoothW, smoothH, radius, 1.0F, false);

                switch (mode) {
                    case "LOW_HP" -> renderLowHp(graphics, 0.0F, cy, smoothW, playerHp, sync);
                    case "COMBAT" -> renderCombat(graphics, 0.0F, cy, smoothW, target, dt, sync);
                    case "ITEM" -> renderItemToast(graphics, 0.0F, cy, sync);
                    default -> renderIdle(graphics, 0.0F, cy, timeStr, icon, time, sync);
                }
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderIdle(GuiGraphicsExtractor graphics, float x, float cy, String timeStr,
                            boolean icon, boolean time, Color sync) {
        float cx = x + AppleGlass.PAD_CARD;
        if (icon) {
            int hour = LocalTime.now().getHour();
            boolean isDay = hour >= 6 && hour < 20;
            String dayIcon = isDay ? AppleGlass.ICON_SUN : AppleGlass.ICON_MOON;
            AppleGlass.drawIcon(graphics, Fonts.ICONS3, dayIcon, cx, cy, sync);
            cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        }
        if (time) {
            AppleGlass.drawText(graphics, timeStr, cx, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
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

    private void renderItemToast(GuiGraphicsExtractor graphics, float x, float cy, Color sync) {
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

    @Override
    public float previewHeight() {
        return 40.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        boolean icon = showIcon.get();
        boolean time = showTime.get();
        if (!icon && !time) {
            return;
        }
        String timeStr = LocalTime.now().format(TIME_FMT);
        float w = AppleGlass.PAD_CARD + (icon ? AppleGlass.ICON_BOX : 0.0F) + (icon && time ? AppleGlass.GAP_INNER : 0.0F)
                + (time ? AppleGlass.textWidth(timeStr, AppleGlass.TEXT_BODY) : 0.0F) + AppleGlass.PAD_CARD;
        float h = 20.0F;
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, w, h, 6.0F, 1.0F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            AppleGlass.drawIsland(graphics, 0.0F, 0.0F, w, h, 10.0F, alpha, false);
            float cx = AppleGlass.PAD_CARD;
            float cy = h * 0.5F;
            if (icon) {
                int hour = LocalTime.now().getHour();
                boolean isDay = hour >= 6 && hour < 20;
                String dayIcon = isDay ? AppleGlass.ICON_SUN : AppleGlass.ICON_MOON;
                AppleGlass.drawIcon(graphics, Fonts.ICONS3, dayIcon, cx, cy, sync);
                cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            }
            if (time) {
                AppleGlass.drawText(graphics, timeStr, cx, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
            }
        });
    }
}
