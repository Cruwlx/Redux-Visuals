package com.ion.redux.client.render.particles;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.ColorMath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class WorldParticleSystem {
    public static final String MODE_PRISM = "Кристалл";
    public static final String MODE_VORTEX = "Вихрь";

    public static final List<String> PROCEDURAL_MODES = List.of(MODE_PRISM, MODE_VORTEX);

    private static final int MAX_PARTICLES = 220;
    private static final float GLOW_SIZE = 2.35F;
    private static final float GLOW_INTENSITY = 0.30F;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private static final double TWO_PI = Math.PI * 2.0;

    private static final int HEX_SEGS = 6;
    private static final double[] HEX_COS = buildCircleCos(HEX_SEGS);
    private static final double[] HEX_SIN = buildCircleSin(HEX_SEGS);

    // Normalized directional light for Prism crystalline shading
    private static final double LIGHT_X = 0.371390676;
    private static final double LIGHT_Y = 0.854198555;
    private static final double LIGHT_Z = 0.360248956;

    // Vortex trail buffer sizing
    private static final int VORTEX_TRAIL_CAP = 16;
    private static final double VORTEX_SAMPLE_DIST_SQR = 0.032 * 0.032;

    private static final String ASSET_BASE = "/assets/redux/textures/World_render/Particles/";
    private static final Map<String, String> TEXTURE_FILES = new LinkedHashMap<>();

    static {
        TEXTURE_FILES.put("Star", "star.png");
        TEXTURE_FILES.put("Spark", "spark.png");
        TEXTURE_FILES.put("Snowflake", "snowflake.png");
        TEXTURE_FILES.put("Heart", "heart.png");
        TEXTURE_FILES.put("Lightning", "lightning.png");
        TEXTURE_FILES.put("Crown", "crown.png");
        TEXTURE_FILES.put("Dollar", "dollar.png");
        TEXTURE_FILES.put("Rhombus", "rhombus.png");
        TEXTURE_FILES.put("Point", "point.png");
        TEXTURE_FILES.put("Line", "line.png");
        TEXTURE_FILES.put("Orbiz", "orbiznew.png");
        TEXTURE_FILES.put("Moon", "moon.png");
        TEXTURE_FILES.put("Cross", "cross.png");
        TEXTURE_FILES.put("Hexagon", "hexagon.png");
        TEXTURE_FILES.put("Triangle", "triangle.png");
        TEXTURE_FILES.put("Sakura", "sakura.png");
        TEXTURE_FILES.put("Note", "note.png");
    }

    public static final List<String> TEXTURE_NAMES = List.copyOf(TEXTURE_FILES.keySet());

    private final List<WorldParticle> particles = new ArrayList<>();
    private final List<SpawnChoice> activePool = new ArrayList<>(20);

    // Reusable scratch buffers (zero per-frame allocations)
    private final double[] vec3A = new double[3];
    private final double[] vec3B = new double[3];
    private final double[] vec3D = new double[3];
    private final double[] vec3E = new double[3];

    private final double[] eqX = new double[HEX_SEGS];
    private final double[] eqY = new double[HEX_SEGS];
    private final double[] eqZ = new double[HEX_SEGS];

    private final double[] trailBufX = new double[VORTEX_TRAIL_CAP + 1];
    private final double[] trailBufY = new double[VORTEX_TRAIL_CAP + 1];
    private final double[] trailBufZ = new double[VORTEX_TRAIL_CAP + 1];

    private double moveYawCursor;

    public void clear() {
        particles.clear();
        activePool.clear();
        moveYawCursor = 0.0;
    }

    public boolean isEmpty() {
        return particles.isEmpty();
    }

    public void spawnAttackBurst(Entity target, Set<String> textures, Set<String> modes3D,
                                 float baseSize, int spawnCount, float life,
                                 int primaryArgb, int secondaryArgb, boolean twoColor) {
        populateActivePool(textures, modes3D);
        if (activePool.isEmpty()) {
            return;
        }

        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        double halfW = Math.max(0.12, (box.maxX - box.minX) * 0.34);
        double halfD = Math.max(0.12, (box.maxZ - box.minZ) * 0.34);
        double minY = box.minY + (box.maxY - box.minY) * 0.22;
        double maxY = box.minY + (box.maxY - box.minY) * 0.84;

        double baseYaw = rng.nextDouble(0.0, TWO_PI);
        double sector = TWO_PI / Math.max(1, spawnCount);
        double jitter = sector * 0.42;

        for (int i = 0; i < spawnCount; i++) {
            double yaw = baseYaw + i * sector + rng.nextDouble(-jitter, jitter);
            double pitch = rng.nextDouble(-0.78, 0.14);
            double horiz = Math.cos(pitch);
            double cosYaw = Math.cos(yaw);
            double sinYaw = Math.sin(yaw);
            double dx = cosYaw * horiz;
            double dy = Math.sin(pitch);
            double dz = sinYaw * horiz;

            double spawnX = center.x + cosYaw * rng.nextDouble(0.04, halfW) + rng.nextDouble(-0.08, 0.08);
            double spawnY = rng.nextDouble(minY, maxY);
            double spawnZ = center.z + sinYaw * rng.nextDouble(0.04, halfD) + rng.nextDouble(-0.08, 0.08);

            double speed = rng.nextDouble(1.85, 4.35);
            float particleLife = life * (float) rng.nextDouble(0.72, 1.28);

            SpawnChoice choice = pickRandomChoice(rng);
            addParticle(choice.kind, choice.texture,
                    spawnX, spawnY, spawnZ,
                    dx * speed, dy * speed * 0.65 - rng.nextDouble(0.10, 0.45), dz * speed,
                    baseSize * (float) rng.nextDouble(0.64, 1.32),
                    particleLife,
                    primaryArgb, secondaryArgb, twoColor, rng);
        }
    }

    public void spawnJumpBurst(double originX, double originY, double originZ,
                               Set<String> textures, Set<String> modes3D,
                               float baseSize, int spawnCount, float life,
                               int primaryArgb, int secondaryArgb, boolean twoColor,
                               boolean rainbow, double timeSec) {
        populateActivePool(textures, modes3D);
        if (activePool.isEmpty()) {
            return;
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double baseAngle = rng.nextDouble(0.0, TWO_PI);
        double sector = TWO_PI / Math.max(1, spawnCount);
        double jitter = sector * 0.42;
        int alphaMask = primaryArgb & 0xFF000000;

        for (int i = 0; i < spawnCount; i++) {
            double angle = baseAngle + i * sector + rng.nextDouble(-jitter, jitter);
            double spawnRadius = rng.nextDouble(0.06, 0.38);
            double pitch = rng.nextDouble(-0.62, 0.10);
            double horiz = Math.cos(pitch);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double dx = cos * horiz;
            double dy = Math.sin(pitch);
            double dz = sin * horiz;

            double speed = rng.nextDouble(0.75, 2.25);
            float particleLife = life * (float) rng.nextDouble(0.74, 1.26);

            int pCol = primaryArgb;
            int sCol = secondaryArgb;
            boolean pTwoColor = twoColor;
            if (rainbow) {
                float hue = (float) (((i / (double) Math.max(1, spawnCount)) + timeSec * 0.22) % 1.0);
                pCol = alphaMask | (ColorMath.hsbArgb(hue, 0.78F, 1.0F) & 0xFFFFFF);
                sCol = pCol;
                pTwoColor = false;
            }

            SpawnChoice choice = pickRandomChoice(rng);
            addParticle(choice.kind, choice.texture,
                    originX + cos * spawnRadius,
                    originY + rng.nextDouble(0.14, 0.42),
                    originZ + sin * spawnRadius,
                    dx * speed, dy * speed * 0.55 - rng.nextDouble(0.05, 0.25), dz * speed,
                    baseSize * (float) rng.nextDouble(0.66, 1.28),
                    particleLife,
                    pCol, sCol, pTwoColor, rng);
        }
    }

    public void spawnMoveStep(double originX, double originY, double originZ,
                              Set<String> textures, Set<String> modes3D,
                              float baseSize, int countSetting, float life,
                              int primaryArgb, int secondaryArgb, boolean twoColor,
                              boolean rainbow, double timeSec) {
        populateActivePool(textures, modes3D);
        if (activePool.isEmpty()) {
            return;
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int perStep = Math.max(1, Math.round(countSetting * 0.25F));
        float stepLife = life * 0.85F;
        float stepSize = baseSize * 0.86F;
        int alphaMask = primaryArgb & 0xFF000000;

        for (int i = 0; i < perStep; i++) {
            moveYawCursor = (moveYawCursor + GOLDEN_ANGLE) % TWO_PI;
            double angle = moveYawCursor + rng.nextDouble(-0.42, 0.42);
            double spawnRadius = rng.nextDouble(0.05, 0.34);
            double pitch = rng.nextDouble(-0.48, 0.10);
            double horiz = Math.cos(pitch);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double speed = rng.nextDouble(0.45, 1.45);
            double vx = cos * horiz * speed;
            double vy = Math.sin(pitch) * speed * 0.45 - rng.nextDouble(0.05, 0.22);
            double vz = sin * horiz * speed;
            float particleLife = stepLife * (float) rng.nextDouble(0.72, 1.24);

            int pCol = primaryArgb;
            int sCol = secondaryArgb;
            boolean pTwoColor = twoColor;
            if (rainbow) {
                float hue = (float) ((timeSec * 0.22 + i * 0.08 + moveYawCursor / TWO_PI) % 1.0);
                pCol = alphaMask | (ColorMath.hsbArgb(hue, 0.78F, 1.0F) & 0xFFFFFF);
                sCol = pCol;
                pTwoColor = false;
            }

            SpawnChoice choice = pickRandomChoice(rng);
            addParticle(choice.kind, choice.texture,
                    originX + cos * spawnRadius,
                    originY + rng.nextDouble(0.04, 0.38),
                    originZ + sin * spawnRadius,
                    vx, vy, vz,
                    stepSize * (float) rng.nextDouble(0.66, 1.24),
                    particleLife,
                    pCol, sCol, pTwoColor, rng);
        }
    }

    public void updateAndRender(@Nullable ClientLevel level, Vec3 camPos, float dt,
                                float spreadForce, float spreadSpeed, float gravity,
                                float skyBrightness, boolean shouldRender) {
        updateAndRender(level, camPos, dt, spreadForce, spreadSpeed, gravity, skyBrightness, shouldRender, "Классика");
    }

    public void updateAndRender(@Nullable ClientLevel level, Vec3 camPos, float dt,
                                float spreadForce, float spreadSpeed, float gravity,
                                float skyBrightness, boolean shouldRender, @Nullable String glowMode) {
        if (particles.isEmpty()) {
            return;
        }

        float motionDt = dt * spreadSpeed;
        double horizDrag = Math.exp((-1.85 / Math.max(0.10, spreadForce)) * motionDt);
        double vertDrag = Math.exp(-1.85 * motionDt);
        double directionBlend = 1.0 - Math.exp(-12.0 * dt);
        boolean hasTextured = false;

        int size = particles.size();
        int liveCount = 0;
        for (int i = 0; i < size; i++) {
            WorldParticle particle = particles.get(i);
            if (!particle.update(level, dt, motionDt, gravity, horizDrag, vertDrag, directionBlend)) {
                continue;
            }
            if (liveCount != i) {
                particles.set(liveCount, particle);
            }
            liveCount++;
            hasTextured |= particle.kind == ParticleKind.TEXTURED;
        }
        if (liveCount < size) {
            particles.subList(liveCount, size).clear();
        }
        if (liveCount == 0 || !shouldRender) {
            return;
        }

        if (hasTextured && glowMode != null) {
            Identifier glowTex = Render3DUtils.resolveGlowTexture(glowMode);
            if (glowTex != null) {
                for (int i = 0; i < particles.size(); i++) {
                    WorldParticle p = particles.get(i);
                    if (p.kind == ParticleKind.TEXTURED) {
                        p.renderBackground(glowTex, GLOW_SIZE, GLOW_INTENSITY, skyBrightness);
                    }
                }
            }
        }

        for (int i = 0; i < particles.size(); i++) {
            WorldParticle p = particles.get(i);
            switch (p.kind) {
                case TEXTURED -> p.renderForeground(skyBrightness);
                case PRISM -> renderPrism(p, camPos, skyBrightness);
                case VORTEX -> renderVortex(p, skyBrightness);
            }
        }
    }

    private void addParticle(ParticleKind kind, @Nullable Identifier texId,
                             double px, double py, double pz,
                             double vx, double vy, double vz,
                             float size, float maxLife,
                             int primaryArgb, int secondaryArgb, boolean twoColor,
                             ThreadLocalRandom rng) {
        if (particles.size() >= MAX_PARTICLES) {
            particles.remove(0);
        }

        double gravityScale = rng.nextDouble(0.85, 1.35);
        float roll = (float) rng.nextDouble(0.0, TWO_PI);
        float angularVel = (float) rng.nextDouble(1.5, 4.5) * (rng.nextBoolean() ? 1.0F : -1.0F);
        float spinDir = angularVel >= 0.0F ? 1.0F : -1.0F;
        float seedPhase = (float) rng.nextDouble(0.0, TWO_PI);

        particles.add(new WorldParticle(
                kind, texId,
                px, py, pz,
                vx, vy, vz,
                gravityScale, size, maxLife,
                roll, angularVel, spinDir, seedPhase,
                primaryArgb, secondaryArgb, twoColor
        ));
    }

    private void populateActivePool(Set<String> enabledTextures, Set<String> enabled3D) {
        activePool.clear();
        if (!enabledTextures.isEmpty()) {
            for (String name : enabledTextures) {
                Identifier id = resolveTexture(name);
                if (id != null) {
                    activePool.add(new SpawnChoice(ParticleKind.TEXTURED, id));
                }
            }
        }
        if (!enabled3D.isEmpty()) {
            for (String name : enabled3D) {
                ParticleKind kind = resolveProceduralKind(name);
                if (kind != null) {
                    activePool.add(new SpawnChoice(kind, null));
                }
            }
        }
    }

    private SpawnChoice pickRandomChoice(ThreadLocalRandom rng) {
        return activePool.size() == 1 ? activePool.get(0) : activePool.get(rng.nextInt(activePool.size()));
    }

    private static @Nullable ParticleKind resolveProceduralKind(String modeName) {
        return switch (modeName) {
            case MODE_PRISM -> ParticleKind.PRISM;
            case MODE_VORTEX -> ParticleKind.VORTEX;
            default -> null;
        };
    }

    private static @Nullable Identifier resolveTexture(String modeName) {
        String file = TEXTURE_FILES.get(modeName);
        if (file == null) {
            return null;
        }
        String key = "particle_" + file.substring(0, file.length() - 4).toLowerCase();
        return Render3DUtils.resolveAssetTexture(key, ASSET_BASE + file);
    }

    // -------------------------------------------------------------------------
    // Mode 1: Кристалл — Velocity-aligned faceted 3D crystal + floating splinters
    // Colors match textured billboards strictly: primary <-> secondary (mono = exact primary).
    // -------------------------------------------------------------------------
    private void renderPrism(WorldParticle p, Vec3 camPos, float skyBrightness) {
        float fade = p.currentAlpha();
        if (fade <= 0.004F) {
            return;
        }
        float progress = p.age / p.maxLife;
        float s = p.currentScale();
        float lineScale = p.lineScale();
        float flash = p.bounceFlash;

        int primary = ColorMath.multiplyRgb(p.primaryArgb, skyBrightness);
        int secondary = p.twoColor
                ? ColorMath.multiplyRgb(p.secondaryArgb, skyBrightness)
                : primary;

        buildOrthonormalBasis(p.dirX, p.dirY, p.dirZ, vec3A, vec3B);
        double cr = Math.cos(p.roll);
        double sr = Math.sin(p.roll);
        vec3D[0] = vec3A[0] * cr + vec3B[0] * sr;
        vec3D[1] = vec3A[1] * cr + vec3B[1] * sr;
        vec3D[2] = vec3A[2] * cr + vec3B[2] * sr;
        vec3E[0] = -vec3A[0] * sr + vec3B[0] * cr;
        vec3E[1] = -vec3A[1] * sr + vec3B[1] * cr;
        vec3E[2] = -vec3A[2] * sr + vec3B[2] * cr;

        double thinFactor = 1.0 - smoothstep(0.68F, 1.0F, progress) * 0.35;
        double frontLen = s * 1.54;
        double rearLen = s * 0.94;
        double eqRad = s * 0.45 * thinFactor;

        double waistX = p.px - p.dirX * (s * 0.14);
        double waistY = p.py - p.dirY * (s * 0.14);
        double waistZ = p.pz - p.dirZ * (s * 0.14);

        double frontX = p.px + p.dirX * frontLen;
        double frontY = p.py + p.dirY * frontLen;
        double frontZ = p.pz + p.dirZ * frontLen;
        double rearX = p.px - p.dirX * rearLen;
        double rearY = p.py - p.dirY * rearLen;
        double rearZ = p.pz - p.dirZ * rearLen;

        for (int i = 0; i < HEX_SEGS; i++) {
            double hc = HEX_COS[i];
            double hs = HEX_SIN[i];
            eqX[i] = waistX + (vec3D[0] * hc + vec3E[0] * hs) * eqRad;
            eqY[i] = waistY + (vec3D[1] * hc + vec3E[1] * hs) * eqRad;
            eqZ[i] = waistZ + (vec3D[2] * hc + vec3E[2] * hs) * eqRad;
        }

        int tipEdge = ColorMath.multiplyAlpha(secondary, fade * 0.96F);
        int rearEdge = ColorMath.multiplyAlpha(primary, fade * 0.52F);

        for (int i = 0; i < HEX_SEGS; i++) {
            int j = (i + 1) % HEX_SEGS;
            double ax = eqX[i], ay = eqY[i], az = eqZ[i];
            double bx = eqX[j], by = eqY[j], bz = eqZ[j];
            float facetWave = p.twoColor ? (0.5F + 0.5F * (float) Math.sin((i / (float) HEX_SEGS) * TWO_PI + p.seedPhase)) : 0.0F;
            int facetBase = ColorMath.lerp(primary, secondary, facetWave);

            int fCol = shadeCrystalFacet(
                    p.px, p.py, p.pz, camPos,
                    frontX, frontY, frontZ, ax, ay, az, bx, by, bz,
                    primary, secondary, facetWave, p.twoColor, fade, flash, 1.0F
            );
            int fTipAlpha = Math.min(242, Math.round((fCol >>> 24) * 1.18F));
            int fTipCol = (fTipAlpha << 24) | (secondary & 0xFFFFFF);
            Render3DUtils.drawTriangle(frontX, frontY, frontZ, ax, ay, az, bx, by, bz,
                    fTipCol, fCol, fCol, true);

            int rCol = shadeCrystalFacet(
                    p.px, p.py, p.pz, camPos,
                    rearX, rearY, rearZ, bx, by, bz, ax, ay, az,
                    primary, secondary, facetWave, p.twoColor, fade, flash, 0.80F
            );
            Render3DUtils.drawTriangle(rearX, rearY, rearZ, bx, by, bz, ax, ay, az,
                    ColorMath.multiplyAlpha(rCol, 0.72F), rCol, rCol, true);

            int waistCol = ColorMath.multiplyAlpha(facetBase, fade * 0.90F);
            Render3DUtils.drawLine(frontX, frontY, frontZ, ax, ay, az, tipEdge, waistCol, 1.65F * lineScale, true);
            Render3DUtils.drawLine(rearX, rearY, rearZ, ax, ay, az, rearEdge, waistCol, 1.25F * lineScale, true);
            Render3DUtils.drawLine(ax, ay, az, bx, by, bz, waistCol, waistCol, 1.40F * lineScale, true);
        }

        Render3DUtils.drawLine(rearX, rearY, rearZ, frontX, frontY, frontZ,
                ColorMath.multiplyAlpha(primary, fade * 0.35F), tipEdge, 1.9F * lineScale, true);

        double speed = Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz);
        if (speed > 0.28) {
            double wakeLen = Math.min(0.88, speed * 0.16) * (0.65 + s * 1.4) * p.exitScaleFactor();
            double wx = rearX - p.dirX * wakeLen;
            double wy = rearY - p.dirY * wakeLen;
            double wz = rearZ - p.dirZ * wakeLen;
            Render3DUtils.drawLine(rearX, rearY, rearZ, wx, wy, wz,
                    ColorMath.multiplyAlpha(primary, fade * 0.65F), primary & 0x00FFFFFF, 2.2F * lineScale, true);
            Render3DUtils.drawLine(rearX, rearY, rearZ, wx, wy, wz,
                    ColorMath.multiplyAlpha(secondary, fade * 0.80F), secondary & 0x00FFFFFF, 1.0F * lineScale, true);
        }

        float shatter = smoothstep(0.56F, 1.0F, progress);
        double orbitR = s * (0.76 + shatter * 1.55);
        double splinterScale = s * 0.30;
        for (int k = 0; k < 3; k++) {
            double oa = p.seedPhase + k * (TWO_PI / 3.0) + p.age * (3.6 + k * 0.45);
            double lift = Math.sin(oa * 1.5 + p.age * 4.0) * s * 0.48 + shatter * k * s * 0.35;
            double orbitCos = Math.cos(oa);
            double orbitSin = Math.sin(oa);
            double ox = waistX + (vec3D[0] * orbitCos + vec3E[0] * orbitSin) * orbitR + p.dirX * lift;
            double oy = waistY + (vec3D[1] * orbitCos + vec3E[1] * orbitSin) * orbitR + p.dirY * lift;
            double oz = waistZ + (vec3D[2] * orbitCos + vec3E[2] * orbitSin) * orbitR + p.dirZ * lift;

            double sa = oa * 2.1 + p.age * 5.0;
            double ca = Math.cos(sa);
            double sn = Math.sin(sa);
            double p0x = ox + (p.dirX * ca + vec3D[0] * sn) * splinterScale * 1.35;
            double p0y = oy + (p.dirY * ca + vec3D[1] * sn) * splinterScale * 1.35;
            double p0z = oz + (p.dirZ * ca + vec3D[2] * sn) * splinterScale * 1.35;

            double p1x = ox + (-p.dirX * sn + vec3E[0] * ca) * splinterScale * 0.65;
            double p1y = oy + (-p.dirY * sn + vec3E[1] * ca) * splinterScale * 0.65;
            double p1z = oz + (-p.dirZ * sn + vec3E[2] * ca) * splinterScale * 0.65;

            double p2x = ox - (p.dirX * ca + vec3D[0] * sn) * splinterScale * 0.72 + vec3E[0] * splinterScale * 0.45;
            double p2y = oy - (p.dirY * ca + vec3D[1] * sn) * splinterScale * 0.72 + vec3E[1] * splinterScale * 0.45;
            double p2z = oz - (p.dirZ * ca + vec3D[2] * sn) * splinterScale * 0.72 + vec3E[2] * splinterScale * 0.45;

            int sc = ColorMath.lerp(primary, secondary, k * 0.48F);
            int sTip = ColorMath.multiplyAlpha(sc, fade * 0.62F);
            int sBase = ColorMath.multiplyAlpha(sc, fade * 0.36F);
            int sEdge = ColorMath.multiplyAlpha(sc, fade * 0.88F);
            Render3DUtils.drawTriangle(p0x, p0y, p0z, p1x, p1y, p1z, p2x, p2y, p2z, sTip, sBase, sBase, true);
            Render3DUtils.drawLine(p0x, p0y, p0z, p1x, p1y, p1z, sEdge, sEdge, 1.15F * lineScale, true);
            Render3DUtils.drawLine(p1x, p1y, p1z, p2x, p2y, p2z, sEdge, sEdge, 1.15F * lineScale, true);
            Render3DUtils.drawLine(p2x, p2y, p2z, p0x, p0y, p0z, sEdge, sEdge, 1.15F * lineScale, true);
        }

        if (flash > 0.02F) {
            double rad = p.size * (0.62 + (1.0 - flash) * 2.25);
            double inner = Math.max(0.02, rad - p.size * 0.24 * flash);
            int ringOuter = ColorMath.multiplyAlpha(primary, flash * fade * 0.70F);
            int ringInner = secondary & 0x00FFFFFF;
            int ringLine = ColorMath.multiplyAlpha(secondary, flash * fade * 0.90F);
            double ry = p.bounceY + 0.025;
            for (int i = 0; i < HEX_SEGS; i++) {
                int j = (i + 1) % HEX_SEGS;
                double x0o = p.bounceX + HEX_COS[i] * rad;
                double z0o = p.bounceZ + HEX_SIN[i] * rad;
                double x1o = p.bounceX + HEX_COS[j] * rad;
                double z1o = p.bounceZ + HEX_SIN[j] * rad;
                double x0i = p.bounceX + HEX_COS[i] * inner;
                double z0i = p.bounceZ + HEX_SIN[i] * inner;
                double x1i = p.bounceX + HEX_COS[j] * inner;
                double z1i = p.bounceZ + HEX_SIN[j] * inner;
                Render3DUtils.drawQuad(x0i, ry, z0i, x0o, ry, z0o, x1o, ry, z1o, x1i, ry, z1i,
                        ringInner, ringOuter, ringOuter, ringInner, true);
                Render3DUtils.drawLine(x0o, ry, z0o, x1o, ry, z1o, ringLine, ringLine, 1.8F * lineScale, true);
            }
        }
    }

    private static int shadeCrystalFacet(double cx, double cy, double cz, Vec3 camPos,
                                         double x0, double y0, double z0,
                                         double x1, double y1, double z1,
                                         double x2, double y2, double z2,
                                         int primary, int secondary, float facetWave,
                                         boolean twoColor, float fade, float flash, float faceWeight) {
        double e1x = x1 - x0, e1y = y1 - y0, e1z = z1 - z0;
        double e2x = x2 - x0, e2y = y2 - y0, e2z = z2 - z0;
        double nx = e1y * e2z - e1z * e2y;
        double ny = e1z * e2x - e1x * e2z;
        double nz = e1x * e2y - e1y * e2x;
        double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen < 1.0E-8) {
            return ColorMath.multiplyAlpha(primary, fade * 0.35F);
        }
        nx /= nLen;
        ny /= nLen;
        nz /= nLen;

        double fx = (x0 + x1 + x2) / 3.0;
        double fy = (y0 + y1 + y2) / 3.0;
        double fz = (z0 + z1 + z2) / 3.0;
        if (nx * (fx - cx) + ny * (fy - cy) + nz * (fz - cz) < 0.0) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }

        double diff = 0.38 + 0.62 * Math.max(0.0, nx * LIGHT_X + ny * LIGHT_Y + nz * LIGHT_Z);
        double vx = camPos.x - fx, vy = camPos.y - fy, vz = camPos.z - fz;
        double vLen = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (vLen > 1.0E-6) {
            vx /= vLen;
            vy /= vLen;
            vz /= vLen;
        } else {
            vx = 0.0;
            vy = 1.0;
            vz = 0.0;
        }

        double hx = LIGHT_X + vx, hy = LIGHT_Y + vy, hz = LIGHT_Z + vz;
        double hLen = Math.sqrt(hx * hx + hy * hy + hz * hz);
        double ndh = hLen > 1.0E-6 ? Math.max(0.0, (nx * hx + ny * hy + nz * hz) / hLen) : 0.0;
        double spec = Math.pow(ndh, 12.0);
        double ndv = Math.abs(nx * vx + ny * vy + nz * vz);
        double fresnel = Math.pow(1.0 - Math.min(1.0, ndv), 2.0);

        float toneMix = twoColor
                ? Math.clamp((float) (facetWave * 0.45 + spec * 0.50 + fresnel * 0.25 + flash * 0.30), 0.0F, 1.0F)
                : 0.0F;
        int finalRgb = ColorMath.lerp(primary, secondary, toneMix);
        float alpha = Math.clamp((float) (0.20 + 0.26 * diff + 0.28 * fresnel + 0.30 * spec) * faceWeight, 0.0F, 0.90F);
        return ColorMath.multiplyAlpha(finalRgb, fade * alpha);
    }

    // -------------------------------------------------------------------------
    // Mode 2: Вихрь — Twisting silk ribbon streamer + helical filament + dart tip
    // Colors match textured billboards strictly: primary <-> secondary (mono = exact primary).
    // -------------------------------------------------------------------------
    private void renderVortex(WorldParticle p, float skyBrightness) {
        float fade = p.currentAlpha();
        if (fade <= 0.004F) {
            return;
        }
        float s = p.currentScale();
        float lineScale = p.lineScale();
        float exitT = p.exitProgress();
        double retract = Math.pow(exitT, 1.35) * 0.88;

        int primary = ColorMath.multiplyRgb(p.primaryArgb, skyBrightness);
        int secondary = p.twoColor
                ? ColorMath.multiplyRgb(p.secondaryArgb, skyBrightness)
                : primary;

        int totalPts = 1;
        trailBufX[0] = p.px;
        trailBufY[0] = p.py;
        trailBufZ[0] = p.pz;
        if (p.trailX != null && p.trailCount > 0) {
            for (int k = 0; k < p.trailCount; k++) {
                int idx = (p.trailHead - 1 - k + VORTEX_TRAIL_CAP) % VORTEX_TRAIL_CAP;
                double sx = p.trailX[idx];
                double sy = p.trailY[idx];
                double sz = p.trailZ[idx];
                if (k == 0) {
                    double dSq = (sx - p.px) * (sx - p.px) + (sy - p.py) * (sy - p.py) + (sz - p.pz) * (sz - p.pz);
                    if (dSq < 1.0E-5) {
                        continue;
                    }
                }
                if (retract > 0.0) {
                    sx += (p.px - sx) * retract;
                    sy += (p.py - sy) * retract;
                    sz += (p.pz - sz) * retract;
                }
                trailBufX[totalPts] = sx;
                trailBufY[totalPts] = sy;
                trailBufZ[totalPts] = sz;
                totalPts++;
            }
        }

        double tx = p.dirX, ty = p.dirY, tz = p.dirZ;
        if (totalPts >= 2) {
            double dx = trailBufX[0] - trailBufX[1];
            double dy = trailBufY[0] - trailBufY[1];
            double dz = trailBufZ[0] - trailBufZ[1];
            double dLen = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dLen > 1.0E-5) {
                tx = dx / dLen;
                ty = dy / dLen;
                tz = dz / dLen;
            }
        }

        if (totalPts >= 2) {
            buildOrthonormalBasis(tx, ty, tz, vec3A, vec3B);
            double prevU0 = vec3A[0], prevU1 = vec3A[1], prevU2 = vec3A[2];
            double prevV0 = vec3B[0], prevV1 = vec3B[1], prevV2 = vec3B[2];

            double maxHalfW = s * 0.36;
            double maxHelixR = s * 0.42;

            double prevX = trailBufX[0], prevY = trailBufY[0], prevZ = trailBufZ[0];
            double twist0 = p.age * 5.2 * p.spinDir + p.seedPhase;
            double ct0 = Math.cos(twist0);
            double st0 = Math.sin(twist0);
            double prevSideX = prevU0 * ct0 + prevV0 * st0;
            double prevSideY = prevU1 * ct0 + prevV1 * st0;
            double prevSideZ = prevU2 * ct0 + prevV2 * st0;
            double hAng0 = -p.age * 8.4 * p.spinDir + p.seedPhase;
            double helixCos0 = Math.cos(hAng0);
            double helixSin0 = Math.sin(hAng0);
            double prevHX = prevX + (prevU0 * helixCos0 + prevV0 * helixSin0) * maxHelixR * 0.45;
            double prevHY = prevY + (prevU1 * helixCos0 + prevV1 * helixSin0) * maxHelixR * 0.45;
            double prevHZ = prevZ + (prevU2 * helixCos0 + prevV2 * helixSin0) * maxHelixR * 0.45;
            float prevW = (float) maxHalfW;
            int prevMid = ColorMath.multiplyAlpha(primary, fade * 0.44F);
            int prevEdge = primary & 0x00FFFFFF;
            int prevSpine = ColorMath.multiplyAlpha(secondary, fade * 0.94F);
            int prevHelix = ColorMath.multiplyAlpha(secondary, fade * 0.85F);

            for (int k = 1; k < totalPts; k++) {
                double cx = trailBufX[k], cy = trailBufY[k], cz = trailBufZ[k];
                double dx = prevX - cx, dy = prevY - cy, dz = prevZ - cz;
                double segLen = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (segLen > 1.0E-5) {
                    double stx = dx / segLen, sty = dy / segLen, stz = dz / segLen;
                    double dot = prevU0 * stx + prevU1 * sty + prevU2 * stz;
                    double nu0 = prevU0 - stx * dot;
                    double nu1 = prevU1 - sty * dot;
                    double nu2 = prevU2 - stz * dot;
                    double nuLen = Math.sqrt(nu0 * nu0 + nu1 * nu1 + nu2 * nu2);
                    if (nuLen > 1.0E-5) {
                        prevU0 = nu0 / nuLen;
                        prevU1 = nu1 / nuLen;
                        prevU2 = nu2 / nuLen;
                        prevV0 = sty * prevU2 - stz * prevU1;
                        prevV1 = stz * prevU0 - stx * prevU2;
                        prevV2 = stx * prevU1 - sty * prevU0;
                    }
                }

                float uFrac = k / (float) (totalPts - 1);
                float tailFade = (float) Math.pow(1.0F - uFrac, 0.88);
                float curW = (float) (maxHalfW * Math.pow(1.0F - uFrac, 0.72));

                double twist = uFrac * 4.8 + p.age * 5.2 * p.spinDir + p.seedPhase;
                double ct = Math.cos(twist);
                double st = Math.sin(twist);
                double curSideX = prevU0 * ct + prevV0 * st;
                double curSideY = prevU1 * ct + prevV1 * st;
                double curSideZ = prevU2 * ct + prevV2 * st;

                int curCol = ColorMath.lerp(primary, secondary, uFrac);
                int curMid = ColorMath.multiplyAlpha(curCol, fade * tailFade * 0.44F);
                int curEdge = curCol & 0x00FFFFFF;
                int curSpine = ColorMath.multiplyAlpha(ColorMath.lerp(secondary, primary, uFrac),
                        fade * tailFade * 0.94F);

                Render3DUtils.drawQuad(
                        prevX - prevSideX * prevW, prevY - prevSideY * prevW, prevZ - prevSideZ * prevW,
                        prevX, prevY, prevZ,
                        cx, cy, cz,
                        cx - curSideX * curW, cy - curSideY * curW, cz - curSideZ * curW,
                        prevEdge, prevMid, curMid, curEdge, true
                );
                Render3DUtils.drawQuad(
                        prevX, prevY, prevZ,
                        prevX + prevSideX * prevW, prevY + prevSideY * prevW, prevZ + prevSideZ * prevW,
                        cx + curSideX * curW, cy + curSideY * curW, cz + curSideZ * curW,
                        cx, cy, cz,
                        prevMid, prevEdge, curEdge, curMid, true
                );

                Render3DUtils.drawLine(prevX, prevY, prevZ, cx, cy, cz, prevSpine, curSpine,
                        (1.0F + (1.0F - uFrac) * 1.3F) * lineScale, true);

                double hAng = uFrac * 13.8 - p.age * 8.4 * p.spinDir + p.seedPhase;
                double hRad = maxHelixR * (0.45 + 0.55 * (float) Math.sin(uFrac * Math.PI)) * (1.0 - uFrac * 0.35);
                double helixCos = Math.cos(hAng);
                double helixSin = Math.sin(hAng);
                double hx = cx + (prevU0 * helixCos + prevV0 * helixSin) * hRad;
                double hy = cy + (prevU1 * helixCos + prevV1 * helixSin) * hRad;
                double hz = cz + (prevU2 * helixCos + prevV2 * helixSin) * hRad;
                int curHelix = ColorMath.multiplyAlpha(ColorMath.lerp(secondary, primary, uFrac * 0.65F),
                        fade * tailFade * 0.84F);
                Render3DUtils.drawLine(prevHX, prevHY, prevHZ, hx, hy, hz, prevHelix, curHelix,
                        (0.9F + (1.0F - uFrac) * 0.85F) * lineScale, true);

                prevX = cx;
                prevY = cy;
                prevZ = cz;
                prevSideX = curSideX;
                prevSideY = curSideY;
                prevSideZ = curSideZ;
                prevHX = hx;
                prevHY = hy;
                prevHZ = hz;
                prevW = curW;
                prevMid = curMid;
                prevEdge = curEdge;
                prevSpine = curSpine;
                prevHelix = curHelix;
            }
        }

        buildOrthonormalBasis(tx, ty, tz, vec3A, vec3B);
        double tipX = p.px + tx * s * 0.62;
        double tipY = p.py + ty * s * 0.62;
        double tipZ = p.pz + tz * s * 0.62;
        double backX = p.px - tx * s * 0.16;
        double backY = p.py - ty * s * 0.16;
        double backZ = p.pz - tz * s * 0.16;
        double dartR = s * 0.22;

        double spin = p.roll * 1.8;
        double cs = Math.cos(spin), sn = Math.sin(spin);
        double bx = (vec3A[0] * cs + vec3B[0] * sn) * dartR;
        double by = (vec3A[1] * cs + vec3B[1] * sn) * dartR;
        double bz = (vec3A[2] * cs + vec3B[2] * sn) * dartR;
        double rx = (-vec3A[0] * sn + vec3B[0] * cs) * dartR;
        double ry = (-vec3A[1] * sn + vec3B[1] * cs) * dartR;
        double rz = (-vec3A[2] * sn + vec3B[2] * cs) * dartR;

        int tipCol = ColorMath.multiplyAlpha(secondary, fade * 0.96F);
        int baseCol = ColorMath.multiplyAlpha(primary, fade * 0.50F);
        int edgeCol = ColorMath.multiplyAlpha(primary, fade * 0.92F);

        double c0x = backX + bx, c0y = backY + by, c0z = backZ + bz;
        double c1x = backX + rx, c1y = backY + ry, c1z = backZ + rz;
        double c2x = backX - bx, c2y = backY - by, c2z = backZ - bz;
        double c3x = backX - rx, c3y = backY - ry, c3z = backZ - rz;

        Render3DUtils.drawTriangle(tipX, tipY, tipZ, c0x, c0y, c0z, c1x, c1y, c1z, tipCol, baseCol, baseCol, true);
        Render3DUtils.drawTriangle(tipX, tipY, tipZ, c1x, c1y, c1z, c2x, c2y, c2z, tipCol, baseCol, baseCol, true);
        Render3DUtils.drawTriangle(tipX, tipY, tipZ, c2x, c2y, c2z, c3x, c3y, c3z, tipCol, baseCol, baseCol, true);
        Render3DUtils.drawTriangle(tipX, tipY, tipZ, c3x, c3y, c3z, c0x, c0y, c0z, tipCol, baseCol, baseCol, true);
        Render3DUtils.drawLine(tipX, tipY, tipZ, c0x, c0y, c0z, tipCol, edgeCol, 1.3F * lineScale, true);
        Render3DUtils.drawLine(tipX, tipY, tipZ, c1x, c1y, c1z, tipCol, edgeCol, 1.3F * lineScale, true);
        Render3DUtils.drawLine(tipX, tipY, tipZ, c2x, c2y, c2z, tipCol, edgeCol, 1.3F * lineScale, true);
        Render3DUtils.drawLine(tipX, tipY, tipZ, c3x, c3y, c3z, tipCol, edgeCol, 1.3F * lineScale, true);
        Render3DUtils.drawLine(c0x, c0y, c0z, c1x, c1y, c1z, edgeCol, edgeCol, 1.05F * lineScale, true);
        Render3DUtils.drawLine(c1x, c1y, c1z, c2x, c2y, c2z, edgeCol, edgeCol, 1.05F * lineScale, true);
        Render3DUtils.drawLine(c2x, c2y, c2z, c3x, c3y, c3z, edgeCol, edgeCol, 1.05F * lineScale, true);
        Render3DUtils.drawLine(c3x, c3y, c3z, c0x, c0y, c0z, edgeCol, edgeCol, 1.05F * lineScale, true);
    }

    private static void buildOrthonormalBasis(double nx, double ny, double nz, double[] outU, double[] outV) {
        double refX = Math.abs(ny) < 0.90 ? 0.0 : 1.0;
        double refY = Math.abs(ny) < 0.90 ? 1.0 : 0.0;
        double ux = -nz * refY;
        double uy = nz * refX;
        double uz = nx * refY - ny * refX;
        double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (len > 1.0E-8) {
            ux /= len;
            uy /= len;
            uz /= len;
        } else {
            ux = 1.0;
            uy = 0.0;
            uz = 0.0;
        }
        outU[0] = ux;
        outU[1] = uy;
        outU[2] = uz;
        outV[0] = ny * uz - nz * uy;
        outV[1] = nz * ux - nx * uz;
        outV[2] = nx * uy - ny * ux;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static double[] buildCircleCos(int segs) {
        double[] out = new double[segs + 1];
        for (int i = 0; i <= segs; i++) {
            out[i] = Math.cos((TWO_PI * i) / segs);
        }
        return out;
    }

    private static double[] buildCircleSin(int segs) {
        double[] out = new double[segs + 1];
        for (int i = 0; i <= segs; i++) {
            out[i] = Math.sin((TWO_PI * i) / segs);
        }
        return out;
    }

    private enum ParticleKind {
        TEXTURED,
        PRISM,
        VORTEX
    }

    private record SpawnChoice(ParticleKind kind, @Nullable Identifier texture) {
    }

    private static final class WorldParticle {
        private static final double FLOOR_FRICTION = 0.80;

        private final ParticleKind kind;
        private final @Nullable Identifier texture;
        private double px;
        private double py;
        private double pz;
        private double vx;
        private double vy;
        private double vz;
        private double dirX;
        private double dirY;
        private double dirZ;
        private final double gravityScale;
        private final float size;
        private final float maxLife;
        private float roll;
        private float angularVel;
        private final float spinDir;
        private final float seedPhase;
        private boolean canTriggerImpact = true;
        private float bounceFlash;
        private double bounceX;
        private double bounceY;
        private double bounceZ;
        private final int primaryArgb;
        private final int secondaryArgb;
        private final boolean twoColor;
        private float age;

        private final double @Nullable [] trailX;
        private final double @Nullable [] trailY;
        private final double @Nullable [] trailZ;
        private int trailHead;
        private int trailCount;

        WorldParticle(ParticleKind kind, @Nullable Identifier texture,
                      double px, double py, double pz,
                      double vx, double vy, double vz, double gravityScale,
                      float size, float maxLife, float roll, float angularVel,
                      float spinDir, float seedPhase,
                      int primaryArgb, int secondaryArgb, boolean twoColor) {
            this.kind = kind;
            this.texture = texture;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.gravityScale = gravityScale;
            this.size = size;
            this.maxLife = Math.max(0.1F, maxLife);
            this.roll = roll;
            this.angularVel = angularVel;
            this.spinDir = spinDir;
            this.seedPhase = seedPhase;
            this.primaryArgb = primaryArgb;
            this.secondaryArgb = secondaryArgb;
            this.twoColor = twoColor;

            double vLen = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (vLen > 1.0E-5) {
                this.dirX = vx / vLen;
                this.dirY = vy / vLen;
                this.dirZ = vz / vLen;
            } else {
                this.dirX = 0.0;
                this.dirY = 1.0;
                this.dirZ = 0.0;
            }

            if (kind == ParticleKind.VORTEX) {
                this.trailX = new double[VORTEX_TRAIL_CAP];
                this.trailY = new double[VORTEX_TRAIL_CAP];
                this.trailZ = new double[VORTEX_TRAIL_CAP];
                recordTrailPoint(px, py, pz);
            } else {
                this.trailX = null;
                this.trailY = null;
                this.trailZ = null;
            }
        }

        private void recordTrailPoint(double x, double y, double z) {
            if (trailX == null || trailY == null || trailZ == null) {
                return;
            }
            trailX[trailHead] = x;
            trailY[trailHead] = y;
            trailZ[trailHead] = z;
            trailHead = (trailHead + 1) % VORTEX_TRAIL_CAP;
            if (trailCount < VORTEX_TRAIL_CAP) {
                trailCount++;
            }
        }

        boolean update(@Nullable ClientLevel level, float dt, float motionDt, float gravityForce,
                       double horizDrag, double vertDrag, double directionBlend) {
            age += dt;
            if (age >= maxLife) {
                return false;
            }

            vx *= horizDrag;
            vy = (vy - gravityForce * gravityScale * motionDt) * vertDrag;
            vz *= horizDrag;

            double moveDx = vx * motionDt;
            double moveDy = vy * motionDt;
            double moveDz = vz * motionDt;

            if (level == null) {
                px += moveDx;
                py += moveDy;
                pz += moveDz;
            } else {
                double radius = Math.max(0.035, size * 0.25);
                if (collides(level, px, py, pz, radius)) {
                    px += moveDx;
                    py += moveDy;
                    pz += moveDz;
                } else {
                    double totalDist = Math.sqrt(moveDx * moveDx + moveDy * moveDy + moveDz * moveDz);
                    int steps = Math.clamp((int) Math.ceil(totalDist / 0.10), 1, 12);
                    double sx = moveDx / steps;
                    double sy = moveDy / steps;
                    double sz = moveDz / steps;
                    for (int s = 0; s < steps; s++) {
                        if (!collides(level, px + sx, py + sy, pz + sz, radius)) {
                            px += sx;
                            py += sy;
                            pz += sz;
                            continue;
                        }
                        if (!collides(level, px + sx, py, pz, radius)) {
                            px += sx;
                        } else {
                            vx = 0.0;
                            sx = 0.0;
                        }
                        if (!collides(level, px, py + sy, pz, radius)) {
                            py += sy;
                        } else {
                            if (kind == ParticleKind.PRISM && vy < -0.45 && canTriggerImpact) {
                                bounceFlash = 1.0F;
                                bounceX = px;
                                bounceY = py - radius;
                                bounceZ = pz;
                                canTriggerImpact = false;
                            }
                            vy = 0.0;
                            sy = 0.0;
                            vx *= FLOOR_FRICTION;
                            vz *= FLOOR_FRICTION;
                            sx *= FLOOR_FRICTION;
                            sz *= FLOOR_FRICTION;
                            angularVel *= 0.92F;
                        }
                        if (!collides(level, px, py, pz + sz, radius)) {
                            pz += sz;
                        } else {
                            vz = 0.0;
                            sz = 0.0;
                        }
                    }
                }
            }

            if (bounceFlash > 0.0F) {
                bounceFlash = Math.max(0.0F, bounceFlash - dt * 2.8F);
            }

            if (kind == ParticleKind.PRISM || kind == ParticleKind.VORTEX) {
                double speedSq = vx * vx + vy * vy + vz * vz;
                if (speedSq > 0.05) {
                    double inv = 1.0 / Math.sqrt(speedSq);
                    dirX += (vx * inv - dirX) * directionBlend;
                    dirY += (vy * inv - dirY) * directionBlend;
                    dirZ += (vz * inv - dirZ) * directionBlend;
                    double dLen = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
                    if (dLen > 1.0E-5) {
                        dirX /= dLen;
                        dirY /= dLen;
                        dirZ /= dLen;
                    }
                } else if (kind == ParticleKind.PRISM) {
                    double a = dt * 1.4 * spinDir;
                    double ca = Math.cos(a), sa = Math.sin(a);
                    double ndx = dirX * ca - dirZ * sa;
                    double ndz = dirX * sa + dirZ * ca;
                    dirX = ndx;
                    dirZ = ndz;
                }
            }

            if (kind == ParticleKind.VORTEX && trailX != null && trailY != null && trailZ != null) {
                int lastIdx = (trailHead - 1 + VORTEX_TRAIL_CAP) % VORTEX_TRAIL_CAP;
                double ddx = px - trailX[lastIdx];
                double ddy = py - trailY[lastIdx];
                double ddz = pz - trailZ[lastIdx];
                if (ddx * ddx + ddy * ddy + ddz * ddz >= VORTEX_SAMPLE_DIST_SQR) {
                    recordTrailPoint(px, py, pz);
                }
            }

            roll += angularVel * dt;
            return true;
        }

        private static boolean collides(ClientLevel level, double px, double py, double pz, double r) {
            return !level.noBlockCollision(null, new AABB(px - r, py - r, pz - r, px + r, py + r, pz + r));
        }

        private float exitProgress() {
            return Math.clamp((age / maxLife - 0.55F) / 0.45F, 0.0F, 1.0F);
        }

        private float exitScaleFactor() {
            float outT = exitProgress();
            return 1.0F - (float) Math.pow(outT, 1.65);
        }

        private float lineScale() {
            return Math.max(0.32F, 0.32F + 0.68F * exitScaleFactor());
        }

        private float currentAlpha() {
            float progress = age / maxLife;
            float fadeIn = Math.clamp(progress / 0.14F, 0.0F, 1.0F);
            float fadeOut = 1.0F - (float) Math.pow(Math.clamp((progress - 0.55F) / 0.45F, 0.0F, 1.0F), 1.4);
            return fadeIn * fadeOut;
        }

        private float currentScale() {
            float progress = age / maxLife;
            float fadeIn = Math.clamp(progress / 0.14F, 0.0F, 1.0F);
            return size * (0.45F + 0.55F * fadeIn) * (1.0F - progress * 0.25F) * exitScaleFactor();
        }

        void renderBackground(Identifier glowTexture, float glowScaleMult, float glowAlphaMult, float skyBrightness) {
            float alpha = currentAlpha() * glowAlphaMult;
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(primaryArgb, skyBrightness), alpha);
            int argb2 = twoColor
                    ? ColorMath.multiplyAlpha(ColorMath.multiplyRgb(secondaryArgb, skyBrightness), alpha)
                    : argb1;
            Render3DUtils.drawTexturedBillboard(
                    glowTexture, px, py, pz, currentScale() * glowScaleMult, roll * 0.4F, argb1, argb2, 0.0F, true);
        }

        void renderForeground(float skyBrightness) {
            if (texture == null) {
                return;
            }
            float alpha = currentAlpha();
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(primaryArgb, skyBrightness), alpha);
            int argb2 = twoColor
                    ? ColorMath.multiplyAlpha(ColorMath.multiplyRgb(secondaryArgb, skyBrightness), alpha)
                    : argb1;
            Render3DUtils.drawTexturedBillboard(texture, px, py, pz, currentScale(), roll, argb1, argb2, 0.0F, true);
        }
    }
}
