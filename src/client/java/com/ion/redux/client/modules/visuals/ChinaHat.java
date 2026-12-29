package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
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
    public static final String MODE_CLASSIC = "Классика";
    public static final String MODE_ORBITS = "Орбиты";
    public static final String MODE_CROWN = "Корона";
    public static final String MODE_PRISM = "Призма";
    public static final String MODE_COMET = "Комета";
    public static final String MODE_HARMONY = "Гармония";

    private static final String TARGET_SELF = "Себя";
    private static final String TARGET_PLAYERS = "Игроки";
    private static final String TARGET_MOBS = "Мобы";
    private static final String TARGET_OTHER = "Другие";

    private static final double TWO_PI = Math.PI * 2.0;
    private static final int SEGMENTS = 96;
    private static final int TORUS_TUBE_HALO = 18;
    private static final int TORUS_TUBE_CORE = 12;
    private static final int ORBIT_SEGMENTS = 64;
    private static final int CROWN_SEGMENTS = 72;
    private static final int CROWN_SPIKES = 7;
    private static final int PRISM_SIDES = 6;
    private static final int COMET_ARCS = 3;
    private static final int COMET_STEPS = 28;
    private static final int HARMONY_RING_SEGMENTS = 72;

    private static final double[] COS_TABLE = new double[SEGMENTS + 1];
    private static final double[] SIN_TABLE = new double[SEGMENTS + 1];
    private static final double[] HALO_PHI_COS = new double[TORUS_TUBE_HALO + 1];
    private static final double[] HALO_PHI_SIN = new double[TORUS_TUBE_HALO + 1];
    private static final double[] CORE_PHI_COS = new double[TORUS_TUBE_CORE + 1];
    private static final double[] CORE_PHI_SIN = new double[TORUS_TUBE_CORE + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = (TWO_PI * i) / SEGMENTS;
            COS_TABLE[i] = Math.cos(angle);
            SIN_TABLE[i] = Math.sin(angle);
        }
        for (int j = 0; j <= TORUS_TUBE_HALO; j++) {
            double phi = (TWO_PI * j) / TORUS_TUBE_HALO;
            HALO_PHI_COS[j] = Math.cos(phi);
            HALO_PHI_SIN[j] = Math.sin(phi);
        }
        for (int j = 0; j <= TORUS_TUBE_CORE; j++) {
            double phi = (TWO_PI * j) / TORUS_TUBE_CORE;
            CORE_PHI_COS[j] = Math.cos(phi);
            CORE_PHI_SIN[j] = Math.sin(phi);
        }
    }

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_CLASSIC,
            List.of(MODE_CLASSIC, MODE_ORBITS, MODE_CROWN, MODE_PRISM, MODE_COMET, MODE_HARMONY)
    ));
    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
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
    private final double[] prismBotX = new double[PRISM_SIDES];
    private final double[] prismBotZ = new double[PRISM_SIDES];
    private final double[] prismTopX = new double[PRISM_SIDES];
    private final double[] prismTopZ = new double[PRISM_SIDES];
    private final int[] prismBotCol = new int[PRISM_SIDES];
    private final int[] prismTopCol = new int[PRISM_SIDES];
    private final Trails.RimTubeChain tubeCore = new Trails.RimTubeChain(Trails.TUBE_SIDES_6);
    private final Trails.RimTubeChain tubeHalo = new Trails.RimTubeChain(Trails.TUBE_SIDES_8);
    private final Trails.RimTubeChain tubeCore2 = new Trails.RimTubeChain(Trails.TUBE_SIDES_6);
    private final Trails.RimTubeChain tubeHalo2 = new Trails.RimTubeChain(Trails.TUBE_SIDES_8);

    // Smoothly integrated per-entity animation state so speed changes never multiply wall-clock timeSec (prevents flicker).
    private final Map<Integer, EntityAnim> entityAnims = new HashMap<>();
    private long lastFrameNanos;
    private long animFrameCounter;

    private static final class EntityAnim {
        float smoothSpeed;
        double orbitPhase;
        double cometPhase;
        long lastSeenFrame;
    }

    public ChinaHat() {
        super("ChinaHat", "3D-головные эффекты: классика, орбиты, корона, призма, комета, гармония", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        entityAnims.clear();
        lastFrameNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        entityAnims.clear();
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            entityAnims.clear();
            return;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = nowNanos;
        animFrameCounter++;

        float partialTicks = event.partialTicks();
        Vec3 camPos = event.cameraPos();
        Entity cameraEntity = mc.getCameraEntity();
        boolean hideFirstPerson = firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson();

        float baseRadius = radius.floatValue();
        float baseHeight = height.floatValue();
        float blurVal = blurStrength.floatValue();
        float bloomVal = bloomStrength.floatValue();
        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;

        Color primaryCol = color.get();
        int rawBaseArgb = primaryCol.argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        if (masterAlpha <= 0.002F) {
            return;
        }

        boolean isRainbow = style.is("Радуга");
        boolean isGradient = style.is("Градиент");
        float hatBrightness = 1.0F;
        int conePrimaryArgb = 0xFF000000 | (rawBaseArgb & 0xFFFFFF);
        int secondaryArgb;
        if (isGradient) {
            secondaryArgb = GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, hatBrightness) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(conePrimaryArgb, 0.28F) & 0xFFFFFF));
        } else {
            secondaryArgb = conePrimaryArgb;
        }
        int midArgb = ColorMath.lerp(conePrimaryArgb, secondaryArgb, 0.50F);
        int headGlowArgb = 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);

        double timePhase = timeSec * 1.35;
        int tipBaseArgb;
        if (isRainbow) {
            tipBaseArgb = ColorMath.hsbArgb((float) ((timeSec * 0.22 + 0.12) % 1.0), 0.76F, hatBrightness);
        } else if (isGradient) {
            float tipWave = 0.5F + 0.5F * (float) Math.sin(timePhase * 0.95);
            tipBaseArgb = ColorMath.lerp(midArgb, headGlowArgb, 0.35F + 0.35F * tipWave);
        } else {
            float monoWave = 0.5F + 0.5F * (float) Math.sin(timePhase * 1.15);
            tipBaseArgb = ColorMath.brighter(conePrimaryArgb, 0.10F + 0.22F * monoWave);
        }

        String activeMode = mode.get();
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        boolean emitBloom = bloomVal > 0.01F;
        boolean emitBlur = blurVal > 0.01F;
        if (emitBlur) {
            float blurReg = (MODE_ORBITS.equals(activeMode) || MODE_COMET.equals(activeMode)) ? blurVal * 0.85F : blurVal;
            ChinaHatBlurRenderer.registerEffectParams(blurReg, bloomVal);
        }
        int blurAlphaByte = emitBlur
                ? Math.round(Math.clamp((0.55F + 0.35F * masterAlpha) * Math.min(blurVal, 1.0F), 0.0F, 0.90F) * 255.0F)
                : 0;

        float speedLerp = 1.0F - (float) Math.exp(-5.5F * dt);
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
            Vec3 vel = entity.getDeltaMovement();
            float rawSpeedFactor = (float) Math.clamp(Math.sqrt(vel.x * vel.x + vel.z * vel.z) * 20.0 / 6.5, 0.0, 1.35);

            EntityAnim anim = entityAnims.computeIfAbsent(entity.getId(), ignored -> new EntityAnim());
            anim.smoothSpeed += (rawSpeedFactor - anim.smoothSpeed) * speedLerp;
            anim.orbitPhase += dt * (1.0 + anim.smoothSpeed * 0.90);
            anim.cometPhase += dt * (1.0 + anim.smoothSpeed * 0.85);
            anim.lastSeenFrame = animFrameCounter;
            float speedFactor = anim.smoothSpeed;

            switch (activeMode) {
                case MODE_ORBITS -> renderOrbitsMode(
                        entityPos.x, baseY, entityPos.z, camPos, hatRadius, hatHeight, sizeScale, speedFactor, anim.orbitPhase,
                        conePrimaryArgb, secondaryArgb, headGlowArgb, tipBaseArgb,
                        masterAlpha, rimLineAlpha, bloomVal, emitBloom, emitBlur, blurAlphaByte,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness
                );
                case MODE_CROWN -> renderCrownMode(
                        entityPos.x, baseY, entityPos.z, camPos, hatRadius, hatHeight, sizeScale, speedFactor,
                        conePrimaryArgb, secondaryArgb, headGlowArgb, tipBaseArgb,
                        masterAlpha, rimLineAlpha, bloomVal, emitBloom, emitBlur, blurAlphaByte,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness
                );
                case MODE_PRISM -> renderPrismMode(
                        entityPos.x, baseY, entityPos.z, camPos, hatRadius, hatHeight, sizeScale, speedFactor,
                        conePrimaryArgb, secondaryArgb, headGlowArgb, tipBaseArgb,
                        masterAlpha, rimLineAlpha, bloomVal, emitBloom, emitBlur, blurAlphaByte,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness
                );
                case MODE_COMET -> renderCometMode(
                        entityPos.x, baseY, entityPos.z, camPos, hatRadius, hatHeight, sizeScale, anim.cometPhase,
                        conePrimaryArgb, secondaryArgb, headGlowArgb,
                        masterAlpha, rimLineAlpha, bloomVal, emitBloom, emitBlur, blurAlphaByte,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness
                );
                case MODE_HARMONY -> renderHarmonyMode(
                        entityPos.x, baseY, entityPos.z, camPos, hatRadius, hatHeight, sizeScale, speedFactor,
                        conePrimaryArgb, secondaryArgb, headGlowArgb,
                        masterAlpha, rimLineAlpha, bloomVal, emitBloom, emitBlur, blurAlphaByte,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness
                );
                default -> renderHatCone(
                        entityPos.x, baseY, entityPos.z,
                        camPos.x, camPos.y, camPos.z,
                        hatRadius, hatHeight, sizeScale,
                        conePrimaryArgb, secondaryArgb, headGlowArgb, tipBaseArgb,
                        masterAlpha, rimLineAlpha, bloomVal,
                        timePhase, timeSec, isRainbow, isGradient, hatBrightness, emitBlur, blurAlphaByte
                );
            }
        }
        if ((animFrameCounter & 63L) == 0L) {
            long cutoff = animFrameCounter - 120L;
            entityAnims.values().removeIf(a -> a.lastSeenFrame < cutoff);
        }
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
    private void renderOrbitsMode(
            double cx, double baseY, double cz, Vec3 camPos,
            float hatRadius, float hatHeight, float sizeScale, float speedFactor, double orbitPhase,
            int primaryArgb, int secondaryArgb, int headGlowArgb, int tipBaseArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal, boolean emitBloom,
            boolean emitBlur, int blurAlphaByte,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float bloomScale = Math.min(1.65F, bloomVal);
        double classicOuterR = (Trails.CLASSIC_HALO_BASE_R + Trails.CLASSIC_HALO_BLOOM_R * bloomScale) * sizeScale;
        double classicCoreR = Trails.CLASSIC_CORE_R * sizeScale;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double centerY = baseY + hatHeight * 0.50;

        double[] radii = {hatRadius * (1.06 + speedFactor * 0.06), hatRadius * 0.86, hatRadius * 0.66};
        double[] tiltX = {
                0.28 + Math.sin(timeSec * 1.1) * 0.14,
                0.76 + Math.cos(timeSec * 0.85) * 0.18,
                -1.08 + Math.sin(timeSec * 1.4) * 0.16
        };
        double[] spinY = {orbitPhase * 0.95, -orbitPhase * 1.45 + 1.2, orbitPhase * 2.15 + 2.4};
        double[] ringScale = {1.0, 0.86, 0.74};
        float[] ringHaloAlpha = {0.88F, 0.70F, 0.56F};

        for (int r = 0; r < 3; r++) {
            double outerR = radii[r];
            double innerR = outerR * 0.72;
            double bandH = hatHeight * (0.24 - r * 0.03);
            double tx = tiltX[r];
            double sy = spinY[r];
            double cosX = Math.cos(tx), sinX = Math.sin(tx);
            double cosY = Math.cos(sy), sinY = Math.sin(sy);

            double coreR = classicCoreR * ringScale[r];
            double innerCoreR = coreR * 0.42;
            double haloR = classicOuterR * ringHaloAlpha[r];
            float cAlpha = coreTubeAlpha * (r == 0 ? 1.0F : (r == 1 ? 0.90F : 0.80F));
            float hAlpha = outerTubeAlpha * ringHaloAlpha[r];

            tubeCore.reset();
            tubeHalo.reset();
            tubeCore2.reset();

            double prevOx = 0.0, prevOy = 0.0, prevOz = 0.0;
            double prevIx = 0.0, prevIy = 0.0, prevIz = 0.0;
            int prevOuterFill = 0, prevInnerFill = 0, prevOuterBlur = 0, prevInnerBlur = 0;

            for (int i = 0; i <= ORBIT_SEGMENTS; i++) {
                double localAng = (TWO_PI * i) / ORBIT_SEGMENTS;
                double ca = Math.cos(localAng);
                double sa = Math.sin(localAng);

                // Outer ring point (tilt X -> spin Y).
                double oLx = ca * outerR;
                double oLz = sa * outerR;
                double oRy = bandH * cosX - oLz * sinX;
                double oRz = bandH * sinX + oLz * cosX;
                double ox = cx + (oLx * cosY + oRz * sinY);
                double oy = centerY + oRy;
                double oz = cz + (-oLx * sinY + oRz * cosY);

                // Inner ring point (slightly recessed vertically so the glass band reads from every angle).
                double iLx = ca * innerR;
                double iLz = sa * innerR;
                double iRy = -bandH * cosX - iLz * sinX;
                double iRz = -bandH * sinX + iLz * cosX;
                double ix = cx + (iLx * cosY + iRz * sinY);
                double iy = centerY + iRy;
                double iz = cz + (-iLx * sinY + iRz * cosY);

                int segArgb = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb,
                        localAng + sy + r * 2.1, timePhase, timeSec, isRainbow, isGradient, brightness);
                int outerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.28F);
                int innerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.07F);
                int outerBlur = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
                int innerBlur = ((int) (blurAlphaByte * 0.52F) << 24) | (segArgb & 0xFFFFFF);
                int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), cAlpha);
                int innerCoreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.22F), cAlpha * 0.55F);
                int haloCol = ColorMath.multiplyAlpha(segArgb, hAlpha);

                if (i > 0) {
                    Render3DUtils.drawQuad(
                            prevIx, prevIy, prevIz,
                            prevOx, prevOy, prevOz,
                            ox, oy, oz,
                            ix, iy, iz,
                            prevInnerFill, prevOuterFill, outerFill, innerFill, true
                    );
                    if (emitBlur && blurAlphaByte > 2) {
                        ChinaHatBlurRenderer.addQuadRel(
                                (float) (prevIx - camPos.x), (float) (prevIy - camPos.y), (float) (prevIz - camPos.z), prevInnerBlur,
                                (float) (prevOx - camPos.x), (float) (prevOy - camPos.y), (float) (prevOz - camPos.z), prevOuterBlur,
                                (float) (ox - camPos.x), (float) (oy - camPos.y), (float) (oz - camPos.z), outerBlur,
                                (float) (ix - camPos.x), (float) (iy - camPos.y), (float) (iz - camPos.z), innerBlur
                        );
                    }
                }

                if (emitBloom) {
                    tubeHalo.addPoint(ox, oy, oz, haloR, haloCol);
                }
                tubeCore.addPoint(ox, oy, oz, coreR, coreCol);
                tubeCore2.addPoint(ix, iy, iz, innerCoreR, innerCoreCol);

                prevOx = ox; prevOy = oy; prevOz = oz;
                prevIx = ix; prevIy = iy; prevIz = iz;
                prevOuterFill = outerFill; prevInnerFill = innerFill;
                prevOuterBlur = outerBlur; prevInnerBlur = innerBlur;
            }
        }

        // Hovering breathing zenith diamond core inside the glass rings.
        double bob = Math.sin(timeSec * 3.0) * 0.032 * sizeScale;
        double coreSize = (0.062 + 0.012 * Math.sin(timeSec * 4.5)) * sizeScale;
        int coreGem = ColorMath.multiplyAlpha(ColorMath.brighter(tipBaseArgb, 0.28F), Math.min(1.0F, coreTubeAlpha * 1.05F));
        Trails.drawDiamond3D(cx, centerY + bob, cz, coreSize, timeSec * 2.2, coreGem);
    }

    /**
     * Sculpted lotus crown: smooth continuous 7-petal frosted-glass shell with 3-stop gradient fill,
     * bordered on both bottom and upper scalloped rims by exact Classic-style rim_glow neon tubes.
     */
    private void renderCrownMode(
            double cx, double baseY, double cz, Vec3 camPos,
            float hatRadius, float hatHeight, float sizeScale, float speedFactor,
            int primaryArgb, int secondaryArgb, int headGlowArgb, int tipBaseArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal, boolean emitBloom,
            boolean emitBlur, int blurAlphaByte,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float bloomScale = Math.min(1.65F, bloomVal);
        double classicOuterR = (Trails.CLASSIC_HALO_BASE_R + Trails.CLASSIC_HALO_BLOOM_R * bloomScale) * sizeScale;
        double classicCoreR = Trails.CLASSIC_CORE_R * sizeScale;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double crownR = hatRadius * (0.94 + speedFactor * 0.05);
        double rot = timeSec * 0.45;

        tubeCore.reset();
        tubeHalo.reset();
        tubeCore2.reset();
        tubeHalo2.reset();

        double prevBx = 0.0, prevBy = 0.0, prevBz = 0.0;
        double prevMx = 0.0, prevMy = 0.0, prevMz = 0.0;
        double prevTx = 0.0, prevTy = 0.0, prevTz = 0.0;
        int prevBotFill = 0, prevMidFill = 0, prevTopFill = 0;
        int prevBotBlur = 0, prevTopBlur = 0;

        for (int i = 0; i <= CROWN_SEGMENTS; i++) {
            double localAng = (TWO_PI * i) / CROWN_SEGMENTS;
            double ang = rot + localAng;
            double ca = Math.cos(ang);
            double sa = Math.sin(ang);

            double lobe = 0.5 + 0.5 * Math.cos(localAng * CROWN_SPIKES);
            double peak = Math.pow(lobe, 1.8);
            double breath = 0.90 + 0.10 * Math.sin(timeSec * 3.0 + localAng * 2.0);

            double botY = baseY + Math.sin(localAng * CROWN_SPIKES) * 0.012 * sizeScale;
            double topY = baseY + hatHeight * (0.48 + (0.94 + speedFactor * 0.22) * peak) * breath;
            double midY = (botY + topY) * 0.5;
            double topR = crownR * (0.96 + 0.18 * peak);
            double midR = (crownR + topR) * 0.5;

            double bx = cx + ca * crownR;
            double bz = cz + sa * crownR;
            double mx = cx + ca * midR;
            double mz = cz + sa * midR;
            double tx = cx + ca * topR;
            double tz = cz + sa * topR;

            int segArgb = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang, timePhase, timeSec, isRainbow, isGradient, brightness);
            int botFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.30F);
            int midFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.14F);
            int topFill = ColorMath.multiplyAlpha(ColorMath.lerp(segArgb, tipBaseArgb, 0.20F + 0.20F * (float) peak), masterAlpha * 0.26F);
            int botBlur = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
            int topBlur = ((int) (blurAlphaByte * 0.85F) << 24) | (segArgb & 0xFFFFFF);

            int botCoreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha);
            int topCoreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.28F), coreTubeAlpha);
            int botHaloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * 0.92F);
            int topHaloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * 0.86F);

            if (i > 0) {
                Render3DUtils.drawQuad(
                        prevBx, prevBy, prevBz,
                        prevMx, prevMy, prevMz,
                        mx, midY, mz,
                        bx, botY, bz,
                        prevBotFill, prevMidFill, midFill, botFill, true
                );
                Render3DUtils.drawQuad(
                        prevMx, prevMy, prevMz,
                        prevTx, prevTy, prevTz,
                        tx, topY, tz,
                        mx, midY, mz,
                        prevMidFill, prevTopFill, topFill, midFill, true
                );
                if (emitBlur && blurAlphaByte > 2) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevBx - camPos.x), (float) (prevBy - camPos.y), (float) (prevBz - camPos.z), prevBotBlur,
                            (float) (prevTx - camPos.x), (float) (prevTy - camPos.y), (float) (prevTz - camPos.z), prevTopBlur,
                            (float) (tx - camPos.x), (float) (topY - camPos.y), (float) (tz - camPos.z), topBlur,
                            (float) (bx - camPos.x), (float) (botY - camPos.y), (float) (bz - camPos.z), botBlur
                    );
                }
            }

            if (emitBloom) {
                tubeHalo.addPoint(bx, botY, bz, classicOuterR, botHaloCol);
                tubeHalo2.addPoint(tx, topY, tz, classicOuterR * 0.88, topHaloCol);
            }
            tubeCore.addPoint(bx, botY, bz, classicCoreR, botCoreCol);
            tubeCore2.addPoint(tx, topY, tz, classicCoreR * 0.92, topCoreCol);

            prevBx = bx; prevBy = botY; prevBz = bz;
            prevMx = mx; prevMy = midY; prevMz = mz;
            prevTx = tx; prevTy = topY; prevTz = tz;
            prevBotFill = botFill; prevMidFill = midFill; prevTopFill = topFill;
            prevBotBlur = botBlur; prevTopBlur = topBlur;
        }

        // Subtle floating pearl diamonds hovering above the 7 crown peaks.
        for (int s = 0; s < CROWN_SPIKES; s++) {
            double localAng = (TWO_PI * s) / CROWN_SPIKES;
            double ang = rot + localAng;
            double breath = 0.90 + 0.10 * Math.sin(timeSec * 3.0 + localAng * 2.0);
            double peakY = baseY + hatHeight * (1.42 + speedFactor * 0.22) * breath + 0.068 * sizeScale;
            double peakR = crownR * 1.14;
            int segArgb = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang, timePhase, timeSec, isRainbow, isGradient, brightness);
            Trails.drawDiamond3D(
                    cx + Math.cos(ang) * peakR, peakY, cz + Math.sin(ang) * peakR,
                    0.026 * sizeScale, timeSec * 3.4 + s,
                    ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.28F), coreTubeAlpha)
            );
        }
    }

    /**
     * Two-tier faceted crystal glass dome hat: full frosted-glass walls and pyramidal cap,
     * bordered by exact Classic-style rim_glow neon rings and sleek beveled facet ridges.
     */
    private void renderPrismMode(
            double cx, double baseY, double cz, Vec3 camPos,
            float hatRadius, float hatHeight, float sizeScale, float speedFactor,
            int primaryArgb, int secondaryArgb, int headGlowArgb, int tipBaseArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal, boolean emitBloom,
            boolean emitBlur, int blurAlphaByte,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float bloomScale = Math.min(1.65F, bloomVal);
        double classicOuterR = (Trails.CLASSIC_HALO_BASE_R + Trails.CLASSIC_HALO_BLOOM_R * bloomScale) * sizeScale;
        double classicCoreR = Trails.CLASSIC_CORE_R * sizeScale;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);

        double botR = hatRadius * (1.04 + speedFactor * 0.06);
        double midR = hatRadius * 0.64;
        double midY = baseY + hatHeight * 0.58;
        double apexY = baseY + hatHeight * (1.26 + speedFactor * 0.14);
        double spin = timeSec * 0.45;

        for (int v = 0; v < PRISM_SIDES; v++) {
            double ang = spin + (TWO_PI * v) / PRISM_SIDES;
            double ca = Math.cos(ang);
            double sa = Math.sin(ang);
            prismBotX[v] = cx + ca * botR;
            prismBotZ[v] = cz + sa * botR;
            prismTopX[v] = cx + ca * midR;
            prismTopZ[v] = cz + sa * midR;

            int colB = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang, timePhase, timeSec, isRainbow, isGradient, brightness);
            int colT = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang + 0.35, timePhase, timeSec, isRainbow, isGradient, brightness);
            prismBotCol[v] = colB;
            prismTopCol[v] = colT;
        }

        int tipAdditive = ColorMath.multiplyAlpha(tipBaseArgb, masterAlpha * 0.34F);
        int tipBlurArgb = (blurAlphaByte << 24) | (tipBaseArgb & 0xFFFFFF);
        int apexCore = ColorMath.multiplyAlpha(ColorMath.brighter(tipBaseArgb, 0.28F), coreTubeAlpha);

        for (int v = 0; v < PRISM_SIDES; v++) {
            int vn = (v + 1) % PRISM_SIDES;
            double bx0 = prismBotX[v], bz0 = prismBotZ[v];
            double bx1 = prismBotX[vn], bz1 = prismBotZ[vn];
            double mx0 = prismTopX[v], mz0 = prismTopZ[v];
            double mx1 = prismTopX[vn], mz1 = prismTopZ[vn];

            // Full translucent frosted-glass lower skirt + upper crystal cap.
            int fillB0 = ColorMath.multiplyAlpha(prismBotCol[v], masterAlpha * 0.26F);
            int fillB1 = ColorMath.multiplyAlpha(prismBotCol[vn], masterAlpha * 0.26F);
            int fillM0 = ColorMath.multiplyAlpha(prismTopCol[v], masterAlpha * 0.18F);
            int fillM1 = ColorMath.multiplyAlpha(prismTopCol[vn], masterAlpha * 0.18F);

            Render3DUtils.drawQuad(bx0, baseY, bz0, bx1, baseY, bz1, mx1, midY, mz1, mx0, midY, mz0, fillB0, fillB1, fillM1, fillM0, true);
            Render3DUtils.drawTriangle(cx, apexY, cz, mx0, midY, mz0, mx1, midY, mz1, tipAdditive, fillM0, fillM1, true);

            if (emitBlur && blurAlphaByte > 2) {
                int blB0 = (blurAlphaByte << 24) | (prismBotCol[v] & 0xFFFFFF);
                int blB1 = (blurAlphaByte << 24) | (prismBotCol[vn] & 0xFFFFFF);
                int blM0 = ((int) (blurAlphaByte * 0.85F) << 24) | (prismTopCol[v] & 0xFFFFFF);
                int blM1 = ((int) (blurAlphaByte * 0.85F) << 24) | (prismTopCol[vn] & 0xFFFFFF);
                ChinaHatBlurRenderer.addQuadRel(
                        (float) (bx0 - camPos.x), (float) (baseY - camPos.y), (float) (bz0 - camPos.z), blB0,
                        (float) (bx1 - camPos.x), (float) (baseY - camPos.y), (float) (bz1 - camPos.z), blB1,
                        (float) (mx1 - camPos.x), (float) (midY - camPos.y), (float) (mz1 - camPos.z), blM1,
                        (float) (mx0 - camPos.x), (float) (midY - camPos.y), (float) (mz0 - camPos.z), blM0
                );
                ChinaHatBlurRenderer.addTriangleRel(
                        (float) (cx - camPos.x), (float) (apexY - camPos.y), (float) (cz - camPos.z), tipBlurArgb,
                        (float) (mx1 - camPos.x), (float) (midY - camPos.y), (float) (mz1 - camPos.z), blM1,
                        (float) (mx0 - camPos.x), (float) (midY - camPos.y), (float) (mz0 - camPos.z), blM0
                );
            }

            // Crisp Classic-style rim_glow hexagonal brim + upper shoulder ring.
            int cB0 = ColorMath.multiplyAlpha(ColorMath.brighter(prismBotCol[v], 0.26F), coreTubeAlpha);
            int cB1 = ColorMath.multiplyAlpha(ColorMath.brighter(prismBotCol[vn], 0.26F), coreTubeAlpha);
            int hB0 = ColorMath.multiplyAlpha(prismBotCol[v], outerTubeAlpha);
            int hB1 = ColorMath.multiplyAlpha(prismBotCol[vn], outerTubeAlpha);
            int cM0 = ColorMath.multiplyAlpha(ColorMath.brighter(prismTopCol[v], 0.26F), coreTubeAlpha * 0.92F);
            int cM1 = ColorMath.multiplyAlpha(ColorMath.brighter(prismTopCol[vn], 0.26F), coreTubeAlpha * 0.92F);
            int hM0 = ColorMath.multiplyAlpha(prismTopCol[v], outerTubeAlpha * 0.74F);
            int hM1 = ColorMath.multiplyAlpha(prismTopCol[vn], outerTubeAlpha * 0.74F);

            Trails.drawRimTubePair(
                    bx0, baseY, bz0, bx1, baseY, bz1,
                    classicCoreR, classicOuterR, cB0, cB1, hB0, hB1,
                    emitBloom, Trails.TUBE_SIDES_6, Trails.TUBE_SIDES_8
            );
            Trails.drawRimTubePair(
                    mx0, midY, mz0, mx1, midY, mz1,
                    classicCoreR * 0.84, classicOuterR * 0.72, cM0, cM1, hM0, hM1,
                    emitBloom, Trails.TUBE_SIDES_6, Trails.TUBE_SIDES_8
            );

            // Sleek beveled crystal facet edges connecting brim -> shoulder -> apex.
            Trails.drawRimTubeSegment(
                    bx0, baseY, bz0, mx0, midY, mz0,
                    classicCoreR * 0.58, classicCoreR * 0.52, cB0, cM0, Trails.TUBE_SIDES_6
            );
            Trails.drawRimTubeSegment(
                    mx0, midY, mz0, cx, apexY, cz,
                    classicCoreR * 0.50, classicCoreR * 0.34, cM0, apexCore, Trails.TUBE_SIDES_6
            );
        }

        // Refined apex crystal crown node.
        Trails.drawDiamond3D(cx, apexY + 0.032 * sizeScale, cz, 0.042 * sizeScale, -timeSec * 2.4, apexCore);
    }

    /**
     * Celestial crescent sails: 3 wide tilted translucent frosted-glass comet wings
     * tapering to fine needles, bordered by exact Classic-style rim_glow neon tubes.
     */
    private void renderCometMode(
            double cx, double baseY, double cz, Vec3 camPos,
            float hatRadius, float hatHeight, float sizeScale, double cometPhase,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal, boolean emitBloom,
            boolean emitBlur, int blurAlphaByte,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float bloomScale = Math.min(1.65F, bloomVal);
        double classicOuterR = (Trails.CLASSIC_HALO_BASE_R + Trails.CLASSIC_HALO_BLOOM_R * bloomScale) * sizeScale;
        double classicCoreR = Trails.CLASSIC_CORE_R * sizeScale;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double centerY = baseY + hatHeight * 0.44;

        double[] radii = {1.06, 0.90, 0.74};
        double[] tilts = {0.20, -0.44, 0.58};
        double[] speeds = {1.95, -2.45, 2.85};
        double[] arcSpans = {3.10, 2.75, 2.40};
        double[] phaseOff = {0.0, 2.1, 4.2};

        for (int c = 0; c < COMET_ARCS; c++) {
            double rad = hatRadius * radii[c];
            double tx = tilts[c];
            double cosX = Math.cos(tx), sinX = Math.sin(tx);
            double headAng = cometPhase * speeds[c] + phaseOff[c];
            double yawPrecess = timeSec * (c % 2 == 0 ? 0.32 : -0.42) + c * 1.1;
            double cosY = Math.cos(yawPrecess), sinY = Math.sin(yawPrecess);

            tubeCore.reset();
            tubeHalo.reset();
            tubeCore2.reset();

            double prevOx = 0.0, prevOy = 0.0, prevOz = 0.0;
            double prevIx = 0.0, prevIy = 0.0, prevIz = 0.0;
            int prevOuterFill = 0, prevInnerFill = 0, prevOuterBlur = 0, prevInnerBlur = 0;
            float leadScale = c == 0 ? 1.0F : 0.88F;

            for (int s = 0; s <= COMET_STEPS; s++) {
                float u = s / (float) COMET_STEPS;
                double ang = headAng - (1.0 - u) * arcSpans[c];
                double ca = Math.cos(ang);
                double sa = Math.sin(ang);

                double wing = Math.pow(u, 0.75) * (0.28 + 0.72 * Math.sin(Math.min(1.0, (1.0 - u) / 0.14) * Math.PI * 0.5));
                double halfH = hatHeight * (0.46 - c * 0.06) * wing;
                double waveY = Math.sin(ang * 2.0 + timeSec * 2.0) * 0.03 * sizeScale;
                double outRad = rad * (1.0 + 0.08 * wing);
                double inRad = rad * (1.0 - 0.16 * wing);

                double oLx = ca * outRad;
                double oLz = sa * outRad;
                double oRy = halfH * cosX - oLz * sinX + waveY;
                double oRz = halfH * sinX + oLz * cosX;
                double ox = cx + (oLx * cosY + oRz * sinY);
                double oy = centerY + oRy;
                double oz = cz + (-oLx * sinY + oRz * cosY);

                double iLx = ca * inRad;
                double iLz = sa * inRad;
                double iRy = -halfH * cosX - iLz * sinX + waveY;
                double iRz = -halfH * sinX + iLz * cosX;
                double ix = cx + (iLx * cosY + iRz * sinY);
                double iy = centerY + iRy;
                double iz = cz + (-iLx * sinY + iRz * cosY);

                int segArgb = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang + c * 1.3, timePhase, timeSec, isRainbow, isGradient, brightness);
                float tailPow = (float) Math.pow(u, 1.35);
                int outerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.30F * tailPow);
                int innerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.05F * tailPow);
                int outerBlur = ((int) (blurAlphaByte * tailPow) << 24) | (segArgb & 0xFFFFFF);
                int innerBlur = ((int) (blurAlphaByte * 0.42F * tailPow) << 24) | (segArgb & 0xFFFFFF);

                int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha * tailPow * leadScale);
                int innerCoreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.22F), coreTubeAlpha * tailPow * 0.55F * leadScale);
                int haloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * 0.86F * tailPow);

                if (s > 0 && tailPow > 0.015F) {
                    Render3DUtils.drawQuad(
                            prevIx, prevIy, prevIz,
                            prevOx, prevOy, prevOz,
                            ox, oy, oz,
                            ix, iy, iz,
                            prevInnerFill, prevOuterFill, outerFill, innerFill, true
                    );
                    if (emitBlur && ((prevOuterBlur >>> 24) > 2 || (outerBlur >>> 24) > 2)) {
                        ChinaHatBlurRenderer.addQuadRel(
                                (float) (prevIx - camPos.x), (float) (prevIy - camPos.y), (float) (prevIz - camPos.z), prevInnerBlur,
                                (float) (prevOx - camPos.x), (float) (prevOy - camPos.y), (float) (prevOz - camPos.z), prevOuterBlur,
                                (float) (ox - camPos.x), (float) (oy - camPos.y), (float) (oz - camPos.z), outerBlur,
                                (float) (ix - camPos.x), (float) (iy - camPos.y), (float) (iz - camPos.z), innerBlur
                        );
                    }
                }

                double coreR = classicCoreR * (0.25 + 0.75 * u) * leadScale;
                double haloR = classicOuterR * 0.86 * (0.28 + 0.72 * u);
                if (emitBloom) {
                    tubeHalo.addPoint(ox, oy, oz, haloR, haloCol);
                }
                tubeCore.addPoint(ox, oy, oz, coreR, coreCol);
                tubeCore2.addPoint(ix, iy, iz, classicCoreR * 0.45 * (0.20 + 0.80 * u), innerCoreCol);

                if (s == COMET_STEPS) {
                    Trails.drawDiamond3D(
                            (ox + ix) * 0.5, (oy + iy) * 0.5, (oz + iz) * 0.5,
                            (c == 0 ? 0.048 : 0.036) * sizeScale, timeSec * 4.8 + c,
                            ColorMath.brighter(coreCol, 0.28F)
                    );
                }

                prevOx = ox; prevOy = oy; prevOz = oz;
                prevIx = ix; prevIy = iy; prevIz = iz;
                prevOuterFill = outerFill; prevInnerFill = innerFill;
                prevOuterBlur = outerBlur; prevInnerBlur = innerBlur;
            }
        }
    }

    /**
     * Aurora harmonic halo: continuous smooth undulating frosted-glass wave crown with
     * 3-stop gradient fill, bordered top & bottom by exact Classic-style rim_glow neon tubes.
     */
    private void renderHarmonyMode(
            double cx, double baseY, double cz, Vec3 camPos,
            float hatRadius, float hatHeight, float sizeScale, float speedFactor,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal, boolean emitBloom,
            boolean emitBlur, int blurAlphaByte,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float bloomScale = Math.min(1.65F, bloomVal);
        double classicOuterR = (Trails.CLASSIC_HALO_BASE_R + Trails.CLASSIC_HALO_BLOOM_R * bloomScale) * sizeScale;
        double classicCoreR = Trails.CLASSIC_CORE_R * sizeScale;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double rot = timeSec * 0.38;

        double rimCoreR = classicCoreR * 0.94;
        double rimHaloR = classicOuterR * 0.85;
        float rimHaloAlpha = outerTubeAlpha * 0.85F;

        tubeCore.reset();
        tubeHalo.reset();
        tubeCore2.reset();
        tubeHalo2.reset();

        double prevX = 0.0, prevLowY = 0.0, prevMidY = 0.0, prevHighY = 0.0, prevZ = 0.0;
        int prevEdgeFill = 0, prevMidFill = 0, prevBlur = 0;

        for (int i = 0; i <= HARMONY_RING_SEGMENTS; i++) {
            double localAng = (TWO_PI * i) / HARMONY_RING_SEGMENTS;
            double ang = rot + localAng;
            double rad = hatRadius * (0.94 + 0.10 * Math.sin(localAng * 3.0 - timeSec * 2.4) + speedFactor * 0.05);
            double px = cx + Math.cos(ang) * rad;
            double pz = cz + Math.sin(ang) * rad;

            double lowY = baseY + Math.cos(localAng * 3.0 + timeSec * 2.8) * 0.045 * sizeScale;
            double highY = baseY + hatHeight * (0.96 + speedFactor * 0.24)
                    + (Math.sin(localAng * 4.0 - timeSec * 3.6) * 0.095 + Math.cos(localAng * 7.0 + timeSec * 4.2) * 0.045) * sizeScale;
            double midY = (lowY + highY) * 0.5;

            int segArgb = resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, ang, timePhase, timeSec, isRainbow, isGradient, brightness);
            int edgeFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.30F);
            int midFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.12F);
            int blurCol = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
            int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha);
            int haloCol = ColorMath.multiplyAlpha(segArgb, rimHaloAlpha);

            if (i > 0) {
                Render3DUtils.drawQuad(
                        prevX, prevLowY, prevZ,
                        prevX, prevMidY, prevZ,
                        px, midY, pz,
                        px, lowY, pz,
                        prevEdgeFill, prevMidFill, midFill, edgeFill, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevMidY, prevZ,
                        prevX, prevHighY, prevZ,
                        px, highY, pz,
                        px, midY, pz,
                        prevMidFill, prevEdgeFill, edgeFill, midFill, true
                );
                if (emitBlur && blurAlphaByte > 2) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevX - camPos.x), (float) (prevLowY - camPos.y), (float) (prevZ - camPos.z), prevBlur,
                            (float) (prevX - camPos.x), (float) (prevHighY - camPos.y), (float) (prevZ - camPos.z), prevBlur,
                            (float) (px - camPos.x), (float) (highY - camPos.y), (float) (pz - camPos.z), blurCol,
                            (float) (px - camPos.x), (float) (lowY - camPos.y), (float) (pz - camPos.z), blurCol
                    );
                }
            }

            if (emitBloom) {
                tubeHalo.addPoint(px, lowY, pz, rimHaloR, haloCol);
                tubeHalo2.addPoint(px, highY, pz, rimHaloR, haloCol);
            }
            tubeCore.addPoint(px, lowY, pz, rimCoreR, coreCol);
            tubeCore2.addPoint(px, highY, pz, rimCoreR, coreCol);

            prevX = px;
            prevLowY = lowY;
            prevMidY = midY;
            prevHighY = highY;
            prevZ = pz;
            prevEdgeFill = edgeFill;
            prevMidFill = midFill;
            prevBlur = blurCol;
        }
    }

    private static void renderHatCone(
            double apexX, double baseY, double apexZ,
            double camX, double camY, double camZ,
            float hatRadius, float hatHeight, float sizeScale,
            int primaryArgb, int secondaryArgb, int headGlowArgb, int tipBaseArgb,
            float masterAlpha, float rimLineAlpha, float bloomVal,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float skyBrightness,
            boolean emitBlur, int blurAlphaByte
    ) {
        double apexY = baseY + hatHeight;
        float relApexX = (float) (apexX - camX);
        float relApexY = (float) (apexY - camY);
        float relApexZ = (float) (apexZ - camZ);
        float relBaseY = (float) (baseY - camY);

        float bloomScale = Math.min(1.65F, bloomVal);
        boolean emitBloom = bloomVal > 0.01F;

        int tipAdditive = ColorMath.multiplyAlpha(tipBaseArgb, masterAlpha * 0.34F);
        int tipBlurArgb = (blurAlphaByte << 24) | (tipBaseArgb & 0xFFFFFF);

        double outerTubeR = (0.145 + 0.085 * bloomScale) * sizeScale;
        double coreTubeR = 0.022 * sizeScale;

        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);

        double prevCos = 0.0;
        double prevSin = 0.0;
        double prevX = 0.0;
        double prevZ = 0.0;
        float prevRelX = 0.0F;
        float prevRelZ = 0.0F;
        boolean hasPrev = false;

        int prevBlurArgb = 0;
        int prevRimFill = 0;
        int prevOuterColor = 0;
        int prevCoreColor = 0;

        for (int i = 0; i <= SEGMENTS; i++) {
            double cos = COS_TABLE[i];
            double sin = SIN_TABLE[i];
            double px = apexX + cos * hatRadius;
            double pz = apexZ + sin * hatRadius;
            float relX = (float) (px - camX);
            float relZ = (float) (pz - camZ);

            int segArgb = resolveSegmentArgb(
                    primaryArgb, secondaryArgb, headGlowArgb,
                    i, timePhase, timeSec, isRainbow, isGradient, skyBrightness
            );
            int rimFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * 0.24F);
            int blurArgb = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
            int outerColor = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha);
            int coreColor = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha);

            if (hasPrev) {
                if (emitBlur) {
                    ChinaHatBlurRenderer.addTriangleRel(
                            relApexX, relApexY, relApexZ, tipBlurArgb,
                            relX, relBaseY, relZ, blurArgb,
                            prevRelX, relBaseY, prevRelZ, prevBlurArgb
                    );
                }

                Render3DUtils.drawTriangle(
                        apexX, apexY, apexZ,
                        prevX, baseY, prevZ,
                        px, baseY, pz,
                        tipAdditive, prevRimFill, rimFill, true
                );

                if (emitBloom) {
                    emitTorusSegment(
                            apexX, baseY, apexZ, hatRadius, outerTubeR,
                            prevCos, prevSin, cos, sin, prevOuterColor, outerColor,
                            HALO_PHI_COS, HALO_PHI_SIN, TORUS_TUBE_HALO
                    );
                }
                emitTorusSegment(
                        apexX, baseY, apexZ, hatRadius, coreTubeR,
                        prevCos, prevSin, cos, sin, prevCoreColor, coreColor,
                        CORE_PHI_COS, CORE_PHI_SIN, TORUS_TUBE_CORE
                );
            }

            prevCos = cos;
            prevSin = sin;
            prevX = px;
            prevZ = pz;
            prevRelX = relX;
            prevRelZ = relZ;
            hasPrev = true;

            prevBlurArgb = blurArgb;
            prevRimFill = rimFill;
            prevOuterColor = outerColor;
            prevCoreColor = coreColor;
        }
    }

    private static void emitTorusSegment(
            double cx, double cy, double cz,
            double majorR, double minorR,
            double cosT0, double sinT0,
            double cosT1, double sinT1,
            int c0, int c1,
            double[] phiCos, double[] phiSin, int tubeSides
    ) {
        double pCos = phiCos[0];
        double pSin = phiSin[0];
        double r0 = majorR + minorR * pCos;
        double y0 = cy + minorR * pSin;

        float nx00 = (float) (pCos * cosT0);
        float ny0 = (float) pSin;
        float nz00 = (float) (pCos * sinT0);
        float nx10 = (float) (pCos * cosT1);
        float nz10 = (float) (pCos * sinT1);

        double x00 = cx + r0 * cosT0;
        double z00 = cz + r0 * sinT0;
        double x10 = cx + r0 * cosT1;
        double z10 = cz + r0 * sinT1;

        for (int j = 1; j <= tubeSides; j++) {
            double nCos = phiCos[j];
            double nSin = phiSin[j];
            double r1 = majorR + minorR * nCos;
            double y1 = cy + minorR * nSin;

            float nx01 = (float) (nCos * cosT0);
            float ny1 = (float) nSin;
            float nz01 = (float) (nCos * sinT0);
            float nx11 = (float) (nCos * cosT1);
            float nz11 = (float) (nCos * sinT1);

            double x01 = cx + r1 * cosT0;
            double z01 = cz + r1 * sinT0;
            double x11 = cx + r1 * cosT1;
            double z11 = cz + r1 * sinT1;

            Render3DUtils.drawRimGlowQuad(
                    x00, y0, z00, nx00, ny0, nz00, c0,
                    x01, y1, z01, nx01, ny1, nz01, c0,
                    x11, y1, z11, nx11, ny1, nz11, c1,
                    x10, y0, z10, nx10, ny0, nz10, c1
            );

            r0 = r1;
            y0 = y1;
            nx00 = nx01;
            ny0 = ny1;
            nz00 = nz01;
            nx10 = nx11;
            nz10 = nz11;
            x00 = x01;
            z00 = z01;
            x10 = x11;
            z10 = z11;
        }
    }

    private static int resolveSegmentArgb(
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            int segIndex, double timePhase, double timeSec,
            boolean isRainbow, boolean isGradient, float skyBrightness
    ) {
        double angle = (TWO_PI * segIndex) / SEGMENTS;
        return resolveAngleArgb(primaryArgb, secondaryArgb, headGlowArgb, angle, timePhase, timeSec, isRainbow, isGradient, skyBrightness);
    }

    private static int resolveAngleArgb(
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double angle, double timePhase, double timeSec,
            boolean isRainbow, boolean isGradient, float skyBrightness
    ) {
        float wave = 0.5F + 0.5F * (float) Math.cos(angle - timePhase);
        float smoothWave = wave * wave * (3.0F - 2.0F * wave);
        float crest = wave * wave * wave;

        if (isRainbow) {
            float phase = (float) ((((angle / TWO_PI) + timeSec * 0.22) % 1.0 + 1.0) % 1.0);
            int rainbow = ColorMath.hsbArgb(phase, 0.78F, skyBrightness);
            return ColorMath.brighter(rainbow, crest * 0.22F);
        }
        if (isGradient) {
            int grad = ColorMath.lerp(primaryArgb, secondaryArgb, smoothWave);
            return ColorMath.lerp(grad, headGlowArgb, crest * 0.30F);
        }
        return ColorMath.brighter(primaryArgb, smoothWave * 0.16F + crest * 0.16F);
    }
}
