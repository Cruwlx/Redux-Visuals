package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.ColorMath;
import com.ion.redux.client.render.particles.WorldParticleSystem;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class Trails extends Module {
    private static final int MAX_POINTS = 260;
    private static final double MIN_SAMPLE_DIST_SQR = 0.036 * 0.036;
    private static final double MAX_TELEPORT_JUMP_SQR = 36.0;
    private final SliderSetting duration = addSetting(new SliderSetting("Длина", 0.75F, 0.25F, 2.00F, 0.05F, "с"));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.60F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting scale = addSetting(new SliderSetting("Масштаб", 1.00F, 0.50F, 1.80F, 0.05F, "x"));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));
    private final ModeSetting firstPerson = addSetting(new ModeSetting(
            "От 1-го лица",
            "Выкл",
            List.of("Выкл", "Вкл")
    ));

    private final GroupSetting particlesGroup = addSetting(new GroupSetting("Партиклы"));
    private final BooleanSetting particlesEnabled = addSetting(new BooleanSetting("Включить", true));
    private final MultiModeSetting particleModes3D = addSetting(new MultiModeSetting(
            "3D режимы",
            WorldParticleSystem.PROCEDURAL_MODES,
            Set.of()
    ).visible(particlesEnabled::isEnabled));
    private final SliderSetting particleSize = addSetting(new SliderSetting("Размер", 0.22F, 0.08F, 0.50F, 0.01F)
            .visible(particlesEnabled::isEnabled));
    private final SliderSetting particleCount = addSetting(new SliderSetting("Количество", 8.0F, 1.0F, 24.0F, 1.0F)
            .visible(particlesEnabled::isEnabled));
    private final SliderSetting particleSpreadForce = addSetting(new SliderSetting("Сила разлёта", 1.00F, 0.10F, 3.50F, 0.05F, "x")
            .visible(particlesEnabled::isEnabled));
    private final SliderSetting particleSpreadSpeed = addSetting(new SliderSetting("Скорость разлёта", 1.00F, 0.25F, 3.00F, 0.05F, "x")
            .visible(particlesEnabled::isEnabled));
    private final SliderSetting particleLifetime = addSetting(new SliderSetting("Время жизни", 0.90F, 0.30F, 2.50F, 0.05F, "с")
            .visible(particlesEnabled::isEnabled));
    private final SliderSetting particleGravity = addSetting(new SliderSetting("Гравитация", 1.65F, 0.00F, 10.00F, 0.05F)
            .visible(particlesEnabled::isEnabled));

    private final Deque<TrailPoint> points = new ArrayDeque<>();
    private final WorldParticleSystem particleSystem = new WorldParticleSystem();
    private @Nullable ClientLevel lastLevel;
    private long lastFrameNanos;
    private float moveCooldown;
    private double cumulativeArc;

    private final double[] rx = new double[MAX_POINTS + 1];
    private final double[] ryBot = new double[MAX_POINTS + 1];
    private final double[] ryCenter = new double[MAX_POINTS + 1];
    private final double[] rz = new double[MAX_POINTS + 1];
    private final float[] rLife = new float[MAX_POINTS + 1];
    private final double[] rWorldArc = new double[MAX_POINTS + 1];

    public Trails() {
        super("Trails", "Классический светящийся 3D-шлейф", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        resetHistory();
    }

    @Override
    protected void onDisable() {
        resetHistory();
    }

    private void resetHistory() {
        points.clear();
        particleSystem.clear();
        lastLevel = null;
        lastFrameNanos = System.nanoTime();
        moveCooldown = 0.0F;
        cumulativeArc = 0.0;
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || !player.isAlive() || player.isRemoved()) {
            resetHistory();
            return;
        }
        if (level != lastLevel) {
            points.clear();
            particleSystem.clear();
            cumulativeArc = 0.0;
            moveCooldown = 0.0F;
            lastLevel = level;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = nowNanos;
        long maxAgeNanos = (long) (duration.floatValue() * 1.0E9F);
        float partialTicks = event.partialTicks();
        Vec3 livePos = player.getPosition(partialTicks);
        double liveBottomY = livePos.y + 0.06;
        double liveTopY = livePos.y + Math.max(0.45, player.getBbHeight() * BabyBoy.scale(player) - 0.02);
        Vec3 delta = player.getDeltaMovement();

        recordPoint(livePos.x, liveBottomY, liveTopY, livePos.z, nowNanos, maxAgeNanos);

        int rawBaseArgb = GuiTheme.accentColor().argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        int primaryArgb = 0xFF000000 | (rawBaseArgb & 0xFFFFFF);
        int secondaryArgb = ColorMath.brighter(primaryArgb, 0.38F);
        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;
        boolean hideFirstPerson = firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson();
        Vec3 camPos = event.cameraPos();

        moveCooldown = Math.max(0.0F, moveCooldown - dt);
        double horizSpeed = Math.hypot(delta.x, delta.z);
        if (particlesEnabled.isEnabled() && !hideFirstPerson && masterAlpha > 0.002F
                && (player.isSprinting() || horizSpeed > 0.085) && moveCooldown <= 0.0F) {
            moveCooldown = 0.055F;
            int alphaMask = Math.round(Math.min(1.0F, masterAlpha * 1.55F) * 255.0F) << 24;
            particleSystem.spawnMoveStep(
                    livePos.x, liveBottomY + (liveTopY - liveBottomY) * 0.48, livePos.z,
                    Set.of("Heart"),
                    particleModes3D.get(),
                    particleSize.floatValue(),
                    Math.round(particleCount.floatValue()),
                    particleLifetime.floatValue(),
                    alphaMask | (primaryArgb & 0xFFFFFF),
                    alphaMask | (secondaryArgb & 0xFFFFFF),
                    true,
                    false,
                    timeSec
            );
        }

        if (!hideFirstPerson && masterAlpha > 0.002F && !points.isEmpty()) {
            int count = buildSamples(livePos.x, liveBottomY, liveTopY, livePos.z, nowNanos, maxAgeNanos);
            if (count >= 2) {
                float scaleVal = scale.floatValue() * BabyBoy.scale(player);
                renderClassic(count, camPos, masterAlpha, bloomStrength.floatValue(), scaleVal, timeSec, primaryArgb);
            }
        }

        particleSystem.updateAndRender(
                level, camPos, dt,
                particleSpreadForce.floatValue(),
                particleSpreadSpeed.floatValue(),
                particleGravity.floatValue(),
                1.0F,
                !hideFirstPerson && masterAlpha > 0.002F
        );
    }

    private Vec3 trailCenterPoint(int index) {
        return new Vec3(rx[index], ryCenter[index], rz[index]);
    }

    private void renderClassic(int count, Vec3 camera, float opacity, float bloom,
                               float scale, double time, int accent) {
        Vec3 previousCore = null;
        Vec3 previousSide = null;
        Vec3 previousOffset = null;
        int previousGlow = 0;
        double origin = Math.floor(rWorldArc[0] / 4.0) * 4.0;
        float previousU = 0;
        for (int i = 0; i < count; i++) {
            double arc = rWorldArc[i];
            int next = Math.min(count - 1, i + 1);
            int last = Math.max(0, i - 1);
            Vec3 core = classicTrailPoint(i, count, scale, time);
            // The animated ripple moves the centre, but must not twist the ribbon's cross section.
            Vec3 tangent = trailCenterPoint(next).subtract(trailCenterPoint(last));
            float life = (float) Math.pow(rLife[i], 0.68);
            float alpha = life * opacity;

            Vec3 side = tangent.cross(camera.subtract(core)).normalize();
            if (side.lengthSqr() < 0.5) {
                side = previousSide != null ? previousSide : new Vec3(0, 1, 0);
            } else if (previousSide != null && side.dot(previousSide) < 0.0) {
                side = side.scale(-1.0);
            }

            double taper = 0.22 + 0.78 * life;
            Vec3 offset = side.scale((0.095 + 0.27 * bloom) * scale * taper);
            float u = (float) ((arc - origin) * 4.0);
            int glow = ColorMath.multiplyAlpha(accent, alpha * 1.48F);
            if (previousCore != null) {
                ChinaHatBlurRenderer.addClassicBloomSegment(previousCore.subtract(camera), core.subtract(camera),
                        previousOffset, offset, previousU, u, previousGlow, glow, bloom);
            }
            previousCore = core;
            previousSide = side;
            previousOffset = offset;
            previousGlow = glow;
            previousU = u;
        }
    }

    private Vec3 classicTrailPoint(int index, int count, float scale, double time) {
        int next = Math.min(count - 1, index + 1);
        int last = Math.max(0, index - 1);
        double arc = rWorldArc[index];
        double phase = arc * 8.0 - time * 4.0;
        double finePhase = arc * 19.0 - time * 8.0;
        Vec3 sideways = new Vec3(rz[next] - rz[last], 0.0, rx[last] - rx[next]).normalize();
        double lateral = Math.cos(phase) * 0.042 + Math.cos(finePhase) * 0.014;
        double vertical = Math.sin(phase) * 0.052 + Math.sin(finePhase) * 0.022;
        return trailCenterPoint(index).add(sideways.scale(lateral * scale)).add(0.0, vertical * scale, 0.0);
    }

    private void recordPoint(double x, double yBot, double yTop, double z, long nowNanos, long maxAgeNanos) {
        while (!points.isEmpty() && nowNanos - points.peekFirst().timeNanos >= maxAgeNanos) {
            points.removeFirst();
        }
        TrailPoint last = points.peekLast();
        double arc = cumulativeArc;
        if (last != null) {
            double dx = x - last.x;
            double dy = yBot - last.yBot;
            double dz = z - last.z;
            double distSqr = dx * dx + dy * dy + dz * dz;
            if (distSqr > MAX_TELEPORT_JUMP_SQR) {
                points.clear();
                cumulativeArc = 0.0;
                arc = 0.0;
            } else if (distSqr < MIN_SAMPLE_DIST_SQR) {
                return;
            } else {
                arc += Math.sqrt(distSqr);
                cumulativeArc = arc;
            }
        }
        points.addLast(new TrailPoint(x, yBot, yTop, z, nowNanos, arc));
        while (points.size() > MAX_POINTS) {
            points.removeFirst();
        }
    }

    private int buildSamples(double liveX, double liveBot, double liveTop, double liveZ, long nowNanos, long maxAgeNanos) {
        int n = 0;
        double invMaxAge = 1.0 / Math.max(1L, maxAgeNanos);
        for (TrailPoint pt : points) {
            if (n >= MAX_POINTS) {
                break;
            }
            float life = Math.clamp(1.0F - (float) ((nowNanos - pt.timeNanos) * invMaxAge), 0.0F, 1.0F);
            if (life <= 0.002F) {
                continue;
            }
            rx[n] = pt.x;
            ryBot[n] = pt.yBot;
            ryCenter[n] = pt.yBot + (pt.yTop - pt.yBot) * 0.67;
            rz[n] = pt.z;
            rLife[n] = life;
            rWorldArc[n] = pt.worldArc;
            n++;
        }
        if (n == 0) {
            return 0;
        }
        double lastDx = liveX - rx[n - 1];
        double lastDy = liveBot - ryBot[n - 1];
        double lastDz = liveZ - rz[n - 1];
        double lastDistSqr = lastDx * lastDx + lastDy * lastDy + lastDz * lastDz;
        if (lastDistSqr > 1.0E-5) {
            rx[n] = liveX;
            ryBot[n] = liveBot;
            ryCenter[n] = liveBot + (liveTop - liveBot) * 0.67;
            rz[n] = liveZ;
            rLife[n] = 1.0F;
            rWorldArc[n] = rWorldArc[n - 1] + Math.sqrt(lastDistSqr);
            n++;
        } else {
            rx[n - 1] = liveX;
            ryBot[n - 1] = liveBot;
            ryCenter[n - 1] = liveBot + (liveTop - liveBot) * 0.67;
            rz[n - 1] = liveZ;
            rLife[n - 1] = 1.0F;
        }

        return n;
    }

    private record TrailPoint(double x, double yBot, double yTop, double z, long timeNanos, double worldArc) {
    }
}
