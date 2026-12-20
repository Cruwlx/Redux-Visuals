package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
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

    private final GroupSetting fillGroup = addSetting(new GroupSetting("Заливка"));
    private final ColorSetting fillColor = addSetting(new ColorSetting(
            "Цвет заливки",
            Color.rgba(127, 147, 255, 65)
    ));

    private final GroupSetting outlineGroup = addSetting(new GroupSetting("Обводка"));
    private final ColorSetting outlineColor = addSetting(new ColorSetting(
            "Цвет обводки",
            Color.rgba(127, 147, 255, 225)
    ));
    private final SliderSetting lineWidth = addSetting(new SliderSetting(
            "Толщина",
            1.8F,
            0.5F,
            5.0F,
            0.1F
    ));

    private final Vector3f scratchForward = new Vector3f();

    public CustomHitbox() {
        super("Custom Hitbox", "Настройка заливки и обводки хитбоксов на F3 + B", Category.EFFECTS);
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
        Quaternionf orient = event.camera().orientation;
        scratchForward.set(0.0F, 0.0F, -1.0F).rotate(orient);
        float fwdX = scratchForward.x;
        float fwdY = scratchForward.y;
        float fwdZ = scratchForward.z;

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
                    drawOutline, outlineArgb, width,
                    camX, camY, camZ,
                    fwdX, fwdY, fwdZ
            );

            if (entity instanceof EnderDragon dragon) {
                for (EnderDragonPart part : dragon.getSubEntities()) {
                    renderEntity(
                            part, partialTick,
                            drawFill, fillArgb,
                            drawOutline, outlineArgb, width,
                            camX, camY, camZ,
                            fwdX, fwdY, fwdZ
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
            int outlineArgb,
            float lineWidth,
            double camX,
            double camY,
            double camZ,
            float fwdX,
            float fwdY,
            float fwdZ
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
            Render3DUtils.drawBoxOutline(
                    x0 + camX, y0 + camY, z0 + camZ,
                    x1 + camX, y1 + camY, z1 + camZ,
                    outlineArgb, lineWidth, true
            );
        }
    }
}
