package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public class CustomHitbox extends Module {
    private static final String ELEM_FILL = "Заливка";
    private static final String ELEM_OUTLINE = "Обводка";

    private static final String OUTLINE_NORMAL = "Обычная";

    private static final String TARGET_PLAYERS = "Игроки";
    private static final String TARGET_MOBS = "Мобы";
    private static final String TARGET_ITEMS = "Предметы";
    private static final String TARGET_OTHER = "Другое";

    private static volatile @Nullable CustomHitbox instance;

    private final MultiModeSetting elements = addSetting(new MultiModeSetting(
            "Элементы",
            List.of(ELEM_FILL, ELEM_OUTLINE),
            Set.of(ELEM_FILL, ELEM_OUTLINE)
    ));
    private final MultiModeSetting targets = addSetting(new MultiModeSetting(
            "Цели",
            List.of(TARGET_PLAYERS, TARGET_MOBS, TARGET_ITEMS, TARGET_OTHER),
            Set.of(TARGET_PLAYERS, TARGET_MOBS, TARGET_ITEMS, TARGET_OTHER)
    ));

    private final GroupSetting fillGroup = addSetting(new GroupSetting("Заливка").visible(() -> elements.isEnabled(ELEM_FILL)));
    private final ColorSetting fillColor = addSetting(new ColorSetting(
            "Цвет заливки",
            Color.rgba(127, 147, 255, 65)
    ).visible(() -> elements.isEnabled(ELEM_FILL)));

    private final GroupSetting outlineGroup = addSetting(new GroupSetting("Обводка").visible(() -> elements.isEnabled(ELEM_OUTLINE)));
    private final ModeSetting outlineStyle = addSetting(new ModeSetting(
            "Вид обводки",
            OUTLINE_NORMAL,
            List.of(OUTLINE_NORMAL, Render3DUtils.BLOOM)
    ).visible(() -> elements.isEnabled(ELEM_OUTLINE)));
    private final ColorSetting outlineColor = addSetting(new ColorSetting(
            "Цвет обводки",
            Color.rgba(127, 147, 255, 225)
    ).visible(() -> elements.isEnabled(ELEM_OUTLINE)));
    private final SliderSetting lineWidth = addSetting(new SliderSetting(
            "Толщина",
            1.8F,
            0.5F,
            5.0F,
            0.1F
    ).visible(() -> elements.isEnabled(ELEM_OUTLINE)));

    private final Vector3f scratchForward = new Vector3f();
    private final Vector3f scratchRight = new Vector3f();

    public CustomHitbox() {
        super("Custom Hitbox", "Настройка заливки и обводки хитбоксов на F3 + B", Category.COMBAT);
        instance = this;
    }

    public static boolean shouldReplaceVanilla() {
        CustomHitbox mod = instance;
        return mod != null && mod.isEnabled();
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.debugEntries == null) {
            return;
        }
        if (!mc.debugEntries.isCurrentlyEnabled(DebugScreenEntries.ENTITY_HITBOXES)) {
            return;
        }

        int fillArgb = elements.isEnabled(ELEM_FILL) ? fillColor.get().argb() : 0;
        int outlineArgb = elements.isEnabled(ELEM_OUTLINE) ? outlineColor.get().argb() : 0;
        boolean drawFill = (fillArgb >>> 24) != 0;
        boolean drawOutline = (outlineArgb >>> 24) != 0;
        if (!drawFill && !drawOutline) {
            return;
        }

        float width = lineWidth.floatValue();
        boolean bloomOutline = outlineStyle.is(Render3DUtils.BLOOM);
        int outlineSecondaryArgb = outlineArgb;
        if (bloomOutline && GuiTheme.isTwoColorMode()) {
            int alphaByte = (outlineArgb >>> 24) & 0xFF;
            outlineSecondaryArgb = (alphaByte << 24) | (GuiTheme.resolveSecondaryArgb(outlineColor, 1.0F) & 0xFFFFFF);
        }
        Quaternionf orient = event.camera().orientation;
        scratchForward.set(0.0F, 0.0F, -1.0F).rotate(orient);
        scratchRight.set(1.0F, 0.0F, 0.0F).rotate(orient);
        float fwdX = scratchForward.x;
        float fwdY = scratchForward.y;
        float fwdZ = scratchForward.z;
        Vec3 fallbackSide = new Vec3(scratchRight.x, scratchRight.y, scratchRight.z);

        Vec3 camPos = event.cameraPos();
        double camX = camPos.x;
        double camY = camPos.y;
        double camZ = camPos.z;
        Entity cameraEntity = mc.getCameraEntity();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        var deltaTracker = mc.getDeltaTracker();
        var tickRate = mc.level.tickRateManager();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.isRemoved() || entity.isInvisible()) {
                continue;
            }
            if (entity == cameraEntity && firstPerson) {
                continue;
            }
            if (!matchesTarget(entity)) {
                continue;
            }
            if (!entity.shouldRender(camX, camY, camZ)) {
                continue;
            }

            float partialTick = deltaTracker.getGameTimeDeltaPartialTick(!tickRate.isEntityFrozen(entity));
            renderEntity(
                    entity, partialTick,
                    drawFill, fillArgb,
                    drawOutline, bloomOutline, outlineArgb, outlineSecondaryArgb, width,
                    camPos, camX, camY, camZ,
                    fwdX, fwdY, fwdZ, fallbackSide
            );

            if (entity instanceof EnderDragon dragon) {
                for (EnderDragonPart part : dragon.getSubEntities()) {
                    renderEntity(
                            part, partialTick,
                            drawFill, fillArgb,
                            drawOutline, bloomOutline, outlineArgb, outlineSecondaryArgb, width,
                            camPos, camX, camY, camZ,
                            fwdX, fwdY, fwdZ, fallbackSide
                    );
                }
            }
        }
    }

    private boolean matchesTarget(Entity entity) {
        if (entity instanceof Player) {
            return targets.isEnabled(TARGET_PLAYERS);
        }
        if (entity instanceof Mob) {
            return targets.isEnabled(TARGET_MOBS);
        }
        if (entity instanceof ItemEntity) {
            return targets.isEnabled(TARGET_ITEMS);
        }
        return targets.isEnabled(TARGET_OTHER);
    }

    private void renderEntity(
            Entity entity,
            float partialTick,
            boolean drawFill,
            int fillArgb,
            boolean drawOutline,
            boolean bloomOutline,
            int outlineArgb,
            int outlineSecondaryArgb,
            float lineWidth,
            Vec3 camPos,
            double camX,
            double camY,
            double camZ,
            float fwdX,
            float fwdY,
            float fwdZ,
            Vec3 fallbackSide
    ) {
        double inv = 1.0 - partialTick;
        double shiftX = (entity.xo - entity.getX()) * inv - camX;
        double shiftY = (entity.yo - entity.getY()) * inv - camY;
        double shiftZ = (entity.zo - entity.getZ()) * inv - camZ;
        AABB raw = entity.getBoundingBox();

        float x0 = (float) (raw.minX + shiftX);
        float y0 = (float) (raw.minY + shiftY);
        float z0 = (float) (raw.minZ + shiftZ);
        float x1 = (float) (raw.maxX + shiftX);
        float y1 = (float) (raw.maxY + shiftY);
        float z1 = (float) (raw.maxZ + shiftZ);

        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float cz = (z0 + z1) * 0.5F;
        float sx = x1 - x0;
        float sy = y1 - y0;
        float sz = z1 - z0;
        float radiusSq = 0.25F * (sx * sx + sy * sy + sz * sz);
        float forwardProj = cx * fwdX + cy * fwdY + cz * fwdZ;
        if (forwardProj < 0.0F && forwardProj * forwardProj > radiusSq + 1.0F) {
            return;
        }

        if (drawFill) {
            Render3DUtils.drawFilledBoxRel(x0, y0, z0, x1, y1, z1, fillArgb, true);
        }
        if (drawOutline) {
            double wx0 = x0 + camX;
            double wy0 = y0 + camY;
            double wz0 = z0 + camZ;
            double wx1 = x1 + camX;
            double wy1 = y1 + camY;
            double wz1 = z1 + camZ;
            if (bloomOutline) {
                float minDim = Math.min(sx, Math.min(sy, sz));
                double halfWidth = Math.min(Math.max(0.035, lineWidth * 0.055), Math.max(0.04, minDim * 0.38));
                drawBloomBoxOutline(wx0, wy0, wz0, wx1, wy1, wz1, camPos, fallbackSide, halfWidth, outlineArgb, outlineSecondaryArgb);
            } else {
                Render3DUtils.drawBoxOutline(wx0, wy0, wz0, wx1, wy1, wz1, outlineArgb, lineWidth, true);
            }
        }
    }

    private static void drawBloomBoxOutline(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            Vec3 camera, Vec3 fallbackSide,
            double halfWidth, int primaryArgb, int secondaryArgb
    ) {
        Vec3 c000 = new Vec3(x0, y0, z0);
        Vec3 c100 = new Vec3(x1, y0, z0);
        Vec3 c101 = new Vec3(x1, y0, z1);
        Vec3 c001 = new Vec3(x0, y0, z1);
        Vec3 c010 = new Vec3(x0, y1, z0);
        Vec3 c110 = new Vec3(x1, y1, z0);
        Vec3 c111 = new Vec3(x1, y1, z1);
        Vec3 c011 = new Vec3(x0, y1, z1);

        // A single radial glow fills each joint. The three incident strips fade into it.
        int cornerColor = ColorMath.lerp(primaryArgb, secondaryArgb, 0.5F);
        for (Vec3 corner : new Vec3[]{c000, c100, c101, c001, c010, c110, c111, c011}) {
            Render3DUtils.drawTexturedBillboard(Render3DUtils.resolveGlowTexture(Render3DUtils.BLOOM),
                    corner, (float) (halfWidth * 2.0), 0.0F, cornerColor, true);
        }

        // Bottom ring
        drawBloomEdge(c000, c100, camera, fallbackSide, halfWidth, 0.0F, primaryArgb, secondaryArgb);
        drawBloomEdge(c100, c101, camera, fallbackSide, halfWidth, 1.3F, secondaryArgb, primaryArgb);
        drawBloomEdge(c101, c001, camera, fallbackSide, halfWidth, 2.6F, primaryArgb, secondaryArgb);
        drawBloomEdge(c001, c000, camera, fallbackSide, halfWidth, 3.9F, secondaryArgb, primaryArgb);

        // Top ring
        drawBloomEdge(c010, c110, camera, fallbackSide, halfWidth, 5.2F, secondaryArgb, primaryArgb);
        drawBloomEdge(c110, c111, camera, fallbackSide, halfWidth, 6.5F, primaryArgb, secondaryArgb);
        drawBloomEdge(c111, c011, camera, fallbackSide, halfWidth, 7.8F, secondaryArgb, primaryArgb);
        drawBloomEdge(c011, c010, camera, fallbackSide, halfWidth, 9.1F, primaryArgb, secondaryArgb);

        // Vertical pillars
        drawBloomEdge(c000, c010, camera, fallbackSide, halfWidth, 10.4F, primaryArgb, secondaryArgb);
        drawBloomEdge(c100, c110, camera, fallbackSide, halfWidth, 11.7F, secondaryArgb, primaryArgb);
        drawBloomEdge(c101, c111, camera, fallbackSide, halfWidth, 13.0F, primaryArgb, secondaryArgb);
        drawBloomEdge(c001, c011, camera, fallbackSide, halfWidth, 14.3F, secondaryArgb, primaryArgb);
    }

    private static void drawBloomEdge(
            Vec3 start, Vec3 end, Vec3 camera, Vec3 fallbackSide,
            double halfWidth, float uStart, int startColor, int endColor
    ) {
        double dx = end.x - start.x;
        double dy = end.y - start.y;
        double dz = end.z - start.z;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4) {
            return;
        }
        Vec3 dir = new Vec3(dx, dy, dz);
        Vec3 side = edgeSide(dir, camera.subtract(start), fallbackSide, halfWidth);
        float uLength = (float) Math.min(8.0, len * 3.0);
        double fadeFraction = Math.min(0.45, halfWidth * 0.7 / len);
        Vec3 innerStart = start.add(dir.scale(fadeFraction));
        Vec3 innerEnd = end.subtract(dir.scale(fadeFraction));
        float uInnerStart = uStart + uLength * (float) fadeFraction;
        float uInnerEnd = uStart + uLength * (float) (1.0 - fadeFraction);
        int innerStartColor = ColorMath.lerp(startColor, endColor, (float) fadeFraction);
        int innerEndColor = ColorMath.lerp(endColor, startColor, (float) fadeFraction);
        ChinaHatBlurRenderer.addClassicBloomSegment(start.subtract(camera), innerStart.subtract(camera),
                side, side, uStart, uInnerStart, startColor & 0xFFFFFF, innerStartColor, 1.0F);
        ChinaHatBlurRenderer.addClassicBloomSegment(innerStart.subtract(camera), innerEnd.subtract(camera),
                side, side, uInnerStart, uInnerEnd, innerStartColor, innerEndColor, 1.0F);
        ChinaHatBlurRenderer.addClassicBloomSegment(innerEnd.subtract(camera), end.subtract(camera),
                side, side, uInnerEnd, uStart + uLength, innerEndColor, endColor & 0xFFFFFF, 1.0F);
    }

    private static Vec3 edgeSide(Vec3 dir, Vec3 toCam, Vec3 fallback, double halfWidth) {
        double sx = dir.y * toCam.z - dir.z * toCam.y;
        double sy = dir.z * toCam.x - dir.x * toCam.z;
        double sz = dir.x * toCam.y - dir.y * toCam.x;
        double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1.0E-5) {
            double fl = fallback.length();
            return fl > 1.0E-5 ? fallback.scale(halfWidth / fl) : new Vec3(halfWidth, 0.0, 0.0);
        }
        double scale = halfWidth / len;
        return new Vec3(sx * scale, sy * scale, sz * scale);
    }
}
