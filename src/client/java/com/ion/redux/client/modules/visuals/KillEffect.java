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
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.ion.redux.client.render.killeffect.BlackHoleRenderer;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionData;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionGhost;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class KillEffect extends Module {
    private static final String MODE_CUBES = "Кубики";
    private static final String MODE_SOUL = "Душа";
    private static final String MODE_PILLAR = "Столб света";
    private static final String MODE_BLACK_HOLE = "Чёрная дыра";
    private static final String MODE_SAKURA = "Сакура";

    private static final String TARGET_ALL = "Все";
    private static final String TARGET_PLAYERS = "Игроки";

    private static final String SAKURA_TEX_KEY = "particle_sakura";
    private static final String SAKURA_TEX_PATH = "/assets/redux/textures/World_render/Particles/sakura.png";
    private static final String SPARK_TEX_KEY = "particle_spark";
    private static final String SPARK_TEX_PATH = "/assets/redux/textures/World_render/Particles/spark.png";

    private static final long HIT_MEMORY_NANOS = 6_000_000_000L;
    private static final long DEDUPE_NANOS = 2_500_000_000L;

    private static final float BH_SUCTION_END = 0.56F;
    private static final float BH_EXPLODE_AT = 0.62F;
    private static final float BH_SCORCH_LIFETIME_SEC = 10.0F;
    private static final float BH_CRACK_COOL_SEC = 4.4F;

    private static final SoundEvent BH_SOUND_SUCTION = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath("redux", "killeffect.blackhole_suction")
    );
    private static final SoundEvent BH_SOUND_EXPLOSION = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath("redux", "killeffect.blackhole_explosion")
    );

    private static volatile @Nullable KillEffect instance;

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_CUBES,
            List.of(MODE_CUBES, MODE_SOUL, MODE_PILLAR, MODE_BLACK_HOLE, MODE_SAKURA)
    ));
    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final ModeSetting targets = addSetting(new ModeSetting(
            "Цели",
            TARGET_ALL,
            List.of(TARGET_ALL, TARGET_PLAYERS)
    ));
    private final BooleanSetting onlyMine = addSetting(new BooleanSetting("Только мои", false));
    private final SliderSetting size = addSetting(new SliderSetting("Размер", 1.00F, 0.60F, 2.00F, 0.05F));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность", 1.80F, 0.80F, 3.50F, 0.10F, "с"));
    private final SliderSetting bloom = addSetting(new SliderSetting("Bloom", 1.15F, 0.00F, 2.00F, 0.05F));
    private final BooleanSetting sound = addSetting(new BooleanSetting("Звук", true));
    private final SliderSetting soundVolume = addSetting(
            new SliderSetting("Громкость", 0.80F, 0.10F, 1.50F, 0.05F)
                    .visible(sound::isEnabled)
    );

    private final List<DeathFX> effects = new ArrayList<>();
    private final List<GroundScorch> groundScorches = new ArrayList<>();
    private final Map<Integer, TrackedTarget> recentlyHit = new HashMap<>();
    private final Map<Integer, Long> triggeredIds = new HashMap<>();
    private long lastFrameNanos;

    public KillEffect() {
        super("KillEffect", "3D-анимация при смерти цели: кубики, душа, столб, чёрная дыра, сакура", Category.COMBAT);
        instance = this;
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        effects.clear();
        groundScorches.clear();
        recentlyHit.clear();
        triggeredIds.clear();
        BlackHoleSuctionGhost.clear();
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        if (!(event.target() instanceof LivingEntity living)) {
            return;
        }
        if (!matchesTarget(living)) {
            return;
        }
        recentlyHit.put(living.getId(), new TrackedTarget(
                living.position(),
                living.getBbWidth(),
                living.getBbHeight(),
                System.nanoTime()
        ));
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        triggeredIds.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_NANOS);
        recentlyHit.entrySet().removeIf(e -> now - e.getValue().hitNanos > HIT_MEMORY_NANOS);

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player) {
                continue;
            }
            if (!matchesTarget(living)) {
                continue;
            }
            int id = living.getId();
            if (onlyMine.isEnabled() && !recentlyHit.containsKey(id)) {
                continue;
            }
            if (living.isDeadOrDying() || !living.isAlive() || living.deathTime > 0) {
                if (!triggeredIds.containsKey(id)) {
                    triggeredIds.put(id, now);
                    recentlyHit.remove(id);
                    spawnEffect(id, living.position(), living.getBbWidth(), living.getBbHeight());
                }
            } else if (recentlyHit.containsKey(id)) {
                TrackedTarget prev = recentlyHit.get(id);
                if (prev != null) {
                    prev.pos = living.position();
                    prev.width = living.getBbWidth();
                    prev.height = living.getBbHeight();
                }
            }
        }

        if (effects.isEmpty() && groundScorches.isEmpty()) {
            return;
        }

        double timeSec = (now % 1_000_000_000_000L) / 1.0E9;
        float bloomVal = bloom.floatValue();
        int primary = 0xFF000000 | (color.get().argb() & 0xFFFFFF);
        int secondary = resolveSecondaryArgb(primary);
        Identifier glowTex = Render3DUtils.resolveGlowTexture(glowStyle.get());
        Identifier sakuraTex = Render3DUtils.resolveAssetTexture(SAKURA_TEX_KEY, SAKURA_TEX_PATH);
        Identifier sparkTex = Render3DUtils.resolveAssetTexture(SPARK_TEX_KEY, SPARK_TEX_PATH);

        renderGroundScorches(dt, timeSec, bloomVal);

        Iterator<DeathFX> it = effects.iterator();
        while (it.hasNext()) {
            DeathFX fx = it.next();
            fx.age = (now - fx.startNanos) / 1.0E9F;
            if (fx.age >= fx.lifetime) {
                if (fx.entityId != -1) {
                    BlackHoleSuctionGhost.removeEntity(fx.entityId);
                }
                it.remove();
                continue;
            }
            float p = Math.clamp(fx.age / fx.lifetime, 0.0F, 1.0F);
            int c1 = style.is("Радуга")
                    ? ColorMath.hsbArgb((float) ((timeSec * 0.25 + fx.seed) % 1.0), 0.78F, 1.0F)
                    : primary;
            int c2 = style.is("Радуга")
                    ? ColorMath.hsbArgb((float) ((timeSec * 0.25 + fx.seed + 0.16) % 1.0), 0.72F, 1.0F)
                    : secondary;

            switch (fx.kind) {
                case MODE_SOUL -> renderSoul(fx, p, c1, c2, bloomVal, glowTex, sparkTex);
                case MODE_PILLAR -> renderPillar(fx, p, c1, c2, bloomVal, glowTex, sparkTex);
                case MODE_BLACK_HOLE -> {
                    renderBlackHole(fx, p, dt, now, c1, c2, bloomVal, glowTex);
                    fx.renderedLiveThisFrame = false;
                }
                case MODE_SAKURA -> renderSakura(fx, p, dt, c1, c2, bloomVal, sakuraTex, glowTex);
                default -> renderCubes(fx, p, dt, c1, c2, bloomVal, glowTex);
            }
        }
    }

    public static @Nullable BlackHoleSuctionData extractBlackHoleSuction(LivingEntity entity) {
        KillEffect inst = instance;
        if (inst == null || !inst.isEnabled() || inst.effects.isEmpty()) {
            return null;
        }
        int id = entity.getId();
        long now = System.nanoTime();
        for (int i = inst.effects.size() - 1; i >= 0; i--) {
            DeathFX fx = inst.effects.get(i);
            if (!MODE_BLACK_HOLE.equals(fx.kind) || fx.entityId != id) {
                continue;
            }
            float age = (now - fx.startNanos) / 1.0E9F;
            float p = Math.clamp(age / fx.lifetime, 0.0F, 1.0F);
            if (p >= BH_EXPLODE_AT) {
                return null;
            }
            fx.renderedLiveThisFrame = true;
            return computeSuctionData(fx, p, entity.getX(), entity.getY(), entity.getZ());
        }
        return null;
    }

    private static BlackHoleSuctionData computeSuctionData(DeathFX fx, float p, double ex, double ey, double ez) {
        float suctionT = Math.clamp(p / BH_SUCTION_END, 0.0F, 1.0F);
        float pull = easeInCubic(suctionT);
        float centerH = fx.height * 0.5F;
        double dx = fx.bhX - ex;
        double dy = fx.bhY - (ey + centerH);
        double dz = fx.bhZ - ez;

        float ox = (float) (dx * pull);
        float oy = (float) (dy * pull);
        float oz = (float) (dz * pull);

        float spinAngle = (float) (suctionT * suctionT * (14.0 + fx.seed * 6.0) + suctionT * 3.5);
        float tiltAngle = (float) (Math.sin(suctionT * Math.PI * 1.4) * 0.55 + suctionT * 0.95);

        float stretchPhase = (float) Math.sin(Math.min(1.0F, suctionT / 0.88F) * Math.PI * 0.5);
        float stretch = 1.0F + stretchPhase * 1.25F;
        float squash = 1.0F - stretchPhase * 0.72F;
        float swallow = suctionT > 0.72F ? 1.0F - easeInQuad((suctionT - 0.72F) / 0.28F) : 1.0F;
        float overallScale = Math.max(0.0F, swallow);

        return new BlackHoleSuctionData(
                fx.entityId,
                suctionT,
                ox, oy, oz,
                centerH,
                (float) dx, (float) dy, (float) dz,
                spinAngle, tiltAngle,
                stretch, squash,
                overallScale
        );
    }

    private void spawnEffect(int entityId, Vec3 pos, float width, float height) {
        if (effects.size() >= 18) {
            DeathFX removed = effects.remove(0);
            if (removed.entityId != -1) {
                BlackHoleSuctionGhost.removeEntity(removed.entityId);
            }
        }
        String kind = mode.get();
        float s = size.floatValue() * Math.clamp(width / 0.60F, 0.80F, 2.00F);
        float life = duration.floatValue();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double groundY = resolveGroundY(pos.x, pos.y, pos.z);
        DeathFX fx = new DeathFX(kind, entityId, pos.x, pos.y, pos.z, groundY, width, height, s, life, rng.nextFloat());
        if (MODE_BLACK_HOLE.equals(kind)) {
            fx.bhX = pos.x;
            fx.bhY = pos.y + height * 0.78 + 0.45 * s;
            fx.bhZ = pos.z;
            int warpCount = 38;
            for (int i = 0; i < warpCount; i++) {
                double ang = rng.nextDouble(0.0, Math.PI * 2.0);
                double r = rng.nextDouble(1.15, 3.35) * s;
                double dy = rng.nextDouble(-1.05, 1.15) * s;
                fx.particles.add(new Particle(
                        ang, r, dy,
                        rng.nextDouble(3.8, 7.8),
                        rng.nextDouble(0.0, 0.48),
                        0.0,
                        (float) rng.nextDouble(0.045, 0.095) * s,
                        (float) rng.nextDouble(0.45, 1.05) * s,
                        rng.nextFloat() * 0.6F,
                        0.0F,
                        rng.nextFloat()
                ));
            }
            int smokeCount = 26;
            for (int i = 0; i < smokeCount; i++) {
                double ang = (Math.PI * 2.0 * i) / smokeCount + rng.nextDouble(-0.18, 0.18);
                double speed = rng.nextDouble(1.6, 5.1) * s;
                double rise = rng.nextDouble(0.55, 2.45) * s;
                fx.smokePuffs.add(new Particle(
                        fx.bhX + Math.cos(ang) * 0.25 * s,
                        Math.max(groundY + 0.28, fx.bhY + rng.nextDouble(-0.35, 0.35) * s),
                        fx.bhZ + Math.sin(ang) * 0.25 * s,
                        Math.cos(ang) * speed,
                        rise,
                        Math.sin(ang) * speed,
                        (float) rng.nextDouble(0.85, 1.65) * s,
                        (float) rng.nextDouble(0.0, Math.PI * 2.0),
                        (float) rng.nextDouble(-1.4, 1.4),
                        0.0F,
                        rng.nextFloat()
                ));
            }
            int emberCount = 68;
            for (int i = 0; i < emberCount; i++) {
                double az = rng.nextDouble(0.0, Math.PI * 2.0);
                double el = rng.nextDouble(-0.38, 1.12);
                double speed = rng.nextDouble(4.2, 12.8) * s;
                double ce = Math.cos(el);
                fx.blastStreaks.add(new Particle(
                        fx.bhX, fx.bhY, fx.bhZ,
                        Math.cos(az) * ce * speed,
                        Math.sin(el) * speed + 1.8 * s,
                        Math.sin(az) * ce * speed,
                        (float) rng.nextDouble(0.025, 0.068) * s,
                        (float) rng.nextDouble(0.28, 0.72) * s,
                        0.0F,
                        0.0F,
                        rng.nextFloat()
                ));
            }
        } else if (MODE_CUBES.equals(kind)) {
            int count = 38;
            for (int i = 0; i < count; i++) {
                double rx = rng.nextDouble(-0.5, 0.5) * width;
                double ry = rng.nextDouble(0.08, 0.96) * height;
                double rz = rng.nextDouble(-0.5, 0.5) * width;
                double out = rng.nextDouble(1.2, 3.6);
                double ang = rng.nextDouble(0.0, Math.PI * 2.0);
                fx.particles.add(new Particle(
                        pos.x + rx, pos.y + ry, pos.z + rz,
                        Math.cos(ang) * out, rng.nextDouble(1.8, 4.8), Math.sin(ang) * out,
                        (float) rng.nextDouble(0.09, 0.19) * s,
                        (float) rng.nextDouble(0.0, Math.PI * 2.0),
                        (float) rng.nextDouble(-6.5, 6.5),
                        (float) rng.nextDouble(-6.5, 6.5),
                        rng.nextFloat()
                ));
            }
        } else if (MODE_SAKURA.equals(kind)) {
            int count = 48;
            for (int i = 0; i < count; i++) {
                double ang = rng.nextDouble(0.0, Math.PI * 2.0);
                double speed = rng.nextDouble(1.0, 3.2) * s;
                fx.particles.add(new Particle(
                        pos.x + rng.nextDouble(-0.35, 0.35) * width,
                        pos.y + rng.nextDouble(0.15, 0.95) * height,
                        pos.z + rng.nextDouble(-0.35, 0.35) * width,
                        Math.cos(ang) * speed,
                        rng.nextDouble(1.1, 3.4),
                        Math.sin(ang) * speed,
                        (float) rng.nextDouble(0.16, 0.32) * s,
                        (float) rng.nextDouble(0.0, Math.PI * 2.0),
                        (float) rng.nextDouble(-4.2, 4.2),
                        (float) rng.nextDouble(0.0, Math.PI * 2.0),
                        rng.nextFloat()
                ));
            }
        } else if (MODE_SOUL.equals(kind) || MODE_PILLAR.equals(kind)) {
            int count = MODE_PILLAR.equals(kind) ? 30 : 22;
            for (int i = 0; i < count; i++) {
                double ang = rng.nextDouble(0.0, Math.PI * 2.0);
                double r = rng.nextDouble(0.18, MODE_PILLAR.equals(kind) ? 0.95 : 0.65) * s;
                fx.particles.add(new Particle(
                        ang, r, rng.nextDouble(0.0, height * 0.8),
                        rng.nextDouble(1.4, 3.6),
                        rng.nextDouble(2.0, 4.8),
                        0.0,
                        (float) rng.nextDouble(0.10, 0.22) * s,
                        (float) rng.nextDouble(0.0, Math.PI * 2.0),
                        0.0F,
                        0.0F,
                        rng.nextFloat()
                ));
            }
        }

        effects.add(fx);
        playKillSound(kind, MODE_BLACK_HOLE.equals(kind) ? new Vec3(fx.bhX, fx.bhY, fx.bhZ) : pos, life);
    }

    private void playKillSound(String kind, Vec3 pos, float lifetime) {
        if (!sound.isEnabled()) {
            return;
        }
        float vol = soundVolume.floatValue();
        if (vol <= 0.01F) {
            return;
        }
        switch (kind) {
            case MODE_SOUL -> {
                playLocal(pos, SoundEvents.SOUL_ESCAPE.value(), vol * 0.95F, 1.05F);
                playLocal(pos, SoundEvents.AMETHYST_BLOCK_CHIME, vol * 0.70F, 1.25F);
            }
            case MODE_PILLAR -> {
                playLocal(pos, SoundEvents.BEACON_ACTIVATE, vol * 0.75F, 1.35F);
                playLocal(pos, SoundEvents.BELL_RESONATE, vol * 0.65F, 1.45F);
            }
            case MODE_BLACK_HOLE -> {
                float suctionDur = Math.max(0.45F, lifetime * BH_EXPLODE_AT);
                float pitch = Math.clamp(1.15F / suctionDur, 0.58F, 1.65F);
                playLocal(pos, BH_SOUND_SUCTION, vol * 1.05F, pitch);
            }
            case MODE_SAKURA -> {
                playLocal(pos, SoundEvents.CHERRY_LEAVES_BREAK, vol * 0.95F, 1.10F);
                playLocal(pos, SoundEvents.AMETHYST_BLOCK_CHIME, vol * 0.75F, 1.55F);
            }
            default -> {
                playLocal(pos, SoundEvents.GLASS_BREAK, vol * 0.70F, 1.15F);
                playLocal(pos, SoundEvents.AMETHYST_CLUSTER_BREAK, vol * 0.85F, 0.95F);
            }
        }
    }

    private static double resolveGroundY(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return y;
        }
        Double found = BlackHoleRenderer.findSurfaceY(mc.level, new BlockPos.MutableBlockPos(), x, y, z);
        return found != null ? found : y;
    }

    private static void playLocal(Vec3 pos, SoundEvent event, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            mc.level.playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch, false);
        }
    }

    private void renderCubes(DeathFX fx, float p, float dt, int c1, int c2, float bloomVal, @Nullable Identifier glowTex) {
        float fadeOut = 1.0F - (float) Math.pow(Math.max(0.0F, (p - 0.52F) / 0.48F), 1.6);
        float floorY = (float) fx.y + 0.08F;

        for (Particle pt : fx.particles) {
            double drag = Math.exp(-1.8 * dt);
            pt.vx *= drag;
            pt.vy -= 8.8 * dt;
            pt.vz *= drag;
            pt.x += pt.vx * dt;
            pt.y += pt.vy * dt;
            pt.z += pt.vz * dt;
            if (pt.y < floorY) {
                pt.y = floorY;
                pt.vy = Math.abs(pt.vy) * 0.48;
                pt.vx *= 0.72;
                pt.vz *= 0.72;
            }
            pt.rotX += pt.spinX * dt;
            pt.rotY += pt.spinY * dt;

            float s = pt.size * (1.0F - p * 0.48F);
            if (s <= 0.01F) {
                continue;
            }
            int col = ColorMath.lerp(c1, c2, pt.colorMix);
            int fillCol = ColorMath.multiplyAlpha(col, fadeOut * 0.48F);
            int edgeCol = ColorMath.multiplyAlpha(ColorMath.brighter(col, 0.35F), fadeOut * 0.92F);
            drawRotatedCube(pt.x, pt.y, pt.z, s, pt.rotX, pt.rotY, fillCol, edgeCol);

            if (glowTex != null && bloomVal > 0.05F) {
                int gc = ColorMath.multiplyAlpha(col, fadeOut * 0.24F * Math.min(1.5F, bloomVal));
                Render3DUtils.drawTexturedBillboard(glowTex, pt.x, pt.y, pt.z, s * 3.4F, 0.0F, gc, true);
            }
        }
        if (p < 0.45F) {
            float rp = p / 0.45F;
            float rad = (0.3F + easeOutCubic(rp) * 1.9F) * fx.scale;
            float a = (1.0F - rp) * 0.65F;
            drawHorizontalRing(fx.x, fx.y + 0.06, fx.z, rad, 0.08F * fx.scale, c1, c2, a);
        }
    }

    private void renderSoul(DeathFX fx, float p, int c1, int c2, float bloomVal,
                            @Nullable Identifier glowTex, @Nullable Identifier sparkTex) {
        float fadeIn = Math.min(1.0F, p / 0.12F);
        float fadeOut = 1.0F - (float) Math.pow(Math.max(0.0F, (p - 0.55F) / 0.45F), 1.5);
        float alpha = fadeIn * fadeOut;
        float riseY = easeOutQuad(p) * 3.8F * fx.scale;
        double orbY = fx.y + fx.height * 0.55 + riseY;

        if (p < 0.65F) {
            float rp = p / 0.65F;
            float rad = (0.28F + easeOutCubic(rp) * 1.65F) * fx.scale;
            drawHorizontalRing(fx.x, fx.y + 0.06, fx.z, rad, 0.07F * fx.scale, c1, c2, (1.0F - rp) * 0.72F);
        }

        int segs = 28;
        double prevX = fx.x, prevY = fx.y + 0.1, prevZ = fx.z;
        for (int i = 1; i <= segs; i++) {
            float u = i / (float) segs;
            float h = u * (float) (orbY - fx.y);
            double ang = u * 9.5 + p * 7.5;
            double rad = Math.sin(u * Math.PI) * 0.38 * fx.scale * (1.0 - p * 0.35);
            double px = fx.x + Math.cos(ang) * rad;
            double py = fx.y + 0.1 + h;
            double pz = fx.z + Math.sin(ang) * rad;
            float ua = (float) Math.pow(u, 1.35) * alpha;
            int col = ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, u), ua * 0.85F);
            Render3DUtils.drawLine(prevX, prevY, prevZ, px, py, pz, col, col, 2.5F, true);
            prevX = px;
            prevY = py;
            prevZ = pz;
        }

        if (glowTex != null) {
            float orbSize = (0.72F + 0.25F * (float) Math.sin(p * 14.0)) * fx.scale * (1.0F - p * 0.30F);
            Render3DUtils.drawTexturedBillboard(glowTex, fx.x, orbY, fx.z, orbSize * (1.2F + bloomVal * 0.55F), 0.0F,
                    ColorMath.multiplyAlpha(c1, alpha * 0.55F), true);
            Render3DUtils.drawTexturedBillboard(glowTex, fx.x, orbY, fx.z, orbSize * 0.65F, 0.0F,
                    ColorMath.multiplyAlpha(ColorMath.brighter(c2, 0.45F), alpha * 0.95F), true);
        }

        if (sparkTex != null) {
            for (Particle pt : fx.particles) {
                double ang = pt.x + p * pt.vy;
                double rad = pt.y * (1.0 - p * 0.45);
                double py = fx.y + pt.z + p * pt.vx * 1.4F;
                double px = fx.x + Math.cos(ang) * rad;
                double pz = fx.z + Math.sin(ang) * rad;
                int col = ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, pt.colorMix), alpha * 0.85F);
                Render3DUtils.drawTexturedBillboard(sparkTex, px, py, pz, pt.size, (float) ang, col, true);
            }
        }
    }

    private void renderPillar(DeathFX fx, float p, int c1, int c2, float bloomVal,
                              @Nullable Identifier glowTex, @Nullable Identifier sparkTex) {
        float fadeIn = Math.min(1.0F, p / 0.10F);
        float fadeOut = 1.0F - (float) Math.pow(Math.max(0.0F, (p - 0.35F) / 0.65F), 1.45);
        float alpha = fadeIn * fadeOut;

        float pillarRadius = (0.58F - p * 0.24F) * fx.scale;
        float coreRadius = pillarRadius * 0.42F;
        double topY = fx.y + 18.0 * fx.scale;
        int sides = 28;

        for (int i = 0; i < sides; i++) {
            double a0 = (Math.PI * 2.0 * i) / sides;
            double a1 = (Math.PI * 2.0 * (i + 1)) / sides;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1s = Math.cos(a1), s1s = Math.sin(a1);

            int botOuter = ColorMath.multiplyAlpha(c1, alpha * 0.42F * (0.75F + 0.35F * Math.min(1.5F, bloomVal)));
            int topOuter = ColorMath.multiplyAlpha(c2, 0.0F);
            Render3DUtils.drawQuad(
                    fx.x + c0 * pillarRadius, fx.y, fx.z + s0 * pillarRadius,
                    fx.x + c1s * pillarRadius, fx.y, fx.z + s1s * pillarRadius,
                    fx.x + c1s * pillarRadius, topY, fx.z + s1s * pillarRadius,
                    fx.x + c0 * pillarRadius, topY, fx.z + s0 * pillarRadius,
                    botOuter, botOuter, topOuter, topOuter, true
            );

            int botCore = ColorMath.multiplyAlpha(ColorMath.brighter(c2, 0.42F), alpha * 0.68F);
            int topCore = ColorMath.multiplyAlpha(c2, 0.0F);
            Render3DUtils.drawQuad(
                    fx.x + c0 * coreRadius, fx.y, fx.z + s0 * coreRadius,
                    fx.x + c1s * coreRadius, fx.y, fx.z + s1s * coreRadius,
                    fx.x + c1s * coreRadius, topY * 0.78, fx.z + s1s * coreRadius,
                    fx.x + c0 * coreRadius, topY * 0.78, fx.z + s0 * coreRadius,
                    botCore, botCore, topCore, topCore, true
            );
        }

        for (int rIdx = 0; rIdx < 3; rIdx++) {
            float rp = Math.clamp((p - rIdx * 0.12F) / 0.68F, 0.0F, 1.0F);
            if (rp <= 0.0F || rp >= 1.0F) {
                continue;
            }
            float rad = (0.35F + easeOutCubic(rp) * (2.2F + rIdx * 0.55F)) * fx.scale;
            drawHorizontalRing(fx.x, fx.y + 0.05 + rIdx * 0.03, fx.z, rad, 0.09F * fx.scale, c1, c2, (1.0F - rp) * 0.78F);
        }

        if (sparkTex != null) {
            for (Particle pt : fx.particles) {
                double ang = pt.x + p * pt.vy;
                double rad = pt.y * (1.0 - p * 0.35);
                double py = fx.y + pt.z + p * pt.vx * 2.8F;
                double px = fx.x + Math.cos(ang) * rad;
                double pz = fx.z + Math.sin(ang) * rad;
                int col = ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, pt.colorMix), alpha * 0.90F);
                Render3DUtils.drawTexturedBillboard(sparkTex, px, py, pz, pt.size, (float) ang, col, true);
            }
        }
        if (glowTex != null) {
            Render3DUtils.drawTexturedBillboard(glowTex, fx.x, fx.y + 0.4, fx.z, 2.8F * fx.scale, 0.0F,
                    ColorMath.multiplyAlpha(c1, alpha * 0.42F), true);
        }
    }

    private void renderGroundScorches(float dt, double timeSec, float bloomVal) {
        if (groundScorches.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        Iterator<GroundScorch> it = groundScorches.iterator();
        while (it.hasNext()) {
            GroundScorch sc = it.next();
            float age = (now - sc.startNanos) / 1.0E9F;
            if (age >= sc.lifetime) {
                it.remove();
                continue;
            }
            float p = Math.clamp(age / sc.lifetime, 0.0F, 1.0F);
            float expand = easeOutCubic(Math.min(1.0F, age / 0.22F));
            float radius = sc.maxRadius * (0.28F + 0.72F * expand);

            float sootFade = p < 0.58F ? 1.0F : 1.0F - easeInQuad((p - 0.58F) / 0.42F);
            int sootArgb = ColorMath.multiplyAlpha(0xFF0A0810, sootFade * 0.94F);

            float crackT = Math.clamp(age / BH_CRACK_COOL_SEC, 0.0F, 1.0F);
            float crackFade = (1.0F - easeOutQuad(crackT)) * (0.85F + 0.15F * Math.min(1.5F, bloomVal));
            int glowColor = style.is("Радуга")
                    ? ColorMath.hsbArgb((float) ((timeSec * 0.22 + sc.seed) % 1.0), 0.75F, 1.0F)
                    : ColorMath.lerp(sc.c1, sc.c2, crackT * 0.65F);
            int cooledCol = ColorMath.lerp(glowColor, 0xFFFF6828, crackT * 0.42F);
            int crackArgb = crackFade > 0.006F ? ColorMath.multiplyAlpha(cooledCol, Math.min(1.0F, crackFade)) : 0;

            BlackHoleRenderer.drawGroundScorch(sc.x, sc.groundY, sc.z, radius, sootArgb, crackArgb, sc.rotation);
        }
    }

    private void renderBlackHole(DeathFX fx, float p, float dt, long now, int c1, int c2, float bloomVal,
                                 @Nullable Identifier glowTex) {
        double cx = fx.bhX;
        double cy = fx.bhY;
        double cz = fx.bhZ;
        double groundY = fx.groundY;
        float s = fx.scale;
        float bloomClamped = Math.min(1.6F, Math.max(0.2F, bloomVal));

        if (p < BH_EXPLODE_AT) {
            if (!fx.renderedLiveThisFrame) {
                BlackHoleSuctionData ghostSuction = computeSuctionData(fx, p, fx.x, fx.y, fx.z);
                float tintFade = Math.max(0.0F, 1.0F - Math.max(0.0F, ghostSuction.progress() - 0.65F) / 0.35F);
                int ghostTint = ColorMath.lerp(0xFFFFFFFF, c2, ghostSuction.progress() * 0.65F);
                BlackHoleSuctionGhost.renderGhost(
                        fx.entityId, fx.x, fx.y, fx.z,
                        ghostSuction,
                        ColorMath.multiplyAlpha(ghostTint, tintFade)
                );
            }

            float openT = Math.min(1.0F, p / 0.16F);
            float openScale = easeOutBack(openT);
            float collapse = 1.0F;
            float crunchBoost = 0.0F;
            if (p > BH_SUCTION_END) {
                float ct = Math.clamp((p - BH_SUCTION_END) / (BH_EXPLODE_AT - BH_SUCTION_END), 0.0F, 1.0F);
                collapse = Math.max(0.06F, 1.0F - easeInCubic(ct) * 0.94F);
                crunchBoost = ct;
            }

            float pulse = 1.0F + 0.055F * (float) Math.sin(fx.age * 13.5);
            float rScale = Math.max(0.02F, openScale * collapse * pulse) * s;
            float alpha = Math.min(1.0F, p / 0.09F);

            if (glowTex != null && bloomVal > 0.05F) {
                Render3DUtils.drawTexturedBillboard(
                        glowTex, cx, cy, cz,
                        (2.8F + crunchBoost * 1.4F) * rScale,
                        0.0F,
                        ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, 0.45F), alpha * 0.32F * bloomClamped),
                        true
                );
            }

            float spinSpeed = 2.6F + p * 6.5F + crunchBoost * 14.0F;
            float diskSpin = fx.age * spinSpeed * 0.55F + fx.seed * 6.28F;
            BlackHoleRenderer.drawTiltedDisk(
                    cx, cy, cz,
                    1.68F * rScale,
                    0.46F + 0.12F * (float) Math.sin(fx.age * 1.7),
                    0.22F * (float) Math.cos(fx.age * 1.3),
                    diskSpin,
                    ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, 0.25F), alpha * (0.85F + crunchBoost * 0.15F))
            );
            BlackHoleRenderer.drawTiltedDisk(
                    cx, cy, cz,
                    1.28F * rScale,
                    -0.68F + 0.10F * (float) Math.cos(fx.age * 2.1),
                    -0.30F,
                    -diskSpin * 1.35F + 1.4F,
                    ColorMath.multiplyAlpha(ColorMath.brighter(c2, 0.22F), alpha * 0.62F * Math.min(1.3F, bloomClamped))
            );

            BlackHoleRenderer.drawVoidBillboard(
                    cx, cy, cz,
                    1.32F * rScale,
                    ColorMath.multiplyAlpha(c1, alpha)
            );

            int ringCol = ColorMath.lerp(c1, 0xFFFFFFFF, crunchBoost * 0.78F);
            BlackHoleRenderer.drawPhotonRingBillboard(
                    cx, cy, cz,
                    1.92F * rScale,
                    diskSpin * 0.4F,
                    ColorMath.multiplyAlpha(ringCol, alpha * (0.92F + crunchBoost * 0.08F))
            );

            for (Particle pt : fx.particles) {
                float cycle = (float) ((fx.age * (1.25 + pt.vx * 0.14) / fx.lifetime + pt.vy) % 1.0);
                float localPull = easeInQuad(cycle);
                double rad = pt.y * (1.0 - localPull * 0.90) * (0.65 + 0.35 * collapse);
                double ang = pt.x + fx.age * pt.vx * (0.75 + localPull * 1.45);
                double dy = pt.z * (1.0 - localPull * 0.88);
                double px = cx + Math.cos(ang) * rad;
                double py = cy + dy;
                double pz = cz + Math.sin(ang) * rad;

                double vx = -Math.sin(ang) * pt.vx * rad * 0.45 - Math.cos(ang) * (1.8 + localPull * 5.2);
                double vy = -dy * (2.2 + localPull * 3.5);
                double vz = Math.cos(ang) * pt.vx * rad * 0.45 - Math.sin(ang) * (1.8 + localPull * 5.2);

                float streakAlpha = alpha * Math.min(1.0F, cycle * 4.0F) * (1.0F - Math.max(0.0F, (cycle - 0.82F) / 0.18F));
                int col = ColorMath.lerp(ColorMath.lerp(c1, c2, pt.colorMix), 0xFFFFFFFF, localPull * 0.68F);
                int headCol = ColorMath.multiplyAlpha(col, streakAlpha * 0.92F);
                int tailCol = col & 0x00FFFFFF;
                float len = pt.rotX * (0.55F + localPull * 0.95F);
                BlackHoleRenderer.drawVelocityStreak(px, py, pz, vx, vy, vz, len, pt.size * 0.65F, headCol, tailCol);
            }

            float gPulse = (fx.age * 1.35F) % 1.0F;
            float gRad = (1.85F - easeOutQuad(gPulse) * 1.45F) * s * Math.min(1.0F, openT * 1.2F);
            drawHorizontalRing(cx, groundY + 0.04, cz, Math.max(0.18F, gRad), 0.14F * s, c1, c2,
                    alpha * (float) Math.sin(gPulse * Math.PI) * 0.55F);

            if (crunchBoost > 0.25F && glowTex != null) {
                float fp = (crunchBoost - 0.25F) / 0.75F;
                Render3DUtils.drawTexturedBillboard(
                        glowTex, cx, cy, cz,
                        (0.45F + fp * 2.2F) * s,
                        0.0F,
                        ColorMath.multiplyAlpha(0xFFFFFFFF, easeInQuad(fp) * 0.96F),
                        true
                );
            }
            return;
        }

        if (!fx.exploded) {
            fx.exploded = true;
            if (fx.entityId != -1) {
                BlackHoleSuctionGhost.removeEntity(fx.entityId);
            }
            if (sound.isEnabled()) {
                float vol = soundVolume.floatValue();
                if (vol > 0.01F) {
                    playLocal(new Vec3(cx, cy, cz), BH_SOUND_EXPLOSION, vol * 1.15F, 0.94F + fx.seed * 0.12F);
                }
            }
            if (groundScorches.size() >= 14) {
                groundScorches.remove(0);
            }
            groundScorches.add(new GroundScorch(
                    cx, groundY, cz,
                    2.65F * s,
                    now,
                    BH_SCORCH_LIFETIME_SEC,
                    c1, c2,
                    fx.seed * (float) (Math.PI * 2.0),
                    fx.seed
            ));
        }

        float ep = Math.clamp((p - BH_EXPLODE_AT) / (1.0F - BH_EXPLODE_AT), 0.0F, 1.0F);
        float expAge = fx.age - fx.lifetime * BH_EXPLODE_AT;

        if (ep < 0.42F && glowTex != null) {
            float fp = ep / 0.42F;
            float flashAlpha = (float) Math.pow(1.0F - fp, 2.1);
            Render3DUtils.drawTexturedBillboard(
                    glowTex, cx, cy, cz,
                    (2.2F + easeOutCubic(fp) * 6.5F) * s,
                    0.0F,
                    ColorMath.multiplyAlpha(ColorMath.lerp(0xFFFFFFFF, c2, fp * 0.55F), flashAlpha * 0.98F),
                    true
            );
            Render3DUtils.drawTexturedBillboard(
                    glowTex, cx, cy, cz,
                    (3.4F + easeOutCubic(fp) * 8.2F) * s,
                    0.0F,
                    ColorMath.multiplyAlpha(c1, flashAlpha * 0.55F * bloomClamped),
                    true
            );
        }

        if (ep < 0.88F) {
            float fbP = ep / 0.88F;
            float fbRadius = (0.35F + easeOutCubic(fbP) * 2.65F) * s;
            float fbAlpha = Math.max(0.0F, 1.0F - (float) Math.pow(fbP, 1.35));
            int fbCol = ColorMath.lerp(ColorMath.brighter(c2, 0.35F), c1, fbP * 0.72F);
            BlackHoleRenderer.drawFireballSphere(cx, cy, cz, fbRadius, expAge, 0.95F + fbP * 0.65F,
                    ColorMath.multiplyAlpha(fbCol, fbAlpha));

            if (fbP < 0.65F) {
                float coreP = fbP / 0.65F;
                float coreR = fbRadius * (0.64F - coreP * 0.14F);
                int coreCol = ColorMath.lerp(0xFFFFFFFF, c2, coreP * 0.65F);
                BlackHoleRenderer.drawFireballSphere(cx, cy, cz, coreR, expAge * 1.4F + 2.1F, 1.25F,
                        ColorMath.multiplyAlpha(coreCol, (1.0F - coreP) * 0.92F));
            }
        }

        if (ep < 0.72F) {
            float sp = ep / 0.72F;
            float domeR = (0.45F + easeOutCubic(sp) * 4.85F) * s;
            float domeA = (float) Math.pow(1.0F - sp, 1.55) * 0.78F;
            BlackHoleRenderer.drawShockwaveDome(cx, groundY + 0.03, cz, domeR, 0.62F,
                    ColorMath.multiplyAlpha(ColorMath.lerp(c2, 0xFFFFFFFF, 0.35F), domeA));
        }

        for (int rIdx = 0; rIdx < 2; rIdx++) {
            float rp = Math.clamp((ep - rIdx * 0.10F) / 0.74F, 0.0F, 1.0F);
            if (rp <= 0.0F || rp >= 1.0F) {
                continue;
            }
            float rad = (0.42F + easeOutCubic(rp) * (4.15F + rIdx * 1.25F)) * s;
            float width = (0.34F - rp * 0.16F) * s;
            drawHorizontalRing(cx, groundY + 0.055 + rIdx * 0.025, cz, rad, Math.max(0.08F, width),
                    c1, ColorMath.brighter(c2, 0.42F), (1.0F - rp) * (rIdx == 0 ? 0.92F : 0.60F));
        }

        float smokeGlobalFade = ep < 0.68F ? 1.0F : 1.0F - easeInQuad((ep - 0.68F) / 0.32F);
        int smokeTint = ColorMath.lerp(c1, c2, 0.42F);
        for (Particle puff : fx.smokePuffs) {
            double drag = Math.exp(-3.1 * dt);
            puff.vx *= drag;
            puff.vz *= drag;
            puff.vy = puff.vy * Math.exp(-1.9 * dt) + 0.65 * dt;
            puff.x += puff.vx * dt;
            puff.y += puff.vy * dt;
            puff.z += puff.vz * dt;
            puff.rotX += puff.spinX * dt;

            float puffSize = puff.size * (0.58F + easeOutCubic(Math.min(1.0F, ep * 1.4F)) * 1.35F);
            float puffAlpha = Math.min(1.0F, ep / 0.10F) * smokeGlobalFade * (0.72F + 0.25F * puff.colorMix);
            BlackHoleRenderer.drawSmokeBillboard(
                    puff.x, puff.y, puff.z,
                    puffSize,
                    puff.rotX,
                    ColorMath.multiplyAlpha(smokeTint, puffAlpha)
            );
        }

        float floorY = (float) groundY + 0.05F;
        for (Particle st : fx.blastStreaks) {
            double drag = Math.exp(-1.35 * dt);
            st.vx *= drag;
            st.vy = st.vy * drag - 10.5 * dt;
            st.vz *= drag;
            st.x += st.vx * dt;
            st.y += st.vy * dt;
            st.z += st.vz * dt;
            if (st.y < floorY) {
                st.y = floorY;
                st.vy = Math.abs(st.vy) * 0.42;
                st.vx *= 0.68;
                st.vz *= 0.68;
                if (glowTex != null && st.vx * st.vx + st.vz * st.vz > 2.5) {
                    Render3DUtils.drawTexturedBillboard(glowTex, st.x, st.y + 0.05, st.z,
                            0.32F * s, 0.0F,
                            ColorMath.multiplyAlpha(c2, (1.0F - ep) * 0.65F), true);
                }
            }
            float streakAlpha = Math.max(0.0F, 1.0F - (float) Math.pow(ep, 1.15));
            int col = ColorMath.lerp(ColorMath.lerp(0xFFFFFFFF, c2, 0.35F + ep * 0.45F), c1, st.colorMix * 0.55F);
            int headCol = ColorMath.multiplyAlpha(col, streakAlpha * 0.96F);
            int tailCol = col & 0x00FFFFFF;
            float speedFactor = (float) Math.min(1.4, Math.sqrt(st.vx * st.vx + st.vy * st.vy + st.vz * st.vz) / 6.5);
            BlackHoleRenderer.drawVelocityStreak(
                    st.x, st.y, st.z,
                    st.vx, st.vy, st.vz,
                    st.rotX * (0.45F + 0.85F * speedFactor),
                    st.size * (0.7F + 0.3F * (1.0F - ep)),
                    headCol, tailCol
            );
        }
    }

    private void renderSakura(DeathFX fx, float p, float dt, int c1, int c2, float bloomVal,
                              @Nullable Identifier sakuraTex, @Nullable Identifier glowTex) {
        int pinkA = ColorMath.lerp(0xFFFFA8D4, c1, style.is("Моно") ? 0.85F : 0.30F);
        int pinkB = ColorMath.lerp(0xFFFFD8EC, c2, style.is("Моно") ? 0.85F : 0.25F);
        float fadeOut = 1.0F - (float) Math.pow(Math.max(0.0F, (p - 0.55F) / 0.45F), 1.5);

        for (Particle pt : fx.particles) {
            double drag = Math.exp(-2.1 * dt);
            pt.vx = pt.vx * drag + Math.sin(p * 7.0 + pt.rotY) * 0.85 * dt;
            pt.vy = (pt.vy - 1.35 * dt) * drag + Math.cos(p * 5.0 + pt.rotY) * 0.35 * dt;
            pt.vz = pt.vz * drag + Math.cos(p * 6.5 + pt.rotY) * 0.85 * dt;
            pt.x += pt.vx * dt;
            pt.y += pt.vy * dt;
            pt.z += pt.vz * dt;
            pt.rotX += pt.spinX * dt;

            int col = ColorMath.lerp(pinkA, pinkB, pt.colorMix);
            int pc = ColorMath.multiplyAlpha(col, fadeOut * 0.95F);
            if (sakuraTex != null) {
                Render3DUtils.drawTexturedBillboard(sakuraTex, pt.x, pt.y, pt.z, pt.size, pt.rotX, pc, true);
            }
            if (glowTex != null && bloomVal > 0.05F) {
                Render3DUtils.drawTexturedBillboard(glowTex, pt.x, pt.y, pt.z, pt.size * 2.1F, 0.0F,
                        ColorMath.multiplyAlpha(col, fadeOut * 0.22F * Math.min(1.5F, bloomVal)), true);
            }
        }
        if (p < 0.55F) {
            float rp = p / 0.55F;
            float rad = (0.3F + easeOutCubic(rp) * 1.85F) * fx.scale;
            drawHorizontalRing(fx.x, fx.y + 0.06, fx.z, rad, 0.07F * fx.scale, pinkA, pinkB, (1.0F - rp) * 0.60F);
        }
    }

    private static void drawHorizontalRing(double cx, double cy, double cz, float radius, float width,
                                           int c1, int c2, float alpha) {
        if (alpha <= 0.005F) {
            return;
        }
        int segs = 48;
        float rIn = Math.max(0.01F, radius - width * 0.5F);
        float rOut = radius + width * 0.5F;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            double co0 = Math.cos(a0), si0 = Math.sin(a0);
            double co1 = Math.cos(a1), si1 = Math.sin(a1);
            int col0 = ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, 0.5F + 0.5F * (float) co0), alpha);
            int col1 = ColorMath.multiplyAlpha(ColorMath.lerp(c1, c2, 0.5F + 0.5F * (float) co1), alpha);
            int outer0 = col0 & 0x00FFFFFF;
            int outer1 = col1 & 0x00FFFFFF;

            Render3DUtils.drawQuad(
                    cx + co0 * rIn, cy, cz + si0 * rIn,
                    cx + co1 * rIn, cy, cz + si1 * rIn,
                    cx + co1 * rOut, cy, cz + si1 * rOut,
                    cx + co0 * rOut, cy, cz + si0 * rOut,
                    col0, col1, outer1, outer0, true
            );
            Render3DUtils.drawLine(
                    cx + co0 * radius, cy, cz + si0 * radius,
                    cx + co1 * radius, cy, cz + si1 * radius,
                    ColorMath.brighter(col0, 0.25F), ColorMath.brighter(col1, 0.25F), 2.0F, true
            );
        }
    }

    private static void drawRotatedCube(double cx, double cy, double cz, float halfSize,
                                        float rx, float ry, int fillCol, int edgeCol) {
        float cosX = (float) Math.cos(rx), sinX = (float) Math.sin(rx);
        float cosY = (float) Math.cos(ry), sinY = (float) Math.sin(ry);

        double[][] v = new double[8][3];
        int idx = 0;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    float x = sx * halfSize;
                    float y = sy * halfSize;
                    float z = sz * halfSize;
                    float y1 = y * cosX - z * sinX;
                    float z1 = y * sinX + z * cosX;
                    float x2 = x * cosY + z1 * sinY;
                    float z2 = -x * sinY + z1 * cosY;
                    v[idx][0] = cx + x2;
                    v[idx][1] = cy + y1;
                    v[idx][2] = cz + z2;
                    idx++;
                }
            }
        }
        int[][] faces = {
                {0, 1, 3, 2}, {4, 6, 7, 5},
                {0, 4, 5, 1}, {2, 3, 7, 6},
                {0, 2, 6, 4}, {1, 5, 7, 3}
        };
        for (int[] f : faces) {
            Render3DUtils.drawQuad(
                    v[f[0]][0], v[f[0]][1], v[f[0]][2],
                    v[f[1]][0], v[f[1]][1], v[f[1]][2],
                    v[f[2]][0], v[f[2]][1], v[f[2]][2],
                    v[f[3]][0], v[f[3]][1], v[f[3]][2],
                    fillCol, true
            );
        }
        int[][] edges = {
                {0, 1}, {1, 3}, {3, 2}, {2, 0},
                {4, 5}, {5, 7}, {7, 6}, {6, 4},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] e : edges) {
            Render3DUtils.drawLine(
                    v[e[0]][0], v[e[0]][1], v[e[0]][2],
                    v[e[1]][0], v[e[1]][1], v[e[1]][2],
                    edgeCol, edgeCol, 1.4F, true
            );
        }
    }

    private static void drawOpaqueSphere(double cx, double cy, double cz, float radius, int argb) {
        int stacks = 10;
        int slices = 16;
        for (int i = 0; i < stacks; i++) {
            double phi0 = Math.PI * i / stacks;
            double phi1 = Math.PI * (i + 1) / stacks;
            double sp0 = Math.sin(phi0), cp0 = Math.cos(phi0);
            double sp1 = Math.sin(phi1), cp1 = Math.cos(phi1);
            for (int j = 0; j < slices; j++) {
                double th0 = Math.PI * 2.0 * j / slices;
                double th1 = Math.PI * 2.0 * (j + 1) / slices;
                double ct0 = Math.cos(th0), st0 = Math.sin(th0);
                double ct1 = Math.cos(th1), st1 = Math.sin(th1);

                Render3DUtils.drawOpaqueTriangle(
                        cx + radius * sp0 * ct0, cy + radius * cp0, cz + radius * sp0 * st0,
                        cx + radius * sp1 * ct0, cy + radius * cp1, cz + radius * sp1 * st0,
                        cx + radius * sp1 * ct1, cy + radius * cp1, cz + radius * sp1 * st1,
                        argb, argb, argb
                );
                Render3DUtils.drawOpaqueTriangle(
                        cx + radius * sp0 * ct0, cy + radius * cp0, cz + radius * sp0 * st0,
                        cx + radius * sp1 * ct1, cy + radius * cp1, cz + radius * sp1 * st1,
                        cx + radius * sp0 * ct1, cy + radius * cp0, cz + radius * sp0 * st1,
                        argb, argb, argb
                );
            }
        }
    }

    private static void drawTiltedTorus(double cx, double cy, double cz, float majorR, float minorR,
                                        float tiltX, float spinY, int c1, int c2) {
        int segs = 36;
        float cosT = (float) Math.cos(tiltX), sinT = (float) Math.sin(tiltX);
        float cosS = (float) Math.cos(spinY), sinS = (float) Math.sin(spinY);
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float w = 0.5F + 0.5F * (float) Math.cos(a0 * 2.0 + spinY);
            int col = ColorMath.lerp(c1, c2, w);

            double x0 = Math.cos(a0) * majorR, z0 = Math.sin(a0) * majorR;
            double x1 = Math.cos(a1) * majorR, z1 = Math.sin(a1) * majorR;
            double y0 = -z0 * sinT, rz0 = z0 * cosT;
            double y1 = -z1 * sinT, rz1 = z1 * cosT;
            double wx0 = cx + x0 * cosS + rz0 * sinS, wz0 = cz - x0 * sinS + rz0 * cosS;
            double wx1 = cx + x1 * cosS + rz1 * sinS, wz1 = cz - x1 * sinS + rz1 * cosS;

            Render3DUtils.drawLine(wx0, cy + y0, wz0, wx1, cy + y1, wz1, col, col, 3.0F + minorR * 25.0F, true);
        }
    }

    private boolean matchesTarget(LivingEntity entity) {
        if (targets.is(TARGET_PLAYERS)) {
            return entity instanceof Player;
        }
        return true;
    }

    private int resolveSecondaryArgb(int primaryArgb) {
        if (style.is("Градиент")) {
            return GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
        }
        return primaryArgb;
    }

    private static float easeOutQuad(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv;
    }

    private static float easeInQuad(float t) {
        return t * t;
    }

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float u = t - 1.0F;
        return 1.0F + c3 * u * u * u + c1 * u * u;
    }

    private static final class TrackedTarget {
        Vec3 pos;
        float width;
        float height;
        final long hitNanos;

        TrackedTarget(Vec3 pos, float width, float height, long hitNanos) {
            this.pos = pos;
            this.width = width;
            this.height = height;
            this.hitNanos = hitNanos;
        }
    }

    private static final class DeathFX {
        final String kind;
        final int entityId;
        final double x, y, z, groundY;
        double bhX, bhY, bhZ;
        final float width, height, scale, lifetime, seed;
        final long startNanos;
        final List<Particle> particles = new ArrayList<>();
        final List<Particle> smokePuffs = new ArrayList<>();
        final List<Particle> blastStreaks = new ArrayList<>();
        float age;
        boolean exploded;
        boolean renderedLiveThisFrame;

        DeathFX(String kind, int entityId, double x, double y, double z, double groundY,
                float width, float height, float scale, float lifetime, float seed) {
            this.kind = kind;
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.groundY = groundY;
            this.bhX = x;
            this.bhY = y + height * 0.6;
            this.bhZ = z;
            this.width = width;
            this.height = height;
            this.scale = scale;
            this.lifetime = Math.max(0.4F, lifetime);
            this.seed = seed;
            this.startNanos = System.nanoTime();
        }
    }

    private static final class GroundScorch {
        final double x, groundY, z;
        final float maxRadius, lifetime, rotation, seed;
        final long startNanos;
        final int c1, c2;

        GroundScorch(double x, double groundY, double z, float maxRadius,
                     long startNanos, float lifetime, int c1, int c2, float rotation, float seed) {
            this.x = x;
            this.groundY = groundY;
            this.z = z;
            this.maxRadius = maxRadius;
            this.startNanos = startNanos;
            this.lifetime = lifetime;
            this.c1 = c1;
            this.c2 = c2;
            this.rotation = rotation;
            this.seed = seed;
        }
    }

    private static final class Particle {
        double x, y, z, vx, vy, vz;
        final float size;
        float rotX, rotY;
        final float spinX, spinY;
        final float colorMix;

        Particle(double x, double y, double z, double vx, double vy, double vz,
                 float size, float rotX, float spinX, float spinY, float colorMix) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.rotX = rotX;
            this.spinX = spinX;
            this.spinY = spinY;
            this.colorMix = colorMix;
        }
    }
}
