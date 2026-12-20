package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class Particles extends Module {
    private static final String TRIGGER_RUN = "При беге";
    private static final String TRIGGER_JUMP = "При прыжке";
    private static final String TRIGGER_HIT = "При ударе";

    private static final float GLOW_SIZE = 2.35F;
    private static final float GLOW_INTENSITY = 0.30F;
    private static final double GOLDEN_ANGLE = 2.399963229728653;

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

    private final MultiModeSetting triggers = addSetting(new MultiModeSetting(
            "Триггер",
            List.of(TRIGGER_RUN, TRIGGER_JUMP, TRIGGER_HIT),
            Set.of(TRIGGER_RUN, TRIGGER_JUMP, TRIGGER_HIT)
    ));
    private final MultiModeSetting textures = addSetting(new MultiModeSetting(
            "Текстура",
            List.copyOf(TEXTURE_FILES.keySet()),
            Set.of("Star")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting size = addSetting(new SliderSetting("Размер", 0.22F, 0.08F, 0.50F, 0.01F));
    private final SliderSetting count = addSetting(new SliderSetting("Количество", 8.0F, 1.0F, 24.0F, 1.0F));
    private final SliderSetting spreadForce = addSetting(new SliderSetting("Сила разлёта", 1.00F, 0.10F, 3.50F, 0.05F, "x"));
    private final SliderSetting spreadSpeed = addSetting(new SliderSetting("Скорость разлёта", 1.00F, 0.25F, 3.00F, 0.05F, "x"));
    private final SliderSetting lifetime = addSetting(new SliderSetting("Время жизни", 0.90F, 0.30F, 2.50F, 0.05F, "с"));
    private final SliderSetting gravity = addSetting(new SliderSetting("Гравитация", 1.65F, 0.00F, 10.00F, 0.05F));

    private final List<WorldParticle> particles = new ArrayList<>();
    private long lastFrameNanos;
    private float runCooldown;
    private double runYawCursor;
    private boolean wasOnGround = true;

    public Particles() {
        super("Particles", "Красивые 3D партиклы при беге, прыжке и ударе", Category.EFFECTS);
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
        runCooldown = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        wasOnGround = mc.player == null || mc.player.onGround();
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        if (!triggers.isEnabled(TRIGGER_HIT)) {
            return;
        }
        List<Identifier> activeTextures = resolveActiveTextures();
        if (activeTextures.isEmpty()) {
            return;
        }

        Entity target = event.target();
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int spawnCount = Math.round(count.floatValue());
        float life = lifetime.floatValue();
        float baseSize = size.floatValue();
        Color baseColor = color.get();

        double halfW = Math.max(0.12, (box.maxX - box.minX) * 0.34);
        double halfD = Math.max(0.12, (box.maxZ - box.minZ) * 0.34);
        double minY = box.minY + (box.maxY - box.minY) * 0.22;
        double maxY = box.minY + (box.maxY - box.minY) * 0.84;

        double baseYaw = rng.nextDouble(0.0, Math.PI * 2.0);
        double sector = (Math.PI * 2.0) / Math.max(1, spawnCount);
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

            Identifier texId = pickRandomTexture(activeTextures, rng);
            addParticle(texId, spawnX, spawnY, spawnZ,
                    dx * speed, dy * speed * 0.65 - rng.nextDouble(0.10, 0.45), dz * speed,
                    baseSize * (float) rng.nextDouble(0.64, 1.32),
                    particleLife,
                    baseColor,
                    rng);
        }
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            handlePlayerTriggers(mc, dt);
        }

        if (particles.isEmpty()) {
            return;
        }

        ClientLevel level = mc.level;
        float gravityForce = gravity.floatValue();
        float forceMult = spreadForce.floatValue();
        float motionDt = dt * spreadSpeed.floatValue();
        Iterator<WorldParticle> it = particles.iterator();
        while (it.hasNext()) {
            if (!it.next().update(level, dt, motionDt, gravityForce, forceMult)) {
                it.remove();
            }
        }
        if (particles.isEmpty()) {
            return;
        }

        float skyBrightness = Math.max(Ambience.getSkyBrightnessFactor(event.partialTicks()), 0.88F);
        int secondaryArgb = GuiTheme.resolveSecondaryArgb(color, skyBrightness);

        Identifier glowTex = Render3DUtils.resolveGlowTexture();
        if (glowTex != null) {
            for (int i = 0; i < particles.size(); i++) {
                particles.get(i).renderBackground(glowTex, GLOW_SIZE, GLOW_INTENSITY, skyBrightness, secondaryArgb);
            }
        }
        for (int i = 0; i < particles.size(); i++) {
            particles.get(i).renderForeground(skyBrightness, secondaryArgb);
        }
    }

    private void handlePlayerTriggers(Minecraft mc, float dt) {
        var player = mc.player;
        if (player == null) {
            return;
        }
        boolean onGround = player.onGround();
        Vec3 delta = player.getDeltaMovement();
        double horizSpeed = Math.hypot(delta.x, delta.z);

        if (triggers.isEnabled(TRIGGER_JUMP) && wasOnGround && !onGround && delta.y > 0.12) {
            List<Identifier> activeTextures = resolveActiveTextures();
            if (!activeTextures.isEmpty()) {
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                int spawnCount = Math.round(count.floatValue());
                float life = lifetime.floatValue();
                float baseSize = size.floatValue();
                Color baseColor = color.get();
                double originX = player.getX();
                double originY = player.getY() + 0.08;
                double originZ = player.getZ();

                double baseAngle = rng.nextDouble(0.0, Math.PI * 2.0);
                double sector = (Math.PI * 2.0) / Math.max(1, spawnCount);
                double jitter = sector * 0.42;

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

                    Identifier texId = pickRandomTexture(activeTextures, rng);
                    addParticle(texId,
                            originX + cos * spawnRadius,
                            originY + rng.nextDouble(0.14, 0.42),
                            originZ + sin * spawnRadius,
                            dx * speed, dy * speed * 0.55 - rng.nextDouble(0.05, 0.25), dz * speed,
                            baseSize * (float) rng.nextDouble(0.66, 1.28),
                            particleLife,
                            baseColor,
                            rng);
                }
            }
        }
        wasOnGround = onGround;

        runCooldown = Math.max(0.0F, runCooldown - dt);
        if (triggers.isEnabled(TRIGGER_RUN) && onGround && (player.isSprinting() || horizSpeed > 0.085) && runCooldown <= 0.0F) {
            List<Identifier> activeTextures = resolveActiveTextures();
            if (!activeTextures.isEmpty()) {
                runCooldown = 0.055F;
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                int perStep = Math.max(1, Math.round(count.floatValue() * 0.25F));
                float life = lifetime.floatValue() * 0.85F;
                float baseSize = size.floatValue() * 0.86F;
                Color baseColor = color.get();
                double originX = player.getX();
                double originY = player.getY() + 0.18;
                double originZ = player.getZ();

                for (int i = 0; i < perStep; i++) {
                    runYawCursor = (runYawCursor + GOLDEN_ANGLE) % (Math.PI * 2.0);
                    double angle = runYawCursor + rng.nextDouble(-0.42, 0.42);
                    double spawnRadius = rng.nextDouble(0.05, 0.34);
                    double pitch = rng.nextDouble(-0.48, 0.10);
                    double horiz = Math.cos(pitch);
                    double cos = Math.cos(angle);
                    double sin = Math.sin(angle);
                    double speed = rng.nextDouble(0.45, 1.45);
                    double vx = cos * horiz * speed;
                    double vy = Math.sin(pitch) * speed * 0.45 - rng.nextDouble(0.05, 0.22);
                    double vz = sin * horiz * speed;
                    float particleLife = life * (float) rng.nextDouble(0.72, 1.24);

                    Identifier texId = pickRandomTexture(activeTextures, rng);
                    addParticle(texId,
                            originX + cos * spawnRadius,
                            originY + rng.nextDouble(0.04, 0.38),
                            originZ + sin * spawnRadius,
                            vx, vy, vz,
                            baseSize * (float) rng.nextDouble(0.66, 1.24),
                            particleLife,
                            baseColor,
                            rng);
                }
            }
        }
    }

    private void addParticle(Identifier texId, double px, double py, double pz,
                             double vx, double vy, double vz,
                             float size, float maxLife, Color baseColor, ThreadLocalRandom rng) {
        if (particles.size() >= 220) {
            particles.remove(0);
        }

        double gravityScale = rng.nextDouble(0.85, 1.35);
        float roll = (float) rng.nextDouble(0.0, Math.PI * 2.0);
        float angularVel = (float) rng.nextDouble(1.5, 4.5) * (rng.nextBoolean() ? 1.0F : -1.0F);

        particles.add(new WorldParticle(texId, px, py, pz, vx, vy, vz, gravityScale, size, maxLife, roll, angularVel, baseColor.argb()));
    }

    private List<Identifier> resolveActiveTextures() {
        Set<String> enabled = textures.get();
        if (enabled.isEmpty()) {
            return List.of();
        }
        List<Identifier> resolved = new ArrayList<>(enabled.size());
        for (String name : enabled) {
            Identifier id = resolveTexture(name);
            if (id != null) {
                resolved.add(id);
            }
        }
        return resolved;
    }

    private static Identifier pickRandomTexture(List<Identifier> list, ThreadLocalRandom rng) {
        return list.size() == 1 ? list.get(0) : list.get(rng.nextInt(list.size()));
    }

    private static @Nullable Identifier resolveTexture(String modeName) {
        String file = TEXTURE_FILES.get(modeName);
        if (file == null) {
            return null;
        }
        String key = "particle_" + file.substring(0, file.length() - 4).toLowerCase();
        return Render3DUtils.resolveAssetTexture(key, ASSET_BASE + file);
    }

    private static final class WorldParticle {
        private static final double FLOOR_FRICTION = 0.80;

        private final Identifier texture;
        private double px;
        private double py;
        private double pz;
        private double vx;
        private double vy;
        private double vz;
        private final double gravityScale;
        private final float size;
        private final float maxLife;
        private float roll;
        private float angularVel;
        private final int baseArgb;
        private float age;

        WorldParticle(Identifier texture, double px, double py, double pz,
                      double vx, double vy, double vz, double gravityScale,
                      float size, float maxLife, float roll, float angularVel, int baseArgb) {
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
            this.baseArgb = baseArgb;
        }

        boolean update(@Nullable ClientLevel level, float dt, float motionDt, float gravityForce, float forceMult) {
            age += dt;
            if (age >= maxLife) {
                return false;
            }

            double horizDrag = Math.exp((-1.85 / Math.max(0.10, forceMult)) * motionDt);
            double vertDrag = Math.exp(-1.85 * motionDt);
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

            roll += angularVel * dt;
            return true;
        }

        private static boolean collides(ClientLevel level, double px, double py, double pz, double r) {
            return !level.noBlockCollision(null, new AABB(px - r, py - r, pz - r, px + r, py + r, pz + r));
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
            return size * (0.45F + 0.55F * fadeIn) * (1.0F - progress * 0.25F);
        }

        void renderBackground(Identifier glowTexture, float glowScaleMult, float glowAlphaMult,
                              float skyBrightness, int secondaryArgb) {
            float alpha = currentAlpha() * glowAlphaMult;
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(baseArgb, skyBrightness), alpha);
            int argb2 = GuiTheme.isTwoColorMode()
                    ? ColorMath.multiplyAlpha(secondaryArgb, alpha)
                    : argb1;
            Render3DUtils.drawTexturedBillboard(
                    glowTexture, px, py, pz, currentScale() * glowScaleMult, roll * 0.4F, argb1, argb2, 0.0F, true);
        }

        void renderForeground(float skyBrightness, int secondaryArgb) {
            float alpha = currentAlpha();
            int argb1 = ColorMath.multiplyAlpha(ColorMath.multiplyRgb(baseArgb, skyBrightness), alpha);
            int argb2 = GuiTheme.isTwoColorMode()
                    ? ColorMath.multiplyAlpha(secondaryArgb, alpha)
                    : argb1;
            Render3DUtils.drawTexturedBillboard(texture, px, py, pz, currentScale(), roll, argb1, argb2, 0.0F, true);
        }
    }
}
