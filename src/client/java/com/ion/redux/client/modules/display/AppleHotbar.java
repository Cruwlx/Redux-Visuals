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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class AppleHotbar extends Module {
    private static final int SLOT_COUNT = 9;
    private static final long ITEM_NAME_DURATION_NANOS = 2_000_000_000L;

    private static volatile InstanceHolder holder;

    private final BooleanSetting showVitals = addSetting(new BooleanSetting("Статус бары", true));
    private final BooleanSetting showItemName = addSetting(new BooleanSetting("Название предмета", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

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
        boolean frost = strongFrost.get();

        float defaultX = (DisplayUtil.width() - dockW) * 0.5F;
        float defaultY = DisplayUtil.height() - dockH - 8.0F;

        float[] pos = HudDragManager.begin(graphics, "hotbar", "Hotbar", defaultX, defaultY, dockW, dockH, dockRadius);
        try {
            float dockX = pos[0];
            float dockY = pos[1];
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawCard(graphics, dockX, dockY, dockW, dockH, dockRadius, 1.0F, frost);

            float selX = dockX + dockPad + smoothSlot * (slotSize + slotGap);
            float selY = dockY + dockPad;
            AppleGlass.drawAccentGlass(graphics, selX, selY, slotSize, slotSize, AppleGlass.RADIUS_CONTROL, 1.0F);

            ItemStack offhand = player.getOffhandItem();
            boolean hasOffhand = !offhand.isEmpty();
            float offX = dockX - dockH - AppleGlass.GAP_INNER;
            float offY = dockY;
            if (hasOffhand) {
                AppleGlass.drawCard(graphics, offX, offY, dockH, dockH, dockRadius, 1.0F, frost);
            }

            boolean survivalLike = !player.isCreative() && !player.isSpectator();
            float vitalsTopY = dockY;
            if (showVitals.get() && survivalLike) {
                vitalsTopY = renderVitals(graphics, player, dockX, dockY, dockW, dt, frost, sync);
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
                    float nameX = dockX + (dockW - nameW) * 0.5F;
                    float nameY = vitalsTopY - nameH - AppleGlass.GAP_INNER;
                    AppleGlass.drawPill(graphics, nameX, nameY, nameW, nameH, 7.0F, fade * 0.96F, frost);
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
                float slotCx = dockX + dockPad + i * (slotSize + slotGap) + slotSize * 0.5F;
                float slotCy = dockY + dockPad + slotSize * 0.5F;
                renderScaledItem(graphics, mc, stack, slotCx, slotCy, itemScale);
            }
            if (hasOffhand) {
                renderScaledItem(graphics, mc, offhand, offX + dockH * 0.5F, offY + dockH * 0.5F, itemScale);
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private float renderVitals(GuiGraphicsExtractor graphics, Player player, float dockX, float dockY, float dockW,
                               float dt, boolean frost, Color sync) {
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

        AppleGlass.drawPill(graphics, dockX, y, sideW, pillH, AppleGlass.RADIUS_SMALL, 1.0F, frost);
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
        AppleGlass.drawPill(graphics, foodX, y, sideW, pillH, AppleGlass.RADIUS_SMALL, 1.0F, frost);
        AppleGlass.drawText(graphics, String.valueOf(food), foodX + 6.0F, cy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
        AppleGlass.drawProgressBar(graphics, foodX + numW + 4.0F, cy - AppleGlass.BAR_HEIGHT * 0.5F, barW,
                Math.clamp(smoothFood / 20.0F, 0.0F, 1.0F), sync, 1.0F);
        AppleGlass.drawIcon(graphics, Fonts.ICONS, AppleGlass.ICON_FLAME, foodX + sideW - 14.0F, cy, sync);

        float topY = y;
        if (armor > 0) {
            float aw = 28.0F;
            float ah = 12.0F;
            float ay = y - ah - AppleGlass.GAP_INNER;
            AppleGlass.drawPill(graphics, dockX, ay, aw, ah, AppleGlass.RADIUS_SMALL, 1.0F, frost);
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, dockX + 4.0F, ay + ah * 0.5F, sync);
            AppleGlass.drawTextRight(graphics, String.valueOf(armor), dockX + aw - 6.0F, ay + ah * 0.5F,
                    AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
            topY = ay;
        }
        if (air < maxAir) {
            float aw = 48.0F;
            float ah = 12.0F;
            float ax = dockX + dockW - aw;
            float ay = y - ah - AppleGlass.GAP_INNER;
            AppleGlass.drawPill(graphics, ax, ay, aw, ah, AppleGlass.RADIUS_SMALL, 1.0F, frost);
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
}
