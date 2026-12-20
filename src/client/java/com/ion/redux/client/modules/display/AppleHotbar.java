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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class AppleHotbar extends Module implements HudPreviewable {
    private static final int SLOT_COUNT = 9;
    private static final long ITEM_NAME_DURATION_NANOS = 2_000_000_000L;

    private static volatile InstanceHolder holder;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showVitals = addSetting(new BooleanSetting("Статус бары", true));
    private final BooleanSetting showOffhand = addSetting(new BooleanSetting("Оффхенд", true));
    private final BooleanSetting showArmor = addSetting(new BooleanSetting("Броня", true));
    private final BooleanSetting showAir = addSetting(new BooleanSetting("Воздух", true));
    private final BooleanSetting showItemName = addSetting(new BooleanSetting("Название предмета", true));

    private float smoothSlot = -1.0F;
    private int lastSelectedSlot = -1;
    private String selectedItemLabel = "";
    private long selectedChangedNanos;
    private float smoothHealth = 20.0F;
    private float smoothFood = 20.0F;
    private float smoothXp;

    private record InstanceHolder(AppleHotbar module) {}

    public AppleHotbar() {
        super("Hotbar", "Хотбар в стиле Apple Liquid Glass", Category.DISPLAY);
        holder = new InstanceHolder(this);
        setEnabled(true);
    }

    public static boolean shouldHideVanilla() {
        return holder != null && holder.module.isEnabled();
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();
        Player player = mc.player;
        Inventory inv = player.getInventory();
        int selected = Math.clamp(inv.getSelectedSlot(), 0, SLOT_COUNT - 1);

        smoothSlot = smoothSlot < 0.0F ? selected : AppleGlass.lerp(smoothSlot, selected, 16.0F, dt);

        if (selected != lastSelectedSlot) {
            lastSelectedSlot = selected;
            ItemStack main = inv.getItem(selected);
            selectedItemLabel = main.isEmpty() ? "" : main.getHoverName().getString();
            selectedChangedNanos = System.nanoTime();
        }

        float slotSize = 20.0F;
        float slotGap = 2.0F;
        float dockPad = AppleGlass.PAD_COMPACT;
        float dockW = SLOT_COUNT * slotSize + (SLOT_COUNT - 1) * slotGap + dockPad * 2.0F;
        float dockH = slotSize + dockPad * 2.0F;
        float dockRadius = AppleGlass.RADIUS_CARD;
        float scale = scaleSetting.floatValue();
        float scaledW = dockW * scale;
        float scaledH = dockH * scale;

        float defaultX = (DisplayUtil.width() - scaledW) * 0.5F;
        float defaultY = DisplayUtil.height() - scaledH - 8.0F;

        float[] pos = HudDragManager.begin(graphics, "hotbar", "Hotbar", defaultX, defaultY, scaledW, scaledH, dockRadius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                Color sync = AppleGlass.iconColor();

                AppleGlass.drawCard(graphics, 0.0F, 0.0F, dockW, dockH, dockRadius, 1.0F, false);

                float selX = dockPad + smoothSlot * (slotSize + slotGap);
                float selY = dockPad;
                AppleGlass.drawAccentGlass(graphics, selX, selY, slotSize, slotSize, AppleGlass.RADIUS_CONTROL, 1.0F);

                ItemStack offhand = player.getOffhandItem();
                boolean hasOffhand = showOffhand.get() && !offhand.isEmpty();
                float offX = -dockH - AppleGlass.GAP_INNER;
                if (hasOffhand) {
                    AppleGlass.drawCard(graphics, offX, 0.0F, dockH, dockH, dockRadius, 1.0F, false);
                }

                boolean survivalLike = !player.isCreative() && !player.isSpectator();
                float vitalsTopY = 0.0F;
                if (showVitals.get() && survivalLike) {
                    vitalsTopY = renderVitals(graphics, player, 0.0F, 0.0F, dockW, dt, sync);
                }

                if (showItemName.get() && !selectedItemLabel.isEmpty()) {
                    long elapsed = System.nanoTime() - selectedChangedNanos;
                    if (elapsed < ITEM_NAME_DURATION_NANOS) {
                        float ageSec = elapsed / 1.0E9F;
                        float fade = ageSec < 0.14F
                                ? ageSec / 0.14F
                                : (ageSec > 1.55F ? Math.clamp((2.0F - ageSec) / 0.45F, 0.0F, 1.0F) : 1.0F);
                        float nameW = AppleGlass.textWidth(selectedItemLabel, AppleGlass.TEXT_BODY) + 16.0F;
                        float nameH = 14.0F;
                        float nameX = (dockW - nameW) * 0.5F;
                        float nameY = vitalsTopY - nameH - AppleGlass.GAP_INNER;
                        AppleGlass.drawPill(graphics, nameX, nameY, nameW, nameH, 7.0F, fade * 0.96F, false);
                        AppleGlass.drawTextCentered(graphics, selectedItemLabel, nameX + nameW * 0.5F, nameY + nameH * 0.5F,
                                AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(fade));
                    }
                }

                Render2DUtils.nextStratum(graphics);

                float itemScale = 0.88F;
                for (int i = 0; i < SLOT_COUNT; i++) {
                    ItemStack stack = inv.getItem(i);
                    if (stack.isEmpty()) {
                        continue;
                    }
                    float slotCx = dockPad + i * (slotSize + slotGap) + slotSize * 0.5F;
                    float slotCy = dockPad + slotSize * 0.5F;
                    renderScaledItem(graphics, mc, stack, slotCx, slotCy, itemScale);
                }
                if (hasOffhand) {
                    renderScaledItem(graphics, mc, offhand, offX + dockH * 0.5F, dockH * 0.5F, itemScale);
                }
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private float renderVitals(GuiGraphicsExtractor graphics, Player player, float dockX, float dockY, float dockW,
                               float dt, Color sync) {
        float maxHp = Math.max(1.0F, player.getMaxHealth());
        float hp = Math.clamp(player.getHealth(), 0.0F, maxHp);
        float absorb = Math.max(0.0F, player.getAbsorptionAmount());
        int food = player.getFoodData().getFoodLevel();
        int armor = player.getArmorValue();
        int air = player.getAirSupply();
        int maxAir = Math.max(1, player.getMaxAirSupply());

        smoothHealth = AppleGlass.lerp(smoothHealth, hp, 12.0F, dt);
        smoothFood = AppleGlass.lerp(smoothFood, food, 10.0F, dt);
        smoothXp = AppleGlass.lerp(smoothXp, player.experienceProgress, 10.0F, dt);

        float pillH = 14.0F;
        float y = dockY - pillH - AppleGlass.GAP_INNER;
        float centerW = 24.0F;
        float gap = AppleGlass.GAP_INNER;
        float sideW = (dockW - centerW - gap * 2.0F) * 0.5F;
        float cy = y + pillH * 0.5F;

        AppleGlass.drawPill(graphics, dockX, y, sideW, pillH, AppleGlass.RADIUS_SMALL, 1.0F, false);
        AppleGlass.drawIcon(graphics, Fonts.ICONS, AppleGlass.ICON_HEART, dockX + 6.0F, cy, sync);
        float numW = 14.0F;
        float barW = sideW - 18.0F - numW - 4.0F;
        AppleGlass.drawProgressBar(graphics, dockX + 18.0F, cy - AppleGlass.BAR_HEIGHT * 0.5F, barW,
                Math.clamp(smoothHealth / maxHp, 0.0F, 1.0F), sync, 1.0F);
        AppleGlass.drawTextRight(graphics, String.valueOf((int) Math.ceil(hp + absorb)),
                dockX + sideW - 6.0F, cy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);

        float xpX = dockX + sideW + gap;
        AppleGlass.drawAccentGlass(graphics, xpX, y, centerW, pillH, AppleGlass.RADIUS_SMALL, 1.0F);
        AppleGlass.drawTextCentered(graphics, String.valueOf(player.experienceLevel),
                xpX + centerW * 0.5F, cy - 0.5F, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
        if (smoothXp > 0.01F) {
            float xpBarW = centerW - 8.0F;
            Render2DUtils.drawRoundedRect(graphics, xpX + 4.0F, y + pillH - 2.4F, xpBarW, 1.2F, 0.6F,
                    Color.rgba(255, 255, 255, 32));
            Render2DUtils.drawRoundedRect(graphics, xpX + 4.0F, y + pillH - 2.4F,
                    xpBarW * Math.clamp(smoothXp, 0.0F, 1.0F), 1.2F, 0.6F, sync);
        }

        float foodX = xpX + centerW + gap;
        AppleGlass.drawPill(graphics, foodX, y, sideW, pillH, AppleGlass.RADIUS_SMALL, 1.0F, false);
        AppleGlass.drawText(graphics, String.valueOf(food), foodX + 6.0F, cy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
        AppleGlass.drawProgressBar(graphics, foodX + numW + 4.0F, cy - AppleGlass.BAR_HEIGHT * 0.5F, barW,
                Math.clamp(smoothFood / 20.0F, 0.0F, 1.0F), sync, 1.0F);
        AppleGlass.drawIcon(graphics, Fonts.ICONS, AppleGlass.ICON_FLAME, foodX + sideW - 14.0F, cy, sync);

        float topY = y;
        if (showArmor.get() && armor > 0) {
            float aw = 28.0F;
            float ah = 12.0F;
            float ay = y - ah - AppleGlass.GAP_INNER;
            AppleGlass.drawPill(graphics, dockX, ay, aw, ah, AppleGlass.RADIUS_SMALL, 1.0F, false);
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, dockX + 4.0F, ay + ah * 0.5F, sync);
            AppleGlass.drawTextRight(graphics, String.valueOf(armor), dockX + aw - 6.0F, ay + ah * 0.5F,
                    AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
            topY = ay;
        }
        if (showAir.get() && air < maxAir) {
            float aw = 48.0F;
            float ah = 12.0F;
            float ax = dockX + dockW - aw;
            float ay = y - ah - AppleGlass.GAP_INNER;
            AppleGlass.drawPill(graphics, ax, ay, aw, ah, AppleGlass.RADIUS_SMALL, 1.0F, false);
            AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_CLOUD, ax + 4.0F, ay + ah * 0.5F, sync);
            AppleGlass.drawProgressBar(graphics, ax + 16.0F, ay + (ah - AppleGlass.BAR_HEIGHT) * 0.5F, aw - 22.0F,
                    Math.clamp(air / (float) maxAir, 0.0F, 1.0F), sync, 1.0F);
            topY = Math.min(topY, ay);
        }

        return topY;
    }

    private void renderScaledItem(GuiGraphicsExtractor graphics, Minecraft mc, ItemStack stack,
                                  float centerX, float centerY, float scale) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(centerX - 8.0F * scale, centerY - 8.0F * scale);
        graphics.pose().scale(scale, scale);
        graphics.item(stack, 0, 0);
        graphics.itemDecorations(mc.font, stack, 0, 0);
        graphics.pose().popMatrix();
    }

    @Override
    public float previewHeight() {
        return showVitals.get() ? 48.0F : 38.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        float slotSize = 20.0F;
        float slotGap = 2.0F;
        float dockPad = AppleGlass.PAD_COMPACT;
        float dockW = SLOT_COUNT * slotSize + (SLOT_COUNT - 1) * slotGap + dockPad * 2.0F;
        float dockH = slotSize + dockPad * 2.0F;
        boolean vitals = showVitals.get();
        float vitalsH = vitals ? 18.0F : 0.0F;
        float totalH = dockH + vitalsH;

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, dockW, totalH, 6.0F, 0.86F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            float dockY = vitalsH;

            if (vitals) {
                float pillH = 14.0F;
                float centerW = 24.0F;
                float gap = AppleGlass.GAP_INNER;
                float sideW = (dockW - centerW - gap * 2.0F) * 0.5F;
                float cy = pillH * 0.5F;
                float barW = sideW - 36.0F;

                AppleGlass.drawPill(graphics, 0.0F, 0.0F, sideW, pillH, AppleGlass.RADIUS_SMALL, alpha, false);
                AppleGlass.drawIcon(graphics, Fonts.ICONS, AppleGlass.ICON_HEART, 6.0F, cy, sync);
                AppleGlass.drawProgressBar(graphics, 18.0F, cy - AppleGlass.BAR_HEIGHT * 0.5F, barW, 0.82F, sync, alpha);
                AppleGlass.drawTextRight(graphics, "16", sideW - 6.0F, cy, AppleGlass.TEXT_LABEL,
                        AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));

                float xpX = sideW + gap;
                AppleGlass.drawAccentGlass(graphics, xpX, 0.0F, centerW, pillH, AppleGlass.RADIUS_SMALL, alpha);
                AppleGlass.drawTextCentered(graphics, "18", xpX + centerW * 0.5F, cy - 0.5F,
                        AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));

                float foodX = xpX + centerW + gap;
                AppleGlass.drawPill(graphics, foodX, 0.0F, sideW, pillH, AppleGlass.RADIUS_SMALL, alpha, false);
                AppleGlass.drawText(graphics, "20", foodX + 6.0F, cy, AppleGlass.TEXT_LABEL,
                        AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));
                AppleGlass.drawProgressBar(graphics, foodX + 18.0F, cy - AppleGlass.BAR_HEIGHT * 0.5F, barW, 1.0F, sync, alpha);
                AppleGlass.drawIcon(graphics, Fonts.ICONS, AppleGlass.ICON_FLAME, foodX + sideW - 14.0F, cy, sync);
            }

            AppleGlass.drawCard(graphics, 0.0F, dockY, dockW, dockH, AppleGlass.RADIUS_CARD, alpha, false);
            float selX = dockPad + 2.0F * (slotSize + slotGap);
            AppleGlass.drawAccentGlass(graphics, selX, dockY + dockPad, slotSize, slotSize, AppleGlass.RADIUS_CONTROL, alpha);
            for (int i = 0; i < SLOT_COUNT; i++) {
                if (i == 2) {
                    continue;
                }
                float sx = dockPad + i * (slotSize + slotGap) + 3.0F;
                float sy = dockY + dockPad + 3.0F;
                Render2DUtils.drawRoundedRect(graphics, sx, sy, slotSize - 6.0F, slotSize - 6.0F, 4.0F,
                        Color.rgba(255, 255, 255, 14).multiplyAlpha(alpha));
            }
        });
    }
}
