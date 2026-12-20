package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AppleTotemCounter extends Module {
    private ItemStack totemIcon;

    private final BooleanSetting hideWhenZero = addSetting(new BooleanSetting("Скрывать при 0", false));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    private int lastCount = -1;
    private float popAnim;

    public AppleTotemCounter() {
        super("Totem Counter", "Счётчик тотемов в стиле Apple Liquid Glass", Category.DISPLAY);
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

        float defaultX = (DisplayUtil.width() + 204.0F) * 0.5F + AppleGlass.GAP_INNER;
        float defaultY = DisplayUtil.height() - pillH - 8.0F;

        GuiGraphicsExtractor graphics = event.graphics();
        float[] pos = HudDragManager.begin(graphics, "totems", "Totem Counter", defaultX, defaultY, pillW, pillH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            float cy = y + pillH * 0.5F;
            float cx = x + pillW * 0.5F;
            float scale = 1.0F + popAnim * 0.05F;

            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, cy);
            graphics.pose().scale(scale, scale);
            graphics.pose().translate(-cx, -cy);
            try {
                AppleGlass.drawCard(graphics, x, y, pillW, pillH, radius, 1.0F, strongFrost.get());

                Color textCol = count > 0 ? AppleGlass.TEXT_PRIMARY : AppleGlass.TEXT_MUTED;
                AppleGlass.drawTextRight(graphics, label, x + pillW - AppleGlass.PAD_CARD, cy,
                        AppleGlass.TEXT_TITLE, textCol);

                if (totemIcon == null) {
                    totemIcon = new ItemStack(Items.TOTEM_OF_UNDYING);
                }
                Render2DUtils.nextStratum(graphics);
                float itemScale = 0.88F;
                float itemCx = x + 13.0F;
                graphics.pose().pushMatrix();
                graphics.pose().translate(itemCx - 8.0F * itemScale, cy - 8.0F * itemScale);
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
}
