package com.ion.redux.client.render.weather;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/**
 * World-locked toroidal snow deformation field (256x256 over 48x48 blocks).
 * R = depression depth, G = pushed-up snow rim ridge, B = packed ice/compression, A = 255.
 */
public final class SnowTrackField {
    public static final int SIZE = 256;
    public static final float WORLD_SPAN = 48.0F;
    public static final float TEXELS_PER_BLOCK = SIZE / WORLD_SPAN;
    public static final float TEXEL_UV_STEP = 1.0F / SIZE;
    private static final int HALF_SIZE = SIZE / 2;

    private static final float ENTITY_RANGE_SQ = 24.0F * 24.0F;
    private static final long MIN_UPLOAD_INTERVAL_NANOS = 16_000_000L; // ~60 Hz upload cap
    private static final float PRESS_RATE_DEPTH = 9.5F;   // ~0.28s smooth sinking curve
    private static final float PRESS_RATE_RIM = 12.0F;    // raised snow collar blooms smoothly with weight
    private static final float PRESS_RATE_PACK = 7.0F;    // icy sheen settles slightly behind depth
    private static final float REFILL_PER_SEC_DEPTH = 0.022F; // ~45s full natural snowfall refill
    private static final float REFILL_PER_SEC_RIM = 0.026F;
    private static final float REFILL_PER_SEC_PACK = 0.018F;

    // Displayed (smoothly animated) deformation field uploaded to GPU
    private final float[] depth = new float[SIZE * SIZE];
    private final float[] rim = new float[SIZE * SIZE];
    private final float[] pack = new float[SIZE * SIZE];

    // Target deformation field written immediately by footsteps and slowly refilled by snowfall
    private final float[] targetDepth = new float[SIZE * SIZE];
    private final float[] targetRim = new float[SIZE * SIZE];
    private final float[] targetPack = new float[SIZE * SIZE];

    private boolean hasPendingAnim;

    private final Int2ObjectOpenHashMap<EntityTrack> entityTracks = new Int2ObjectOpenHashMap<>();

    private @Nullable DynamicTexture texture;
    private @Nullable NativeImage image;
    private @Nullable ClientLevel lastLevel;

    private boolean initialized;
    private boolean dirty;
    private int centerCellX;
    private int centerCellZ;
    private long lastUploadNanos;
    private float refillAccumSec;

    // Player stride state
    private boolean hasPlayerPos;
    private double lastPlayerX;
    private double lastPlayerY;
    private double lastPlayerZ;
    private boolean wasPlayerOnGround;
    private float playerStrideDist;
    private boolean playerLeftFoot;
    private float lastPlayerYaw;

    private int frameStamp;

    public void reset() {
        java.util.Arrays.fill(depth, 0.0F);
        java.util.Arrays.fill(rim, 0.0F);
        java.util.Arrays.fill(pack, 0.0F);
        java.util.Arrays.fill(targetDepth, 0.0F);
        java.util.Arrays.fill(targetRim, 0.0F);
        java.util.Arrays.fill(targetPack, 0.0F);
        entityTracks.clear();
        initialized = false;
        hasPlayerPos = false;
        hasPendingAnim = false;
        dirty = true;
    }

    public void update(double camX, double camZ, float dt, boolean active) {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        if (level != lastLevel) {
            lastLevel = level;
            reset();
        }

        ensureTexture();

        int newCellX = Mth.floor(camX * TEXELS_PER_BLOCK);
        int newCellZ = Mth.floor(camZ * TEXELS_PER_BLOCK);
        if (!initialized) {
            centerCellX = newCellX;
            centerCellZ = newCellZ;
            initialized = true;
            dirty = true;
        } else {
            scrollToroidal(newCellX, newCellZ);
        }

        // Gradual snowfall refill so tracks soften naturally over time
        refillAccumSec += dt;
        if (refillAccumSec >= 0.25F) {
            float step = refillAccumSec;
            refillAccumSec = 0.0F;
            refillSnow(step);
        }

        frameStamp++;
        LocalPlayer player = mc.player;
        if (player != null) {
            updatePlayerTracks(level, player);
        }
        updateEntityTracks(level, camX, camZ);

        // Smoothly press new footprints down into the snow (and gently settle refilling tracks)
        if (hasPendingAnim) {
            animateTracks(dt);
        }

        long now = System.nanoTime();
        if (dirty && (now - lastUploadNanos >= MIN_UPLOAD_INTERVAL_NANOS)) {
            uploadTexture();
            lastUploadNanos = now;
            dirty = false;
        }
    }

    private void scrollToroidal(int newCellX, int newCellZ) {
        int dx = newCellX - centerCellX;
        int dz = newCellZ - centerCellZ;
        if (dx == 0 && dz == 0) {
            return;
        }

        if (Math.abs(dx) >= SIZE || Math.abs(dz) >= SIZE) {
            java.util.Arrays.fill(depth, 0.0F);
            java.util.Arrays.fill(rim, 0.0F);
            java.util.Arrays.fill(pack, 0.0F);
            java.util.Arrays.fill(targetDepth, 0.0F);
            java.util.Arrays.fill(targetRim, 0.0F);
            java.util.Arrays.fill(targetPack, 0.0F);
            hasPendingAnim = false;
            centerCellX = newCellX;
            centerCellZ = newCellZ;
            dirty = true;
            return;
        }

        // Clear newly entered X columns on the leading edge so old tracks never wrap into view
        if (dx > 0) {
            int start = centerCellX + HALF_SIZE;
            for (int i = 0; i < dx; i++) {
                int cx = Math.floorMod(start + i, SIZE);
                for (int z = 0; z < SIZE; z++) {
                    int idx = z * SIZE + cx;
                    clearCell(idx);
                }
            }
        } else if (dx < 0) {
            int start = centerCellX - HALF_SIZE - 1;
            for (int i = 0; i < -dx; i++) {
                int cx = Math.floorMod(start - i, SIZE);
                for (int z = 0; z < SIZE; z++) {
                    int idx = z * SIZE + cx;
                    clearCell(idx);
                }
            }
        }

        // Clear newly entered Z rows on the leading edge
        if (dz > 0) {
            int start = centerCellZ + HALF_SIZE;
            for (int i = 0; i < dz; i++) {
                int cz = Math.floorMod(start + i, SIZE);
                int row = cz * SIZE;
                for (int x = 0; x < SIZE; x++) {
                    clearCell(row + x);
                }
            }
        } else if (dz < 0) {
            int start = centerCellZ - HALF_SIZE - 1;
            for (int i = 0; i < -dz; i++) {
                int cz = Math.floorMod(start - i, SIZE);
                int row = cz * SIZE;
                for (int x = 0; x < SIZE; x++) {
                    clearCell(row + x);
                }
            }
        }

        centerCellX = newCellX;
        centerCellZ = newCellZ;
        dirty = true;
    }

    private void clearCell(int idx) {
        depth[idx] = 0.0F;
        rim[idx] = 0.0F;
        pack[idx] = 0.0F;
        targetDepth[idx] = 0.0F;
        targetRim[idx] = 0.0F;
        targetPack[idx] = 0.0F;
    }

    private void animateTracks(float dt) {
        float kDepth = 1.0F - (float) Math.exp(-PRESS_RATE_DEPTH * dt);
        float kRim = 1.0F - (float) Math.exp(-PRESS_RATE_RIM * dt);
        float kPack = 1.0F - (float) Math.exp(-PRESS_RATE_PACK * dt);
        boolean stillMoving = false;
        boolean changed = false;
        int len = SIZE * SIZE;

        for (int i = 0; i < len; i++) {
            float td = targetDepth[i];
            float d = depth[i];
            float diffD = td - d;
            if (Math.abs(diffD) > 0.002F) {
                if (diffD > 0.0F) {
                    depth[i] = d + diffD * kDepth;
                    stillMoving = true;
                } else {
                    // Refilling tracks gently follow target down
                    depth[i] = td;
                }
                changed = true;
            } else if (diffD != 0.0F) {
                depth[i] = td;
                changed = true;
            }

            float tr = targetRim[i];
            float r = rim[i];
            float diffR = tr - r;
            if (Math.abs(diffR) > 0.002F) {
                if (diffR > 0.0F) {
                    rim[i] = r + diffR * kRim;
                    stillMoving = true;
                } else {
                    rim[i] = tr;
                }
                changed = true;
            } else if (diffR != 0.0F) {
                rim[i] = tr;
                changed = true;
            }

            float tp = targetPack[i];
            float p = pack[i];
            float diffP = tp - p;
            if (Math.abs(diffP) > 0.002F) {
                if (diffP > 0.0F) {
                    pack[i] = p + diffP * kPack;
                    stillMoving = true;
                } else {
                    pack[i] = tp;
                }
                changed = true;
            } else if (diffP != 0.0F) {
                pack[i] = tp;
                changed = true;
            }
        }

        hasPendingAnim = stillMoving;
        if (changed) {
            dirty = true;
        }
    }

    private void refillSnow(float dt) {
        float dDec = REFILL_PER_SEC_DEPTH * dt;
        float rDec = REFILL_PER_SEC_RIM * dt;
        float pDec = REFILL_PER_SEC_PACK * dt;
        boolean changed = false;
        int len = SIZE * SIZE;
        for (int i = 0; i < len; i++) {
            float td = targetDepth[i];
            float tr = targetRim[i];
            float tp = targetPack[i];
            if (td > 0.001F || tr > 0.001F || tp > 0.001F) {
                td = Math.max(0.0F, td - dDec);
                tr = Math.max(0.0F, tr - rDec);
                tp = Math.max(0.0F, tp - pDec);
                targetDepth[i] = td;
                targetRim[i] = tr;
                targetPack[i] = tp;
                if (depth[i] > td) {
                    depth[i] = td;
                }
                if (rim[i] > tr) {
                    rim[i] = tr;
                }
                if (pack[i] > tp) {
                    pack[i] = tp;
                }
                changed = true;
            }
        }
        if (changed) {
            dirty = true;
        }
    }

    private void updatePlayerTracks(ClientLevel level, LocalPlayer player) {
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        boolean onGround = player.onGround();

        if (!hasPlayerPos) {
            hasPlayerPos = true;
            lastPlayerX = px;
            lastPlayerY = py;
            lastPlayerZ = pz;
            wasPlayerOnGround = onGround;
            lastPlayerYaw = player.getYRot() * Mth.DEG_TO_RAD;
            if (onGround && isSkyExposed(level, px, py, pz)) {
                stampFootPair(px, pz, lastPlayerYaw, 0.21F, 0.34F, 0.16F, 0.72F, 0.65F, 0.55F);
            }
            return;
        }

        double dx = px - lastPlayerX;
        double dz = pz - lastPlayerZ;
        double dy = py - lastPlayerY;
        double distXZ = Math.sqrt(dx * dx + dz * dz);

        // Teleport guard
        if (distXZ > 5.0 || Math.abs(dy) > 5.0) {
            lastPlayerX = px;
            lastPlayerY = py;
            lastPlayerZ = pz;
            wasPlayerOnGround = onGround;
            return;
        }

        float moveYaw = distXZ > 0.008 ? (float) Math.atan2(-dx, dz) : player.getYRot() * Mth.DEG_TO_RAD;
        lastPlayerYaw = moveYaw;

        boolean sprinting = player.isSprinting();
        boolean crouching = player.isCrouching();
        boolean exposed = isSkyExposed(level, px, py, pz);

        // Landing impact crater in deep snow!
        if (!wasPlayerOnGround && onGround && exposed) {
            float fallAmt = Math.clamp((float) (-dy * 0.8 + 0.65), 0.65F, 1.35F);
            stampImpact(px, pz, 0.58F + fallAmt * 0.18F, Math.min(1.0F, 0.92F * fallAmt), Math.min(1.0F, 0.96F * fallAmt));
            playerStrideDist = 0.0F;
        } else if (wasPlayerOnGround && !onGround && exposed) {
            // Jump push-off double-print
            stampFootPair(lastPlayerX, lastPlayerZ, moveYaw, 0.20F, 0.38F, 0.18F, 0.92F, 0.88F, 0.78F);
        } else if (onGround && exposed) {
            // Alternating left/right boot prints
            playerStrideDist += (float) distXZ;
            float strideLen = crouching ? 0.42F : (sprinting ? 0.70F : 0.54F);
            if (playerStrideDist >= strideLen) {
                float stepYaw = moveYaw;
                float side = playerLeftFoot ? -0.19F : 0.19F;
                playerLeftFoot = !playerLeftFoot;

                float fwdX = (float) -Math.sin(stepYaw);
                float fwdZ = (float) Math.cos(stepYaw);
                float rightX = fwdZ;
                float rightZ = -fwdX;

                float halfLen = sprinting ? 0.38F : 0.32F;
                float halfWidth = sprinting ? 0.175F : 0.155F;
                float dStr = crouching ? 0.58F : (sprinting ? 0.96F : 0.80F);
                float rStr = crouching ? 0.48F : (sprinting ? 0.92F : 0.72F);
                float pStr = crouching ? 0.45F : (sprinting ? 0.88F : 0.68F);

                // Stamp along travel line in case frame skipped
                double fx = px + rightX * side;
                double fz = pz + rightZ * side;
                stampBootPrint(fx, fz, stepYaw, halfLen, halfWidth, dStr, rStr, pStr);
                if (sprinting && distXZ > 0.18) {
                    // Slight rear snow-kick drag behind sprint step
                    stampBootPrint(fx - fwdX * 0.22, fz - fwdZ * 0.22, stepYaw, 0.22F, 0.14F, 0.48F, 0.62F, 0.35F);
                }
                playerStrideDist %= strideLen;
            }
        }

        lastPlayerX = px;
        lastPlayerY = py;
        lastPlayerZ = pz;
        wasPlayerOnGround = onGround;
    }

    private void updateEntityTracks(ClientLevel level, double camX, double camZ) {
        LocalPlayer self = Minecraft.getInstance().player;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == self) {
                continue;
            }
            double ex = living.getX();
            double ez = living.getZ();
            double dxCam = ex - camX;
            double dzCam = ez - camZ;
            if (dxCam * dxCam + dzCam * dzCam > ENTITY_RANGE_SQ) {
                continue;
            }

            int id = living.getId();
            EntityTrack track = entityTracks.get(id);
            boolean onGround = living.onGround();
            if (track == null) {
                track = new EntityTrack(ex, ez, onGround, frameStamp);
                entityTracks.put(id, track);
                continue;
            }
            track.lastSeenFrame = frameStamp;

            double dx = ex - track.x;
            double dz = ez - track.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 4.0 && onGround && isSkyExposed(level, ex, living.getY(), ez)) {
                track.stride += (float) dist;
                float bbW = Math.max(0.35F, Math.min(2.0F, living.getBbWidth()));
                float stepLen = Math.max(0.42F, bbW * 0.85F);
                if (!track.wasOnGround || track.stride >= stepLen) {
                    float yaw = dist > 0.01 ? (float) Math.atan2(-dx, dz) : living.getYRot() * Mth.DEG_TO_RAD;
                    float fwdX = (float) -Math.sin(yaw);
                    float fwdZ = (float) Math.cos(yaw);
                    float side = (track.left ? -1.0F : 1.0F) * bbW * 0.28F;
                    track.left = !track.left;
                    float size = Math.max(0.14F, bbW * 0.28F);
                    stampBootPrint(ex + fwdZ * side, ez - fwdX * side, yaw, size * 1.45F, size * 0.88F, 0.72F, 0.62F, 0.58F);
                    track.stride = 0.0F;
                }
            }
            track.x = ex;
            track.z = ez;
            track.wasOnGround = onGround;
        }

        // Prune stale entities every ~120 frames
        if ((frameStamp & 127) == 0 && !entityTracks.isEmpty()) {
            ObjectIterator<Int2ObjectMap.Entry<EntityTrack>> it = entityTracks.int2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                if (frameStamp - it.next().getValue().lastSeenFrame > 180) {
                    it.remove();
                }
            }
        }
    }

    private void stampFootPair(
            double x,
            double z,
            float yaw,
            float halfSpread,
            float halfLen,
            float halfWidth,
            float dStr,
            float rStr,
            float pStr
    ) {
        float fwdX = (float) -Math.sin(yaw);
        float fwdZ = (float) Math.cos(yaw);
        float rightX = fwdZ;
        float rightZ = -fwdX;
        stampBootPrint(x - rightX * halfSpread, z - rightZ * halfSpread, yaw, halfLen, halfWidth, dStr, rStr, pStr);
        stampBootPrint(x + rightX * halfSpread, z + rightZ * halfSpread, yaw, halfLen, halfWidth, dStr, rStr, pStr);
    }

    private void stampBootPrint(
            double wx,
            double wz,
            float yaw,
            float halfLen,
            float halfWidth,
            float dStr,
            float rStr,
            float pStr
    ) {
        float cos = (float) Math.cos(yaw);
        float sin = (float) Math.sin(yaw);
        float padRadius = Math.max(halfLen, halfWidth) * 1.85F;
        int minX = Mth.floor((wx - padRadius) * TEXELS_PER_BLOCK);
        int maxX = Mth.ceil((wx + padRadius) * TEXELS_PER_BLOCK);
        int minZ = Mth.floor((wz - padRadius) * TEXELS_PER_BLOCK);
        int maxZ = Mth.ceil((wz + padRadius) * TEXELS_PER_BLOCK);

        for (int cz = minZ; cz <= maxZ; cz++) {
            float tz = (cz + 0.5F) / TEXELS_PER_BLOCK - (float) wz;
            int wrapZ = Math.floorMod(cz, SIZE);
            int row = wrapZ * SIZE;
            for (int cx = minX; cx <= maxX; cx++) {
                float tx = (cx + 0.5F) / TEXELS_PER_BLOCK - (float) wx;
                // Rotate into boot-local space (lx = right, lz = forward)
                float lx = tx * cos + tz * sin;
                float lz = -tx * sin + tz * cos;

                // Subtle anatomical sole shape: slightly narrower arch, rounded heel & toe
                float arch = 1.0F - 0.16F * (float) Math.exp(-Math.pow(lz / (halfLen * 0.45F), 2.0));
                float nx = lx / (halfWidth * arch);
                float nz = lz / halfLen;
                float dist = (float) Math.sqrt(nx * nx + nz * nz);

                if (dist > 1.85F) {
                    continue;
                }

                int idx = row + Math.floorMod(cx, SIZE);
                if (dist <= 1.05F) {
                    float inner = 1.0F - Mth.clamp((dist - 0.58F) / 0.47F, 0.0F, 1.0F);
                    inner = inner * inner * (3.0F - 2.0F * inner);
                    targetDepth[idx] = Math.max(targetDepth[idx], inner * dStr);
                    targetPack[idx] = Math.max(targetPack[idx], inner * pStr);
                    // Slightly crush any existing rim inside the fresh boot hollow
                    targetRim[idx] *= (1.0F - inner * 0.72F);
                }

                // Raised displaced snow collar ringing the boot edge
                float rimDiff = (dist - 1.18F) / 0.38F;
                float rimAdd = (float) Math.exp(-(rimDiff * rimDiff)) * rStr;
                if (rimAdd > 0.02F) {
                    targetRim[idx] = Math.min(1.0F, Math.max(targetRim[idx], rimAdd * (1.0F - targetDepth[idx] * 0.45F)));
                }
            }
        }
        hasPendingAnim = true;
    }

    private void stampImpact(double wx, double wz, float radius, float dStr, float rStr) {
        float pad = radius * 1.75F;
        int minX = Mth.floor((wx - pad) * TEXELS_PER_BLOCK);
        int maxX = Mth.ceil((wx + pad) * TEXELS_PER_BLOCK);
        int minZ = Mth.floor((wz - pad) * TEXELS_PER_BLOCK);
        int maxZ = Mth.ceil((wz + pad) * TEXELS_PER_BLOCK);

        for (int cz = minZ; cz <= maxZ; cz++) {
            float tz = (cz + 0.5F) / TEXELS_PER_BLOCK - (float) wz;
            int row = Math.floorMod(cz, SIZE) * SIZE;
            for (int cx = minX; cx <= maxX; cx++) {
                float tx = (cx + 0.5F) / TEXELS_PER_BLOCK - (float) wx;
                float dist = (float) Math.sqrt(tx * tx + tz * tz) / radius;
                if (dist > 1.75F) {
                    continue;
                }
                int idx = row + Math.floorMod(cx, SIZE);
                if (dist <= 1.0F) {
                    float inner = 1.0F - dist * dist;
                    targetDepth[idx] = Math.max(targetDepth[idx], inner * dStr);
                    targetPack[idx] = Math.max(targetPack[idx], inner * dStr * 0.85F);
                    targetRim[idx] *= (1.0F - inner * 0.78F);
                }
                float rimDiff = (dist - 1.16F) / 0.32F;
                float rimAdd = (float) Math.exp(-(rimDiff * rimDiff)) * rStr;
                if (rimAdd > 0.02F) {
                    targetRim[idx] = Math.min(1.0F, Math.max(targetRim[idx], rimAdd * (1.0F - targetDepth[idx] * 0.4F)));
                }
            }
        }
        hasPendingAnim = true;
    }

    private static boolean isSkyExposed(ClientLevel level, double x, double y, double z) {
        int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
        // Allow footprint stamping under trees, eaves, and overhangs where partial wind-blown snow drifts
        return y >= topY - 7.5;
    }

    private void ensureTexture() {
        if (texture == null || image == null) {
            image = new NativeImage(SIZE, SIZE, false);
            texture = new DynamicTexture(() -> "redux_snow_tracks", image);
        }
    }

    private void uploadTexture() {
        NativeImage img = image;
        DynamicTexture tex = texture;
        if (img == null || tex == null) {
            return;
        }
        for (int z = 0; z < SIZE; z++) {
            int row = z * SIZE;
            for (int x = 0; x < SIZE; x++) {
                int idx = row + x;
                int r = Math.min(255, Math.max(0, (int) (depth[idx] * 255.0F + 0.5F)));
                int g = Math.min(255, Math.max(0, (int) (rim[idx] * 255.0F + 0.5F)));
                int b = Math.min(255, Math.max(0, (int) (pack[idx] * 255.0F + 0.5F)));
                img.setPixel(x, z, (255 << 24) | (r << 16) | (g << 8) | b);
            }
        }
        tex.upload();
    }

    public @Nullable GpuTextureView textureView() {
        return texture != null ? texture.getTextureView() : null;
    }

    public boolean isReady() {
        return initialized && texture != null;
    }

    public void close() {
        entityTracks.clear();
        initialized = false;
        hasPlayerPos = false;
        lastLevel = null;
        if (texture != null) {
            texture.close();
            texture = null;
        }
        if (image != null) {
            image.close();
            image = null;
        }
    }

    private static final class EntityTrack {
        double x;
        double z;
        boolean wasOnGround;
        float stride;
        boolean left;
        int lastSeenFrame;

        EntityTrack(double x, double z, boolean wasOnGround, int frame) {
            this.x = x;
            this.z = z;
            this.wasOnGround = wasOnGround;
            this.lastSeenFrame = frame;
        }
    }
}
