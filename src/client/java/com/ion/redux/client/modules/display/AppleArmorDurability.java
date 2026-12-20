package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AppleArmorDurability extends Module {
    private static final String FMT_PERCENT = "Проценты";
    private static final String FMT_POINTS = "Число";

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private ItemStack[] previewStacks;

    private final ModeSetting format = addSetting(new ModeSetting("Формат", FMT_PERCENT, List.of(FMT_PERCENT, FMT_POINTS)));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    public AppleArmorDurability() {
        super("Armor Durability", "Прочность брони в стиле Apple Liquid Glass", Category.DISPLAY);
        setEnabled(true);
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        record ArmorRow(ItemStack stack, int current, int max, float ratio) {}
        List<ArmorRow> rows = new ArrayList<>(4);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                int max = stack.getMaxDamage();
                int cur = Math.max(0, max - stack.getDamageValue());
                rows.add(new ArmorRow(stack, cur, max, Math.clamp(cur / (float) max, 0.0F, 1.0F)));
            } else {
                rows.add(new ArmorRow(stack, 1, 1, 1.0F));
            }
        }

        boolean preview = rows.isEmpty() && HudDragManager.isChatOpen();
        if (preview) {
            if (previewStacks == null) {
                previewStacks = new ItemStack[]{
                        new ItemStack(Items.NETHERITE_HELMET),
                        new ItemStack(Items.NETHERITE_CHESTPLATE),
                        new ItemStack(Items.NETHERITE_LEGGINGS),
                        new ItemStack(Items.NETHERITE_BOOTS)
                };
            }
            int[] sampleMax = {407, 592, 555, 481};
            float[] sampleRatio = {0.92F, 0.78F, 0.85F, 0.64F};
            for (int i = 0; i < 4; i++) {
                int cur = Math.round(sampleMax[i] * sampleRatio[i]);
                rows.add(new ArmorRow(previewStacks[i], cur, sampleMax[i], sampleRatio[i]));
            }
        }
        if (rows.isEmpty()) {
            return;
        }

        float rowH = 18.0F;
        float rowGap = 2.0F;
        float padX = 6.0F;
        float padY = AppleGlass.PAD_COMPACT;
        float cardW = 84.0F;
        float cardH = padY * 2.0F + rows.size() * rowH + (rows.size() - 1) * rowGap;
        float radius = AppleGlass.RADIUS_CARD;

        float defaultX = DisplayUtil.width() - cardW - 8.0F;
        float defaultY = DisplayUtil.height() - cardH - 8.0F;

        float[] pos = HudDragManager.begin(graphics, "armor", "Armor Durability", defaultX, defaultY, cardW, cardH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            Color sync = AppleGlass.iconColor();
            boolean usePercent = format.is(FMT_PERCENT);

            AppleGlass.drawCard(graphics, x, y, cardW, cardH, radius, 1.0F, strongFrost.get());

            float ry = y + padY;
            float barX = x + padX + 18.0F;
            float barW = cardW - padX * 2.0F - 18.0F;
            for (ArmorRow row : rows) {
                float textY = ry + 6.0F;
                String label = row.stack().isDamageableItem() || preview
                        ? (usePercent ? Math.round(row.ratio() * 100.0F) + "%" : String.valueOf(row.current()))
                        : "MAX";
                Color valueCol = row.ratio() <= 0.2F ? AppleGlass.TEXT_PRIMARY : AppleGlass.TEXT_SECONDARY;
                AppleGlass.drawText(graphics, label, barX, textY, AppleGlass.TEXT_LABEL, valueCol);
                AppleGlass.drawProgressBar(graphics, barX, ry + 12.0F, barW, row.ratio(), sync, 1.0F);
                ry += rowH + rowGap;
            }

            Render2DUtils.nextStratum(graphics);
            float itemScale = 0.84F;
            ry = y + padY;
            for (ArmorRow row : rows) {
                float itemCx = x + padX + 8.0F;
                float itemCy = ry + rowH * 0.5F;
                graphics.pose().pushMatrix();
                graphics.pose().translate(itemCx - 8.0F * itemScale, itemCy - 8.0F * itemScale);
                graphics.pose().scale(itemScale, itemScale);
                graphics.item(row.stack(), 0, 0);
                graphics.pose().popMatrix();
                ry += rowH + rowGap;
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }
}
