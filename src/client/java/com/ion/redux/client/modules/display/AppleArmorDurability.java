package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AppleArmorDurability extends Module implements HudPreviewable {
    private static final String FMT_PERCENT = "Проценты";
    private static final String FMT_POINTS = "Число";

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private ItemStack[] previewStacks;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final ModeSetting format = addSetting(new ModeSetting("Формат", FMT_PERCENT, List.of(FMT_PERCENT, FMT_POINTS)));
    private final BooleanSetting showBar = addSetting(new BooleanSetting("Полоса прочности", true));
    private final BooleanSetting showText = addSetting(new BooleanSetting("Текст прочности", true));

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

        boolean bar = showBar.get();
        boolean text = showText.get();
        float rowH = 18.0F;
        float rowGap = 2.0F;
        float padX = 6.0F;
        float padY = AppleGlass.PAD_COMPACT;
        float cardW = (bar || text) ? 84.0F : 28.0F;
        float cardH = padY * 2.0F + rows.size() * rowH + (rows.size() - 1) * rowGap;
        float radius = AppleGlass.RADIUS_CARD;
        float scale = scaleSetting.floatValue();
        float scaledW = cardW * scale;
        float scaledH = cardH * scale;

        float defaultX = DisplayUtil.width() - scaledW - 8.0F;
        float defaultY = DisplayUtil.height() - scaledH - 8.0F;

        float[] pos = HudDragManager.begin(graphics, "armor", "Armor Durability", defaultX, defaultY, scaledW, scaledH, radius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                Color sync = AppleGlass.iconColor();
                boolean usePercent = format.is(FMT_PERCENT);

                AppleGlass.drawCard(graphics, 0.0F, 0.0F, cardW, cardH, radius, 1.0F, false);

                float ry = padY;
                float barX = padX + 18.0F;
                float barW = cardW - padX * 2.0F - 18.0F;
                for (ArmorRow row : rows) {
                    if (text) {
                        float textY = bar ? (ry + 6.0F) : (ry + rowH * 0.5F);
                        String label = row.stack().isDamageableItem() || preview
                                ? (usePercent ? Math.round(row.ratio() * 100.0F) + "%" : String.valueOf(row.current()))
                                : "MAX";
                        Color valueCol = row.ratio() <= 0.2F ? AppleGlass.TEXT_PRIMARY : AppleGlass.TEXT_SECONDARY;
                        AppleGlass.drawText(graphics, label, barX, textY, AppleGlass.TEXT_LABEL, valueCol);
                    }
                    if (bar) {
                        float barY = text ? (ry + 12.0F) : (ry + (rowH - AppleGlass.BAR_HEIGHT) * 0.5F);
                        AppleGlass.drawProgressBar(graphics, barX, barY, barW, row.ratio(), sync, 1.0F);
                    }
                    ry += rowH + rowGap;
                }

                Render2DUtils.nextStratum(graphics);
                float itemScale = 0.84F;
                ry = padY;
                for (ArmorRow row : rows) {
                    float itemCx = padX + 8.0F;
                    float itemCy = ry + rowH * 0.5F;
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(itemCx - 8.0F * itemScale, itemCy - 8.0F * itemScale);
                    graphics.pose().scale(itemScale, itemScale);
                    graphics.item(row.stack(), 0, 0);
                    graphics.pose().popMatrix();
                    ry += rowH + rowGap;
                }
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    @Override
    public float previewHeight() {
        return 66.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        int[] sampleMax = {407, 592, 555, 481};
        float[] sampleRatio = {0.92F, 0.78F, 0.85F, 0.64F};
        boolean bar = showBar.get();
        boolean text = showText.get();
        float rowH = 18.0F;
        float rowGap = 2.0F;
        float padX = 6.0F;
        float padY = AppleGlass.PAD_COMPACT;
        float cardW = (bar || text) ? 84.0F : 28.0F;
        float cardH = padY * 2.0F + 4 * rowH + 3 * rowGap;
        boolean usePercent = format.is(FMT_PERCENT);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, cardW, cardH, 5.0F, 0.86F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            AppleGlass.drawCard(graphics, 0.0F, 0.0F, cardW, cardH, AppleGlass.RADIUS_CARD, alpha, false);
            float ry = padY;
            float barX = padX + 18.0F;
            float barW = cardW - padX * 2.0F - 18.0F;
            for (int i = 0; i < 4; i++) {
                AppleGlass.drawIconSlot(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD,
                        padX, ry + 2.0F, 14.0F, 4.0F, alpha);
                if (text) {
                    int cur = Math.round(sampleMax[i] * sampleRatio[i]);
                    String label = usePercent ? Math.round(sampleRatio[i] * 100.0F) + "%" : String.valueOf(cur);
                    float textY = bar ? (ry + 6.0F) : (ry + rowH * 0.5F);
                    AppleGlass.drawText(graphics, label, barX, textY, AppleGlass.TEXT_LABEL,
                            AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));
                }
                if (bar) {
                    float barY = text ? (ry + 12.0F) : (ry + (rowH - AppleGlass.BAR_HEIGHT) * 0.5F);
                    AppleGlass.drawProgressBar(graphics, barX, barY, barW, sampleRatio[i], sync, alpha);
                }
                ry += rowH + rowGap;
            }
        });
    }
}
