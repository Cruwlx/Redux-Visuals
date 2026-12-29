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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AppleTotemCounter extends Module implements HudPreviewable {
    private ItemStack totemIcon;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting hideWhenZero = addSetting(new BooleanSetting("Скрывать при 0", false));

    private int lastCount = -1;
    private float popAnim;

    public AppleTotemCounter() {
        super("Totem Counter", "Счётчик тотемов в стиле Apple Liquid Glass", Category.INTERFACE);
        setEnabled(true);
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();

        int count = countTotems(mc.player.getInventory());
        boolean inChat = HudDragManager.isChatOpen();
        if (hideWhenZero.get() && count == 0 && !inChat) {
            lastCount = 0;
            return;
        }

        if (lastCount >= 0 && count < lastCount) {
            popAnim = 1.0F;
        }
        lastCount = count;
        popAnim = AppleGlass.lerp(popAnim, 0.0F, 10.0F, dt);

        String label = String.valueOf(count);
        float textW = AppleGlass.textWidth(label, AppleGlass.TEXT_TITLE);
        float pillH = 28.0F;
        float pillW = Math.max(40.0F, 24.0F + textW + AppleGlass.PAD_CARD);
        float radius = AppleGlass.RADIUS_CARD;
        float userScale = scaleSetting.floatValue();
        float scaledW = pillW * userScale;
        float scaledH = pillH * userScale;

        float defaultX = (DisplayUtil.width() + 204.0F) * 0.5F + AppleGlass.GAP_INNER;
        float defaultY = DisplayUtil.height() - scaledH - 8.0F;

        GuiGraphicsExtractor graphics = event.graphics();
        float[] pos = HudDragManager.begin(graphics, "totems", "Totem Counter", defaultX, defaultY, scaledW, scaledH, radius * userScale);
        try {
            float popScale = 1.0F + popAnim * 0.05F;
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0] + scaledW * 0.5F, pos[1] + scaledH * 0.5F);
            graphics.pose().scale(userScale * popScale, userScale * popScale);
            graphics.pose().translate(-pillW * 0.5F, -pillH * 0.5F);
            try {
                AppleGlass.drawCard(graphics, 0.0F, 0.0F, pillW, pillH, radius, 1.0F, false);

                Color textCol = count > 0 ? AppleGlass.textPrimary() : AppleGlass.textMuted();
                AppleGlass.drawTextRight(graphics, label, pillW - AppleGlass.PAD_CARD, pillH * 0.5F,
                        AppleGlass.TEXT_TITLE, textCol);

                if (totemIcon == null) {
                    totemIcon = new ItemStack(Items.TOTEM_OF_UNDYING);
                }
                Render2DUtils.nextStratum(graphics);
                float itemScale = 0.88F;
                float itemCx = 13.0F;
                float itemCy = pillH * 0.5F;
                graphics.pose().pushMatrix();
                graphics.pose().translate(itemCx - 8.0F * itemScale, itemCy - 8.0F * itemScale);
                graphics.pose().scale(itemScale, itemScale);
                graphics.item(totemIcon, 0, 0);
                graphics.pose().popMatrix();
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static int countTotems(Inventory inv) {
        int total = 0;
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(Items.TOTEM_OF_UNDYING)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public float previewHeight() {
        return 42.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        Minecraft mc = Minecraft.getInstance();
        int count = mc.player != null ? countTotems(mc.player.getInventory()) : 3;
        String label = String.valueOf(count);
        float textW = AppleGlass.textWidth(label, AppleGlass.TEXT_TITLE);
        float pillH = 28.0F;
        float pillW = Math.max(40.0F, 24.0F + textW + AppleGlass.PAD_CARD);
        final int finalCount = count;

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, pillW, pillH, 6.0F, 0.95F, () -> {
            AppleGlass.drawCard(graphics, 0.0F, 0.0F, pillW, pillH, AppleGlass.RADIUS_CARD, alpha, false);
            AppleGlass.drawIconSlot(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, 6.0F, 6.0F, 16.0F, 5.0F, alpha);
            Color textCol = (finalCount > 0 ? AppleGlass.textPrimary() : AppleGlass.textMuted()).multiplyAlpha(alpha);
            AppleGlass.drawTextRight(graphics, label, pillW - AppleGlass.PAD_CARD, pillH * 0.5F,
                    AppleGlass.TEXT_TITLE, textCol);
        });
    }
}
