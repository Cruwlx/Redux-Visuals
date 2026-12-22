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
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class TargetESP extends Module {
    private static final String MODE_GHOSTS = "Призраки";
    private static final String MODE_MARKER = "Маркер";
    private static final String MODE_SCANNER = "Сканнер";
    private static final String TARGET_PLAYERS = "Игроки";
    private static final String TARGET_ALL = "Все";

    private static final String MARKER_1 = "Маркер 1";
    private static final String MARKER_2 = "Маркер 2";
    private static final String MARKER_3 = "Маркер 3";
    private static final String MARKER_4 = "Маркер 4";
    private static final String MARKER_TEX_BASE = "/assets/redux/textures/World_render/TargetESP/";

    private static final String ORBIZ_TEXTURE_KEY = "particle_orbiznew";
    private static final String ORBIZ_TEXTURE_PATH = "/assets/redux/textures/World_render/Particles/orbiznew.png";

    private static final double MAX_AIM_DISTANCE = 24.0;
    private static final double TRAIL_TIME_STEP = 0.025;
    private static final double HISTORY_RETENTION = 1.0;
    private static final double MAX_TELEPORT_JUMP_SQR = 16.0;

    private static final int MIN_POLY_SAMPLES = 24;
    private static final int MAX_POLY_SAMPLES = 72;
    private static final int MIN_ORBS_PER_GHOST = 6;
    private static final int MAX_ORBS_PER_GHOST = 320;
    private static final double ORB_SPACING_RATIO = 0.22;

    private static final int SCANNER_SEGMENTS = 96;
    private static final int SCANNER_HALO_SIDES = 14;
    private static final int SCANNER_CORE_SIDES = 8;
    private static final double[] SCANNER_ANGLE = new double[SCANNER_SEGMENTS + 1];
    private static final double[] SCANNER_COS = new double[SCANNER_SEGMENTS + 1];
    private static final double[] SCANNER_SIN = new double[SCANNER_SEGMENTS + 1];
    private static final double[] SCANNER_HALO_COS = new double[SCANNER_HALO_SIDES + 1];
    private static final double[] SCANNER_HALO_SIN = new double[SCANNER_HALO_SIDES + 1];
    private static final double[] SCANNER_CORE_COS = new double[SCANNER_CORE_SIDES + 1];
    private static final double[] SCANNER_CORE_SIN = new double[SCANNER_CORE_SIDES + 1];

    static {
        for (int i = 0; i <= SCANNER_SEGMENTS; i++) {
            double angle = (Math.PI * 2.0 * i) / SCANNER_SEGMENTS;
            SCANNER_ANGLE[i] = angle;
            SCANNER_COS[i] = Math.cos(angle);
            SCANNER_SIN[i] = Math.sin(angle);
        }
        for (int j = 0; j <= SCANNER_HALO_SIDES; j++) {
            double phi = (Math.PI * 2.0 * j) / SCANNER_HALO_SIDES;
            SCANNER_HALO_COS[j] = Math.cos(phi);
            SCANNER_HALO_SIN[j] = Math.sin(phi);
        }
        for (int j = 0; j <= SCANNER_CORE_SIDES; j++) {
            double phi = (Math.PI * 2.0 * j) / SCANNER_CORE_SIDES;
            SCANNER_CORE_COS[j] = Math.cos(phi);
            SCANNER_CORE_SIN[j] = Math.sin(phi);
        }
    }

    private static volatile @Nullable TargetESP instance;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_GHOSTS,
            List.of(MODE_GHOSTS, MODE_MARKER, MODE_SCANNER)
    ));
    private final ModeSetting markerTexture = addSetting(new ModeSetting(
            "Текстура",
            MARKER_1,
            List.of(MARKER_1, MARKER_2, MARKER_3, MARKER_4)
    ).visible(() -> mode.is(MODE_MARKER)));
    private final ModeSetting targets = addSetting(new ModeSetting(
            "Цели",
            TARGET_PLAYERS,
            List.of(TARGET_PLAYERS, TARGET_ALL)
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting size = addSetting(
            new SliderSetting("Размер", 0.24F, 0.10F, 0.45F, 0.01F)
                    .visible(() -> mode.is(MODE_GHOSTS))
    );
    private final SliderSetting markerSize = addSetting(
            new SliderSetting("Размер маркера", 1.25F, 0.50F, 2.60F, 0.05F)
                    .visible(() -> mode.is(MODE_MARKER))
    );
    private final SliderSetting trailLength = addSetting(
            new SliderSetting("Длина", 14.0F, 6.0F, 28.0F, 1.0F)
                    .visible(() -> mode.is(MODE_GHOSTS))
    );
    private final SliderSetting speed = addSetting(new SliderSetting("Скорость", 1.0F, 0.3F, 2.5F, 0.1F, "x"));
    private final SliderSetting ghostCount = addSetting(
            new SliderSetting("Призраки", 3.0F, 1.0F, 5.0F, 1.0F)
                    .visible(() -> mode.is(MODE_GHOSTS))
    );
    private final SliderSetting neonOpacity = addSetting(
            new SliderSetting("Прозрачность", 0.70F, 0.00F, 1.00F, 0.05F)
                    .visible(() -> mode.is(MODE_SCANNER))
    );
    private final SliderSetting neonOutlineWidth = addSetting(
            new SliderSetting("Толщина обводки", 1.80F, 0.75F, 4.00F, 0.25F)
                    .visible(() -> mode.is(MODE_SCANNER))
    );
    private final SliderSetting neonBloom = addSetting(
            new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F)
                    .visible(() -> mode.is(MODE_SCANNER))
    );

    private final Deque<PosSample> posHistory = new ArrayDeque<>();
    private final double[] polyX = new double[MAX_POLY_SAMPLES + 1];
    private final double[] polyY = new double[MAX_POLY_SAMPLES + 1];
    private final double[] polyZ = new double[MAX_POLY_SAMPLES + 1];
    private final double[] polyProg = new double[MAX_POLY_SAMPLES + 1];
    private final double[] polyOrbit = new double[MAX_POLY_SAMPLES + 1];
    private final double[] polyCumLen = new double[MAX_POLY_SAMPLES + 1];

    private final double[] orbX = new double[MAX_ORBS_PER_GHOST];
    private final double[] orbY = new double[MAX_ORBS_PER_GHOST];
    private final double[] orbZ = new double[MAX_ORBS_PER_GHOST];
    private final double[] orbArcS = new double[MAX_ORBS_PER_GHOST];
    private final float[] orbSizeArr = new float[MAX_ORBS_PER_GHOST];
    private final float[] orbAlphaArr = new float[MAX_ORBS_PER_GHOST];
    private final float[] orbRollArr = new float[MAX_ORBS_PER_GHOST];
    private final int[] orbRgbArr = new int[MAX_ORBS_PER_GHOST];
    private final double[] anchorScratch = new double[3];

    private final int[] scannerHaloCol = new int[SCANNER_SEGMENTS + 1];
    private final int[] scannerCoreCol = new int[SCANNER_SEGMENTS + 1];
    private final int[] scannerSkirtRgb = new int[SCANNER_SEGMENTS + 1];

    private @Nullable LivingEntity activeTarget;
    private float fadeAlpha;
    private double elapsedTime;
    private double orbitTime;
    private double markerTime;
    private double scannerTime;
    private long lastFrameNanos;

    public TargetESP() {
        super("TargetESP", "Визуальная подсветка цели при наведении", Category.EFFECTS);
        instance = this;
    }

    public static @Nullable TargetESP getInstance() {
        return instance;
    }

    public static boolean isNeonModeActive() {
        return false;
    }

    public static boolean isNeonTargetEntity(LivingEntity entity) {
        return false;
    }

    public float currentFadeAlpha() {
        return fadeAlpha;
    }

    public int rawBaseColorArgb() {
        return color.get().argb();
    }

    public int resolveNeonSecondaryArgb(int primaryArgb) {
        return GuiTheme.isTwoColorMode()
                ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
    }

    public int resolveNeonHeadGlowArgb(int secondaryArgb) {
        return 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
    }

    public float neonOpacity() {
        return neonOpacity.floatValue();
    }

    public float neonBlur() {
        return 0.0F;
    }

    public float neonOutlineWidth() {
        return neonOutlineWidth.floatValue();
    }

    public float neonBloom() {
        return neonBloom.floatValue();
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
        fadeAlpha = 0.0F;
        activeTarget = null;
        markerTime = 0.0;
        scannerTime = 0.0;
        posHistory.clear();
    }

    @Override
    protected void onDisable() {
        activeTarget = null;
        fadeAlpha = 0.0F;
        posHistory.clear();
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            activeTarget = null;
            fadeAlpha = 0.0F;
            posHistory.clear();
            lastFrameNanos = System.nanoTime();
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        float partialTicks = event.partialTicks();
        LivingEntity aimed = findAimedTarget(mc, partialTicks);
        if (aimed != null) {
            if (aimed != activeTarget) {
                activeTarget = aimed;
                scannerTime = 0.0;
                posHistory.clear();
            }
            fadeAlpha = Math.min(1.0F, fadeAlpha + dt * 10.0F);
        } else if (activeTarget != null) {
            if (!activeTarget.isAlive() || activeTarget.isRemoved() || activeTarget.isInvisible()
                    || !isLineOfSightClear(mc, activeTarget, partialTicks)) {
                activeTarget = null;
                fadeAlpha = 0.0F;
                posHistory.clear();
            } else {
                fadeAlpha = Math.max(0.0F, fadeAlpha - dt * 6.5F);
                if (fadeAlpha <= 0.005F) {
                    activeTarget = null;
                    fadeAlpha = 0.0F;
                    posHistory.clear();
                }
            }
        }

        if (activeTarget == null || fadeAlpha <= 0.005F) {
            return;
        }

        float speedMult = speed.floatValue();
        elapsedTime += dt;
        orbitTime += dt * speedMult;
        Vec3 targetPos = activeTarget.getPosition(partialTicks);

        if (mode.is(MODE_MARKER)) {
            markerTime += dt * speedMult * 0.45;
            renderMarker(event.cameraPos(), targetPos, activeTarget.getBbWidth(), activeTarget.getBbHeight());
            return;
        }

        if (mode.is(MODE_SCANNER)) {
            scannerTime += dt * speedMult;
            renderScanner(event.cameraPos(), targetPos, activeTarget.getBbWidth(), activeTarget.getBbHeight());
            return;
        }

        if (!mode.is(MODE_GHOSTS)) {
            return;
        }

        Identifier orbizTex = Render3DUtils.resolveAssetTexture(ORBIZ_TEXTURE_KEY, ORBIZ_TEXTURE_PATH);
        if (orbizTex == null) {
            return;
        }

        recordTargetPos(elapsedTime, targetPos);

        renderGhosts(
                orbizTex,
                activeTarget.getBbWidth(),
                activeTarget.getBbHeight(),
                speedMult
        );
    }

    private void renderMarker(Vec3 camPos, Vec3 targetPos, float targetWidth, float targetHeight) {
        Identifier tex = resolveMarkerTexture();
        if (tex == null) {
            return;
        }

        int rawArgb = color.get().argb();
        float masterAlpha = fadeAlpha * ((rawArgb >>> 24) / 255.0F);
        if (masterAlpha <= 0.005F) {
            return;
        }

        double cycle = markerTime % 2.0;
        double half = cycle < 1.0 ? cycle : cycle - 1.0;
        double moveSpan = 0.74;
        double moveT = half < moveSpan ? smootherStep(half / moveSpan) : 1.0;
        double progress = cycle < 1.0 ? moveT : 1.0 - moveT;
        float roll = (float) (progress * (Math.PI * 1.5));

        double cx = targetPos.x;
        double cy = targetPos.y + targetHeight * 0.5;
        double cz = targetPos.z;

        double dx = camPos.x - cx;
        double dy = camPos.y - cy;
        double dz = camPos.z - cz;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist > 0.05) {
            double pull = Math.min(dist - 0.15, Math.max(0.45, targetWidth * 0.65 + 0.18));
            if (pull > 0.0) {
                double inv = pull / dist;
                cx += dx * inv;
                cy += dy * inv;
                cz += dz * inv;
            }
        }

        float sizeScale = Math.max(0.75F, targetWidth / 0.60F);
        float popScale = 1.32F - 0.32F * (float) smootherStep(fadeAlpha);
        float breathe = 1.0F + 0.035F * (float) Math.sin(elapsedTime * 3.2);
        float drawSize = markerSize.floatValue() * Math.min(1.85F, sizeScale) * popScale * breathe;

        boolean twoColor = GuiTheme.isTwoColorMode();
        int argb1 = ColorMath.multiplyAlpha(0xFF000000 | (rawArgb & 0xFFFFFF), masterAlpha);
        int argb2 = twoColor
                ? ColorMath.multiplyAlpha(0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF), masterAlpha)
                : argb1;

        Identifier glowTex = Render3DUtils.resolveGlowTexture();
        if (glowTex != null) {
            float glowAlpha = masterAlpha * 0.30F;
            int g1 = ColorMath.multiplyAlpha(0xFF000000 | (rawArgb & 0xFFFFFF), glowAlpha);
            int g2 = twoColor
                    ? ColorMath.multiplyAlpha(0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF), glowAlpha)
                    : g1;
            Render3DUtils.drawTexturedBillboard(glowTex, cx, cy, cz, drawSize * 1.45F, roll * 0.35F, g1, g2, 0.0F, true);
        }

        Render3DUtils.drawTexturedBillboard(tex, cx, cy, cz, drawSize, roll, argb1, argb2, 0.0F, true);
    }

    private void renderScanner(Vec3 camPos, Vec3 targetPos, float targetWidth, float targetHeight) {
        int rawArgb = color.get().argb();
        float baseAlpha = (rawArgb >>> 24) / 255.0F;
        float masterAlpha = neonOpacity.floatValue() * baseAlpha;
        float effectiveAlpha = masterAlpha * fadeAlpha;
        if (effectiveAlpha <= 0.004F) {
            return;
        }

        double phase = scannerTime * 2.15;
        double normY = 0.5 - 0.5 * Math.cos(phase);
        double velY = Math.sin(phase);
        double scanY = targetPos.y + targetHeight * (0.04 + 0.92 * normY);

        float popScale = 1.18F - 0.18F * (float) smootherStep(fadeAlpha);
        double radius = Math.max(0.55, targetWidth * 0.80 + 0.14) * popScale;

        int primary = 0xFF000000 | (rawArgb & 0xFFFFFF);
        int secondary = resolveNeonSecondaryArgb(primary);
        int headGlow = resolveNeonHeadGlowArgb(secondary);

        float widthScale = Math.clamp(0.65F + neonOutlineWidth.floatValue() * 0.24F, 0.72F, 1.65F);
        float bloomVal = Math.max(0.0F, neonBloom.floatValue());
        float bloomScale = Math.min(1.65F, bloomVal);
        boolean drawHalo = bloomVal > 0.01F;

        double cx = targetPos.x;
        double cz = targetPos.z;
        double dx = cx - camPos.x;
        double dy = scanY - camPos.y;
        double dz = cz - camPos.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double distScale = Math.clamp(1.0 + Math.max(0.0, dist - 4.0) * 0.03, 1.0, 1.5);

        double haloR = (0.068 + 0.044 * bloomScale) * (0.80 + 0.20 * widthScale) * distScale;
        double coreR = 0.011 * widthScale * distScale;
        float haloAlpha = Math.min(0.45F, effectiveAlpha * 0.34F * bloomScale);
        float coreAlpha = Math.min(0.75F, effectiveAlpha * 0.62F);

        double absVel = Math.abs(velY);
        double skirtDir = velY >= 0.0 ? -1.0 : 1.0;
        double skirtHeight = Math.clamp((0.12 + 0.32 * absVel) * targetHeight, 0.08, targetHeight * 0.48);
        double midY = Math.clamp(scanY + skirtDir * (skirtHeight * 0.38), targetPos.y + 0.01, targetPos.y + targetHeight + 0.04);
        double tailY = Math.clamp(scanY + skirtDir * skirtHeight, targetPos.y + 0.01, targetPos.y + targetHeight + 0.04);
        float skirtTopAlpha = (float) Math.min(0.46, effectiveAlpha * (0.16 + 0.30 * absVel));
        float skirtMidAlpha = skirtTopAlpha * 0.42F;

        double timeSec = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9;
        for (int i = 0; i < SCANNER_SEGMENTS; i++) {
            double a = SCANNER_ANGLE[i];
            float wave = 0.5F + 0.5F * (float) Math.cos(a * 2.0 - timeSec * 1.85);
            float smoothWave = wave * wave * (3.0F - 2.0F * wave);
            float crest = wave * wave * wave;
            int grad = ColorMath.lerp(primary, secondary, smoothWave);
            int rgb = ColorMath.lerp(grad, headGlow, crest * 0.28F);
            scannerSkirtRgb[i] = rgb;
            scannerHaloCol[i] = ColorMath.multiplyAlpha(rgb, haloAlpha);
            scannerCoreCol[i] = ColorMath.multiplyAlpha(ColorMath.brighter(rgb, 0.42F), coreAlpha);
        }
        scannerSkirtRgb[SCANNER_SEGMENTS] = scannerSkirtRgb[0];
        scannerHaloCol[SCANNER_SEGMENTS] = scannerHaloCol[0];
        scannerCoreCol[SCANNER_SEGMENTS] = scannerCoreCol[0];

        boolean drawSkirt = skirtTopAlpha > 0.004F && Math.abs(tailY - scanY) > 0.005;
        for (int i = 0; i < SCANNER_SEGMENTS; i++) {
            int i1 = i + 1;
            double cosT0 = SCANNER_COS[i];
            double sinT0 = SCANNER_SIN[i];
            double cosT1 = SCANNER_COS[i1];
            double sinT1 = SCANNER_SIN[i1];

            double x0 = cx + cosT0 * radius;
            double z0 = cz + sinT0 * radius;
            double x1 = cx + cosT1 * radius;
            double z1 = cz + sinT1 * radius;

            if (drawSkirt) {
                int rgb0 = scannerSkirtRgb[i];
                int rgb1 = scannerSkirtRgb[i1];
                int t0 = ColorMath.multiplyAlpha(ColorMath.brighter(rgb0, 0.20F), skirtTopAlpha);
                int t1 = ColorMath.multiplyAlpha(ColorMath.brighter(rgb1, 0.20F), skirtTopAlpha);
                int m0 = ColorMath.multiplyAlpha(rgb0, skirtMidAlpha);
                int m1 = ColorMath.multiplyAlpha(rgb1, skirtMidAlpha);
                int b0 = rgb0 & 0x00FFFFFF;
                int b1 = rgb1 & 0x00FFFFFF;

                Render3DUtils.drawQuad(
                        x0, scanY, z0,
                        x1, scanY, z1,
                        x1, midY, z1,
                        x0, midY, z0,
                        t0, t1, m1, m0,
                        true
                );
                Render3DUtils.drawQuad(
                        x0, midY, z0,
                        x1, midY, z1,
                        x1, tailY, z1,
                        x0, tailY, z0,
                        m0, m1, b1, b0,
                        true
                );
            }

            if (drawHalo && haloAlpha > 0.002F) {
                int c0 = scannerHaloCol[i];
                int c1 = scannerHaloCol[i1];
                for (int j = 0; j < SCANNER_HALO_SIDES; j++) {
                    int j1 = j + 1;
                    double pCos = SCANNER_HALO_COS[j];
                    double pSin = SCANNER_HALO_SIN[j];
                    double nCos = SCANNER_HALO_COS[j1];
                    double nSin = SCANNER_HALO_SIN[j1];

                    float nx00 = (float) (pCos * cosT0), ny0 = (float) pSin, nz00 = (float) (pCos * sinT0);
                    float nx01 = (float) (nCos * cosT0), ny1 = (float) nSin, nz01 = (float) (nCos * sinT0);
                    float nx10 = (float) (pCos * cosT1), nz10 = (float) (pCos * sinT1);
                    float nx11 = (float) (nCos * cosT1), nz11 = (float) (nCos * sinT1);

                    Render3DUtils.drawRimGlowQuad(
                            x0 + nx00 * haloR, scanY + ny0 * haloR, z0 + nz00 * haloR, nx00, ny0, nz00, c0,
                            x0 + nx01 * haloR, scanY + ny1 * haloR, z0 + nz01 * haloR, nx01, ny1, nz01, c0,
                            x1 + nx11 * haloR, scanY + ny1 * haloR, z1 + nz11 * haloR, nx11, ny1, nz11, c1,
                            x1 + nx10 * haloR, scanY + ny0 * haloR, z1 + nz10 * haloR, nx10, ny0, nz10, c1
                    );
                }
            }

            if (coreAlpha > 0.002F) {
                int c0 = scannerCoreCol[i];
                int c1 = scannerCoreCol[i1];
                for (int j = 0; j < SCANNER_CORE_SIDES; j++) {
                    int j1 = j + 1;
                    double pCos = SCANNER_CORE_COS[j];
                    double pSin = SCANNER_CORE_SIN[j];
                    double nCos = SCANNER_CORE_COS[j1];
                    double nSin = SCANNER_CORE_SIN[j1];

                    double ox00 = pCos * cosT0 * coreR, oy0 = pSin * coreR, oz00 = pCos * sinT0 * coreR;
                    double ox01 = nCos * cosT0 * coreR, oy1 = nSin * coreR, oz01 = nCos * sinT0 * coreR;
                    double ox10 = pCos * cosT1 * coreR, oz10 = pCos * sinT1 * coreR;
                    double ox11 = nCos * cosT1 * coreR, oz11 = nCos * sinT1 * coreR;

                    Render3DUtils.drawQuad(
                            x0 + ox00, scanY + oy0, z0 + oz00,
                            x0 + ox01, scanY + oy1, z0 + oz01,
                            x1 + ox11, scanY + oy1, z1 + oz11,
                            x1 + ox10, scanY + oy0, z1 + oz10,
                            c0, c0, c1, c1,
                            true
                    );
                }
            }
        }
    }

    private @Nullable Identifier resolveMarkerTexture() {
        String selected = markerTexture.get();
        String file;
        String key;
        if (MARKER_2.equals(selected)) {
            file = "target2.png";
            key = "targetesp_marker_2";
        } else if (MARKER_3.equals(selected)) {
            file = "target3.png";
            key = "targetesp_marker_3";
        } else if (MARKER_4.equals(selected)) {
            file = "target4.png";
            key = "targetesp_marker_4";
        } else {
            file = "target.png";
            key = "targetesp_marker_1";
        }
        return Render3DUtils.resolveAssetTexture(key, MARKER_TEX_BASE + file);
    }

    private static double smootherStep(double x) {
        double t = Math.clamp(x, 0.0, 1.0);
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    private void renderGhosts(Identifier orbizTex, float targetWidth, float targetHeight, float speedMult) {
        int count = Math.max(1, Math.round(ghostCount.floatValue()));
        float baseSize = size.floatValue();
        int rawArgb = color.get().argb();
        float masterAlpha = fadeAlpha * ((rawArgb >>> 24) / 255.0F);
        if (masterAlpha <= 0.005F) {
            return;
        }

        int headRgb = GuiTheme.isTwoColorMode()
                ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                : ColorMath.brighter(rawArgb, 0.28F);
        int midRgb = GuiTheme.isTwoColorMode()
                ? ColorMath.lerp(rawArgb, headRgb, 0.50F)
                : ColorMath.brighter(rawArgb, 0.14F);
        int secondaryRgb = GuiTheme.isTwoColorMode() ? headRgb : rawArgb;
        double baseRadius = Math.max(0.55, targetWidth * 0.94);
        double trailDuration = Math.max(0.10, (Math.max(4.0F, trailLength.floatValue()) - 1.0F) * TRAIL_TIME_STEP);
        int polySamples = Math.clamp((int) Math.ceil(trailDuration * (28.0 + 32.0 * speedMult)), MIN_POLY_SAMPLES, MAX_POLY_SAMPLES);

        for (int g = 0; g < count; g++) {
            double phase = (Math.PI * 2.0 * g) / count;
            double dir = (g % 2 == 0) ? 1.0 : -1.0;

            double totalLen = sampleGhostPolyline(g, phase, dir, baseRadius, targetHeight, speedMult, trailDuration, polySamples);
            int orbCount = buildAdaptiveGhostOrbs(
                    polySamples, totalLen, dir, phase, baseSize, masterAlpha, rawArgb, headRgb, midRgb
            );
            if (orbCount == 0) {
                continue;
            }

            normalizeOrbOverlapAlpha(orbCount);

            for (int k = orbCount - 1; k >= 0; k--) {
                int argb1 = ColorMath.multiplyAlpha(rawArgb, orbAlphaArr[k]);
                int argb2 = GuiTheme.isTwoColorMode()
                        ? ColorMath.multiplyAlpha(secondaryRgb, orbAlphaArr[k])
                        : ColorMath.multiplyAlpha(orbRgbArr[k], orbAlphaArr[k]);
                Render3DUtils.drawTexturedBillboard(
                        orbizTex,
                        orbX[k],
                        orbY[k],
                        orbZ[k],
                        orbSizeArr[k],
                        orbRollArr[k],
                        argb1,
                        argb2,
                        0.0F,
                        true
                );
            }
        }
    }

    private double sampleGhostPolyline(
            int ghostIndex,
            double phase,
            double dir,
            double baseRadius,
            float targetHeight,
            float speedMult,
            double trailDuration,
            int polySamples
    ) {
        double cumLen = 0.0;
        for (int k = 0; k <= polySamples; k++) {
            double progress = k / (double) polySamples;
            double tau = progress * trailDuration;
            double sampleRealTime = elapsedTime - tau;
            double evalOrbit = orbitTime - tau * speedMult;
            sampleTargetPos(sampleRealTime, anchorScratch);

            double angle = dir * (evalOrbit * 2.85) + phase + Math.sin(evalOrbit * 1.1 + ghostIndex * 2.094) * 0.40;
            double radius = baseRadius * (0.86 + 0.18 * Math.sin(evalOrbit * 2.0 + ghostIndex * 1.7));
            double lx = Math.cos(angle) * radius;
            double lz = Math.sin(angle) * radius;

            double verticalNorm = 0.52 + 0.42 * Math.cos(evalOrbit * 1.65 + phase);
            double tiltOffset = lx * (0.14 * Math.sin(evalOrbit * 0.8 + phase))
                    + lz * (0.14 * Math.cos(evalOrbit * 0.7 + phase));
            double ly = Math.clamp(targetHeight * verticalNorm + tiltOffset, targetHeight * 0.08, targetHeight * 0.98);

            double wx = anchorScratch[0] + lx;
            double wy = anchorScratch[1] + ly;
            double wz = anchorScratch[2] + lz;

            if (k > 0) {
                double dx = wx - polyX[k - 1];
                double dy = wy - polyY[k - 1];
                double dz = wz - polyZ[k - 1];
                cumLen += Math.sqrt(dx * dx + dy * dy + dz * dz);
            }

            polyX[k] = wx;
            polyY[k] = wy;
            polyZ[k] = wz;
            polyProg[k] = progress;
            polyOrbit[k] = evalOrbit;
            polyCumLen[k] = cumLen;
        }
        return cumLen;
    }

    private int buildAdaptiveGhostOrbs(
            int polySamples,
            double totalLen,
            double dir,
            double phase,
            float baseSize,
            float masterAlpha,
            int rawArgb,
            int headRgb,
            int midRgb
    ) {
        int orbCount = 0;
        int seg = 0;
        double s = 0.0;
        double minStep = totalLen / (MAX_ORBS_PER_GHOST - 1);
        double maxStep = Math.max(1.0E-6, totalLen / (MIN_ORBS_PER_GHOST - 1));

        while (orbCount < MAX_ORBS_PER_GHOST) {
            while (seg < polySamples - 1 && polyCumLen[seg + 1] < s) {
                seg++;
            }
            double segLen = polyCumLen[seg + 1] - polyCumLen[seg];
            double frac = segLen > 1.0E-8 ? Math.clamp((s - polyCumLen[seg]) / segLen, 0.0, 1.0) : 0.0;
            double progress = polyProg[seg] + (polyProg[seg + 1] - polyProg[seg]) * frac;
            float decay = 1.0F - (float) progress;
            if (decay <= 0.0F) {
                break;
            }

            float orbSize = baseSize * (float) Math.pow(decay, 1.45);
            if (orbSize < baseSize * 0.07F) {
                break;
            }
            float orbAlpha = masterAlpha * (float) Math.pow(decay, 1.55);
            if (orbAlpha <= 0.005F) {
                break;
            }

            double evalOrbit = polyOrbit[seg] + (polyOrbit[seg + 1] - polyOrbit[seg]) * frac;
            orbX[orbCount] = polyX[seg] + (polyX[seg + 1] - polyX[seg]) * frac;
            orbY[orbCount] = polyY[seg] + (polyY[seg + 1] - polyY[seg]) * frac;
            orbZ[orbCount] = polyZ[seg] + (polyZ[seg + 1] - polyZ[seg]) * frac;
            orbArcS[orbCount] = s;
            orbSizeArr[orbCount] = orbSize;
            orbAlphaArr[orbCount] = orbAlpha;
            orbRollArr[orbCount] = (float) (evalOrbit * 1.6 * dir + phase);
            orbRgbArr[orbCount] = progress < 0.12
                    ? ColorMath.lerp(headRgb, midRgb, (float) (progress / 0.12))
                    : ColorMath.lerp(midRgb, rawArgb, Math.min(1.0F, (float) ((progress - 0.12) / 0.88) * 1.35F));
            orbCount++;

            if (totalLen <= 1.0E-6) {
                break;
            }
            double ds = Math.clamp(orbSize * ORB_SPACING_RATIO, minStep, maxStep);
            s += ds;
            if (s > totalLen + 1.0E-7) {
                break;
            }
        }
        return orbCount;
    }

    private void normalizeOrbOverlapAlpha(int orbCount) {
        int left = 0;
        int right = 0;
        for (int k = 0; k < orbCount; k++) {
            double halfSpan = orbSizeArr[k] * 0.5;
            double centerS = orbArcS[k];
            while (left < orbCount && centerS - orbArcS[left] > halfSpan) {
                left++;
            }
            while (right > k && orbArcS[right] - centerS > halfSpan) {
                right--;
            }
            while (right + 1 < orbCount && orbArcS[right + 1] - centerS <= halfSpan) {
                right++;
            }
            int overlap = right - left + 1;
            if (overlap > 5) {
                orbAlphaArr[k] *= Math.max(0.25F, 5.0F / overlap);
            }
        }
    }

    private void recordTargetPos(double time, Vec3 pos) {
        PosSample last = posHistory.peekLast();
        if (last != null) {
            double dx = pos.x - last.x;
            double dy = pos.y - last.y;
            double dz = pos.z - last.z;
            if (dx * dx + dy * dy + dz * dz > MAX_TELEPORT_JUMP_SQR) {
                posHistory.clear();
            }
        }
        posHistory.addLast(new PosSample(time, pos.x, pos.y, pos.z));
        double cutoff = time - HISTORY_RETENTION;
        while (posHistory.size() > 2 && posHistory.peekFirst().time < cutoff) {
            posHistory.removeFirst();
        }
    }

    private void sampleTargetPos(double targetTime, double[] out) {
        PosSample prev = null;
        for (PosSample sample : posHistory) {
            if (sample.time >= targetTime) {
                if (prev == null) {
                    out[0] = sample.x;
                    out[1] = sample.y;
                    out[2] = sample.z;
                    return;
                }
                double span = sample.time - prev.time;
                if (span <= 1.0E-6) {
                    out[0] = sample.x;
                    out[1] = sample.y;
                    out[2] = sample.z;
                    return;
                }
                double t = Math.clamp((targetTime - prev.time) / span, 0.0, 1.0);
                out[0] = prev.x + (sample.x - prev.x) * t;
                out[1] = prev.y + (sample.y - prev.y) * t;
                out[2] = prev.z + (sample.z - prev.z) * t;
                return;
            }
            prev = sample;
        }
        if (prev != null) {
            out[0] = prev.x;
            out[1] = prev.y;
            out[2] = prev.z;
        } else {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
        }
    }

    private @Nullable LivingEntity findAimedTarget(Minecraft mc, float partialTicks) {
        var player = mc.player;
        var level = mc.level;
        if (player == null || level == null) {
            return null;
        }

        Vec3 eyePos = player.getEyePosition(partialTicks);
        Vec3 look = player.getViewVector(partialTicks);
        Vec3 rayEnd = eyePos.add(look.scale(MAX_AIM_DISTANCE));

        BlockHitResult blockHit = level.clip(new ClipContext(
                eyePos,
                rayEnd,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                player
        ));
        double maxDistSqr = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceToSqr(eyePos)
                : MAX_AIM_DISTANCE * MAX_AIM_DISTANCE;

        Entity crosshair = mc.crosshairPickEntity;
        if (isValidTarget(crosshair, player)) {
            double distSqr = crosshair.getBoundingBox().distanceToSqr(eyePos);
            if (distSqr <= maxDistSqr) {
                return (LivingEntity) crosshair;
            }
        }

        Iterable<? extends Entity> candidates = targets.is(TARGET_PLAYERS)
                ? level.players()
                : level.entitiesForRendering();

        LivingEntity best = null;
        double bestDistSqr = maxDistSqr;
        for (Entity candidate : candidates) {
            if (!isValidTarget(candidate, player)) {
                continue;
            }
            AABB box = candidate.getBoundingBox();
            if (box.contains(eyePos)) {
                return (LivingEntity) candidate;
            }
            Optional<Vec3> hit = box.clip(eyePos, rayEnd);
            if (hit.isPresent()) {
                double distSqr = hit.get().distanceToSqr(eyePos);
                if (distSqr < bestDistSqr) {
                    bestDistSqr = distSqr;
                    best = (LivingEntity) candidate;
                }
            }
        }
        return best;
    }

    private boolean isLineOfSightClear(Minecraft mc, LivingEntity target, float partialTicks) {
        if (mc.player == null || mc.level == null) {
            return false;
        }
        Vec3 from = mc.player.getEyePosition(partialTicks);
        Vec3 to = target.getPosition(partialTicks).add(0.0, target.getBbHeight() * 0.5, 0.0);
        BlockHitResult hit = mc.level.clip(new ClipContext(
                from,
                to,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                mc.player
        ));
        return hit.getType() == HitResult.Type.MISS;
    }

    private boolean isValidTarget(@Nullable Entity entity, Player localPlayer) {
        if (entity == null || entity == localPlayer || !(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!living.isAlive() || living.isRemoved() || living.isSpectator() || living.isInvisible()) {
            return false;
        }
        if (targets.is(TARGET_PLAYERS) && !(entity instanceof Player)) {
            return false;
        }
        return true;
    }

    private record PosSample(double time, double x, double y, double z) {
    }
}
