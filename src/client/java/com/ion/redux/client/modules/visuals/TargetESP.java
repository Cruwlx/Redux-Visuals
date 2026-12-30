package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.MarkerTextures;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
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
    private static final String MODE_MARKER = "Маркер";
    private static final String MODE_SCANNER = "Сканнер";
    private static final String TARGET_PLAYERS = "Игроки";
    private static final String TARGET_ALL = "Все";

    private static final float FADE_IN_SPEED = 10.0F;
    private static final float FADE_OUT_SPEED = 6.5F;

    private static final double MAX_AIM_DISTANCE = 24.0;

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

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_MARKER,
            List.of(MODE_MARKER, MODE_SCANNER)
    ));
    private final ModeSetting markerTexture = addSetting(new ModeSetting(
            "Текстура",
            MarkerTextures.OPTIONS.getFirst(),
            MarkerTextures.OPTIONS
    ).visible(() -> mode.is(MODE_MARKER)));
    private final ModeSetting targets = addSetting(new ModeSetting(
            "Цели",
            TARGET_PLAYERS,
            List.of(TARGET_PLAYERS, TARGET_ALL)
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting markerSize = addSetting(
            new SliderSetting("Размер маркера", 1.25F, 0.50F, 2.60F, 0.05F)
                    .visible(() -> mode.is(MODE_MARKER))
    );
    private final SliderSetting speed = addSetting(new SliderSetting("Скорость", 1.0F, 0.3F, 2.5F, 0.1F, "x"));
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

    private final int[] scannerHaloCol = new int[SCANNER_SEGMENTS + 1];
    private final int[] scannerCoreCol = new int[SCANNER_SEGMENTS + 1];
    private final int[] scannerSkirtRgb = new int[SCANNER_SEGMENTS + 1];

    private @Nullable LivingEntity activeTarget;
    private float fadeAlpha;
    private double elapsedTime;
    private double markerTime;
    private double scannerTime;
    private long lastFrameNanos;

    public TargetESP() {
        super("TargetESP", "Визуальная подсветка цели при наведении", Category.COMBAT);
        instance = this;
    }

    public static @Nullable TargetESP getInstance() {
        return instance;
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

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
        fadeAlpha = 0.0F;
        activeTarget = null;
        markerTime = 0.0;
        scannerTime = 0.0;
    }

    @Override
    protected void onDisable() {
        activeTarget = null;
        fadeAlpha = 0.0F;
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            activeTarget = null;
            fadeAlpha = 0.0F;
            lastFrameNanos = System.nanoTime();
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.0F, 0.10F);
        lastFrameNanos = now;

        float partialTicks = event.partialTicks();
        LivingEntity aimed = findAimedTarget(mc, partialTicks);
        if (aimed != null) {
            if (aimed != activeTarget) {
                activeTarget = aimed;
                scannerTime = 0.0;
            }
            fadeAlpha = Math.min(1.0F, fadeAlpha + dt * FADE_IN_SPEED);
        } else if (activeTarget != null) {
            if (!activeTarget.isAlive() || activeTarget.isRemoved() || activeTarget.isInvisible()
                    || !isLineOfSightClear(mc, activeTarget, partialTicks)) {
                activeTarget = null;
                fadeAlpha = 0.0F;
            } else {
                fadeAlpha = Math.max(0.0F, fadeAlpha - dt * FADE_OUT_SPEED);
                if (fadeAlpha <= 0.005F) {
                    activeTarget = null;
                    fadeAlpha = 0.0F;
                }
            }
        }

        if (activeTarget == null || fadeAlpha <= 0.005F) {
            return;
        }

        float speedMult = speed.floatValue();
        elapsedTime += dt;
        Vec3 targetPos = activeTarget.getPosition(partialTicks);

        if (mode.is(MODE_MARKER)) {
            markerTime += dt * speedMult * 0.45;
            renderMarker(event.cameraPos(), targetPos, activeTarget.getBbWidth(), activeTarget.getBbHeight() * BabyBoy.scale(activeTarget));
            return;
        }

        scannerTime += dt * speedMult;
        renderScanner(event.cameraPos(), targetPos, activeTarget.getBbWidth(), activeTarget.getBbHeight());
    }

    private void renderMarker(Vec3 camPos, Vec3 targetPos, float targetWidth, float targetHeight) {
        Identifier tex = MarkerTextures.resolve(markerTexture.get());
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

        Identifier glowTex = Render3DUtils.resolveGlowTexture(glowStyle.get());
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

    static float hitAlpha(float elapsedSeconds, float lifetimeSeconds) {
        TargetESP esp = instance;
        float opacity = esp == null ? 1.0F : esp.color.get().alpha() / 255.0F;
        float envelope = Math.clamp(Math.min(elapsedSeconds * FADE_IN_SPEED,
                (lifetimeSeconds - elapsedSeconds) * FADE_OUT_SPEED), 0.0F, 1.0F);
        return opacity * envelope;
    }

    private static double smootherStep(double x) {
        double t = Math.clamp(x, 0.0, 1.0);
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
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

}
