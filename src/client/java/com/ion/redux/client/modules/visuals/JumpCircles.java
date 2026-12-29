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
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class JumpCircles extends Module {
    private static final int MAX_CIRCLES = 12;
    private static final int SEGMENTS = 96;
    private static final int TORUS_TUBE_HALO = 16;
    private static final int TORUS_TUBE_CORE = 10;

    private static final double[] COS_TABLE = new double[SEGMENTS + 1];
    private static final double[] SIN_TABLE = new double[SEGMENTS + 1];
    private static final double[] HALO_PHI_COS = new double[TORUS_TUBE_HALO + 1];
    private static final double[] HALO_PHI_SIN = new double[TORUS_TUBE_HALO + 1];
    private static final double[] CORE_PHI_COS = new double[TORUS_TUBE_CORE + 1];
    private static final double[] CORE_PHI_SIN = new double[TORUS_TUBE_CORE + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = (Math.PI * 2.0 * i) / SEGMENTS;
            COS_TABLE[i] = Math.cos(angle);
            SIN_TABLE[i] = Math.sin(angle);
        }
        for (int j = 0; j <= TORUS_TUBE_HALO; j++) {
            double phi = (Math.PI * 2.0 * j) / TORUS_TUBE_HALO;
            HALO_PHI_COS[j] = Math.cos(phi);
            HALO_PHI_SIN[j] = Math.sin(phi);
        }
        for (int j = 0; j <= TORUS_TUBE_CORE; j++) {
            double phi = (Math.PI * 2.0 * j) / TORUS_TUBE_CORE;
            CORE_PHI_COS[j] = Math.cos(phi);
            CORE_PHI_SIN[j] = Math.sin(phi);
        }
    }

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting maxRadius = addSetting(new SliderSetting("Радиус", 1.15F, 0.50F, 2.50F, 0.05F));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность", 0.90F, 0.35F, 2.20F, 0.05F, "с"));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.80F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));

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

    private final List<CircleInstance> circles = new ArrayList<>();
    private final WorldParticleSystem particleSystem = new WorldParticleSystem();
    private @Nullable ClientLevel lastLevel;
    private long lastFrameNanos;
    private boolean wasOnGround = true;

    public JumpCircles() {
        super("JumpCircles", "Плавные светящиеся круги и партиклы под игроком при прыжке", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        circles.clear();
        particleSystem.clear();
        lastLevel = null;
        lastFrameNanos = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        wasOnGround = mc.player == null || mc.player.onGround();
    }

    @Override
    protected void onDisable() {
        circles.clear();
        particleSystem.clear();
        lastLevel = null;
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            circles.clear();
            particleSystem.clear();
            lastLevel = null;
            lastFrameNanos = System.nanoTime();
            wasOnGround = true;
            return;
        }
        if (level != lastLevel) {
            circles.clear();
            particleSystem.clear();
            lastLevel = level;
            wasOnGround = player.onGround();
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = nowNanos;

        Color primaryCol = color.get();
        int rawBaseArgb = primaryCol.argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        boolean isRainbow = style.is("Радуга");
        boolean isGradient = style.is("Градиент");
        float hatBrightness = 1.0F;
        int primaryArgb = 0xFF000000 | (rawBaseArgb & 0xFFFFFF);
        int secondaryArgb;
        if (isGradient) {
            secondaryArgb = GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, hatBrightness) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
        } else {
            secondaryArgb = primaryArgb;
        }
        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;

        boolean onGround = player.onGround();
        Vec3 delta = player.getDeltaMovement();
        if (wasOnGround && !onGround && delta.y > 0.12) {
            spawnCircle(player.getX(), player.getY() + 0.025, player.getZ(), nowNanos);
            if (particlesEnabled.isEnabled() && masterAlpha > 0.002F) {
                int alphaMask = Math.round(masterAlpha * 255.0F) << 24;
                particleSystem.spawnJumpBurst(
                        player.getX(), player.getY() + 0.08, player.getZ(),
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
        }
        wasOnGround = onGround;

        if (!circles.isEmpty()) {
            long maxAgeNanos = (long) (duration.floatValue() * 1.0E9F);
            Iterator<CircleInstance> it = circles.iterator();
            while (it.hasNext()) {
                if (nowNanos - it.next().startNanos >= maxAgeNanos) {
                    it.remove();
                }
            }
        }

        Vec3 camPos = event.cameraPos();
        if (!circles.isEmpty() && masterAlpha > 0.002F) {
            long maxAgeNanos = (long) (duration.floatValue() * 1.0E9F);
            float blurVal = blurStrength.floatValue();
            float bloomVal = bloomStrength.floatValue();
            boolean emitBlur = blurVal > 0.01F;
            boolean emitBloom = bloomVal > 0.01F;
            if (emitBlur) {
                ChinaHatBlurRenderer.registerEffectParams(blurVal, bloomVal);
            }

            int headGlowArgb = 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
            double timePhase = timeSec * 1.35;
            float targetRadius = maxRadius.floatValue();
            float bloomScale = Math.min(1.65F, bloomVal);
            float blurFadeCap = Math.min(blurVal, 1.0F);
            double invMaxAge = 1.0 / Math.max(1L, maxAgeNanos);

            for (CircleInstance circle : circles) {
                float progress = Math.clamp((float) ((nowNanos - circle.startNanos) * invMaxAge), 0.0F, 1.0F);
                float easeOut = 1.0F - (float) Math.pow(1.0F - progress, 3.0);
                float curRadius = targetRadius * (0.16F + 0.84F * easeOut);

                float fadeIn = smoothstep(progress / 0.10F);
                float fadeOut = (float) Math.pow(1.0F - smoothstep((progress - 0.26F) / 0.74F), 1.15);
                float lifeAlpha = fadeIn * fadeOut;
                if (lifeAlpha <= 0.003F) {
                    continue;
                }

                renderCircle(
                        circle.x, circle.y, circle.z,
                        camPos.x, camPos.y, camPos.z,
                        curRadius, progress, lifeAlpha,
                        primaryArgb, secondaryArgb, headGlowArgb,
                        masterAlpha, bloomScale, blurFadeCap,
                        timePhase + circle.phaseOffset, timeSec,
                        isRainbow, isGradient, hatBrightness,
                        emitBlur, emitBloom
                );
            }
        }

        particleSystem.updateAndRender(
                level, camPos, dt,
                particleSpreadForce.floatValue(),
                particleSpreadSpeed.floatValue(),
                particleGravity.floatValue(),
                hatBrightness,
                masterAlpha > 0.002F
        );
    }

    private void spawnCircle(double x, double y, double z, long nowNanos) {
        if (circles.size() >= MAX_CIRCLES) {
            circles.remove(0);
        }
        double phaseOffset = (circles.size() * 0.85) % (Math.PI * 2.0);
        circles.add(new CircleInstance(x, y, z, nowNanos, phaseOffset));
    }

    private static void renderCircle(
            double cx, double cy, double cz,
            double camX, double camY, double camZ,
            float curRadius, float progress, float lifeAlpha,
            int primaryArgb, int secondaryArgb, int headGlowArgb,
            float masterAlpha, float bloomScale, float blurFadeCap,
            double timePhase, double timeSec,
            boolean isRainbow, boolean isGradient, float skyBrightness,
            boolean emitBlur, boolean emitBloom
    ) {
        float effectiveAlpha = masterAlpha * lifeAlpha;
        float relY = (float) (cy - camY);

        double innerBand = Math.min(curRadius * 0.55, 0.22 + 0.18 * progress);
        double outerBand = emitBloom ? (0.14 + 0.10 * bloomScale) : 0.05;
        double blurInner = Math.max(0.01, curRadius - innerBand * 0.85);
        double blurOuter = curRadius + outerBand * 0.28;

        double tubeScale = 0.65 + 0.35 * (1.0 - progress * 0.35);
        double outerTubeR = (0.125 + 0.080 * bloomScale) * tubeScale;
        double coreTubeR = 0.019 * tubeScale;
        float outerTubeAlpha = Math.min(0.38F, effectiveAlpha * 0.30F * bloomScale);
        float coreTubeAlpha = Math.min(0.95F, (float) Math.pow(effectiveAlpha, 0.78) * 0.90F);

        float fillBaseAlpha = Math.min(0.34F, effectiveAlpha * 0.24F);
        int blurAlphaByte = emitBlur
                ? Math.round(Math.clamp(lifeAlpha * (0.42F + 0.38F * masterAlpha) * blurFadeCap, 0.0F, 0.80F) * 255.0F)
                : 0;

        double prevCos = 0.0;
        double prevSin = 0.0;
        boolean hasPrev = false;

        int prevB0 = 0, prevB1 = 0, prevB2 = 0, prevB3 = 0, prevFadeZero = 0;
        int prevBlurMid = 0;
        int prevOuterTube = 0;
        int prevCoreTube = 0;

        for (int i = 0; i <= SEGMENTS; i++) {
            double cos = COS_TABLE[i];
            double sin = SIN_TABLE[i];

            int segArgb = resolveSegmentArgb(
                    primaryArgb, secondaryArgb, headGlowArgb,
                    i, timePhase, timeSec, isRainbow, isGradient, skyBrightness
            );
            int b0 = ColorMath.multiplyAlpha(segArgb, fillBaseAlpha);
            int b1 = ColorMath.multiplyAlpha(segArgb, fillBaseAlpha * 0.58F);
            int b2 = ColorMath.multiplyAlpha(segArgb, fillBaseAlpha * 0.22F);
            int b3 = ColorMath.multiplyAlpha(segArgb, fillBaseAlpha * 0.05F);
            int fadeZero = segArgb & 0x00FFFFFF;

            int blurMid = (blurAlphaByte << 24) | (segArgb & 0xFFFFFF);
            int outerTubeColor = ColorMath.multiplyAlpha(segArgb, outerTubeAlpha);
            int coreTubeColor = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.26F), coreTubeAlpha);

            if (hasPrev) {
                if (emitBlur && blurAlphaByte > 1) {
                    float pxIn = (float) (cx + prevCos * blurInner - camX);
                    float pzIn = (float) (cz + prevSin * blurInner - camZ);
                    float xIn = (float) (cx + cos * blurInner - camX);
                    float zIn = (float) (cz + sin * blurInner - camZ);

                    float pxM = (float) (cx + prevCos * curRadius - camX);
                    float pzM = (float) (cz + prevSin * curRadius - camZ);
                    float xM = (float) (cx + cos * curRadius - camX);
                    float zM = (float) (cz + sin * curRadius - camZ);

                    float pxOut = (float) (cx + prevCos * blurOuter - camX);
                    float pzOut = (float) (cz + prevSin * blurOuter - camZ);
                    float xOut = (float) (cx + cos * blurOuter - camX);
                    float zOut = (float) (cz + sin * blurOuter - camZ);

                    ChinaHatBlurRenderer.addQuadRel(
                            pxIn, relY, pzIn, prevFadeZero,
                            xIn, relY, zIn, fadeZero,
                            xM, relY, zM, blurMid,
                            pxM, relY, pzM, prevBlurMid
                    );
                    ChinaHatBlurRenderer.addQuadRel(
                            pxM, relY, pzM, prevBlurMid,
                            xM, relY, zM, blurMid,
                            xOut, relY, zOut, fadeZero,
                            pxOut, relY, pzOut, prevFadeZero
                    );
                }

                emitRadialGaussian(cx, cy, cz, prevCos, prevSin, cos, sin, curRadius, -innerBand,
                        prevB0, b0, prevB1, b1, prevB2, b2, prevB3, b3, prevFadeZero, fadeZero);
                emitRadialGaussian(cx, cy, cz, prevCos, prevSin, cos, sin, curRadius, outerBand,
                        prevB0, b0, prevB1, b1, prevB2, b2, prevB3, b3, prevFadeZero, fadeZero);

                if (emitBloom) {
                    emitTorusSegment(
                            cx, cy, cz, curRadius, outerTubeR,
                            prevCos, prevSin, cos, sin, prevOuterTube, outerTubeColor,
                            HALO_PHI_COS, HALO_PHI_SIN, TORUS_TUBE_HALO
                    );
                }
                emitTorusSegment(
                        cx, cy, cz, curRadius, coreTubeR,
                        prevCos, prevSin, cos, sin, prevCoreTube, coreTubeColor,
                        CORE_PHI_COS, CORE_PHI_SIN, TORUS_TUBE_CORE
                );
            }

            prevCos = cos;
            prevSin = sin;
            hasPrev = true;
            prevB0 = b0;
            prevB1 = b1;
            prevB2 = b2;
            prevB3 = b3;
            prevFadeZero = fadeZero;
            prevBlurMid = blurMid;
            prevOuterTube = outerTubeColor;
            prevCoreTube = coreTubeColor;
        }
    }

    private static void emitRadialGaussian(
            double cx, double cy, double cz,
            double cos0, double sin0, double cos1, double sin1,
            double baseR, double span,
            int p0, int c0, int p1, int c1, int p2, int c2, int p3, int c3, int p4, int c4
    ) {
        double r0 = Math.max(0.01, baseR);
        double r1 = Math.max(0.01, baseR + span * 0.22);
        double r2 = Math.max(0.01, baseR + span * 0.50);
        double r3 = Math.max(0.01, baseR + span * 0.78);
        double r4 = Math.max(0.01, baseR + span);

        ringBand(cx, cy, cz, cos0, sin0, cos1, sin1, r0, r1, p0, c0, p1, c1);
        ringBand(cx, cy, cz, cos0, sin0, cos1, sin1, r1, r2, p1, c1, p2, c2);
        ringBand(cx, cy, cz, cos0, sin0, cos1, sin1, r2, r3, p2, c2, p3, c3);
        ringBand(cx, cy, cz, cos0, sin0, cos1, sin1, r3, r4, p3, c3, p4, c4);
    }

    private static void ringBand(
            double cx, double cy, double cz,
            double cos0, double sin0, double cos1, double sin1,
            double ra, double rb,
            int pa, int ca, int pb, int cb
    ) {
        Render3DUtils.drawQuad(
                cx + cos0 * ra, cy, cz + sin0 * ra,
                cx + cos1 * ra, cy, cz + sin1 * ra,
                cx + cos1 * rb, cy, cz + sin1 * rb,
                cx + cos0 * rb, cy, cz + sin0 * rb,
                pa, ca, cb, pb, true
        );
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
        double angle = (Math.PI * 2.0 * segIndex) / SEGMENTS;
        float wave = 0.5F + 0.5F * (float) Math.cos(angle - timePhase);
        float smoothWave = wave * wave * (3.0F - 2.0F * wave);
        float crest = wave * wave * wave;

        if (isRainbow) {
            float phase = (float) (((segIndex / (double) SEGMENTS) + timeSec * 0.22) % 1.0);
            int rainbow = ColorMath.hsbArgb(phase, 0.78F, skyBrightness);
            return ColorMath.brighter(rainbow, crest * 0.22F);
        }
        if (isGradient) {
            int grad = ColorMath.lerp(primaryArgb, secondaryArgb, smoothWave);
            return ColorMath.lerp(grad, headGlowArgb, crest * 0.30F);
        }
        return ColorMath.brighter(primaryArgb, smoothWave * 0.16F + crest * 0.16F);
    }

    private static float smoothstep(float x) {
        float t = Math.clamp(x, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private record CircleInstance(double x, double y, double z, long startNanos, double phaseOffset) {
    }
}
