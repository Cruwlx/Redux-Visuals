package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class AppleRadar extends Module {
    private final SliderSetting range = addSetting(new SliderSetting("Дистанция", 48.0F, 16.0F, 96.0F, 4.0F));
    private final BooleanSetting showMobs = addSetting(new BooleanSetting("Показывать мобов", true));
    private final BooleanSetting rotateWithPlayer = addSetting(new BooleanSetting("Вращать по взгляду", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    public AppleRadar() {
        super("Radar", "Радар сущностей в стиле Apple Liquid Glass", Category.DISPLAY);
        setEnabled(true);
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null || mc.level == null) {
            return;
        }
        AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        float size = 76.0F;
        float radius = AppleGlass.RADIUS_CARD;
        float defaultX = 8.0F;
        float defaultY = 164.0F;

        float[] pos = HudDragManager.begin(graphics, "radar", "Radar", defaultX, defaultY, size, size, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            float cx = x + size * 0.5F;
            float cy = y + size * 0.5F;
            float maxR = size * 0.5F - 6.0F;
            float radarRange = Math.max(8.0F, range.floatValue());
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawCard(graphics, x, y, size, size, radius, 1.0F, strongFrost.get());

            Color gridCol = Color.rgba(255, 255, 255, 16);
            Render2DUtils.drawCircleOutline(graphics, cx, cy, maxR, 0.5F, gridCol);
            Render2DUtils.drawCircleOutline(graphics, cx, cy, maxR * 0.5F, 0.5F, gridCol);
            Render2DUtils.drawRect(graphics, cx - 0.25F, cy - maxR, 0.5F, maxR * 2.0F, gridCol);
            Render2DUtils.drawRect(graphics, cx - maxR, cy - 0.25F, maxR * 2.0F, 0.5F, gridCol);

            boolean rotate = rotateWithPlayer.get();
            double yawRad = rotate ? Math.toRadians(-mc.player.getYRot() + 180.0F) : 0.0;
            double cosYaw = Math.cos(yawRad);
            double sinYaw = Math.sin(yawRad);

            double nx = 0.0;
            double nz = -1.0;
            double rnx = rotate ? (nx * cosYaw - nz * sinYaw) : nx;
            double rnz = rotate ? (nx * sinYaw + nz * cosYaw) : nz;
            AppleGlass.drawTextCentered(graphics, "N",
                    cx + (float) rnx * (maxR - 1.0F), cy + (float) rnz * (maxR - 1.0F),
                    AppleGlass.TEXT_MICRO, AppleGlass.TEXT_MUTED);

            double px = mc.player.getX();
            double pz = mc.player.getZ();
            boolean mobs = showMobs.get();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity == mc.player || !(entity instanceof LivingEntity) || !entity.isAlive()) {
                    continue;
                }
                boolean isPlayer = entity instanceof Player;
                if (!isPlayer && !mobs) {
                    continue;
                }

                double dx = entity.getX() - px;
                double dz = entity.getZ() - pz;
                if (Math.hypot(dx, dz) > radarRange) {
                    continue;
                }

                double rx = rotate ? (dx * cosYaw - dz * sinYaw) : dx;
                double rz = rotate ? (dx * sinYaw + dz * cosYaw) : dz;
                float normX = (float) (rx / radarRange) * maxR;
                float normZ = (float) (rz / radarRange) * maxR;

                float dotR = isPlayer ? 2.0F : 1.25F;
                Color dotCol = isPlayer ? sync : AppleGlass.TEXT_MUTED;
                Render2DUtils.drawCircle(graphics, cx + normX, cy + normZ, dotR, dotCol);
            }

            Render2DUtils.drawRoundedRect(graphics, cx - 0.6F, cy - 5.0F, 1.2F, 4.0F, 0.6F, sync);
            Render2DUtils.drawCircle(graphics, cx, cy, 1.8F, AppleGlass.TEXT_PRIMARY);

            AppleGlass.drawTextRight(graphics, Math.round(radarRange) + "m",
                    x + size - 6.0F, y + size - 6.0F, AppleGlass.TEXT_MICRO, AppleGlass.TEXT_MUTED);
        } finally {
            HudDragManager.end(graphics);
        }
    }
}
