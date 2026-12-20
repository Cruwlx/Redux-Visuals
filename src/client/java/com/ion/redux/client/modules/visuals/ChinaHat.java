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
import java.util.List;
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

    private static final int SEGMENTS = 96;
    private static final int TORUS_TUBE_HALO = 18;
    private static final int TORUS_TUBE_CORE = 12;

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

    public ChinaHat() {
        super("ChinaHat", "Светящаяся коническая шляпа над головой", Category.EFFECTS);
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        float partialTicks = event.partialTicks();
        Vec3 camPos = event.cameraPos();
        Entity cameraEntity = mc.getCameraEntity();
        boolean hideFirstPerson = firstPerson.is("Выкл") && mc.options.getCameraType().isFirstPerson();

        float baseRadius = radius.floatValue();
        float baseHeight = height.floatValue();
        float blurVal = blurStrength.floatValue();
        float bloomVal = bloomStrength.floatValue();
        double timeSec = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9;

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

        float rimLineAlpha = Math.min(1.0F, masterAlpha * 1.25F);
        boolean emitBlur = blurVal > 0.01F;
        if (emitBlur) {
            ChinaHatBlurRenderer.registerEffectParams(blurVal, bloomVal);
        }
        int blurAlphaByte = emitBlur
                ? Math.round(Math.clamp((0.55F + 0.35F * masterAlpha) * Math.min(blurVal, 1.0F), 0.0F, 0.90F) * 255.0F)
                : 0;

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
                    ? 1.0F
                    : Math.clamp(entity.getBbWidth() / 0.60F, 0.65F, 2.25F);
            float hatRadius = baseRadius * sizeScale;
            float hatHeight = baseHeight * (entity instanceof Player ? 1.0F : Math.clamp(sizeScale * 0.85F + 0.15F, 0.70F, 1.90F));

            Vec3 entityPos = entity.getPosition(partialTicks);
            double baseY = entityPos.y + entity.getBbHeight() + 0.06;
            renderHatCone(
                    entityPos.x, baseY, entityPos.z,
                    camPos.x, camPos.y, camPos.z,
                    hatRadius, hatHeight, sizeScale,
                    conePrimaryArgb, secondaryArgb, headGlowArgb, tipBaseArgb,
                    masterAlpha, rimLineAlpha, bloomVal,
                    timePhase, timeSec, isRainbow, isGradient, hatBrightness, emitBlur, blurAlphaByte
            );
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
}
