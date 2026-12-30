package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class ChinaHat extends Module {
    private static final String TARGET_SELF = "Себя";
    private static final String TARGET_PLAYERS = "Игроки";
    private static final String TARGET_MOBS = "Мобы";
    private static final String TARGET_OTHER = "Другие";

    private final MultiModeSetting targets = addSetting(new MultiModeSetting(
            "Цели",
            List.of(TARGET_SELF, TARGET_PLAYERS, TARGET_MOBS, TARGET_OTHER),
            Set.of(TARGET_SELF)
    ));
    private final SliderSetting radius = addSetting(new SliderSetting("Радиус", 0.56F, 0.30F, 1.00F, 0.02F));
    private final SliderSetting height = addSetting(new SliderSetting("Высота", 0.26F, 0.12F, 0.55F, 0.02F));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.55F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));
    private final ModeSetting firstPerson = addSetting(new ModeSetting(
            "От 1-го лица",
            "Выкл",
            List.of("Выкл", "Вкл")
    ));

    // Reusable scratch arrays for prism vertices & harmony wave rings (zero per-frame allocations).
    private final Map<Integer, Matrix4f> headPoses = new HashMap<>();
    private final RoseEffects roseEffect = new RoseEffects();

    public static void beginWorldFrame() {
        ChinaHat module = ModuleRegister.get(ChinaHat.class);
        if (module != null) {
            module.headPoses.clear();
        }
    }

    public static void captureHead(PlayerModel model, AvatarRenderState state, PoseStack poses) {
        ChinaHat module = ModuleRegister.get(ChinaHat.class);
        Minecraft mc = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || mc.level == null || mc.player == null
                || !(mc.level.getEntity(state.id) instanceof Player player)
                || !module.matchesTarget(player, mc.player)) {
            return;
        }

        model.setupAnim(state);
        poses.pushPose();
        try {
            model.root().translateAndRotate(poses);
            model.head.translateAndRotate(poses);
            Matrix4f head = module.headPoses.computeIfAbsent(state.id, ignored -> new Matrix4f());
            head.set(poses.last().pose()).translate(0.0F, -0.52F, 0.0F);
            Vector3f scale = head.getScale(new Vector3f());
            head.scale(-1.0F / scale.x, -1.0F / scale.y, 1.0F / scale.z);
        } finally {
            poses.popPose();
        }
    }

    public ChinaHat() {
        super("ChinaHat", "Классическая светящаяся 3D-шляпа", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        headPoses.clear();
    }

    @Override
    protected void onDisable() {
        headPoses.clear();
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            headPoses.clear();
            return;
        }

        long nowNanos = System.nanoTime();

        float partialTicks = event.partialTicks();
        Vec3 camPos = event.cameraPos();
        Entity cameraEntity = mc.getCameraEntity();
        boolean hideFirstPerson = firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson();

        float baseRadius = radius.floatValue();
        float baseHeight = height.floatValue();
        float blurVal = blurStrength.floatValue();
        float bloomVal = bloomStrength.floatValue();
        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;

        int rawBaseArgb = GuiTheme.accentColor().argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        if (masterAlpha <= 0.002F) {
            headPoses.clear();
            return;
        }

        int accent = 0xFF000000 | (rawBaseArgb & 0xFFFFFF);
        if (blurVal > 0.01F) {
            ChinaHatBlurRenderer.registerEffectParams(blurVal, bloomVal);
        }

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isRemoved() || living.isInvisible()) {
                continue;
            }
            if (entity instanceof Player p && p.isSpectator()) {
                continue;
            }
            if (hideFirstPerson && entity == cameraEntity) {
                continue;
            }
            if (!matchesTarget(entity, mc.player)) {
                continue;
            }
            if (!entity.shouldRender(camPos.x, camPos.y, camPos.z)) {
                continue;
            }

            float sizeScale = entity instanceof Player
                    ? BabyBoy.scale(entity)
                    : Math.clamp(entity.getBbWidth() / 0.60F, 0.65F, 2.25F);
            float hatRadius = baseRadius * sizeScale;
            float hatHeight = baseHeight * (entity instanceof Player ? sizeScale : Math.clamp(sizeScale * 0.85F + 0.15F, 0.70F, 1.90F));

            Vec3 entityPos = entity.getPosition(partialTicks);
            double baseY = entityPos.y + entity.getBbHeight() * BabyBoy.scale(entity) + 0.06;
            Matrix4f head = headPoses.get(entity.getId());
            if (head != null) {
                // Convert camera-relative vertices to offsets from the brim center.
                head.translate((float) (camPos.x - entityPos.x),
                        (float) (camPos.y - baseY), (float) (camPos.z - entityPos.z));
            }
            Render3DUtils.setGeometryTransform(head);
            ChinaHatBlurRenderer.setGeometryTransform(head);
            try {
                roseEffect.hat(entityPos.x, baseY, entityPos.z, camPos,
                        hatRadius, hatHeight, timeSec, masterAlpha, blurVal, bloomVal, accent);
            } finally {
                Render3DUtils.setGeometryTransform(null);
                ChinaHatBlurRenderer.setGeometryTransform(null);
            }
        }
        headPoses.clear();
    }

    private boolean matchesTarget(Entity entity, Player localPlayer) {
        if (entity == localPlayer) {
            return targets.isEnabled(TARGET_SELF);
        }
        if (entity instanceof Player) {
            return targets.isEnabled(TARGET_PLAYERS);
        }
        if (entity instanceof Mob) {
            return targets.isEnabled(TARGET_MOBS);
        }
        return targets.isEnabled(TARGET_OTHER);
    }

    /**
     * Gyroscopic Saturn halo: 3 tilted counter-precessing translucent frosted-glass orbital bands,
     * each bordered on its outer edge by an exact Classic-style rim_glow neon tube.
     */
}
