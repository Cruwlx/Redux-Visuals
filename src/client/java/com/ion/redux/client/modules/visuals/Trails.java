package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class Trails extends Module {
    private static final int MAX_POINTS = 260;
    private static final double MIN_SAMPLE_DIST_SQR = 0.025 * 0.025;
    private static final double MAX_TELEPORT_JUMP_SQR = 36.0;

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting duration = addSetting(new SliderSetting("Длина", 0.75F, 0.25F, 2.00F, 0.05F, "с"));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.60F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));
    private final ModeSetting firstPerson = addSetting(new ModeSetting(
            "От 1-го лица",
            "Выкл",
            List.of("Выкл", "Вкл")
    ));

    private final Deque<TrailPoint> points = new ArrayDeque<>();
    private @Nullable ClientLevel lastLevel;

    private final double[] rx = new double[MAX_POINTS + 1];
    private final double[] ryBot = new double[MAX_POINTS + 1];
    private final double[] ryTop = new double[MAX_POINTS + 1];
    private final double[] rz = new double[MAX_POINTS + 1];
    private final float[] rLife = new float[MAX_POINTS + 1];
    private final double[] rDist = new double[MAX_POINTS + 1];

    public Trails() {
        super("Trails", "Светящийся шлейф за игроком в стиле ChinaHat", Category.EFFECTS);
    }

    @Override
    protected void onEnable() {
        points.clear();
        lastLevel = null;
    }

    @Override
    protected void onDisable() {
        points.clear();
        lastLevel = null;
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || !player.isAlive() || player.isRemoved()) {
            points.clear();
            lastLevel = null;
            return;
        }
        if (level != lastLevel) {
            points.clear();
            lastLevel = level;
        }

        long nowNanos = System.nanoTime();
        long maxAgeNanos = (long) (duration.floatValue() * 1.0E9F);
        float partialTicks = event.partialTicks();
        Vec3 livePos = player.getPosition(partialTicks);
        double liveBottomY = livePos.y + 0.06;
        double liveTopY = livePos.y + Math.max(0.45, player.getBbHeight() - 0.02);

        recordPoint(livePos.x, liveBottomY, liveTopY, livePos.z, nowNanos, maxAgeNanos);

        if (points.isEmpty()) {
            return;
        }
        if (firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson()) {
            return;
        }

        Color primaryCol = color.get();
        int rawBaseArgb = primaryCol.argb();
        float masterAlpha = Math.clamp(((rawBaseArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
        if (masterAlpha <= 0.002F) {
            return;
        }

        int count = buildRibbonSamples(livePos.x, liveBottomY, liveTopY, livePos.z, nowNanos, maxAgeNanos);
        if (count < 2) {
            return;
        }

        float blurVal = blurStrength.floatValue();
        float bloomVal = bloomStrength.floatValue();
        boolean emitBlur = blurVal > 0.01F;
        boolean emitBloom = bloomVal > 0.01F;
        if (emitBlur) {
            ChinaHatBlurRenderer.registerEffectParams(blurVal, bloomVal);
        }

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
        int headGlowArgb = 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);

        double timeSec = (nowNanos % 1_000_000_000_000L) / 1.0E9;
        double timePhase = timeSec * 1.35;
        Vec3 camPos = event.cameraPos();

        float blurFadeCap = Math.min(blurVal, 1.0F);
        float bloomScale = Math.min(1.65F, bloomVal);
        double wingH = emitBloom ? (0.15 + 0.09 * bloomScale) : 0.0;
        double coreHalf = 0.015;
        float railAlphaBase = Math.min(1.0F, (float) Math.pow(masterAlpha, 0.72) * 1.30F);

        double prevX = 0.0;
        double prevBot = 0.0;
        double prevTop = 0.0;
        double prevMid = 0.0;
        double prevZ = 0.0;
        int prevEdgeFill = 0;
        int prevCenterFill = 0;
        int prevW0 = 0;
        int prevW1 = 0;
        int prevW2 = 0;
        int prevW3 = 0;
        int prevCoreColor = 0;
        int prevFadeZero = 0;
        int prevBlurColor = 0;

        for (int i = 0; i < count; i++) {
            double px = rx[i];
            double pBot = ryBot[i];
            double pTop = ryTop[i];
            double pMid = (pBot + pTop) * 0.5;
            double pz = rz[i];
            double distFromHead = rDist[i];

            float tailFade = (float) Math.pow(rLife[i], 1.35);
            float railTailFade = (float) Math.pow(rLife[i], 0.95);
            float headFade = Math.clamp((float) (distFromHead / 0.14), 0.0F, 1.0F);
            float segAlpha = tailFade * headFade;
            float railAlpha = railTailFade * headFade;

            int segArgb = resolveSegmentArgb(
                    primaryArgb, secondaryArgb, headGlowArgb,
                    distFromHead, timePhase, timeSec, isRainbow, isGradient, hatBrightness
            );
            int edgeFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.42F);
            int centerFill = ColorMath.multiplyAlpha(segArgb, masterAlpha * segAlpha * 0.18F);
            float wingBase = Math.min(0.42F, railAlphaBase * railAlpha * 0.32F * bloomScale);
            int w0 = ColorMath.multiplyAlpha(segArgb, wingBase);
            int w1 = ColorMath.multiplyAlpha(segArgb, wingBase * 0.58F);
            int w2 = ColorMath.multiplyAlpha(segArgb, wingBase * 0.22F);
            int w3 = ColorMath.multiplyAlpha(segArgb, wingBase * 0.05F);
            int coreColor = ColorMath.multiplyAlpha(ColorMath.brighter(segArgb, 0.28F), Math.min(1.0F, railAlphaBase * railAlpha * 0.90F));
            int fadeZero = segArgb & 0x00FFFFFF;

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

                if (emitBloom) {
                    emitGaussianWing(prevX, prevTop, prevZ, px, pTop, pz,  wingH, prevW0, w0, prevW1, w1, prevW2, w2, prevW3, w3, prevFadeZero, fadeZero);
                    emitGaussianWing(prevX, prevBot, prevZ, px, pBot, pz, -wingH, prevW0, w0, prevW1, w1, prevW2, w2, prevW3, w3, prevFadeZero, fadeZero);
                }

                Render3DUtils.drawQuad(
                        prevX, prevTop, prevZ,
                        px, pTop, pz,
                        px, pTop + coreHalf, pz,
                        prevX, prevTop + coreHalf, prevZ,
                        prevCoreColor, coreColor, fadeZero, prevFadeZero, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevTop, prevZ,
                        px, pTop, pz,
                        px, pTop - coreHalf, pz,
                        prevX, prevTop - coreHalf, prevZ,
                        prevCoreColor, coreColor, fadeZero, prevFadeZero, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevBot, prevZ,
                        px, pBot, pz,
                        px, pBot + coreHalf, pz,
                        prevX, prevBot + coreHalf, prevZ,
                        prevCoreColor, coreColor, fadeZero, prevFadeZero, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevBot, prevZ,
                        px, pBot, pz,
                        px, pBot - coreHalf, pz,
                        prevX, prevBot - coreHalf, prevZ,
                        prevCoreColor, coreColor, fadeZero, prevFadeZero, true
                );
            }

            prevX = px;
            prevBot = pBot;
            prevTop = pTop;
            prevMid = pMid;
            prevZ = pz;
            prevEdgeFill = edgeFill;
            prevCenterFill = centerFill;
            prevW0 = w0;
            prevW1 = w1;
            prevW2 = w2;
            prevW3 = w3;
            prevCoreColor = coreColor;
            prevFadeZero = fadeZero;
            prevBlurColor = blurColor;
        }
    }

    private static void emitGaussianWing(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            double height,
            int p0, int c0, int p1, int c1, int p2, int c2, int p3, int c3, int p4, int c4
    ) {
        double h1 = height * 0.22;
        double h2 = height * 0.50;
        double h3 = height * 0.78;
        Render3DUtils.drawQuad(x0, y0,      z0, x1, y1,      z1, x1, y1 + h1,     z1, x0, y0 + h1,     z0, p0, c0, c1, p1, true);
        Render3DUtils.drawQuad(x0, y0 + h1, z0, x1, y1 + h1, z1, x1, y1 + h2,     z1, x0, y0 + h2,     z0, p1, c1, c2, p2, true);
        Render3DUtils.drawQuad(x0, y0 + h2, z0, x1, y1 + h2, z1, x1, y1 + h3,     z1, x0, y0 + h3,     z0, p2, c2, c3, p3, true);
        Render3DUtils.drawQuad(x0, y0 + h3, z0, x1, y1 + h3, z1, x1, y1 + height, z1, x0, y0 + height, z0, p3, c3, c4, p4, true);
    }

    private void recordPoint(double x, double yBot, double yTop, double z, long nowNanos, long maxAgeNanos) {
        while (!points.isEmpty() && nowNanos - points.peekFirst().timeNanos >= maxAgeNanos) {
            points.removeFirst();
        }
        TrailPoint last = points.peekLast();
        if (last != null) {
            double dx = x - last.x;
            double dy = yBot - last.yBot;
            double dz = z - last.z;
            double distSqr = dx * dx + dy * dy + dz * dz;
            if (distSqr > MAX_TELEPORT_JUMP_SQR) {
                points.clear();
            } else if (distSqr < MIN_SAMPLE_DIST_SQR) {
                return;
            }
        }
        points.addLast(new TrailPoint(x, yBot, yTop, z, nowNanos));
        while (points.size() > MAX_POINTS) {
            points.removeFirst();
        }
    }

    private int buildRibbonSamples(double liveX, double liveBot, double liveTop, double liveZ, long nowNanos, long maxAgeNanos) {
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
            rz[n] = pt.z;
            rLife[n] = life;
            n++;
        }
        if (n == 0) {
            return 0;
        }
        double lastDx = liveX - rx[n - 1];
        double lastDy = liveBot - ryBot[n - 1];
        double lastDz = liveZ - rz[n - 1];
        if (lastDx * lastDx + lastDy * lastDy + lastDz * lastDz > 1.0E-5) {
            rx[n] = liveX;
            ryBot[n] = liveBot;
            ryTop[n] = liveTop;
            rz[n] = liveZ;
            rLife[n] = 1.0F;
            n++;
        } else {
            rx[n - 1] = liveX;
            ryBot[n - 1] = liveBot;
            ryTop[n - 1] = liveTop;
            rz[n - 1] = liveZ;
            rLife[n - 1] = 1.0F;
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

    private record TrailPoint(double x, double yBot, double yTop, double z, long timeNanos) {
    }
}
