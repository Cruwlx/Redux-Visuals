package com.ion.redux.client.render.killeffect;

import com.ion.redux.client.core.event.impl.EventRender3D;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class BlackHoleRenderer {
    private static final Identifier FX_VSH = Identifier.fromNamespaceAndPath("redux", "core/black_hole_fx");
    private static final Identifier VOID_FSH = Identifier.fromNamespaceAndPath("redux", "core/black_hole_void");
    private static final Identifier DISK_FSH = Identifier.fromNamespaceAndPath("redux", "core/black_hole_disk");
    private static final Identifier EXPLOSION_FSH = Identifier.fromNamespaceAndPath("redux", "core/black_hole_explosion");
    private static final Identifier SCORCH_FSH = Identifier.fromNamespaceAndPath("redux", "core/black_hole_scorch");

    private static final Matrix4f TIME_MATRIX = new Matrix4f();
    private static final TextureTransform TIME_TRANSFORM =
            new TextureTransform("redux_black_hole_time", BlackHoleRenderer::updateTimeMatrix);

    private static final BlendFunction ADDITIVE_BLEND = new BlendFunction(
            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
    );

    private static final RenderType VOID_RT = createFxRenderType(
            "redux_bh_void", VOID_FSH, null, false, false, false
    );
    private static final RenderType PHOTON_RING_RT = createFxRenderType(
            "redux_bh_photon_ring", DISK_FSH, "BH_PHOTON_RING", true, false, false
    );
    private static final RenderType DISK_RT = createFxRenderType(
            "redux_bh_disk", DISK_FSH, null, true, false, false
    );
    private static final RenderType FIREBALL_RT = createFxRenderType(
            "redux_bh_fireball", EXPLOSION_FSH, null, true, false, false
    );
    private static final RenderType SHOCKWAVE_RT = createFxRenderType(
            "redux_bh_shockwave", EXPLOSION_FSH, "BH_SHOCKWAVE", true, false, false
    );
    private static final RenderType SMOKE_RT = createFxRenderType(
            "redux_bh_smoke", EXPLOSION_FSH, "BH_SMOKE", false, false, true
    );
    private static final RenderType SCORCH_SOOT_RT = createFxRenderType(
            "redux_bh_scorch_soot", SCORCH_FSH, null, false, false, true
    );
    private static final RenderType SCORCH_CRACKS_RT = createFxRenderType(
            "redux_bh_scorch_cracks", SCORCH_FSH, "BH_SCORCH_CRACKS", true, false, false
    );

    private static final QuadBatch[] SCORCH_SOOT_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final QuadBatch[] SCORCH_CRACKS_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final QuadBatch[] SMOKE_SLOTS = {new QuadBatch(256), new QuadBatch(256)};
    private static final QuadBatch[] VOID_SLOTS = {new QuadBatch(64), new QuadBatch(64)};
    private static final QuadBatch[] DISK_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final QuadBatch[] PHOTON_SLOTS = {new QuadBatch(64), new QuadBatch(64)};
    private static final QuadBatch[] SHOCKWAVE_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final QuadBatch[] FIREBALL_SLOTS = {new QuadBatch(1024), new QuadBatch(1024)};

    private static final Quaternionf SCRATCH_ORIENT = new Quaternionf();
    private static final Vector3f SCRATCH_RIGHT = new Vector3f();
    private static final Vector3f SCRATCH_UP = new Vector3f();

    private static int slot;
    private static @Nullable EventRender3D activeEvent;
    private static double camX;
    private static double camY;
    private static double camZ;
    private static float camRightX, camRightY, camRightZ;
    private static float camUpX, camUpY, camUpZ;

    private static final long EPOCH_NANOS = System.nanoTime();

    private BlackHoleRenderer() {
    }

    private static RenderType createFxRenderType(
            String name,
            Identifier fragShader,
            @Nullable String define,
            boolean additive,
            boolean depthWrite,
            boolean sortOnUpload
    ) {
        RenderPipeline.Builder pipeBuilder = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                .withVertexShader(FX_VSH)
                .withFragmentShader(fragShader)
                .withColorTargetState(new ColorTargetState(additive ? ADDITIVE_BLEND : BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depthWrite))
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if (define != null) {
            pipeBuilder.withShaderDefine(define);
        }
        RenderPipeline pipeline = RenderPipelines.register(pipeBuilder.build());

        RenderPipeline.Builder oitBuilder = RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)
                .withVertexShader(FX_VSH)
                .withFragmentShader(fragShader)
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
        if (additive) {
            oitBuilder.withShaderDefine("OIT_ADDITIVE");
        }
        if (define != null) {
            oitBuilder.withShaderDefine(define);
        }
        OitPipelineSet oitSet = RenderPipelines.register(OitPipelineSet.builder(name, oitBuilder).build());

        var setup = RenderSetup.builder(pipeline)
                .setOitPipelines(oitSet)
                .setTextureTransform(TIME_TRANSFORM);
        if (sortOnUpload) {
            setup.sortOnUpload();
        }
        return RenderType.create(name, setup.createRenderSetup());
    }

    private static Matrix4f updateTimeMatrix() {
        float t = ((System.nanoTime() - EPOCH_NANOS) % 1_000_000_000_000L) / 1.0E9F;
        return TIME_MATRIX.identity().m00(t);
    }

    public static void begin(EventRender3D event) {
        slot = (slot + 1) & 1;
        resetSlot(slot);
        activeEvent = event;
        Vec3 cam = event.cameraPos();
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        SCRATCH_ORIENT.set(event.camera().orientation);
        SCRATCH_RIGHT.set(1.0F, 0.0F, 0.0F).rotate(SCRATCH_ORIENT);
        SCRATCH_UP.set(0.0F, 1.0F, 0.0F).rotate(SCRATCH_ORIENT);
        camRightX = SCRATCH_RIGHT.x;
        camRightY = SCRATCH_RIGHT.y;
        camRightZ = SCRATCH_RIGHT.z;
        camUpX = SCRATCH_UP.x;
        camUpY = SCRATCH_UP.y;
        camUpZ = SCRATCH_UP.z;
    }

    private static void resetSlot(int s) {
        SCORCH_SOOT_SLOTS[s].count = 0;
        SCORCH_CRACKS_SLOTS[s].count = 0;
        SMOKE_SLOTS[s].count = 0;
        VOID_SLOTS[s].count = 0;
        DISK_SLOTS[s].count = 0;
        PHOTON_SLOTS[s].count = 0;
        SHOCKWAVE_SLOTS[s].count = 0;
        FIREBALL_SLOTS[s].count = 0;
    }

    public static void flush(EventRender3D event) {
        flush(event.collector(), event.poseStack(), slot);
    }

    public static void flush(SubmitNodeCollector collector, PoseStack poseStack, int targetSlot) {
        activeEvent = null;
        flushBatch(collector, poseStack, SCORCH_SOOT_SLOTS[targetSlot], SCORCH_SOOT_RT);
        flushBatch(collector, poseStack, SCORCH_CRACKS_SLOTS[targetSlot], SCORCH_CRACKS_RT);
        flushBatch(collector, poseStack, SMOKE_SLOTS[targetSlot], SMOKE_RT);
        flushBatch(collector, poseStack, DISK_SLOTS[targetSlot], DISK_RT);
        flushBatch(collector, poseStack, VOID_SLOTS[targetSlot], VOID_RT);
        flushBatch(collector, poseStack, PHOTON_SLOTS[targetSlot], PHOTON_RING_RT);
        flushBatch(collector, poseStack, SHOCKWAVE_SLOTS[targetSlot], SHOCKWAVE_RT);
        flushBatch(collector, poseStack, FIREBALL_SLOTS[targetSlot], FIREBALL_RT);
    }

    private static void flushBatch(SubmitNodeCollector collector, PoseStack poseStack, QuadBatch batch, RenderType renderType) {
        int count = batch.count;
        if (count == 0) {
            return;
        }
        float[] data = batch.data;
        int[] argb = batch.argb;
        collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
            for (int i = 0; i < count; i++) {
                int d = i * 5;
                int c = argb[i];
                consumer.addVertex(pose, data[d], data[d + 1], data[d + 2])
                        .setUv(data[d + 3], data[d + 4])
                        .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
            }
        });
    }

    public static void drawVoidBillboard(double wx, double wy, double wz, float size, int tintArgb) {
        drawCameraBillboard(VOID_SLOTS[slot], wx, wy, wz, size, 0.0F, tintArgb);
    }

    public static void drawPhotonRingBillboard(double wx, double wy, double wz, float size, float rollRad, int tintArgb) {
        drawCameraBillboard(PHOTON_SLOTS[slot], wx, wy, wz, size, rollRad, tintArgb);
    }

    public static void drawSmokeBillboard(double wx, double wy, double wz, float size, float rollRad, int tintArgb) {
        drawCameraBillboard(SMOKE_SLOTS[slot], wx, wy, wz, size, rollRad, tintArgb);
    }

    private static void drawCameraBillboard(QuadBatch batch, double wx, double wy, double wz,
                                            float size, float rollRad, int argb) {
        if (activeEvent == null || size <= 0.001F || (argb >>> 24) == 0) {
            return;
        }
        float half = size * 0.5F;
        float cos = (float) Math.cos(rollRad);
        float sin = (float) Math.sin(rollRad);
        float rx = (camRightX * cos + camUpX * sin) * half;
        float ry = (camRightY * cos + camUpY * sin) * half;
        float rz = (camRightZ * cos + camUpZ * sin) * half;
        float ux = (camUpX * cos - camRightX * sin) * half;
        float uy = (camUpY * cos - camRightY * sin) * half;
        float uz = (camUpZ * cos - camRightZ * sin) * half;

        float bx = (float) (wx - camX);
        float by = (float) (wy - camY);
        float bz = (float) (wz - camZ);

        batch.addQuad(
                bx - rx + ux, by - ry + uy, bz - rz + uz, -1.0F, -1.0F, argb,
                bx - rx - ux, by - ry - uy, bz - rz - uz, -1.0F, 1.0F, argb,
                bx + rx - ux, by + ry - uy, bz + rz - uz, 1.0F, 1.0F, argb,
                bx + rx + ux, by + ry + uy, bz + rz + uz, 1.0F, -1.0F, argb
        );
    }

    public static void drawTiltedDisk(double cx, double cy, double cz, float radius,
                                      float tiltX, float tiltZ, float spinY, int argb) {
        if (activeEvent == null || radius <= 0.005F || (argb >>> 24) == 0) {
            return;
        }
        float cosX = (float) Math.cos(tiltX), sinX = (float) Math.sin(tiltX);
        float cosZ = (float) Math.cos(tiltZ), sinZ = (float) Math.sin(tiltZ);
        float cosY = (float) Math.cos(spinY), sinY = (float) Math.sin(spinY);

        float axX = cosY * radius, axY = 0.0F, axZ = -sinY * radius;
        float azX = sinY * radius, azY = 0.0F, azZ = cosY * radius;

        float tmpY = axY * cosX - axZ * sinX;
        float tmpZ = axY * sinX + axZ * cosX;
        axY = tmpY;
        axZ = tmpZ;
        tmpY = azY * cosX - azZ * sinX;
        tmpZ = azY * sinX + azZ * cosX;
        azY = tmpY;
        azZ = tmpZ;

        float tmpX = axX * cosZ - axY * sinZ;
        tmpY = axX * sinZ + axY * cosZ;
        axX = tmpX;
        axY = tmpY;
        tmpX = azX * cosZ - azY * sinZ;
        tmpY = azX * sinZ + azY * cosZ;
        azX = tmpX;
        azY = tmpY;

        float bx = (float) (cx - camX);
        float by = (float) (cy - camY);
        float bz = (float) (cz - camZ);

        DISK_SLOTS[slot].addQuad(
                bx - axX - azX, by - axY - azY, bz - axZ - azZ, -1.0F, -1.0F, argb,
                bx + axX - azX, by + axY - azY, bz + axZ - azZ, 1.0F, -1.0F, argb,
                bx + axX + azX, by + axY + azY, bz + axZ + azZ, 1.0F, 1.0F, argb,
                bx - axX + azX, by - axY + azY, bz - axZ + azZ, -1.0F, 1.0F, argb
        );
    }

    public static void drawFireballSphere(double cx, double cy, double cz, float radius,
                                          float timeSec, float turbulence, int argb) {
        if (activeEvent == null || radius <= 0.01F || (argb >>> 24) == 0) {
            return;
        }
        int stacks = 14;
        int slices = 24;
        float bx = (float) (cx - camX);
        float by = (float) (cy - camY);
        float bz = (float) (cz - camZ);

        QuadBatch batch = FIREBALL_SLOTS[slot];
        batch.ensureCapacity(stacks * slices * 4);

        for (int i = 0; i < stacks; i++) {
            float v0 = i / (float) stacks;
            float v1 = (i + 1) / (float) stacks;
            double phi0 = Math.PI * v0;
            double phi1 = Math.PI * v1;
            double sp0 = Math.sin(phi0), cp0 = Math.cos(phi0);
            double sp1 = Math.sin(phi1), cp1 = Math.cos(phi1);

            for (int j = 0; j < slices; j++) {
                float u0 = j / (float) slices;
                float u1 = (j + 1) / (float) slices;
                double th0 = Math.PI * 2.0 * u0;
                double th1 = Math.PI * 2.0 * u1;
                double ct0 = Math.cos(th0), st0 = Math.sin(th0);
                double ct1 = Math.cos(th1), st1 = Math.sin(th1);

                float r00 = displacedRadius(radius, sp0 * ct0, cp0, sp0 * st0, timeSec, turbulence);
                float r10 = displacedRadius(radius, sp1 * ct0, cp1, sp1 * st0, timeSec, turbulence);
                float r11 = displacedRadius(radius, sp1 * ct1, cp1, sp1 * st1, timeSec, turbulence);
                float r01 = displacedRadius(radius, sp0 * ct1, cp0, sp0 * st1, timeSec, turbulence);

                batch.addQuadUnchecked(
                        bx + (float) (r00 * sp0 * ct0), by + (float) (r00 * cp0), bz + (float) (r00 * sp0 * st0), u0, v0, argb,
                        bx + (float) (r10 * sp1 * ct0), by + (float) (r10 * cp1), bz + (float) (r10 * sp1 * st0), u0, v1, argb,
                        bx + (float) (r11 * sp1 * ct1), by + (float) (r11 * cp1), bz + (float) (r11 * sp1 * st1), u1, v1, argb,
                        bx + (float) (r01 * sp0 * ct1), by + (float) (r01 * cp0), bz + (float) (r01 * sp0 * st1), u1, v0, argb
                );
            }
        }
    }

    private static float displacedRadius(float baseR, double nx, double ny, double nz,
                                         float t, float turbulence) {
        double w1 = Math.sin(nx * 3.7 + t * 5.2) * Math.cos(ny * 3.3 - t * 4.1) * Math.sin(nz * 3.9 + t * 3.6);
        double w2 = Math.sin((nx + nz) * 5.5 - t * 7.8) * Math.cos((ny - nx) * 5.1 + t * 6.4);
        return baseR * (1.0F + (float) (w1 * 0.16 + w2 * 0.08) * turbulence);
    }

    public static void drawShockwaveDome(double cx, double groundY, double cz,
                                         float radius, float heightScale, int argb) {
        if (activeEvent == null || radius <= 0.02F || (argb >>> 24) == 0) {
            return;
        }
        int stacks = 10;
        int slices = 32;
        float bx = (float) (cx - camX);
        float by = (float) (groundY - camY);
        float bz = (float) (cz - camZ);

        QuadBatch batch = SHOCKWAVE_SLOTS[slot];
        batch.ensureCapacity(stacks * slices * 4);

        for (int i = 0; i < stacks; i++) {
            float v0 = i / (float) stacks;
            float v1 = (i + 1) / (float) stacks;
            double phi0 = (Math.PI * 0.5) * (1.0 - v0);
            double phi1 = (Math.PI * 0.5) * (1.0 - v1);
            float sp0 = (float) Math.sin(phi0), cp0 = (float) Math.cos(phi0);
            float sp1 = (float) Math.sin(phi1), cp1 = (float) Math.cos(phi1);

            for (int j = 0; j < slices; j++) {
                float u0 = j / (float) slices;
                float u1 = (j + 1) / (float) slices;
                double th0 = Math.PI * 2.0 * u0;
                double th1 = Math.PI * 2.0 * u1;
                float ct0 = (float) Math.cos(th0), st0 = (float) Math.sin(th0);
                float ct1 = (float) Math.cos(th1), st1 = (float) Math.sin(th1);

                batch.addQuadUnchecked(
                        bx + sp0 * ct0 * radius, by + cp0 * radius * heightScale, bz + sp0 * st0 * radius, u0, v0, argb,
                        bx + sp1 * ct0 * radius, by + cp1 * radius * heightScale, bz + sp1 * st0 * radius, u0, v1, argb,
                        bx + sp1 * ct1 * radius, by + cp1 * radius * heightScale, bz + sp1 * st1 * radius, u1, v1, argb,
                        bx + sp0 * ct1 * radius, by + cp0 * radius * heightScale, bz + sp0 * st1 * radius, u1, v0, argb
                );
            }
        }
    }

    public static void drawGroundScorch(double cx, double fallbackY, double cz, float radius,
                                        int sootArgb, int crackArgb, float spinRad) {
        if (activeEvent == null || radius <= 0.05F) {
            return;
        }
        boolean drawSoot = (sootArgb >>> 24) > 0;
        boolean drawCracks = (crackArgb >>> 24) > 0;
        if (!drawSoot && !drawCracks) {
            return;
        }

        Level level = Minecraft.getInstance().level;
        final int grid = 8;
        final int verts = grid + 1;
        float[] px = new float[verts * verts];
        float[] py = new float[verts * verts];
        float[] pz = new float[verts * verts];
        float[] pu = new float[verts * verts];
        float[] pv = new float[verts * verts];
        boolean[] valid = new boolean[verts * verts];

        float cosR = (float) Math.cos(spinRad);
        float sinR = (float) Math.sin(spinRad);
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

        for (int gz = 0; gz < verts; gz++) {
            float lz = (gz / (float) grid) * 2.0F - 1.0F;
            for (int gx = 0; gx < verts; gx++) {
                float lx = (gx / (float) grid) * 2.0F - 1.0F;
                int idx = gz * verts + gx;
                double wx = cx + lx * radius;
                double wz = cz + lz * radius;
                double wy = fallbackY;
                boolean ok = true;

                if (level != null) {
                    Double found = findSurfaceY(level, mpos, wx, fallbackY, wz);
                    if (found != null) {
                        wy = found;
                    } else {
                        ok = false;
                    }
                }
                px[idx] = (float) (wx - camX);
                py[idx] = (float) (wy + 0.022 - camY);
                pz[idx] = (float) (wz - camZ);
                pu[idx] = lx * cosR - lz * sinR;
                pv[idx] = lx * sinR + lz * cosR;
                valid[idx] = ok;
            }
        }

        QuadBatch sootBatch = SCORCH_SOOT_SLOTS[slot];
        QuadBatch crackBatch = SCORCH_CRACKS_SLOTS[slot];
        if (drawSoot) {
            sootBatch.ensureCapacity(grid * grid * 4);
        }
        if (drawCracks) {
            crackBatch.ensureCapacity(grid * grid * 4);
        }

        for (int gz = 0; gz < grid; gz++) {
            for (int gx = 0; gx < grid; gx++) {
                int i00 = gz * verts + gx;
                int i10 = i00 + 1;
                int i01 = i00 + verts;
                int i11 = i01 + 1;
                if (!valid[i00] || !valid[i10] || !valid[i01] || !valid[i11]) {
                    continue;
                }
                float minY = Math.min(Math.min(py[i00], py[i10]), Math.min(py[i01], py[i11]));
                float maxY = Math.max(Math.max(py[i00], py[i10]), Math.max(py[i01], py[i11]));
                if (maxY - minY > 0.65F) {
                    continue;
                }

                if (drawSoot) {
                    sootBatch.addQuadUnchecked(
                            px[i00], py[i00], pz[i00], pu[i00], pv[i00], sootArgb,
                            px[i10], py[i10], pz[i10], pu[i10], pv[i10], sootArgb,
                            px[i11], py[i11], pz[i11], pu[i11], pv[i11], sootArgb,
                            px[i01], py[i01], pz[i01], pu[i01], pv[i01], sootArgb
                    );
                }
                if (drawCracks) {
                    crackBatch.addQuadUnchecked(
                            px[i00], py[i00] + 0.008F, pz[i00], pu[i00], pv[i00], crackArgb,
                            px[i10], py[i10] + 0.008F, pz[i10], pu[i10], pv[i10], crackArgb,
                            px[i11], py[i11] + 0.008F, pz[i11], pu[i11], pv[i11], crackArgb,
                            px[i01], py[i01] + 0.008F, pz[i01], pu[i01], pv[i01], crackArgb
                    );
                }
            }
        }
    }

    public static @Nullable Double findSurfaceY(Level level, BlockPos.MutableBlockPos mpos,
                                                double wx, double refY, double wz) {
        int bx = (int) Math.floor(wx);
        int bz = (int) Math.floor(wz);
        int startY = (int) Math.floor(refY + 0.85);
        int endY = (int) Math.floor(refY - 3.2);
        for (int y = startY; y >= endY; y--) {
            mpos.set(bx, y, bz);
            BlockState state = level.getBlockState(mpos);
            if (state.isAir()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, mpos);
            if (shape.isEmpty()) {
                continue;
            }
            double top = y + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top <= refY + 1.15) {
                return top;
            }
        }
        return null;
    }

    public static void drawVelocityStreak(double x, double y, double z,
                                          double vx, double vy, double vz,
                                          float tailLen, float halfWidth,
                                          int headColor, int tailColor) {
        if (activeEvent == null) {
            return;
        }
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speed < 1.0E-4) {
            return;
        }
        double dx = vx / speed;
        double dy = vy / speed;
        double dz = vz / speed;

        double tx = x - dx * tailLen;
        double ty = y - dy * tailLen;
        double tz = z - dz * tailLen;

        double toCamX = camX - x;
        double toCamY = camY - y;
        double toCamZ = camZ - z;
        double px = dy * toCamZ - dz * toCamY;
        double py = dz * toCamX - dx * toCamZ;
        double pz = dx * toCamY - dy * toCamX;
        double plen = Math.sqrt(px * px + py * py + pz * pz);
        if (plen < 1.0E-5) {
            return;
        }
        double inv = halfWidth / plen;
        px *= inv;
        py *= inv;
        pz *= inv;

        com.ion.redux.client.render.Render3DUtils.drawQuad(
                x - px, y - py, z - pz,
                x + px, y + py, z + pz,
                tx, ty, tz,
                tx, ty, tz,
                headColor, headColor, tailColor, tailColor, true
        );
    }

    private static final class QuadBatch {
        float[] data;
        int[] argb;
        int count;

        QuadBatch(int initialVertices) {
            this.data = new float[initialVertices * 5];
            this.argb = new int[initialVertices];
        }

        void ensureCapacity(int additionalVertices) {
            int required = count + additionalVertices;
            if (required <= argb.length) {
                return;
            }
            int nextCap = Math.max(argb.length << 1, required);
            data = Arrays.copyOf(data, nextCap * 5);
            argb = Arrays.copyOf(argb, nextCap);
        }

        void addQuad(float x0, float y0, float z0, float u0, float v0, int c0,
                     float x1, float y1, float z1, float u1, float v1, int c1,
                     float x2, float y2, float z2, float u2, float v2, int c2,
                     float x3, float y3, float z3, float u3, float v3, int c3) {
            ensureCapacity(4);
            addQuadUnchecked(
                    x0, y0, z0, u0, v0, c0,
                    x1, y1, z1, u1, v1, c1,
                    x2, y2, z2, u2, v2, c2,
                    x3, y3, z3, u3, v3, c3
            );
        }

        void addQuadUnchecked(float x0, float y0, float z0, float u0, float v0, int c0,
                              float x1, float y1, float z1, float u1, float v1, int c1,
                              float x2, float y2, float z2, float u2, float v2, int c2,
                              float x3, float y3, float z3, float u3, float v3, int c3) {
            int idx = count;
            int d = idx * 5;
            data[d] = x0; data[d + 1] = y0; data[d + 2] = z0; data[d + 3] = u0; data[d + 4] = v0;
            data[d + 5] = x1; data[d + 6] = y1; data[d + 7] = z1; data[d + 8] = u1; data[d + 9] = v1;
            data[d + 10] = x2; data[d + 11] = y2; data[d + 12] = z2; data[d + 13] = u2; data[d + 14] = v2;
            data[d + 15] = x3; data[d + 16] = y3; data[d + 17] = z3; data[d + 18] = u3; data[d + 19] = v3;
            argb[idx] = c0;
            argb[idx + 1] = c1;
            argb[idx + 2] = c2;
            argb[idx + 3] = c3;
            count = idx + 4;
        }
    }
}
