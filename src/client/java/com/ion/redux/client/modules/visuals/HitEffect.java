package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.ion.redux.client.render.hit.HitBlurRenderData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class HitEffect extends Module {
    private static final String MODE_BUBBLE = "Пузырь";
    private static final String MODE_BLUR = "Блюровый";

    private static final String TARGET_ALL = "Все";
    private static final String TARGET_PLAYERS = "Игроки";

    private static final String BUBBLE_TEXTURE_KEY = "hit_bubble";
    private static final String BUBBLE_TEXTURE_PATH = "/assets/redux/textures/World_render/Hit_bubbles/bubble.png";

    private static final float GLOW_SIZE = 2.35F;
    private static final float GLOW_INTENSITY = 0.30F;

    private static volatile @Nullable HitEffect instance;

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final MultiModeSetting modes = addSetting(new MultiModeSetting(
            "Режим",
            List.of(MODE_BUBBLE, MODE_BLUR),
            Set.of(MODE_BUBBLE, MODE_BLUR)
    ));
    private final ModeSetting targets = addSetting(new ModeSetting(
            "Цели",
            TARGET_ALL,
            List.of(TARGET_ALL, TARGET_PLAYERS)
    ).visible(() -> !modes.get().isEmpty()));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255))
            .visible(() -> !modes.get().isEmpty()));

    private final SliderSetting bubbleSize = addSetting(
            new SliderSetting("Размер", 0.95F, 0.35F, 2.20F, 0.05F)
                    .visible(() -> modes.isEnabled(MODE_BUBBLE))
    );
    private final SliderSetting bubbleLifetime = addSetting(
            new SliderSetting("Время", 0.75F, 0.25F, 2.00F, 0.05F, "с")
                    .visible(() -> modes.isEnabled(MODE_BUBBLE))
    );

    private final SliderSetting blurRadius = addSetting(
            new SliderSetting("Радиус", 0.50F, 0.25F, 0.90F, 0.05F)
                    .visible(() -> modes.isEnabled(MODE_BLUR))
    );
    private final SliderSetting blurDuration = addSetting(
            new SliderSetting("Длительность", 0.95F, 0.35F, 2.50F, 0.05F, "с")
                    .visible(() -> modes.isEnabled(MODE_BLUR))
    );
    private final SliderSetting blurStrength = addSetting(
            new SliderSetting("Сила блюра", 1.00F, 0.35F, 2.00F, 0.05F)
                    .visible(() -> modes.isEnabled(MODE_BLUR))
    );
    private final BooleanSetting outlineEnabled = addSetting(
            new BooleanSetting("Обводка", true)
                    .visible(() -> modes.isEnabled(MODE_BLUR))
    );
    private final SliderSetting outlineWidth = addSetting(
            new SliderSetting("Толщина обводки", 2.00F, 1.00F, 4.00F, 0.25F)
                    .visible(() -> modes.isEnabled(MODE_BLUR) && outlineEnabled.isEnabled())
    );

    private final List<BubbleInstance> bubbles = new ArrayList<>();
    private final Map<Integer, List<BlurWave>> blurWaves = new HashMap<>();
    private long lastFrameNanos;

    public HitEffect() {
        super("Hit Effect", "Эффект вылетающего пузыря или расходящегося блюра при ударе", Category.COMBAT);
        instance = this;
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        bubbles.clear();
        blurWaves.clear();
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Entity target = event.target();
        if (!matchesTarget(target)) {
            return;
        }

        if (modes.isEnabled(MODE_BUBBLE)) {
            spawnBubble(mc, target, event.hitPos());
        }
        if (modes.isEnabled(MODE_BLUR) && target instanceof LivingEntity living) {
            spawnBlurWave(living, event.hitPos());
        }
    }

    private boolean matchesTarget(Entity target) {
        if (target.isInvisible()) {
            return false;
        }
        if (targets.is(TARGET_PLAYERS)) {
            return target instanceof Player;
        }
        return true;
    }

    private void spawnBubble(Minecraft mc, Entity target, Vec3 hitPos) {
        if (mc.player == null) {
            return;
        }
        Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        Vec3 toAttacker = mc.player.getEyePosition().subtract(hitPos);
        Vec3 normal = toAttacker.lengthSqr() > 1.0E-6
                ? toAttacker.normalize()
                : mc.player.getEyePosition().subtract(targetCenter);
        if (normal.lengthSqr() > 1.0E-6) {
            normal = normal.normalize();
        } else {
            normal = new Vec3(0.0, 1.0, 0.0);
        }

        Vec3 origin = hitPos.add(normal.scale(0.08));
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double sideSpeed = 0.22;
        Vec3 vel = normal.scale(rng.nextDouble(1.15, 1.65))
                .add(rng.nextDouble(-sideSpeed, sideSpeed), rng.nextDouble(0.12, 0.42), rng.nextDouble(-sideSpeed, sideSpeed));

        float roll = (float) rng.nextDouble(0.0, Math.PI * 2.0);
        float spin = (float) rng.nextDouble(2.4, 4.2) * (rng.nextBoolean() ? 1.0F : -1.0F);
        if (bubbles.size() >= 64) {
            bubbles.remove(0);
        }
        bubbles.add(new BubbleInstance(
                origin.x, origin.y, origin.z,
                vel.x, vel.y, vel.z,
                roll, spin,
                bubbleSize.floatValue(),
                bubbleLifetime.floatValue(),
                0xFF000000 | (color.get().argb() & 0xFFFFFF)
        ));
    }

    private void spawnBlurWave(LivingEntity target, Vec3 hitPos) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.level != null
                ? mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isEntityFrozen(target))
                : 1.0F;
        double ex = Mth.lerp(pt, target.xOld, target.getX());
        double ey = Mth.lerp(pt, target.yOld, target.getY());
        double ez = Mth.lerp(pt, target.zOld, target.getZ());
        float bodyYaw = Mth.rotLerp(pt, target.yBodyRotO, target.yBodyRot);

        AABB tickBox = target.getBoundingBox();
        Vec3 tickPos = target.position();
        double shiftX = ex - tickPos.x;
        double shiftY = ey - tickPos.y;
        double shiftZ = ez - tickPos.z;
        double hx = Math.clamp(hitPos.x, tickBox.minX + shiftX, tickBox.maxX + shiftX);
        double hy = Math.clamp(hitPos.y, tickBox.minY + shiftY, tickBox.maxY + shiftY);
        double hz = Math.clamp(hitPos.z, tickBox.minZ + shiftZ, tickBox.maxZ + shiftZ);

        float width = target.getBbWidth();
        float height = target.getBbHeight();
        double dx = Math.clamp(hx - ex, -width * 0.48, width * 0.48);
        double dy = Math.clamp(hy - ey, height * 0.06, height * 0.94);
        double dz = Math.clamp(hz - ez, -width * 0.48, width * 0.48);

        long now = System.nanoTime();
        long durationNanos = Math.max(150_000_000L, Math.round(blurDuration.floatValue() * 1_000_000_000.0));
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        BlurWave wave = new BlurWave(
                dx,
                dy,
                dz,
                bodyYaw,
                width,
                height,
                now,
                durationNanos,
                (float) rng.nextDouble(0.0, 100.0),
                (float) rng.nextDouble(0.80, 1.24),
                (float) rng.nextDouble(0.80, 1.24),
                (float) rng.nextDouble(-0.55, 0.55)
        );

        List<BlurWave> list = blurWaves.computeIfAbsent(target.getId(), ignored -> new ArrayList<>(2));
        list.removeIf(w -> w.isExpired(now));
        if (list.size() >= 2) {
            list.remove(0);
        }
        list.add(wave);
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        if (!modes.isEnabled(MODE_BUBBLE)) {
            bubbles.clear();
            lastFrameNanos = System.nanoTime();
            return;
        }
        if (bubbles.isEmpty()) {
            lastFrameNanos = System.nanoTime();
            return;
        }
        Identifier bubbleTex = Render3DUtils.resolveAssetTexture(BUBBLE_TEXTURE_KEY, BUBBLE_TEXTURE_PATH);
        if (bubbleTex == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        Iterator<BubbleInstance> it = bubbles.iterator();
        while (it.hasNext()) {
            if (!it.next().update(dt)) {
                it.remove();
            }
        }
        if (bubbles.isEmpty()) {
            return;
        }

        float skyBrightness = Math.max(Ambience.getSkyBrightnessFactor(event.partialTicks()), 0.88F);
        int secondaryArgb = GuiTheme.resolveSecondaryArgb(color, skyBrightness);

        Identifier glowTex = Render3DUtils.resolveGlowTexture(glowStyle.get());
        if (glowTex != null) {
            for (int i = 0; i < bubbles.size(); i++) {
                bubbles.get(i).renderBackground(glowTex, GLOW_SIZE, GLOW_INTENSITY, skyBrightness, secondaryArgb);
            }
        }
        for (int i = 0; i < bubbles.size(); i++) {
            bubbles.get(i).renderForeground(bubbleTex, skyBrightness, secondaryArgb);
        }
    }

    public static boolean isBlurModeActive() {
        HitEffect mod = instance;
        return mod != null && mod.isEnabled() && mod.modes.isEnabled(MODE_BLUR);
    }

    public static @Nullable HitBlurRenderData extractBlurData(LivingEntity entity, LivingEntityRenderState state) {
        HitEffect mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.modes.isEnabled(MODE_BLUR) || !mod.matchesTarget(entity)) {
            return null;
        }
        List<BlurWave> list = mod.blurWaves.get(entity.getId());
        if (list == null || list.isEmpty()) {
            return null;
        }
        long now = System.nanoTime();
        list.removeIf(w -> w.isExpired(now));
        if (list.isEmpty()) {
            mod.blurWaves.remove(entity.getId());
            return null;
        }

        HitBlurRenderData.Wave w0 = list.get(list.size() - 1).toRenderWave(now, state, mod.blurRadius.floatValue());
        HitBlurRenderData.Wave w1 = list.size() >= 2 ? list.get(list.size() - 2).toRenderWave(now, state, mod.blurRadius.floatValue()) : null;
        return w0 != null ? new HitBlurRenderData(w0, w1) : null;
    }

    public static Color getBlurFillColor() {
        HitEffect mod = instance;
        return mod != null ? mod.color.get() : Color.WHITE;
    }

    public static Color getBlurSecondaryColor() {
        HitEffect mod = instance;
        if (mod == null) {
            return Color.WHITE;
        }
        Color primary = mod.color.get();
        int secondaryArgb = ColorMath.resolveCompanionArgb(
                primary.argb(),
                GuiTheme.switchOnColor().argb(),
                mod.color.isUseThemeColor(),
                mod.color.hue(),
                mod.color.saturation(),
                mod.color.brightness(),
                1.0F
        );
        return Color.of(secondaryArgb);
    }

    public static Color getBlurOutlineColor() {
        HitEffect mod = instance;
        if (mod == null) {
            return Color.WHITE;
        }
        Color base = mod.color.get();
        if (mod.color.isUseThemeColor()) {
            int blended = ColorMath.lerp(GuiTheme.accentColor().argb(), GuiTheme.switchOnColor().argb(), 0.45F);
            int luminous = ColorMath.brighter(blended, 0.30F);
            return Color.of((base.alpha() << 24) | (luminous & 0xFFFFFF));
        }
        return Color.of(ColorMath.brighter(base.argb(), 0.35F));
    }

    public static boolean isOutlineEnabled() {
        HitEffect mod = instance;
        return mod != null && mod.outlineEnabled.isEnabled();
    }

    public static float getOutlineWidth() {
        HitEffect mod = instance;
        return mod != null ? mod.outlineWidth.floatValue() : 2.0F;
    }

    public static float getBlurStrength() {
        HitEffect mod = instance;
        return mod != null ? mod.blurStrength.floatValue() : 1.0F;
    }

    private static float smoothstep(float x) {
        float t = Math.clamp(x, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static final class BubbleInstance {
        private double px;
        private double py;
        private double pz;
        private double vx;
        private double vy;
        private double vz;
        private float roll;
        private final float spin;
        private final float maxSize;
        private final float lifetime;
        private final int baseArgb;
        private float age;

        BubbleInstance(double px, double py, double pz,
                       double vx, double vy, double vz,
                       float roll, float spin,
                       float maxSize, float lifetime, int baseArgb) {
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.roll = roll;
            this.spin = spin;
            this.maxSize = maxSize;
            this.lifetime = Math.max(0.1F, lifetime);
            this.baseArgb = baseArgb;
        }

        boolean update(float dt) {
            age += dt;
            if (age >= lifetime) {
                return false;
            }

            double drag = Math.exp(-3.2 * dt);
            vx *= drag;
            vy = (vy - 0.55 * dt) * drag;
            vz *= drag;
            px += vx * dt;
            py += vy * dt;
            pz += vz * dt;
            roll += spin * dt;
            return true;
        }

        private float currentAlpha() {
            float progress = Math.clamp(age / lifetime, 0.0F, 1.0F);
            float fadeIn = Math.clamp(progress / 0.14F, 0.0F, 1.0F);
            float fadeOut = 1.0F - (float) Math.pow(Math.clamp((progress - 0.55F) / 0.45F, 0.0F, 1.0F), 1.4);
            return fadeIn * fadeOut;
        }

        private float currentSize() {
            float progress = Math.clamp(age / lifetime, 0.0F, 1.0F);
            float easeOut = 1.0F - (float) Math.pow(1.0F - progress, 3.0);
            return maxSize * (0.18F + 0.82F * easeOut);
        }

        void renderBackground(Identifier glowTexture, float glowScaleMult, float glowAlphaMult,
                              float skyBrightness, int secondaryArgb) {
            float alpha = currentAlpha() * glowAlphaMult;
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(baseArgb, skyBrightness), alpha);
            int argb2 = GuiTheme.isTwoColorMode()
                    ? ColorMath.multiplyAlpha(secondaryArgb, alpha)
                    : argb1;
            if ((argb1 >>> 24) > 0 || (argb2 >>> 24) > 0) {
                Render3DUtils.drawTexturedBillboard(glowTexture, px, py, pz, currentSize() * glowScaleMult, roll * 0.4F, argb1, argb2, 0.0F, true);
            }
        }

        void renderForeground(Identifier texture, float skyBrightness, int secondaryArgb) {
            float alpha = currentAlpha();
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(baseArgb, skyBrightness), alpha);
            int argb2 = GuiTheme.isTwoColorMode()
                    ? ColorMath.multiplyAlpha(secondaryArgb, alpha)
                    : argb1;
            if ((argb1 >>> 24) > 0 || (argb2 >>> 24) > 0) {
                Render3DUtils.drawTexturedBillboard(texture, px, py, pz, currentSize(), roll, argb1, argb2, 0.0F, true);
            }
        }
    }

    private record BlurWave(
            double dx,
            double dy,
            double dz,
            float hitBodyYawDeg,
            float entityWidth,
            float entityHeight,
            long startNanos,
            long durationNanos,
            float seed,
            float aspectX,
            float aspectY,
            float rotRad
    ) {
        boolean isExpired(long now) {
            return now - startNanos >= durationNanos;
        }

        HitBlurRenderData.@Nullable Wave toRenderWave(long now, LivingEntityRenderState state, float radiusSetting) {
            float progress = Math.clamp((now - startNanos) / (float) durationNanos, 0.0F, 1.0F);
            if (progress >= 1.0F) {
                return null;
            }

            float deltaYawRad = (float) Math.toRadians(state.bodyRot - hitBodyYawDeg);
            float cos = (float) Math.cos(deltaYawRad);
            float sin = (float) Math.sin(deltaYawRad);
            double rdx = dx * cos - dz * sin;
            double rdz = dx * sin + dz * cos;

            float baseSpan = Math.min(entityHeight, Math.max(entityWidth * 1.35F, 0.95F));
            float maxRadius = radiusSetting * Math.clamp(baseSpan * 0.95F, 0.72F, 1.20F);
            float spreadProgress = Math.clamp(progress / 0.78F, 0.0F, 1.0F);
            float easeSpread = (float) Math.pow(spreadProgress, 0.82);
            float radius = 0.05F + easeSpread * maxRadius;
            float softness = Math.clamp(maxRadius * 0.30F, 0.08F, 0.16F);
            float waveWidth = Math.clamp(maxRadius * 0.16F, 0.05F, 0.10F);

            float fadeIn = smoothstep(progress / 0.12F);
            float fadeOut = 1.0F - smoothstep((progress - 0.38F) / 0.62F);
            float alpha = fadeIn * fadeOut;

            return new HitBlurRenderData.Wave(
                    (float) rdx,
                    (float) dy,
                    (float) rdz,
                    radius,
                    softness,
                    alpha,
                    waveWidth,
                    seed,
                    aspectX,
                    aspectY,
                    rotRad + deltaYawRad
            );
        }
    }
}
