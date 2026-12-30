package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

public class FireFly extends Module {
    private static final String ORBIZ_TEXTURE_KEY = "particle_orbiznew";
    private static final String ORBIZ_TEXTURE_PATH = "/assets/redux/textures/World_render/Particles/orbiznew.png";
    private static final int MAX_TRAIL_POINTS = 16;
    private static final float TRAIL_SAMPLE_INTERVAL = 0.036F;

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(92, 118, 255)));
    private final SliderSetting count = addSetting(new SliderSetting("Количество", 48.0F, 8.0F, 120.0F, 1.0F));
    private final SliderSetting size = addSetting(new SliderSetting("Размер", 0.18F, 0.08F, 0.40F, 0.01F));
    private final SliderSetting radius = addSetting(new SliderSetting("Радиус", 20.0F, 6.0F, 42.0F, 1.0F));
    private final SliderSetting height = addSetting(new SliderSetting("Высота", 5.5F, 1.5F, 14.0F, 0.5F));
    private final SliderSetting speed = addSetting(new SliderSetting("Скорость", 1.0F, 0.2F, 2.5F, 0.1F, "x"));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Сила bloom", 1.00F, 0.30F, 1.80F, 0.05F));
    private final SliderSetting trailLength = addSetting(new SliderSetting("Шлейф", 8.0F, 0.0F, MAX_TRAIL_POINTS, 1.0F));

    private final List<FireflyEntity> fireflies = new ArrayList<>();
    private long lastFrameNanos;
    private double elapsedTime;

    public FireFly() {
        super("FireFly", "Красивые светящиеся bloom светлячки по всему миру", Category.WORLD);
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
        elapsedTime = 0.0;
        fireflies.clear();
    }

    @Override
    protected void onDisable() {
        fireflies.clear();
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            fireflies.clear();
            lastFrameNanos = System.nanoTime();
            return;
        }

        Identifier glowTex = Render3DUtils.resolveGlowTexture(glowStyle.get());
        Identifier orbTex = Render3DUtils.resolveAssetTexture(ORBIZ_TEXTURE_KEY, ORBIZ_TEXTURE_PATH);
        if (glowTex == null && orbTex == null) {
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        elapsedTime += dt;

        int desiredCount = Math.max(1, Math.round(count.floatValue()));
        float baseSize = size.floatValue();
        float maxRadius = radius.floatValue();
        float heightSpan = height.floatValue();
        float speedMult = speed.floatValue();
        float bloom = bloomStrength.floatValue();
        int trailMax = Math.clamp(Math.round(trailLength.floatValue()), 0, MAX_TRAIL_POINTS);

        double anchorX = player.getX();
        double anchorY = player.getY();
        double anchorZ = player.getZ();

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        while (fireflies.size() < desiredCount) {
            fireflies.add(spawnFirefly(level, anchorX, anchorY, anchorZ, maxRadius, heightSpan, rng, true));
        }
        if (fireflies.size() > desiredCount) {
            fireflies.subList(desiredCount, fireflies.size()).clear();
        }

        int primaryArgb = color.get().argb();
        float baseAlpha = (primaryArgb >>> 24) / 255.0F;
        if (baseAlpha <= 0.004F) {
            return;
        }
        int opaquePrimary = 0xFF000000 | (primaryArgb & 0xFFFFFF);
        boolean twoColor = GuiTheme.isTwoColorMode();
        int secondaryArgb = twoColor
                ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                : opaquePrimary;
        int coreWhiteArgb = ColorMath.brighter(secondaryArgb, 0.55F);

        for (int i = 0; i < fireflies.size(); i++) {
            FireflyEntity ff = fireflies.get(i);
            if (!ff.update(dt, elapsedTime, anchorX, anchorY, anchorZ, maxRadius, heightSpan, speedMult, trailMax, rng)) {
                fireflies.set(i, spawnFirefly(level, anchorX, anchorY, anchorZ, maxRadius, heightSpan, rng, false));
                ff = fireflies.get(i);
            }
            ff.render(glowTex, orbTex, baseSize, baseAlpha, bloom, trailMax, opaquePrimary, secondaryArgb, coreWhiteArgb, twoColor);
        }
    }

    private static FireflyEntity spawnFirefly(ClientLevel level, double anchorX, double anchorY, double anchorZ,
                                              float maxRadius, float heightSpan, ThreadLocalRandom rng, boolean instantFade) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        double x = anchorX;
        double y = anchorY + 1.5;
        double z = anchorZ;

        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = rng.nextDouble(0.0, Math.PI * 2.0);
            double dist = 1.2 + Math.sqrt(rng.nextDouble()) * Math.max(1.0, maxRadius - 1.2);
            double cx = anchorX + Math.cos(angle) * dist;
            double cz = anchorZ + Math.sin(angle) * dist;

            int bx = (int) Math.floor(cx);
            int bz = (int) Math.floor(cz);
            double baseGroundY = anchorY - 1.5;
            if (level.hasChunkAt(probe.set(bx, (int) Math.floor(anchorY), bz))) {
                int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                if (Math.abs(surfaceY - anchorY) <= 18.0) {
                    baseGroundY = surfaceY;
                }
            }
            double cy = baseGroundY + rng.nextDouble(0.45, Math.max(1.2, heightSpan));
            probe.set(bx, (int) Math.floor(cy), bz);
            if (level.getBlockState(probe).isAir()) {
                x = cx;
                y = cy;
                z = cz;
                break;
            }
            x = cx;
            y = cy;
            z = cz;
        }

        float life = (float) rng.nextDouble(6.0, 13.0);
        float age = instantFade ? (float) rng.nextDouble(0.0, life * 0.6) : 0.0F;

        return new FireflyEntity(
                x, y, z,
                life, age,
                (float) rng.nextDouble(0.65, 1.42),
                rng.nextDouble(0.0, Math.PI * 2.0),
                rng.nextDouble(0.0, Math.PI * 2.0),
                rng.nextDouble(0.0, Math.PI * 2.0),
                rng.nextDouble(0.35, 0.95),
                rng.nextDouble(0.45, 1.15),
                rng.nextDouble(0.30, 0.85),
                rng.nextDouble(0.0, Math.PI * 2.0),
                rng.nextDouble(1.3, 2.7)
        );
    }

    private static final class FireflyEntity {
        private double x;
        private double y;
        private double z;
        private double vx;
        private double vy;
        private double vz;

        private final float maxLife;
        private float age;
        private final float sizeScale;

        private final double phaseX;
        private final double phaseY;
        private final double phaseZ;
        private final double freqX;
        private final double freqY;
        private final double freqZ;
        private final double pulsePhase;
        private final double pulseFreq;

        private final double[] trailX = new double[MAX_TRAIL_POINTS];
        private final double[] trailY = new double[MAX_TRAIL_POINTS];
        private final double[] trailZ = new double[MAX_TRAIL_POINTS];
        private int trailHead;
        private int trailCount;
        private float trailTimer;
        private boolean fadingOut;
        private float fadeOutTimer;

        FireflyEntity(double x, double y, double z,
                      float maxLife, float age, float sizeScale,
                      double phaseX, double phaseY, double phaseZ,
                      double freqX, double freqY, double freqZ,
                      double pulsePhase, double pulseFreq) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxLife = maxLife;
            this.age = age;
            this.sizeScale = sizeScale;
            this.phaseX = phaseX;
            this.phaseY = phaseY;
            this.phaseZ = phaseZ;
            this.freqX = freqX;
            this.freqY = freqY;
            this.freqZ = freqZ;
            this.pulsePhase = pulsePhase;
            this.pulseFreq = pulseFreq;
            this.trailX[0] = x;
            this.trailY[0] = y;
            this.trailZ[0] = z;
            this.trailCount = 1;
        }

        boolean update(float dt, double time, double anchorX, double anchorY, double anchorZ,
                       float maxRadius, float heightSpan, float speedMult, int trailMax, ThreadLocalRandom rng) {
            age += dt;
            if (age >= maxLife) {
                return false;
            }

            double dx = x - anchorX;
            double dz = z - anchorZ;
            double horizDistSq = dx * dx + dz * dz;
            double dy = y - anchorY;

            double killRadius = maxRadius * 1.15;
            if (horizDistSq > killRadius * killRadius || Math.abs(dy) > Math.max(12.0, heightSpan + 8.0)) {
                fadingOut = true;
            }
            if (fadingOut) {
                fadeOutTimer += dt;
                if (fadeOutTimer >= 0.55F) {
                    return false;
                }
            }

            double t = time * speedMult;
            double targetVx = (Math.sin(t * freqX + phaseX) * 0.68 + Math.cos(t * freqZ * 0.63 + phaseZ) * 0.36) * speedMult;
            double targetVy = (Math.sin(t * freqY + phaseY) * 0.34 + Math.sin(t * 0.45 + phaseX) * 0.14) * speedMult;
            double targetVz = (Math.cos(t * freqZ + phaseZ) * 0.68 + Math.sin(t * freqX * 0.71 + phaseY) * 0.36) * speedMult;

            targetVx += rng.nextDouble(-0.06, 0.06);
            targetVy += rng.nextDouble(-0.04, 0.04);
            targetVz += rng.nextDouble(-0.06, 0.06);

            double blend = 1.0 - Math.exp(-2.8 * dt);
            vx += (targetVx - vx) * blend;
            vy += (targetVy - vy) * blend;
            vz += (targetVz - vz) * blend;

            x += vx * dt;
            y += vy * dt;
            z += vz * dt;

            if (trailMax > 0) {
                trailTimer += dt;
                if (trailTimer >= TRAIL_SAMPLE_INTERVAL) {
                    trailTimer -= TRAIL_SAMPLE_INTERVAL;
                    trailHead = (trailHead + 1) % MAX_TRAIL_POINTS;
                    trailX[trailHead] = x;
                    trailY[trailHead] = y;
                    trailZ[trailHead] = z;
                    if (trailCount < MAX_TRAIL_POINTS) {
                        trailCount++;
                    }
                }
            }

            return true;
        }

        private float currentAlpha(float baseAlpha) {
            float progress = age / maxLife;
            float fadeIn = smootherStep(progress / 0.15F);
            float fadeOut = 1.0F - smootherStep((progress - 0.76F) / 0.24F);
            float farFade = fadingOut ? (1.0F - smootherStep(fadeOutTimer / 0.55F)) : 1.0F;
            float pulse = 0.58F + 0.42F * (0.5F + 0.5F * (float) Math.sin(age * pulseFreq + pulsePhase));
            return baseAlpha * fadeIn * fadeOut * farFade * pulse;
        }

        void render(@Nullable Identifier glowTex, @Nullable Identifier orbTex,
                    float baseSize, float baseAlpha, float bloom, int trailMax,
                    int primaryArgb, int secondaryArgb, int coreWhiteArgb, boolean twoColor) {
            float alpha = currentAlpha(baseAlpha);
            if (alpha <= 0.005F) {
                return;
            }

            float pulseScale = 0.86F + 0.24F * (0.5F + 0.5F * (float) Math.sin(age * pulseFreq + pulsePhase));
            float coreSize = baseSize * sizeScale * pulseScale;
            float bloomMult = Math.max(0.2F, bloom);
            float roll = (float) (age * 1.1 + pulsePhase);

            if (glowTex != null && trailMax > 0 && trailCount > 1) {
                int drawSteps = Math.min(trailMax, trailCount - 1);
                for (int i = 1; i <= drawSteps; i++) {
                    int idx = (trailHead - i + MAX_TRAIL_POINTS) % MAX_TRAIL_POINTS;
                    float frac = 1.0F - (i / (float) (drawSteps + 1));
                    float trailAlpha = alpha * frac * frac * Math.min(0.55F, 0.34F * bloomMult);
                    if (trailAlpha <= 0.006F) {
                        continue;
                    }
                    float trailSize = coreSize * (0.75F + 1.55F * frac);
                    int c1 = ColorMath.multiplyAlpha(primaryArgb, trailAlpha);
                    int c2 = twoColor ? ColorMath.multiplyAlpha(secondaryArgb, trailAlpha) : c1;
                    Render3DUtils.drawTexturedBillboard(
                            glowTex, trailX[idx], trailY[idx], trailZ[idx],
                            trailSize, roll * 0.3F, c1, c2, 0.0F, true);
                }
            }

            if (glowTex != null) {
                float outerAlpha = Math.min(1.0F, alpha * 0.38F * bloomMult);
                int outerC1 = ColorMath.multiplyAlpha(primaryArgb, outerAlpha);
                int outerC2 = twoColor ? ColorMath.multiplyAlpha(secondaryArgb, outerAlpha) : outerC1;
                Render3DUtils.drawTexturedBillboard(
                        glowTex, x, y, z, coreSize * 4.4F, roll * 0.25F, outerC1, outerC2, 0.0F, true);

                float innerAlpha = Math.min(1.0F, alpha * 0.62F * bloomMult);
                int innerC1 = ColorMath.multiplyAlpha(primaryArgb, innerAlpha);
                int innerC2 = twoColor ? ColorMath.multiplyAlpha(secondaryArgb, innerAlpha) : innerC1;
                Render3DUtils.drawTexturedBillboard(
                        glowTex, x, y, z, coreSize * 2.15F, roll * 0.4F, innerC1, innerC2, 0.0F, true);
            }

            if (orbTex != null) {
                float coreAlpha = Math.min(1.0F, alpha * 0.96F);
                int coreC1 = ColorMath.multiplyAlpha(secondaryArgb, coreAlpha);
                int coreC2 = ColorMath.multiplyAlpha(coreWhiteArgb, coreAlpha);
                Render3DUtils.drawTexturedBillboard(
                        orbTex, x, y, z, coreSize * 0.92F, roll, coreC1, coreC2, 0.0F, true);
            }
        }

        private static float smootherStep(float x) {
            float t = Math.clamp(x, 0.0F, 1.0F);
            return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
        }
    }
}
