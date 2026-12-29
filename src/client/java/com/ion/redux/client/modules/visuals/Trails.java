package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.Color;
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
    private static final String MODE_RIBBON = "Лента";
    private static final String MODE_HELIX = "ДНК-спираль";
    private static final String MODE_LIGHTNING = "Разряды";
    private static final String MODE_GEOMETRY = "Геометрия";
    private static final String MODE_COMET = "Комета";
    private static final String MODE_WAVE = "Волна";

    private static final int MAX_POINTS = 260;
    private static final double MIN_SAMPLE_DIST_SQR = 0.036 * 0.036;
    private static final double MAX_TELEPORT_JUMP_SQR = 36.0;
    private static final double TWO_PI = Math.PI * 2.0;

    private static final int COMET_STREAMS = 3;
    private static final int HEX_SIDES = 6;
    private static final int MAX_GATES = 48;

    // Shared tube tessellation (precomputed unit circles, zero per-frame allocations).
    static final int TUBE_SIDES_6 = 6;
    static final int TUBE_SIDES_8 = 8;
    static final int TUBE_SIDES_10 = 10;
    private static final double[] COS_6 = buildCircleCos(TUBE_SIDES_6);
    private static final double[] SIN_6 = buildCircleSin(TUBE_SIDES_6);
    private static final double[] COS_8 = buildCircleCos(TUBE_SIDES_8);
    private static final double[] SIN_8 = buildCircleSin(TUBE_SIDES_8);
    private static final double[] COS_10 = buildCircleCos(TUBE_SIDES_10);
    private static final double[] SIN_10 = buildCircleSin(TUBE_SIDES_10);

    // Classic ChinaHat neon-tube proportions (matched 1:1 across ChinaHat and Trails).
    static final double CLASSIC_CORE_R = 0.022;
    static final double CLASSIC_HALO_BASE_R = 0.145;
    static final double CLASSIC_HALO_BLOOM_R = 0.085;

    private static double[] buildCircleCos(int sides) {
        double[] out = new double[sides + 1];
        for (int i = 0; i <= sides; i++) {
            out[i] = Math.cos((TWO_PI * i) / sides);
        }
        return out;
    }

    private static double[] buildCircleSin(int sides) {
        double[] out = new double[sides + 1];
        for (int i = 0; i <= sides; i++) {
            out[i] = Math.sin((TWO_PI * i) / sides);
        }
        return out;
    }

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_RIBBON,
            List.of(MODE_RIBBON, MODE_HELIX, MODE_LIGHTNING, MODE_GEOMETRY, MODE_COMET, MODE_WAVE)
    ));
    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting duration = addSetting(new SliderSetting("Длина", 0.75F, 0.25F, 2.00F, 0.05F, "с"));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.60F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting scale = addSetting(new SliderSetting("Масштаб", 1.00F, 0.50F, 1.80F, 0.05F, "x")
            .visible(() -> !mode.is(MODE_RIBBON)));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));
    private final ModeSetting firstPerson = addSetting(new ModeSetting(
            "От 1-го лица",
            "Выкл",
            List.of("Выкл", "Вкл")
    ));

    private final GroupSetting particlesGroup = addSetting(new GroupSetting("Партиклы"));
    private final BooleanSetting particlesEnabled = addSetting(new BooleanSetting("Включить", true));
    private final MultiModeSetting particleTextures = addSetting(new MultiModeSetting(
            "Текстура",
            WorldParticleSystem.TEXTURE_NAMES,
            Set.of("Star")
    ).visible(particlesEnabled::isEnabled));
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
    private final double[] ryTop = new double[MAX_POINTS + 1];
    private final double[] ryMid = new double[MAX_POINTS + 1];
    private final double[] rz = new double[MAX_POINTS + 1];
    private final float[] rLife = new float[MAX_POINTS + 1];
    private final double[] rDist = new double[MAX_POINTS + 1];
    private final double[] rWorldArc = new double[MAX_POINTS + 1];
    private final float[] rSpeed = new float[MAX_POINTS + 1];

    // Parallel-transport orthonormal frame along the trajectory curve.
    private final double[] fxT = new double[MAX_POINTS + 1];
    private final double[] fyT = new double[MAX_POINTS + 1];
    private final double[] fzT = new double[MAX_POINTS + 1];
    private final double[] fxN = new double[MAX_POINTS + 1];
    private final double[] fyN = new double[MAX_POINTS + 1];
    private final double[] fzN = new double[MAX_POINTS + 1];
    private final double[] fxB = new double[MAX_POINTS + 1];
    private final double[] fyB = new double[MAX_POINTS + 1];
    private final double[] fzB = new double[MAX_POINTS + 1];

    // Scratch vertex rings for prism gates (connects consecutive hexagonal portals).
    private final double[] prevGateX = new double[HEX_SIDES];
    private final double[] prevGateY = new double[HEX_SIDES];
    private final double[] prevGateZ = new double[HEX_SIDES];
    private final int[] prevGateCol = new int[HEX_SIDES];
    private final double[] currGateX = new double[HEX_SIDES];
    private final double[] currGateY = new double[HEX_SIDES];
    private final double[] currGateZ = new double[HEX_SIDES];
    private final int[] currGateCol = new int[HEX_SIDES];
    private final int[] prevGateBlur = new int[HEX_SIDES];
    private final int[] currGateBlur = new int[HEX_SIDES];

    // Seamless rim_glow tube chains (zero allocations per frame).
    private final RimTubeChain chainA = new RimTubeChain(TUBE_SIDES_6);
    private final RimTubeChain chainAHalo = new RimTubeChain(TUBE_SIDES_8);
    private final RimTubeChain chainB = new RimTubeChain(TUBE_SIDES_6);
    private final RimTubeChain chainBHalo = new RimTubeChain(TUBE_SIDES_8);
    private final RimTubeChain chainSpine = new RimTubeChain(TUBE_SIDES_6);

    public Trails() {
        super("Trails", "Светящийся 3D-шлейф: лента, ДНК-спираль, разряды, геометрия, комета, волна", Category.PLAYER);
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
        float liveSpeed = (float) Math.clamp(Math.sqrt(delta.x * delta.x + delta.y * delta.y + delta.z * delta.z) * 20.0, 0.0, 18.0);

        recordPoint(livePos.x, liveBottomY, liveTopY, livePos.z, nowNanos, maxAgeNanos, liveSpeed);

        Color primaryCol = color.get();
        int rawBaseArgb = primaryCol.argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        boolean isRainbow = style.is("Радуга");
        boolean isGradient = style.is("Градиент");
        float brightness = 1.0F;
        int primaryArgb = 0xFF000000 | (rawBaseArgb & 0xFFFFFF);
        int secondaryArgb;
        if (isGradient) {
            secondaryArgb = GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, brightness) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
        } else {
            secondaryArgb = primaryArgb;
        }
        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;
        boolean hideFirstPerson = firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson();
        Vec3 camPos = event.cameraPos();

        moveCooldown = Math.max(0.0F, moveCooldown - dt);
        double horizSpeed = Math.hypot(delta.x, delta.z);
        if (particlesEnabled.isEnabled() && !hideFirstPerson && masterAlpha > 0.002F
                && (player.isSprinting() || horizSpeed > 0.085) && moveCooldown <= 0.0F) {
            moveCooldown = 0.055F;
            int alphaMask = Math.round(masterAlpha * 255.0F) << 24;
            particleSystem.spawnMoveStep(
                    player.getX(), player.getY() + 0.18, player.getZ(),
                    particleTextures.get(),
                    particleModes3D.get(),
                    particleSize.floatValue(),
                    Math.round(particleCount.floatValue()),
                    particleLifetime.floatValue(),
                    alphaMask | (primaryArgb & 0xFFFFFF),
                    alphaMask | (secondaryArgb & 0xFFFFFF),
                    isGradient,
                    isRainbow,
                    timeSec
            );
        }

        if (!hideFirstPerson && masterAlpha > 0.002F && !points.isEmpty()) {
            int count = buildSamples(livePos.x, liveBottomY, liveTopY, livePos.z, liveSpeed, nowNanos, maxAgeNanos);
            if (count >= 2) {
                float blurVal = blurStrength.floatValue();
                float bloomVal = bloomStrength.floatValue();
                float scaleVal = scale.floatValue() * BabyBoy.scale(player);
                boolean emitBlur = blurVal > 0.01F;
                boolean emitBloom = bloomVal > 0.01F;
                int headGlowArgb = 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
                double timePhase = timeSec * 1.35;

                String activeMode = mode.get();
                if (emitBlur) {
                    float blurReg = (MODE_GEOMETRY.equals(activeMode) || MODE_COMET.equals(activeMode)) ? blurVal * 0.85F : blurVal;
                    ChinaHatBlurRenderer.registerEffectParams(blurReg, bloomVal);
                }
                if (MODE_RIBBON.equals(activeMode)) {
                    renderRibbonMode(count, camPos, masterAlpha, blurVal, bloomVal, emitBlur, emitBloom,
                            primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                } else {
                    computeTransportFrames(count);

                    switch (activeMode) {
                        case MODE_HELIX -> renderHelixMode(count, camPos, masterAlpha, blurVal, bloomVal, scaleVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                        case MODE_LIGHTNING -> renderLightningMode(count, camPos, masterAlpha, blurVal, bloomVal, scaleVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                        case MODE_GEOMETRY -> renderGeometryMode(count, camPos, masterAlpha, blurVal, bloomVal, scaleVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                        case MODE_COMET -> renderCometMode(count, camPos, masterAlpha, blurVal, bloomVal, scaleVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                        case MODE_WAVE -> renderWaveMode(count, camPos, masterAlpha, blurVal, bloomVal, scaleVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                        default -> renderRibbonMode(count, camPos, masterAlpha, blurVal, bloomVal, emitBlur, emitBloom,
                                primaryArgb, secondaryArgb, headGlowArgb, timePhase, timeSec, isRainbow, isGradient, brightness);
                    }
                }
            }
        }

        particleSystem.updateAndRender(
                level, camPos, dt,
                particleSpreadForce.floatValue(),
                particleSpreadSpeed.floatValue(),
                particleGravity.floatValue(),
                brightness,
                !hideFirstPerson && masterAlpha > 0.002F
        );
    }

    /**
     * Classic translucent blur ribbon bordered by exact ChinaHat Classic rim_glow neon tubes.
     */
    private void renderRibbonMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float blurFadeCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        double outerTubeR = CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale;
        double coreTubeR = CLASSIC_CORE_R;
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);

        chainA.reset();
        chainAHalo.reset();
        chainB.reset();
        chainBHalo.reset();

        double prevX = 0.0, prevBot = 0.0, prevTop = 0.0, prevMid = 0.0, prevZ = 0.0;
        int prevEdgeFill = 0, prevCenterFill = 0, prevBlurColor = 0;

        for (int i = 0; i < count; i++) {
            double px = rx[i];
            double pBot = ryBot[i];
            double pTop = ryTop[i];
            double pMid = ryMid[i];
            double pz = rz[i];
            double distFromHead = rDist[i];

            float tailFade = (float) Math.pow(rLife[i], 1.35);
            float railTailFade = (float) Math.pow(rLife[i], 0.95);
            float headFade = Math.clamp((float) (distFromHead / 0.14), 0.0F, 1.0F);
            float segAlpha = tailFade * headFade;
            float railAlpha = railTailFade * headFade;

            int segArgb = resolveSegmentArgb(
                    primaryArgb, secondaryArgb, headGlowArgb,
                    distFromHead, timePhase, timeSec, isRainbow, isGradient, brightness
            );
            int edgeFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.34F);
            int centerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.14F);
            int outerColor = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * railAlpha);
            int coreColor = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha * railAlpha);

            int blurAlphaByte = Math.round(Math.clamp(segAlpha * (0.50F + 0.38F * masterAlpha) * blurFadeCap, 0.0F, 0.88F) * 255.0F);
            int blurColor = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);

            if (i > 0) {
                if (emitBlur && (((prevBlurColor >>> 24) > 1) || (blurAlphaByte > 1))) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevX - camPos.x), (float) (prevBot - camPos.y), (float) (prevZ - camPos.z), prevBlurColor,
                            (float) (prevX - camPos.x), (float) (prevTop - camPos.y), (float) (prevZ - camPos.z), prevBlurColor,
                            (float) (px - camPos.x), (float) (pTop - camPos.y), (float) (pz - camPos.z), blurColor,
                            (float) (px - camPos.x), (float) (pBot - camPos.y), (float) (pz - camPos.z), blurColor
                    );
                }

                Render3DUtils.drawQuad(
                        prevX, prevBot, prevZ,
                        prevX, prevMid, prevZ,
                        px, pMid, pz,
                        px, pBot, pz,
                        prevEdgeFill, prevCenterFill, centerFill, edgeFill, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevMid, prevZ,
                        prevX, prevTop, prevZ,
                        px, pTop, pz,
                        px, pMid, pz,
                        prevCenterFill, prevEdgeFill, edgeFill, centerFill, true
                );
            }

            if (emitBloom) {
                chainAHalo.addPoint(px, pTop, pz, outerTubeR * (0.60 + 0.40 * railAlpha), outerColor);
                chainBHalo.addPoint(px, pBot, pz, outerTubeR * (0.60 + 0.40 * railAlpha), outerColor);
            }
            chainA.addPoint(px, pTop, pz, coreTubeR * (0.65 + 0.35 * railAlpha), coreColor);
            chainB.addPoint(px, pBot, pz, coreTubeR * (0.65 + 0.35 * railAlpha), coreColor);

            prevX = px;
            prevBot = pBot;
            prevTop = pTop;
            prevMid = pMid;
            prevZ = pz;
            prevEdgeFill = edgeFill;
            prevCenterFill = centerFill;
            prevBlurColor = blurColor;
        }
    }

    /**
     * Twisted double-helix frosted-glass ribbon locked to world arc-length:
     * continuous 3-stop gradient glass fill + blur mask between both helical strands,
     * bordered by exact ChinaHat Classic rim_glow neon tubes and subtle glowing rungs.
     */
    private void renderHelixMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal, float scaleVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float blurFadeCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        double outerTubeR = (CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale) * 0.88 * scaleVal;
        double coreTubeR = CLASSIC_CORE_R * 0.94 * scaleVal;
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double baseRadius = 0.44 * scaleVal;
        double rungSpacing = 0.48;

        chainA.reset();
        chainAHalo.reset();
        chainB.reset();
        chainBHalo.reset();

        double prevAx = 0.0, prevAy = 0.0, prevAz = 0.0;
        double prevBx = 0.0, prevBy = 0.0, prevBz = 0.0;
        double prevMx = 0.0, prevMy = 0.0, prevMz = 0.0;
        int prevFillA = 0, prevFillB = 0, prevFillMid = 0;
        int prevBlurA = 0, prevBlurB = 0;

        for (int i = 0; i < count; i++) {
            double dist = rDist[i];
            double wArc = rWorldArc[i];
            float life = rLife[i];
            float headFade = Math.clamp((float) (dist / 0.22), 0.0F, 1.0F);
            float tailFade = (float) Math.pow(life, 1.25);
            float railFade = (float) Math.pow(life, 0.95);
            float segAlpha = headFade * tailFade;
            float railAlpha = headFade * railFade;
            float speedBoost = Math.clamp(rSpeed[i] / 7.0F, 0.0F, 1.0F);

            double env = Math.sin(Math.min(1.0, dist / 0.38) * (Math.PI * 0.5)) * (0.28 + 0.72 * Math.pow(life, 0.55));
            double rad = baseRadius * (0.82 + 0.30 * speedBoost) * env;

            double angle = wArc * 2.65 - timeSec * 2.8;
            double cosA = Math.cos(angle);
            double sinA = Math.sin(angle);

            double ox = (fxN[i] * cosA + fxB[i] * sinA) * rad;
            double oy = (fyN[i] * cosA + fyB[i] * sinA) * rad;
            double oz = (fzN[i] * cosA + fzB[i] * sinA) * rad;

            double mx = rx[i], my = ryMid[i], mz = rz[i];
            double ax = mx + ox, ay = my + oy, az = mz + oz;
            double bx = mx - ox, by = my - oy, bz = mz - oz;

            int argbA = resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist, timePhase, timeSec, isRainbow, isGradient, brightness);
            int argbB = isRainbow
                    ? resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist + 2.1, timePhase, timeSec, true, false, brightness)
                    : (isGradient ? ColorMath.lerp(secondaryArgb, primaryArgb, 0.5F + 0.5F * (float) Math.sin(angle * 0.5)) : ColorMath.brighter(primaryArgb, 0.22F));
            int argbMid = ColorMath.lerp(argbA, argbB, 0.5F);

            int fillA = ColorMath.multiplyAlpha(argbA, masterAlpha * segAlpha * 0.32F);
            int fillB = ColorMath.multiplyAlpha(argbB, masterAlpha * segAlpha * 0.32F);
            int fillMid = ColorMath.multiplyAlpha(argbMid, masterAlpha * segAlpha * 0.12F);

            int blurAlphaByte = Math.round(Math.clamp(segAlpha * (0.50F + 0.38F * masterAlpha) * blurFadeCap, 0.0F, 0.88F) * 255.0F);
            int blurA = (blurAlphaByte << 24) | (argbA & 0xFFFFFF);
            int blurB = (blurAlphaByte << 24) | (argbB & 0xFFFFFF);

            int coreA = ColorMath.multiplyAlpha(ColorMath.brighter(argbA, 0.26F), coreTubeAlpha * railAlpha);
            int coreB = ColorMath.multiplyAlpha(ColorMath.brighter(argbB, 0.26F), coreTubeAlpha * railAlpha);
            int haloA = ColorMath.multiplyAlpha(argbA, outerTubeAlpha * railAlpha * 0.90F);
            int haloB = ColorMath.multiplyAlpha(argbB, outerTubeAlpha * railAlpha * 0.90F);
            double lifeScale = 0.60 + 0.40 * railAlpha;

            if (i > 0 && segAlpha > 0.015F) {
                if (emitBlur && (((prevBlurA >>> 24) > 1) || (blurAlphaByte > 1))) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevAx - camPos.x), (float) (prevAy - camPos.y), (float) (prevAz - camPos.z), prevBlurA,
                            (float) (prevBx - camPos.x), (float) (prevBy - camPos.y), (float) (prevBz - camPos.z), prevBlurB,
                            (float) (bx - camPos.x), (float) (by - camPos.y), (float) (bz - camPos.z), blurB,
                            (float) (ax - camPos.x), (float) (ay - camPos.y), (float) (az - camPos.z), blurA
                    );
                }

                Render3DUtils.drawQuad(
                        prevAx, prevAy, prevAz,
                        prevMx, prevMy, prevMz,
                        mx, my, mz,
                        ax, ay, az,
                        prevFillA, prevFillMid, fillMid, fillA, true
                );
                Render3DUtils.drawQuad(
                        prevMx, prevMy, prevMz,
                        prevBx, prevBy, prevBz,
                        bx, by, bz,
                        mx, my, mz,
                        prevFillMid, prevFillB, fillB, fillMid, true
                );

                int prevBucket = (int) Math.floor(rWorldArc[i - 1] / rungSpacing);
                int currBucket = (int) Math.floor(wArc / rungSpacing);
                if (currBucket > prevBucket && segAlpha > 0.06F) {
                    double frac = Math.clamp(((currBucket * rungSpacing) - rWorldArc[i - 1]) / Math.max(1.0E-5, wArc - rWorldArc[i - 1]), 0.0, 1.0);
                    double rAx = prevAx + (ax - prevAx) * frac;
                    double rAy = prevAy + (ay - prevAy) * frac;
                    double rAz = prevAz + (az - prevAz) * frac;
                    double rBx = prevBx + (bx - prevBx) * frac;
                    double rBy = prevBy + (by - prevBy) * frac;
                    double rBz = prevBz + (bz - prevBz) * frac;

                    drawRimTubeSegment(rAx, rAy, rAz, rBx, rBy, rBz,
                            coreTubeR * 0.45 * lifeScale, coreTubeR * 0.45 * lifeScale,
                            ColorMath.multiplyAlpha(coreA, 0.72F), ColorMath.multiplyAlpha(coreB, 0.72F), TUBE_SIDES_6);
                    drawDiamond3D(rAx, rAy, rAz, 0.026 * scaleVal * lifeScale, timeSec * 3.0 + currBucket, coreA);
                    drawDiamond3D(rBx, rBy, rBz, 0.026 * scaleVal * lifeScale, -timeSec * 3.0 + currBucket, coreB);
                }
            }

            if (emitBloom) {
                chainAHalo.addPoint(ax, ay, az, outerTubeR * lifeScale, haloA);
                chainBHalo.addPoint(bx, by, bz, outerTubeR * lifeScale, haloB);
            }
            chainA.addPoint(ax, ay, az, coreTubeR * lifeScale, coreA);
            chainB.addPoint(bx, by, bz, coreTubeR * lifeScale, coreB);

            prevAx = ax; prevAy = ay; prevAz = az;
            prevBx = bx; prevBy = by; prevBz = bz;
            prevMx = mx; prevMy = my; prevMz = mz;
            prevFillA = fillA; prevFillB = fillB; prevFillMid = fillMid;
            prevBlurA = blurA; prevBlurB = blurB;
        }
    }

    /**
     * Electric plasma-glass curtain: full frosted-glass fill bounded by crackling jagged
     * top & bottom ridges using exact ChinaHat Classic rim_glow neon tubes and forked sparks.
     */
    private void renderLightningMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal, float scaleVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float blurFadeCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double coreBaseR = CLASSIC_CORE_R * 0.92 * scaleVal;
        double haloBaseR = (CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale) * 0.90 * scaleVal;
        long flickerTick = (long) (timeSec * 13.0);

        double prevTx = 0.0, prevTy = 0.0, prevTz = 0.0;
        double prevBx = 0.0, prevBy = 0.0, prevBz = 0.0;
        double prevMx = 0.0, prevMy = 0.0, prevMz = 0.0;
        int prevCore = 0, prevHalo = 0, prevEdgeFill = 0, prevMidFill = 0, prevBlur = 0;

        for (int i = 0; i < count; i++) {
            double dist = rDist[i];
            float life = rLife[i];
            float headFade = Math.clamp((float) (dist / 0.16), 0.0F, 1.0F);
            float tailFade = (float) Math.pow(life, 1.25);
            float railFade = (float) Math.pow(life, 0.95);
            float speedBoost = Math.clamp(rSpeed[i] / 6.5F, 0.0F, 1.0F);

            float flash = 0.82F + 0.18F * (float) (Math.abs(hash3(i / 2, 11, flickerTick)) % 100L) / 100.0F;
            float segAlpha = headFade * tailFade;
            float railAlpha = headFade * railFade * flash;

            float jagAmp = (0.14F + 0.14F * speedBoost) * scaleVal;
            double topJ = signedHash(hash3(i, 7, flickerTick)) * jagAmp;
            double topB = signedHash(hash3(i, 19, flickerTick + 2L)) * jagAmp * 0.7;
            double botJ = signedHash(hash3(i, 29, flickerTick + 4L)) * jagAmp;
            double botB = signedHash(hash3(i, 43, flickerTick + 6L)) * jagAmp * 0.7;

            double tx = rx[i] + fxB[i] * topB;
            double ty = ryTop[i] + topJ;
            double tz = rz[i] + fzB[i] * topB;

            double bx = rx[i] + fxB[i] * botB;
            double by = ryBot[i] + botJ;
            double bz = rz[i] + fzB[i] * botB;

            double mx = (tx + bx) * 0.5;
            double my = (ty + by) * 0.5;
            double mz = (tz + bz) * 0.5;

            int segArgb = resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist, timePhase, timeSec, isRainbow, isGradient, brightness);
            int edgeFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.30F * flash);
            int midFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.11F * flash);
            int blurAlphaByte = Math.round(Math.clamp(segAlpha * (0.48F + 0.36F * masterAlpha) * blurFadeCap, 0.0F, 0.86F) * 255.0F);
            int blurCol = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);

            int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.28F), coreTubeAlpha * railAlpha);
            int haloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * railAlpha);

            if (i > 0 && segAlpha > 0.015F) {
                if (emitBlur && (((prevBlur >>> 24) > 1) || (blurAlphaByte > 1))) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevBx - camPos.x), (float) (prevBy - camPos.y), (float) (prevBz - camPos.z), prevBlur,
                            (float) (prevTx - camPos.x), (float) (prevTy - camPos.y), (float) (prevTz - camPos.z), prevBlur,
                            (float) (tx - camPos.x), (float) (ty - camPos.y), (float) (tz - camPos.z), blurCol,
                            (float) (bx - camPos.x), (float) (by - camPos.y), (float) (bz - camPos.z), blurCol
                    );
                }

                Render3DUtils.drawQuad(
                        prevBx, prevBy, prevBz,
                        prevMx, prevMy, prevMz,
                        mx, my, mz,
                        bx, by, bz,
                        prevEdgeFill, prevMidFill, midFill, edgeFill, true
                );
                Render3DUtils.drawQuad(
                        prevMx, prevMy, prevMz,
                        prevTx, prevTy, prevTz,
                        tx, ty, tz,
                        mx, my, mz,
                        prevMidFill, prevEdgeFill, edgeFill, midFill, true
                );

                double lifeScale = 0.60 + 0.40 * railAlpha;
                drawRimTubePair(prevTx, prevTy, prevTz, tx, ty, tz,
                        coreBaseR * lifeScale, haloBaseR * lifeScale,
                        prevCore, coreCol, prevHalo, haloCol, emitBloom, TUBE_SIDES_6, TUBE_SIDES_8);
                drawRimTubePair(prevBx, prevBy, prevBz, bx, by, bz,
                        coreBaseR * lifeScale, haloBaseR * lifeScale,
                        prevCore, coreCol, prevHalo, haloCol, emitBloom, TUBE_SIDES_6, TUBE_SIDES_8);

                long branchHash = hash3(i, 99, flickerTick / 2L);
                if ((branchHash & 15L) == 0L && life > 0.22F) {
                    boolean upper = (branchHash & 16L) != 0L;
                    drawLightningFork(
                            upper ? tx : bx, upper ? ty : by, upper ? tz : bz,
                            fxN[i], fyN[i], fzN[i], fxB[i], fyB[i], fzB[i],
                            branchHash, scaleVal * (0.30 + 0.26 * life),
                            coreCol, haloCol, emitBloom, coreBaseR * 0.62, haloBaseR * 0.60
                    );
                }
            }

            prevTx = tx; prevTy = ty; prevTz = tz;
            prevBx = bx; prevBy = by; prevBz = bz;
            prevMx = mx; prevMy = my; prevMz = mz;
            prevCore = coreCol; prevHalo = haloCol;
            prevEdgeFill = edgeFill; prevMidFill = midFill; prevBlur = blurCol;
        }
    }

    private static void drawLightningFork(
            double sx, double sy, double sz,
            double nx, double ny, double nz,
            double bx, double by, double bz,
            long seed, double totalLen,
            int coreCol, int haloCol, boolean emitBloom, double coreR, double haloR
    ) {
        double cx = sx, cy = sy, cz = sz;
        double dirN = signedHash(seed * 31L);
        double dirB = signedHash(seed * 17L + 7L);
        double dLen = Math.hypot(dirN, dirB);
        if (dLen < 1.0E-4) {
            dirN = 1.0;
            dirB = 0.0;
        } else {
            dirN /= dLen;
            dirB /= dLen;
        }
        int steps = 3;
        double stepLen = totalLen / steps;
        for (int s = 1; s <= steps; s++) {
            float t = 1.0F - (s - 1) / (float) steps;
            float tNext = 1.0F - s / (float) steps;
            double jN = signedHash(seed + s * 131L) * 0.14;
            double jB = signedHash(seed + s * 257L) * 0.14;
            double jY = (signedHash(seed + s * 97L) - 0.18) * 0.14;

            double ex = cx + (nx * dirN + bx * dirB) * stepLen + nx * jN + bx * jB;
            double ey = cy + (ny * dirN + by * dirB) * stepLen + jY;
            double ez = cz + (nz * dirN + bz * dirB) * stepLen + nz * jN + bz * jB;

            drawRimTubePairTapered(cx, cy, cz, ex, ey, ez,
                    coreR * t, coreR * Math.max(0.15, tNext),
                    haloR * t, haloR * Math.max(0.15, tNext),
                    ColorMath.multiplyAlpha(coreCol, t), ColorMath.multiplyAlpha(coreCol, tNext),
                    ColorMath.multiplyAlpha(haloCol, t), ColorMath.multiplyAlpha(haloCol, tNext),
                    emitBloom, TUBE_SIDES_6, TUBE_SIDES_6);
            if (s == 1) {
                drawDiamond3D(cx, cy, cz, 0.024 * t, (seed & 63L) * 0.1, coreCol);
            }
            cx = ex;
            cy = ey;
            cz = ez;
        }
    }

    /**
     * Solid frosted-glass faceted hexagonal crystal tunnel locked to world arc-length behind the player:
     * continuous smooth-twisted translucent glass walls + blur mask, every gate framed by exact
     * ChinaHat Classic rim_glow neon tubes and sleek connecting ridge edges.
     */
    private void renderGeometryMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal, float scaleVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        double gateSpacing = 0.64;
        float bloomScale = Math.min(1.65F, bloomVal);
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        float blurCap = Math.min(blurVal, 1.0F);
        double coreTubeR = CLASSIC_CORE_R * 0.90 * scaleVal;
        double outerTubeR = (CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale) * 0.78 * scaleVal;

        double minArc = rWorldArc[0];
        double maxArc = rWorldArc[count - 1];
        int firstGate = (int) Math.ceil(minArc / gateSpacing);
        int lastGate = (int) Math.floor(maxArc / gateSpacing);
        if (lastGate - firstGate + 1 > MAX_GATES) {
            firstGate = lastGate - MAX_GATES + 1;
        }

        boolean hasPrevGate = false;
        int prevGateFill = 0;
        int sampleCursor = 0;

        for (int g = firstGate; g <= lastGate; g++) {
            double targetArc = g * gateSpacing;
            while (sampleCursor < count - 2 && rWorldArc[sampleCursor + 1] < targetArc) {
                sampleCursor++;
            }
            double segLen = Math.max(1.0E-5, rWorldArc[sampleCursor + 1] - rWorldArc[sampleCursor]);
            double frac = Math.clamp((targetArc - rWorldArc[sampleCursor]) / segLen, 0.0, 1.0);
            int i0 = sampleCursor;
            int i1 = Math.min(count - 1, sampleCursor + 1);

            double cx = lerp(rx[i0], rx[i1], frac);
            double cy = lerp(ryMid[i0], ryMid[i1], frac);
            double cz = lerp(rz[i0], rz[i1], frac);
            double dist = lerp(rDist[i0], rDist[i1], frac);
            float life = (float) lerp(rLife[i0], rLife[i1], frac);
            float speedBoost = Math.clamp((float) lerp(rSpeed[i0], rSpeed[i1], frac) / 7.0F, 0.0F, 1.0F);

            double nx = lerp(fxN[i0], fxN[i1], frac);
            double ny = lerp(fyN[i0], fyN[i1], frac);
            double nz = lerp(fzN[i0], fzN[i1], frac);
            double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nLen > 1.0E-5) {
                nx /= nLen; ny /= nLen; nz /= nLen;
            }
            double bx = lerp(fxB[i0], fxB[i1], frac);
            double by = lerp(fyB[i0], fyB[i1], frac);
            double bz = lerp(fzB[i0], fzB[i1], frac);
            double bLen = Math.sqrt(bx * bx + by * by + bz * bz);
            if (bLen > 1.0E-5) {
                bx /= bLen; by /= bLen; bz /= bLen;
            }

            float headPop = Math.clamp((float) (dist / 0.28), 0.0F, 1.0F);
            float easePop = 1.0F - (1.0F - headPop) * (1.0F - headPop);
            float tailFade = (float) Math.pow(life, 1.25);
            float segAlpha = easePop * tailFade;
            if (segAlpha <= 0.02F) {
                hasPrevGate = false;
                continue;
            }

            float wavePulse = 0.72F + 0.28F * (float) Math.pow(0.5 + 0.5 * Math.cos(dist * 1.4 - timeSec * 4.5), 2.0);
            double radius = (0.48 + (1.0 - life) * 0.22 + speedBoost * 0.12) * scaleVal * (0.68 + 0.32 * easePop);
            // Smooth progressive twist avoids bowtie self-intersection across consecutive tunnel walls.
            double spin = timeSec * 0.60 + g * 0.24;

            int baseCol = resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist, timePhase, timeSec, isRainbow, isGradient, brightness);
            int edgeCore = ColorMath.multiplyAlpha(ColorMath.brighter(baseCol, 0.26F), coreTubeAlpha * segAlpha * wavePulse);
            int edgeHalo = ColorMath.multiplyAlpha(baseCol, outerTubeAlpha * segAlpha * 0.80F * wavePulse);
            int wallFill = ColorMath.multiplyAlpha(baseCol, masterAlpha * segAlpha * 0.20F * wavePulse);
            int blurAlphaByte = Math.round(Math.clamp(segAlpha * (0.34F + 0.26F * masterAlpha) * blurCap, 0.0F, 0.62F) * 255.0F);
            int blurCol = (blurAlphaByte << 24) | (baseCol & 0xFFFFFF);

            for (int v = 0; v < HEX_SIDES; v++) {
                double ang = spin + (TWO_PI * v) / HEX_SIDES;
                double cv = Math.cos(ang);
                double sv = Math.sin(ang);
                currGateX[v] = cx + (nx * cv + bx * sv) * radius;
                currGateY[v] = cy + (ny * cv + by * sv) * radius;
                currGateZ[v] = cz + (nz * cv + bz * sv) * radius;
                currGateCol[v] = edgeCore;
                currGateBlur[v] = blurCol;
            }

            for (int v = 0; v < HEX_SIDES; v++) {
                int vn = (v + 1) % HEX_SIDES;
                double x0 = currGateX[v], y0 = currGateY[v], z0 = currGateZ[v];
                double x1 = currGateX[vn], y1 = currGateY[vn], z1 = currGateZ[vn];

                drawRimTubePair(x0, y0, z0, x1, y1, z1,
                        coreTubeR, outerTubeR,
                        edgeCore, edgeCore, edgeHalo, edgeHalo, emitBloom, TUBE_SIDES_6, TUBE_SIDES_8);

                if (hasPrevGate) {
                    double px0 = prevGateX[v], py0 = prevGateY[v], pz0 = prevGateZ[v];
                    double px1 = prevGateX[vn], py1 = prevGateY[vn], pz1 = prevGateZ[vn];

                    Render3DUtils.drawQuad(px0, py0, pz0, px1, py1, pz1, x1, y1, z1, x0, y0, z0,
                            prevGateFill, prevGateFill, wallFill, wallFill, true);
                    if (emitBlur && (((prevGateBlur[v] >>> 24) > 2) || (blurAlphaByte > 2))) {
                        ChinaHatBlurRenderer.addQuadRel(
                                (float) (px0 - camPos.x), (float) (py0 - camPos.y), (float) (pz0 - camPos.z), prevGateBlur[v],
                                (float) (px1 - camPos.x), (float) (py1 - camPos.y), (float) (pz1 - camPos.z), prevGateBlur[vn],
                                (float) (x1 - camPos.x), (float) (y1 - camPos.y), (float) (z1 - camPos.z), blurCol,
                                (float) (x0 - camPos.x), (float) (y0 - camPos.y), (float) (z0 - camPos.z), blurCol
                        );
                    }

                    drawRimTubeSegment(px0, py0, pz0, x0, y0, z0,
                            coreTubeR * 0.56, coreTubeR * 0.56,
                            ColorMath.multiplyAlpha(prevGateCol[v], 0.62F),
                            ColorMath.multiplyAlpha(edgeCore, 0.62F), TUBE_SIDES_6);
                }
            }

            System.arraycopy(currGateX, 0, prevGateX, 0, HEX_SIDES);
            System.arraycopy(currGateY, 0, prevGateY, 0, HEX_SIDES);
            System.arraycopy(currGateZ, 0, prevGateZ, 0, HEX_SIDES);
            System.arraycopy(currGateCol, 0, prevGateCol, 0, HEX_SIDES);
            System.arraycopy(currGateBlur, 0, prevGateBlur, 0, HEX_SIDES);
            prevGateFill = wallFill;
            hasPrevGate = true;
        }
    }

    /**
     * 3 wide sweeping frosted-glass comet wings spiraling along the trajectory:
     * tapered gradient glass fill + blur mask, outer leading edge bordered by exact
     * ChinaHat Classic rim_glow neon tubes and drifting diamond shards.
     */
    private void renderCometMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal, float scaleVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float blurFadeCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double classicOuterR = (CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale) * 0.88 * scaleVal;

        double[] freq = {1.15, -1.55, 1.95};
        double[] amp = {0.32, 0.38, 0.28};
        double[] phaseOff = {0.0, 2.09, 4.19};
        double[] speedMul = {2.1, -2.5, 2.9};

        for (int s = 0; s < COMET_STREAMS; s++) {
            chainA.reset();
            chainAHalo.reset();
            chainB.reset();
            double leadMul = s == 0 ? 1.0 : 0.84;

            double prevOx = 0.0, prevOy = 0.0, prevOz = 0.0;
            double prevIx = 0.0, prevIy = 0.0, prevIz = 0.0;
            int prevOuterFill = 0, prevInnerFill = 0, prevOuterBlur = 0, prevInnerBlur = 0;

            for (int i = 0; i < count; i++) {
                double dist = rDist[i];
                double wArc = rWorldArc[i];
                float life = rLife[i];
                float headFade = Math.clamp((float) (dist / 0.16), 0.0F, 1.0F);
                float speedBoost = Math.clamp(rSpeed[i] / 7.5F, 0.0F, 1.0F);

                double spreadEnv = (0.35 + 0.65 * Math.pow(1.0 - life, 0.40)) * (1.10 - 0.30 * speedBoost) * Math.min(1.0, dist / 0.24);
                double orbitR = amp[s] * scaleVal * spreadEnv;
                double ang = wArc * freq[s] + timeSec * speedMul[s] + phaseOff[s];
                double c = Math.cos(ang);
                double sn = Math.sin(ang);

                double dirX = fxN[i] * c + fxB[i] * sn;
                double dirY = fyN[i] * c + fyB[i] * sn;
                double dirZ = fzN[i] * c + fzB[i] * sn;

                // Sculpted wing width tapering smoothly from full glass sail near player to a needle tail.
                double wingHalf = 0.16 * leadMul * scaleVal * (0.20 + 0.80 * Math.pow(life, 0.7)) * Math.min(1.0, dist / 0.22);
                double ox = rx[i] + dirX * (orbitR + wingHalf);
                double oy = ryMid[i] + dirY * (orbitR + wingHalf);
                double oz = rz[i] + dirZ * (orbitR + wingHalf);
                double ix = rx[i] + dirX * (orbitR - wingHalf * 0.85);
                double iy = ryMid[i] + dirY * (orbitR - wingHalf * 0.85);
                double iz = rz[i] + dirZ * (orbitR - wingHalf * 0.85);

                int segArgb = resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist + s * 0.65, timePhase, timeSec, isRainbow, isGradient, brightness);
                float streamFade = headFade * (float) Math.pow(life, 1.2);
                int outerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * streamFade * 0.30F);
                int innerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * streamFade * 0.06F);
                int blurAlphaByte = Math.round(Math.clamp(streamFade * (0.46F + 0.34F * masterAlpha) * blurFadeCap, 0.0F, 0.82F) * 255.0F);
                int outerBlur = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
                int innerBlur = ((int) (blurAlphaByte * 0.45F) << 24) | (segArgb & 0xFFFFFF);

                int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha * streamFade * (float) leadMul);
                int innerCoreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.22F), coreTubeAlpha * streamFade * 0.50F * (float) leadMul);
                int haloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * streamFade * 0.86F);

                if (i > 0 && streamFade > 0.015F) {
                    if (emitBlur && (((prevOuterBlur >>> 24) > 1) || (blurAlphaByte > 1))) {
                        ChinaHatBlurRenderer.addQuadRel(
                                (float) (prevIx - camPos.x), (float) (prevIy - camPos.y), (float) (prevIz - camPos.z), prevInnerBlur,
                                (float) (prevOx - camPos.x), (float) (prevOy - camPos.y), (float) (prevOz - camPos.z), prevOuterBlur,
                                (float) (ox - camPos.x), (float) (oy - camPos.y), (float) (oz - camPos.z), outerBlur,
                                (float) (ix - camPos.x), (float) (iy - camPos.y), (float) (iz - camPos.z), innerBlur
                        );
                    }
                    Render3DUtils.drawQuad(
                            prevIx, prevIy, prevIz,
                            prevOx, prevOy, prevOz,
                            ox, oy, oz,
                            ix, iy, iz,
                            prevInnerFill, prevOuterFill, outerFill, innerFill, true
                    );
                }

                double coreR = CLASSIC_CORE_R * leadMul * scaleVal * (0.30 + 0.70 * life);
                double haloR = classicOuterR * leadMul * (0.30 + 0.70 * life);
                if (emitBloom) {
                    chainAHalo.addPoint(ox, oy, oz, haloR, haloCol);
                }
                chainA.addPoint(ox, oy, oz, coreR, coreCol);
                chainB.addPoint(ix, iy, iz, coreR * 0.44, innerCoreCol);

                if (i > 0 && s == 0 && life > 0.16F) {
                    int prevB = (int) Math.floor(rWorldArc[i - 1] / 0.56);
                    int currB = (int) Math.floor(wArc / 0.56);
                    if (currB > prevB) {
                        double drift = (1.0 - life) * 0.22 * scaleVal;
                        drawDiamond3D(ox + dirX * drift, oy + dirY * drift + (1.0 - life) * 0.08, oz + dirZ * drift,
                                (0.022 + 0.018 * life) * scaleVal, timeSec * 4.0 + currB, coreCol);
                    }
                }

                prevOx = ox; prevOy = oy; prevOz = oz;
                prevIx = ix; prevIy = iy; prevIz = iz;
                prevOuterFill = outerFill; prevInnerFill = innerFill;
                prevOuterBlur = outerBlur; prevInnerBlur = innerBlur;
            }
        }
    }

    /**
     * Sculpted harmonic frosted-glass wave ribbon: clean counter-phase undulating top & bottom edges
     * with 3-stop gradient glass fill + blur mask, bordered by exact ChinaHat Classic rim_glow
     * neon tubes and a single graceful central wave crest tube.
     */
    private void renderWaveMode(
            int count, Vec3 camPos, float masterAlpha, float blurVal, float bloomVal, float scaleVal,
            boolean emitBlur, boolean emitBloom,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double timePhase, double timeSec, boolean isRainbow, boolean isGradient, float brightness
    ) {
        float blurCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        float outerTubeAlpha = Math.min(0.42F, masterAlpha * 0.34F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, rimLineAlpha * 0.88F);
        double outerTubeR = (CLASSIC_HALO_BASE_R + CLASSIC_HALO_BLOOM_R * bloomScale) * 0.92 * scaleVal;
        double coreTubeR = CLASSIC_CORE_R * 0.96 * scaleVal;
        double spanHalf = 0.68 * scaleVal;

        chainA.reset();
        chainAHalo.reset();
        chainB.reset();
        chainBHalo.reset();
        chainSpine.reset();

        double prevTx = 0.0, prevTy = 0.0, prevTz = 0.0;
        double prevBx = 0.0, prevBy = 0.0, prevBz = 0.0;
        double prevMx = 0.0, prevMy = 0.0, prevMz = 0.0;
        int prevEdgeFill = 0, prevMidFill = 0, prevBlur = 0;

        for (int i = 0; i < count; i++) {
            double dist = rDist[i];
            double wArc = rWorldArc[i];
            float life = rLife[i];
            float headFade = Math.clamp((float) (dist / 0.18), 0.0F, 1.0F);
            float tailFade = (float) Math.pow(life, 1.28);
            float railFade = (float) Math.pow(life, 0.95);
            float segFade = headFade * tailFade;
            float railAlpha = headFade * railFade;
            float speedBoost = Math.clamp(rSpeed[i] / 6.5F, 0.0F, 1.0F);

            double ampEnv = (0.35 + 0.65 * speedBoost) * Math.sin(Math.min(1.0, dist / 0.34) * (Math.PI * 0.5)) * (0.45 + 0.55 * life);
            double lateral = (Math.sin(wArc * 3.4 - timeSec * 5.2) * 0.24 + Math.cos(wArc * 6.8 - timeSec * 7.4) * 0.09)
                    * ampEnv * scaleVal;
            double topRipple = (Math.sin(wArc * 4.2 - timeSec * 5.8) * 0.16 + Math.cos(wArc * 8.4 + timeSec * 4.2) * 0.05) * ampEnv * scaleVal;
            double botRipple = (Math.cos(wArc * 4.2 + timeSec * 4.6) * 0.12 + Math.sin(wArc * 7.6 - timeSec * 5.0) * 0.04) * ampEnv * scaleVal;
            double envH = spanHalf * (0.58 + 0.42 * (float) Math.pow(life, 0.45));

            double tx = rx[i] + fxB[i] * lateral;
            double ty = ryMid[i] + envH + topRipple;
            double tz = rz[i] + fzB[i] * lateral;

            double bx = rx[i] + fxB[i] * lateral;
            double by = ryMid[i] - envH + botRipple;
            double bz = rz[i] + fzB[i] * lateral;

            double crestShift = Math.sin(wArc * 5.0 - timeSec * 6.5) * 0.12 * ampEnv * scaleVal;
            double mx = rx[i] + fxB[i] * (lateral + crestShift);
            double my = (ty + by) * 0.5 + Math.sin(wArc * 3.8 - timeSec * 5.0) * 0.09 * ampEnv * scaleVal;
            double mz = rz[i] + fzB[i] * (lateral + crestShift);

            int segArgb = resolveSegmentArgb(primaryArgb, secondaryArgb, headGlowArgb, dist, timePhase, timeSec, isRainbow, isGradient, brightness);
            int edgeFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segFade * 0.32F);
            int midFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segFade * 0.12F);
            int blurAlphaByte = Math.round(Math.clamp(segFade * (0.50F + 0.38F * masterAlpha) * blurCap, 0.0F, 0.88F) * 255.0F);
            int blurCol = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);

            int coreCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha * railAlpha);
            int haloCol = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha * railAlpha * 0.90F);
            int crestCol = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.24F), coreTubeAlpha * railAlpha * 0.52F);
            double lifeScale = 0.62 + 0.38 * railAlpha;

            if (i > 0 && segFade > 0.015F) {
                if (emitBlur && (((prevBlur >>> 24) > 1) || (blurAlphaByte > 1))) {
                    ChinaHatBlurRenderer.addQuadRel(
                            (float) (prevBx - camPos.x), (float) (prevBy - camPos.y), (float) (prevBz - camPos.z), prevBlur,
                            (float) (prevTx - camPos.x), (float) (prevTy - camPos.y), (float) (prevTz - camPos.z), prevBlur,
                            (float) (tx - camPos.x), (float) (ty - camPos.y), (float) (tz - camPos.z), blurCol,
                            (float) (bx - camPos.x), (float) (by - camPos.y), (float) (bz - camPos.z), blurCol
                    );
                }
                Render3DUtils.drawQuad(
                        prevBx, prevBy, prevBz,
                        prevMx, prevMy, prevMz,
                        mx, my, mz,
                        bx, by, bz,
                        prevEdgeFill, prevMidFill, midFill, edgeFill, true
                );
                Render3DUtils.drawQuad(
                        prevMx, prevMy, prevMz,
                        prevTx, prevTy, prevTz,
                        tx, ty, tz,
                        mx, my, mz,
                        prevMidFill, prevEdgeFill, edgeFill, midFill, true
                );
            }

            if (emitBloom) {
                chainAHalo.addPoint(tx, ty, tz, outerTubeR * lifeScale, haloCol);
                chainBHalo.addPoint(bx, by, bz, outerTubeR * lifeScale, haloCol);
            }
            chainA.addPoint(tx, ty, tz, coreTubeR * lifeScale, coreCol);
            chainB.addPoint(bx, by, bz, coreTubeR * lifeScale, coreCol);
            chainSpine.addPoint(mx, my, mz, coreTubeR * 0.45 * lifeScale, crestCol);

            prevTx = tx; prevTy = ty; prevTz = tz;
            prevBx = bx; prevBy = by; prevBz = bz;
            prevMx = mx; prevMy = my; prevMz = mz;
            prevEdgeFill = edgeFill; prevMidFill = midFill; prevBlur = blurCol;
        }
    }

    /**
     * Emits a matching pair of ChinaHat Classic rim_glow cylindrical tubes (outer soft halo + inner crisp core).
     */
    static void drawRimTubePair(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            double coreR, double haloR,
            int coreC0, int coreC1, int haloC0, int haloC1,
            boolean emitBloom, int coreSides, int haloSides
    ) {
        if (emitBloom) {
            drawRimTubeSegment(x0, y0, z0, x1, y1, z1, haloR, haloR, haloC0, haloC1, haloSides);
        }
        drawRimTubeSegment(x0, y0, z0, x1, y1, z1, coreR, coreR, coreC0, coreC1, coreSides);
    }

    static void drawRimTubePairTapered(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            double coreR0, double coreR1, double haloR0, double haloR1,
            int coreC0, int coreC1, int haloC0, int haloC1,
            boolean emitBloom, int coreSides, int haloSides
    ) {
        if (emitBloom) {
            drawRimTubeSegment(x0, y0, z0, x1, y1, z1, haloR0, haloR1, haloC0, haloC1, haloSides);
        }
        drawRimTubeSegment(x0, y0, z0, x1, y1, z1, coreR0, coreR1, coreC0, coreC1, coreSides);
    }

    /**
     * Cylindrical 3D tube using Render3DUtils.drawRimGlowQuad with outward CCW winding (matches rim_glow cull=true).
     */
    static void drawRimTubeSegment(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            double r0, double r1,
            int c0, int c1, int sides
    ) {
        if ((r0 <= 1.0E-4 && r1 <= 1.0E-4) || ((c0 >>> 24) == 0 && (c1 >>> 24) == 0)) {
            return;
        }
        double tx = x1 - x0;
        double ty = y1 - y0;
        double tz = z1 - z0;
        double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (len < 1.0E-5) {
            return;
        }
        tx /= len;
        ty /= len;
        tz /= len;

        // Build right-handed basis (U, V, T) so U x V = T -> e_phi x T = outward normal (CCW front face).
        double upX = Math.abs(ty) < 0.92 ? 0.0 : 1.0;
        double upY = Math.abs(ty) < 0.92 ? 1.0 : 0.0;
        double ux = upY * tz;
        double uy = -upX * tz;
        double uz = upX * ty - upY * tx;
        double uInv = 1.0 / Math.max(1.0E-6, Math.sqrt(ux * ux + uy * uy + uz * uz));
        ux *= uInv;
        uy *= uInv;
        uz *= uInv;

        double vx = ty * uz - tz * uy;
        double vy = tz * ux - tx * uz;
        double vz = tx * uy - ty * ux;

        double[] cosTbl = cosTableFor(sides);
        double[] sinTbl = sinTableFor(sides);

        double pc = cosTbl[0];
        double ps = sinTbl[0];
        float nx0 = (float) (ux * pc + vx * ps);
        float ny0 = (float) (uy * pc + vy * ps);
        float nz0 = (float) (uz * pc + vz * ps);

        for (int j = 1; j <= sides; j++) {
            double nc = cosTbl[j];
            double ns = sinTbl[j];
            float nx1 = (float) (ux * nc + vx * ns);
            float ny1 = (float) (uy * nc + vy * ns);
            float nz1 = (float) (uz * nc + vz * ns);

            Render3DUtils.drawRimGlowQuad(
                    x0 + nx0 * r0, y0 + ny0 * r0, z0 + nz0 * r0, nx0, ny0, nz0, c0,
                    x0 + nx1 * r0, y0 + ny1 * r0, z0 + nz1 * r0, nx1, ny1, nz1, c0,
                    x1 + nx1 * r1, y1 + ny1 * r1, z1 + nz1 * r1, nx1, ny1, nz1, c1,
                    x1 + nx0 * r1, y1 + ny0 * r1, z1 + nz0 * r1, nx0, ny0, nz0, c1
            );

            nx0 = nx1;
            ny0 = ny1;
            nz0 = nz1;
        }
    }

    /**
     * Stateful parallel-transport tube emitter that produces completely seamless miter-free 3D rim_glow curves
     * identical in smoothness to ChinaHat Classic's torus rim.
     */
    static final class RimTubeChain {
        private final int sides;
        private final double[] cosTbl;
        private final double[] sinTbl;
        private final double[] prevX;
        private final double[] prevY;
        private final double[] prevZ;
        private final float[] prevNx;
        private final float[] prevNy;
        private final float[] prevNz;
        private int prevCol;
        private double lastX, lastY, lastZ;
        private double ux = 1.0, uy = 0.0, uz = 0.0;
        private boolean hasPrev;
        private boolean hasRing;

        RimTubeChain(int sides) {
            this.sides = sides;
            this.cosTbl = cosTableFor(sides);
            this.sinTbl = sinTableFor(sides);
            this.prevX = new double[sides + 1];
            this.prevY = new double[sides + 1];
            this.prevZ = new double[sides + 1];
            this.prevNx = new float[sides + 1];
            this.prevNy = new float[sides + 1];
            this.prevNz = new float[sides + 1];
        }

        void reset() {
            hasPrev = false;
            hasRing = false;
        }

        void addPoint(double x, double y, double z, double radius, int color) {
            if (!hasPrev) {
                lastX = x;
                lastY = y;
                lastZ = z;
                prevCol = color;
                hasPrev = true;
                hasRing = false;
                return;
            }
            double tx = x - lastX;
            double ty = y - lastY;
            double tz = z - lastZ;
            double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (len < 1.0E-5) {
                return;
            }
            tx /= len;
            ty /= len;
            tz /= len;

            if (!hasRing) {
                double upX = Math.abs(ty) < 0.92 ? 0.0 : 1.0;
                double upY = Math.abs(ty) < 0.92 ? 1.0 : 0.0;
                ux = upY * tz;
                uy = -upX * tz;
                uz = upX * ty - upY * tx;
            } else {
                // Parallel transport previous U perpendicular to new segment tangent.
                double dot = ux * tx + uy * ty + uz * tz;
                ux -= tx * dot;
                uy -= ty * dot;
                uz -= tz * dot;
            }
            double uLen = Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (uLen < 1.0E-5) {
                double upX = Math.abs(ty) < 0.92 ? 0.0 : 1.0;
                double upY = Math.abs(ty) < 0.92 ? 1.0 : 0.0;
                ux = upY * tz;
                uy = -upX * tz;
                uz = upX * ty - upY * tx;
                uLen = Math.max(1.0E-6, Math.sqrt(ux * ux + uy * uy + uz * uz));
            }
            ux /= uLen;
            uy /= uLen;
            uz /= uLen;

            // V = T x U guarantees (U, V, T) right-handed -> outward CCW winding.
            double vx = ty * uz - tz * uy;
            double vy = tz * ux - tx * uz;
            double vz = tx * uy - ty * ux;

            if (!hasRing) {
                for (int j = 0; j <= sides; j++) {
                    double c = cosTbl[j];
                    double s = sinTbl[j];
                    float nx = (float) (ux * c + vx * s);
                    float ny = (float) (uy * c + vy * s);
                    float nz = (float) (uz * c + vz * s);
                    prevNx[j] = nx;
                    prevNy[j] = ny;
                    prevNz[j] = nz;
                    prevX[j] = lastX + nx * radius;
                    prevY[j] = lastY + ny * radius;
                    prevZ[j] = lastZ + nz * radius;
                }
                hasRing = true;
            }

            boolean drawSeg = radius > 1.0E-4 && (((prevCol >>> 24) > 0) || ((color >>> 24) > 0));
            double c0 = cosTbl[0], s0 = sinTbl[0];
            float cn0x = (float) (ux * c0 + vx * s0);
            float cn0y = (float) (uy * c0 + vy * s0);
            float cn0z = (float) (uz * c0 + vz * s0);
            double cx0 = x + cn0x * radius;
            double cy0 = y + cn0y * radius;
            double cz0 = z + cn0z * radius;

            double px0 = prevX[0], py0 = prevY[0], pz0 = prevZ[0];
            float pn0x = prevNx[0], pn0y = prevNy[0], pn0z = prevNz[0];
            prevX[0] = cx0; prevY[0] = cy0; prevZ[0] = cz0;
            prevNx[0] = cn0x; prevNy[0] = cn0y; prevNz[0] = cn0z;

            for (int j = 1; j <= sides; j++) {
                double cj = cosTbl[j], sj = sinTbl[j];
                float cnx = (float) (ux * cj + vx * sj);
                float cny = (float) (uy * cj + vy * sj);
                float cnz = (float) (uz * cj + vz * sj);
                double cx = x + cnx * radius;
                double cy = y + cny * radius;
                double cz = z + cnz * radius;

                double px1 = prevX[j], py1 = prevY[j], pz1 = prevZ[j];
                float pn1x = prevNx[j], pn1y = prevNy[j], pn1z = prevNz[j];

                if (drawSeg) {
                    Render3DUtils.drawRimGlowQuad(
                            px0, py0, pz0, pn0x, pn0y, pn0z, prevCol,
                            px1, py1, pz1, pn1x, pn1y, pn1z, prevCol,
                            cx, cy, cz, cnx, cny, cnz, color,
                            cx0, cy0, cz0, cn0x, cn0y, cn0z, color
                    );
                }

                prevX[j] = cx; prevY[j] = cy; prevZ[j] = cz;
                prevNx[j] = cnx; prevNy[j] = cny; prevNz[j] = cnz;
                px0 = px1; py0 = py1; pz0 = pz1;
                pn0x = pn1x; pn0y = pn1y; pn0z = pn1z;
                cx0 = cx; cy0 = cy; cz0 = cz;
                cn0x = cnx; cn0y = cny; cn0z = cnz;
            }

            lastX = x;
            lastY = y;
            lastZ = z;
            prevCol = color;
        }
    }

    private static double[] cosTableFor(int sides) {
        if (sides >= TUBE_SIDES_10) {
            return COS_10;
        }
        return sides >= TUBE_SIDES_8 ? COS_8 : COS_6;
    }

    private static double[] sinTableFor(int sides) {
        if (sides >= TUBE_SIDES_10) {
            return SIN_10;
        }
        return sides >= TUBE_SIDES_8 ? SIN_8 : SIN_6;
    }

    /**
     * Pure-3D faceted glowing octahedron node (8 additive triangles, zero textures).
     */
    static void drawDiamond3D(double cx, double cy, double cz, double r, double spinRad, int argb) {
        if (r <= 0.002 || (argb >>> 24) <= 2) {
            return;
        }
        double cs = Math.cos(spinRad);
        double sn = Math.sin(spinRad);
        double hr = r * 0.68;
        int tipCol = ColorMath.brighter(argb, 0.28F);
        int softEdge = ColorMath.multiplyAlpha(argb, 0.62F);

        double ax = cx + cs * hr;
        double az = cz + sn * hr;
        double bx = cx - sn * hr;
        double bz = cz + cs * hr;
        double dx = cx - cs * hr;
        double dz = cz - sn * hr;
        double ex = cx + sn * hr;
        double ez = cz - cs * hr;

        double topY = cy + r;
        double botY = cy - r;

        Render3DUtils.drawTriangle(cx, topY, cz, ax, cy, az, bx, cy, bz, tipCol, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, topY, cz, bx, cy, bz, dx, cy, dz, tipCol, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, topY, cz, dx, cy, dz, ex, cy, ez, tipCol, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, topY, cz, ex, cy, ez, ax, cy, az, tipCol, softEdge, softEdge, true);

        Render3DUtils.drawTriangle(cx, botY, cz, bx, cy, bz, ax, cy, az, argb, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, botY, cz, dx, cy, dz, bx, cy, bz, argb, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, botY, cz, ex, cy, ez, dx, cy, dz, argb, softEdge, softEdge, true);
        Render3DUtils.drawTriangle(cx, botY, cz, ax, cy, az, ex, cy, ez, argb, softEdge, softEdge, true);
    }

    private void computeTransportFrames(int count) {
        double prevTx = 0.0, prevTy = 0.0, prevTz = 1.0;
        double nX = 0.0, nY = 1.0, nZ = 0.0;

        for (int i = 0; i < count; i++) {
            int a = Math.max(0, i - 1);
            int b = Math.min(count - 1, i + 1);
            double tx = rx[b] - rx[a];
            double ty = ryMid[b] - ryMid[a];
            double tz = rz[b] - rz[a];
            double tLen = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tLen > 1.0E-5) {
                tx /= tLen;
                ty /= tLen;
                tz /= tLen;
                prevTx = tx;
                prevTy = ty;
                prevTz = tz;
            } else {
                tx = prevTx;
                ty = prevTy;
                tz = prevTz;
            }

            if (i == 0) {
                double upX = Math.abs(ty) < 0.92 ? 0.0 : 1.0;
                double upY = Math.abs(ty) < 0.92 ? 1.0 : 0.0;
                double dot = upX * tx + upY * ty;
                nX = upX - tx * dot;
                nY = upY - ty * dot;
                nZ = -tz * dot;
            } else {
                double dot = nX * tx + nY * ty + nZ * tz;
                nX -= tx * dot;
                nY -= ty * dot;
                nZ -= tz * dot;
            }
            double nLen = Math.sqrt(nX * nX + nY * nY + nZ * nZ);
            if (nLen > 1.0E-5) {
                nX /= nLen;
                nY /= nLen;
                nZ /= nLen;
            } else {
                nX = 0.0;
                nY = 1.0;
                nZ = 0.0;
            }

            double bX = ty * nZ - tz * nY;
            double bY = tz * nX - tx * nZ;
            double bZ = tx * nY - ty * nX;
            double bLen = Math.sqrt(bX * bX + bY * bY + bZ * bZ);
            if (bLen > 1.0E-5) {
                bX /= bLen;
                bY /= bLen;
                bZ /= bLen;
            }

            fxT[i] = tx;
            fyT[i] = ty;
            fzT[i] = tz;
            fxN[i] = nX;
            fyN[i] = nY;
            fzN[i] = nZ;
            fxB[i] = bX;
            fyB[i] = bY;
            fzB[i] = bZ;
        }
    }

    private void recordPoint(double x, double yBot, double yTop, double z, long nowNanos, long maxAgeNanos, float speed) {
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
        points.addLast(new TrailPoint(x, yBot, yTop, z, nowNanos, arc, speed));
        while (points.size() > MAX_POINTS) {
            points.removeFirst();
        }
    }

    private int buildSamples(double liveX, double liveBot, double liveTop, double liveZ, float liveSpeed, long nowNanos, long maxAgeNanos) {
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
            ryTop[n] = pt.yTop;
            ryMid[n] = (pt.yBot + pt.yTop) * 0.5;
            rz[n] = pt.z;
            rLife[n] = life;
            rWorldArc[n] = pt.worldArc;
            rSpeed[n] = pt.speed;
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
            ryTop[n] = liveTop;
            ryMid[n] = (liveBot + liveTop) * 0.5;
            rz[n] = liveZ;
            rLife[n] = 1.0F;
            rWorldArc[n] = rWorldArc[n - 1] + Math.sqrt(lastDistSqr);
            rSpeed[n] = liveSpeed;
            n++;
        } else {
            rx[n - 1] = liveX;
            ryBot[n - 1] = liveBot;
            ryTop[n - 1] = liveTop;
            ryMid[n - 1] = (liveBot + liveTop) * 0.5;
            rz[n - 1] = liveZ;
            rLife[n - 1] = 1.0F;
            rSpeed[n - 1] = liveSpeed;
        }

        double acc = 0.0;
        rDist[n - 1] = 0.0;
        for (int i = n - 2; i >= 0; i--) {
            double dx = rx[i + 1] - rx[i];
            double dy = ryBot[i + 1] - ryBot[i];
            double dz = rz[i + 1] - rz[i];
            acc += Math.sqrt(dx * dx + dy * dy + dz * dz);
            rDist[i] = acc;
        }
        return n;
    }

    private static int resolveSegmentArgb(
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            double distFromHead, double timePhase, double timeSec,
            boolean isRainbow, boolean isGradient, float skyBrightness
    ) {
        double phase = distFromHead * 1.65 - timePhase;
        float wave = 0.5F + 0.5F * (float) Math.cos(phase);
        float smoothWave = wave * wave * (3.0F - 2.0F * wave);
        float crest = wave * wave * wave;

        if (isRainbow) {
            float hue = (float) (((distFromHead * 0.24) + timeSec * 0.22) % 1.0);
            int rainbow = ColorMath.hsbArgb(hue, 0.78F, skyBrightness);
            return ColorMath.brighter(rainbow, crest * 0.22F);
        }
        if (isGradient) {
            int grad = ColorMath.lerp(primaryArgb, secondaryArgb, smoothWave);
            return ColorMath.lerp(grad, headGlowArgb, crest * 0.30F);
        }
        return ColorMath.brighter(primaryArgb, smoothWave * 0.16F + crest * 0.16F);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static long hash3(long x, long y, long z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xBF58476D1CE4E5B9L ^ z * 0x94D049BB133111EBL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    static float signedHash(long h) {
        return ((h & 0xFFFFL) / 32767.5F) - 1.0F;
    }

    private record TrailPoint(double x, double yBot, double yTop, double z, long timeNanos, double worldArc, float speed) {
    }
}
