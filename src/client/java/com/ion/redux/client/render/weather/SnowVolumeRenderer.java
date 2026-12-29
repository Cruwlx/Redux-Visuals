package com.ion.redux.client.render.weather;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * Generates and renders real 3D rounded snow caps physically rising ABOVE blocks,
 * with smooth connected drifts, overhanging rounded skirts, partial under-block snow,
 * and vertex-displaced footprints from SnowTrackField.
 */
public final class SnowVolumeRenderer {
    private static final int RADIUS = 19;
    private static final int SCAN_BELOW = 48;
    private static final int SCAN_ABOVE = 18;
    private static final int REBUILD_MOVE_DIST = 3;
    private static final long REBUILD_INTERVAL_NANOS = 1_100_000_000L;
    private static final int MAX_QUADS = 42_000;
    private static final float SKIRT_BULGE = 0.055F;
    private static final float SAME_TOP_EPS = 0.04F;

    private static final Identifier SNOW_VOL_SHADER = Identifier.fromNamespaceAndPath("redux", "core/weather_snow_volume");
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f MODEL_OFFSET = new Vector3f();

    private static @Nullable RenderPipeline pipeline;

    private static @Nullable GpuBuffer vertexBuffer;
    private static int indexCount;
    private static int meshOriginX = Integer.MIN_VALUE;
    private static int meshOriginY = Integer.MIN_VALUE;
    private static int meshOriginZ = Integer.MIN_VALUE;
    private static long lastRebuildNanos;
    private static @Nullable ClientLevel lastLevel;

    private static final BlockPos.MutableBlockPos SCRATCH_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos SCRATCH_ABOVE = new BlockPos.MutableBlockPos();
    private static final Long2FloatOpenHashMap SNOW_TOPS = new Long2FloatOpenHashMap(4096);
    private static final Long2FloatOpenHashMap SNOW_COVER = new Long2FloatOpenHashMap(4096);

    static {
        SNOW_TOPS.defaultReturnValue(Float.NaN);
        SNOW_COVER.defaultReturnValue(0.0F);
    }

    private SnowVolumeRenderer() {
    }

    private static RenderPipeline ensurePipeline(BindGroupLayout weatherUniformLayout) {
        if (pipeline != null) {
            return pipeline;
        }
        pipeline = RenderPipelines.register(
                RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/weather_snow_volume"))
                        .withVertexShader(SNOW_VOL_SHADER)
                        .withFragmentShader(SNOW_VOL_SHADER)
                        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                        .withBindGroupLayout(weatherUniformLayout)
                        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                        .withPrimitiveTopology(PrimitiveTopology.QUADS)
                        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
                        .withColorTargetState(ColorTargetState.DEFAULT)
                        .withCull(false)
                        .build()
        );
        return pipeline;
    }

    public static boolean render(
            RenderTarget mainTarget,
            CameraRenderState camera,
            BindGroupLayout weatherUniformLayout,
            GpuBuffer ubo,
            @Nullable GpuTextureView trackView,
            boolean hasTracks
    ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || camera.pos == null || !hasTracks || trackView == null) {
            return false;
        }

        Vec3 camPos = camera.pos;
        int bx = Mth.floor(camPos.x);
        int by = Mth.floor(camPos.y);
        int bz = Mth.floor(camPos.z);

        long now = System.nanoTime();
        boolean needRebuild = vertexBuffer == null
                || level != lastLevel
                || Math.abs(bx - meshOriginX) >= REBUILD_MOVE_DIST
                || Math.abs(bz - meshOriginZ) >= REBUILD_MOVE_DIST
                || Math.abs(by - meshOriginY) >= 8
                || (now - lastRebuildNanos >= REBUILD_INTERVAL_NANOS);

        if (needRebuild) {
            rebuildMesh(level, bx, by, bz);
            lastLevel = level;
            lastRebuildNanos = now;
        }

        GpuBuffer vbo = vertexBuffer;
        if (vbo == null || indexCount <= 0) {
            return false;
        }

        RenderPipeline pipe = ensurePipeline(weatherUniformLayout);
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(indexCount);
        GpuSampler repeatLinear = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);

        MODEL_OFFSET.set(
                (float) (meshOriginX - camPos.x),
                (float) (meshOriginY - camPos.y),
                (float) (meshOriginZ - camPos.z)
        );
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(camera.viewRotationMatrix, ONE_COLOR, MODEL_OFFSET, IDENTITY_MAT);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WeatherSnowVolume",
                mainTarget.getColorTextureView(),
                Optional.empty(),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipe));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("WeatherUniforms", ubo);
            pass.setUniform("Sampler0", trackView, repeatLinear);
            pass.setVertexBuffer(0, vbo.slice());
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            pass.drawIndexed(indexCount, 1, 0, 0, 0);
        }
        return true;
    }

    private static void rebuildMesh(ClientLevel level, int originX, int originY, int originZ) {
        meshOriginX = originX;
        meshOriginY = originY;
        meshOriginZ = originZ;

        SNOW_TOPS.clear();
        SNOW_COVER.clear();

        int minY = Math.max(level.getMinY(), originY - SCAN_BELOW);
        int maxY = Math.min(level.getMaxY() - 1, originY + SCAN_ABOVE);

        // Pass 1: Collect eligible upward-facing surfaces (including partial wind-blown drifts under overhangs/trees!)
        for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            int wz = originZ + dz;
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                int wx = originX + dx;
                if (dx * dx + dz * dz > (RADIUS + 1) * (RADIUS + 1)) {
                    continue;
                }
                int topSkyY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz);
                boolean foundSolidGround = false;
                for (int wy = maxY; wy >= minY; wy--) {
                    int belowRoof = topSkyY - (wy + 1);
                    if (belowRoof > 8) {
                        break;
                    }
                    SCRATCH_POS.set(wx, wy, wz);
                    BlockState state = level.getBlockState(SCRATCH_POS);
                    if (state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.ICE)) {
                        continue;
                    }
                    boolean isLeaves = state.is(BlockTags.LEAVES);
                    if (!isLeaves && !state.isFaceSturdy(level, SCRATCH_POS, Direction.UP)) {
                        continue;
                    }

                    SCRATCH_ABOVE.set(wx, wy + 1, wz);
                    BlockState above = level.getBlockState(SCRATCH_ABOVE);
                    if (!above.getFluidState().isEmpty() || above.canOcclude() || above.is(BlockTags.LEAVES)) {
                        continue;
                    }

                    float coverage = computeCoverage(wx, wz, belowRoof, isLeaves);
                    if (coverage <= 0.08F) {
                        continue;
                    }

                    VoxelShape shape = state.getShape(level, SCRATCH_POS);
                    double maxShapeY = shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y);
                    if (maxShapeY < 0.25) {
                        continue;
                    }
                    float topY = (float) (wy + Math.min(1.0, maxShapeY));
                    long key = BlockPos.asLong(wx, wy, wz);
                    SNOW_TOPS.put(key, topY);
                    SNOW_COVER.put(key, coverage);
                    if (!isLeaves && !foundSolidGround) {
                        foundSolidGround = true;
                        break;
                    }
                }
            }
        }

        if (SNOW_TOPS.isEmpty()) {
            releaseBuffer();
            indexCount = 0;
            return;
        }

        // Pass 2: Build 2x2 smooth dome top + plump rounded overhanging skirts on exposed edges
        int vertexSize = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
        int maxVerts = MAX_QUADS * 4;
        int quadCount = 0;

        try (ByteBufferBuilder allocator = ByteBufferBuilder.exactlySized(maxVerts * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

            var it = SNOW_TOPS.long2FloatEntrySet().fastIterator();
            while (it.hasNext() && quadCount + 12 <= MAX_QUADS) {
                var entry = it.next();
                long key = entry.getLongKey();
                float topY = entry.getFloatValue();
                float cov = SNOW_COVER.get(key);

                int wx = BlockPos.getX(key);
                int wy = BlockPos.getY(key);
                int wz = BlockPos.getZ(key);

                boolean connNegX = hasNeighborTop(wx - 1, wy, wz, topY);
                boolean connPosX = hasNeighborTop(wx + 1, wy, wz, topY);
                boolean connNegZ = hasNeighborTop(wx, wy, wz - 1, topY);
                boolean connPosZ = hasNeighborTop(wx, wy, wz + 1, topY);

                float lx0 = wx - originX;
                float lz0 = wz - originZ;
                float ly = topY - originY;

                // Shared watertight vertex roundness & coverage (identical for ALL blocks meeting at each corner/edge!)
                float r00 = cornerRoundAt(wx, wy, wz, topY);
                float r20 = cornerRoundAt(wx + 1, wy, wz, topY);
                float r02 = cornerRoundAt(wx, wy, wz + 1, topY);
                float r22 = cornerRoundAt(wx + 1, wy, wz + 1, topY);

                float r10 = edgeRoundAt(wx, wy, wz, wx, wz - 1, topY);
                float r01 = edgeRoundAt(wx, wy, wz, wx - 1, wz, topY);
                float r21 = edgeRoundAt(wx, wy, wz, wx + 1, wz, topY);
                float r12 = edgeRoundAt(wx, wy, wz, wx, wz + 1, topY);
                float r11 = 1.0F;

                int c00 = covToByte(cornerCoverageAt(wx, wy, wz, topY));
                int c20 = covToByte(cornerCoverageAt(wx + 1, wy, wz, topY));
                int c02 = covToByte(cornerCoverageAt(wx, wy, wz + 1, topY));
                int c22 = covToByte(cornerCoverageAt(wx + 1, wy, wz + 1, topY));

                int c10 = covToByte(edgeCoverageAt(wx, wy, wz, wx, wz - 1, topY, cov));
                int c01 = covToByte(edgeCoverageAt(wx, wy, wz, wx - 1, wz, topY, cov));
                int c21 = covToByte(edgeCoverageAt(wx, wy, wz, wx + 1, wz, topY, cov));
                int c12 = covToByte(edgeCoverageAt(wx, wy, wz, wx, wz + 1, topY, cov));
                int c11 = covToByte(cov);

                float[][] rx = {
                        {r00, r10, r20},
                        {r01, r11, r21},
                        {r02, r12, r22}
                };
                int[][] cx = {
                        {c00, c10, c20},
                        {c01, c11, c21},
                        {c02, c12, c22}
                };
                float[] off = {0.0F, 0.5F, 1.0F};

                // Top 2x2 subdivided rounded snow blanket (100% watertight across all corners & inner L-junctions!)
                for (int gz = 0; gz < 2; gz++) {
                    for (int gx = 0; gx < 2; gx++) {
                        float x0 = lx0 + off[gx];
                        float x1 = lx0 + off[gx + 1];
                        float z0 = lz0 + off[gz];
                        float z1 = lz0 + off[gz + 1];

                        emitVert(builder, x0, ly, z0, x0, z0, rx[gz][gx], cx[gz][gx], 0);
                        emitVert(builder, x0, ly, z1, x0, z1, rx[gz + 1][gx], cx[gz + 1][gx], 0);
                        emitVert(builder, x1, ly, z1, x1, z1, rx[gz + 1][gx + 1], cx[gz + 1][gx + 1], 0);
                        emitVert(builder, x1, ly, z0, x1, z0, rx[gz][gx + 1], cx[gz][gx + 1], 0);
                        quadCount++;
                    }
                }

                // Rounded overhanging outer skirts (split at midpoint so edge welds watertight with 2x2 top!)
                if (!connNegX) {
                    emitSkirt(builder, lx0, ly, lz0 + 1.0F, lx0, ly, lz0 + 0.5F, -SKIRT_BULGE, 0.0F, r02, r01, c02, c01);
                    emitSkirt(builder, lx0, ly, lz0 + 0.5F, lx0, ly, lz0, -SKIRT_BULGE, 0.0F, r01, r00, c01, c00);
                    quadCount += 2;
                }
                if (!connPosX) {
                    emitSkirt(builder, lx0 + 1.0F, ly, lz0, lx0 + 1.0F, ly, lz0 + 0.5F, SKIRT_BULGE, 0.0F, r20, r21, c20, c21);
                    emitSkirt(builder, lx0 + 1.0F, ly, lz0 + 0.5F, lx0 + 1.0F, ly, lz0 + 1.0F, SKIRT_BULGE, 0.0F, r21, r22, c21, c22);
                    quadCount += 2;
                }
                if (!connNegZ) {
                    emitSkirt(builder, lx0, ly, lz0, lx0 + 0.5F, ly, lz0, 0.0F, -SKIRT_BULGE, r00, r10, c00, c10);
                    emitSkirt(builder, lx0 + 0.5F, ly, lz0, lx0 + 1.0F, ly, lz0, 0.0F, -SKIRT_BULGE, r10, r20, c10, c20);
                    quadCount += 2;
                }
                if (!connPosZ) {
                    emitSkirt(builder, lx0 + 1.0F, ly, lz0 + 1.0F, lx0 + 0.5F, ly, lz0 + 1.0F, 0.0F, SKIRT_BULGE, r22, r12, c22, c12);
                    emitSkirt(builder, lx0 + 0.5F, ly, lz0 + 1.0F, lx0, ly, lz0 + 1.0F, 0.0F, SKIRT_BULGE, r12, r02, c12, c02);
                    quadCount += 2;
                }
            }

            if (quadCount == 0) {
                releaseBuffer();
                indexCount = 0;
                return;
            }

            try (MeshData mesh = builder.buildOrThrow()) {
                GpuBuffer next = RenderSystem.getDevice().createBuffer(
                        () -> "SnowVolume 3D mesh",
                        GpuBuffer.USAGE_VERTEX,
                        mesh.vertexBuffer()
                );
                releaseBuffer();
                vertexBuffer = next;
                indexCount = quadCount * 6;
            }
        }
    }

    private static void emitSkirt(
            BufferBuilder builder,
            float x0,
            float y,
            float z0,
            float x1,
            float y1,
            float z1,
            float bulgeX,
            float bulgeZ,
            float topR0,
            float topR1,
            int cov0,
            int cov1
    ) {
        // Top rim joins the rounded cap vertex-for-vertex; bottom curls slightly outward and tucks into block side
        emitVert(builder, x0, y, z0, x0, z0, topR0, cov0, 200);
        emitVert(builder, x1, y1, z1, x1, z1, topR1, cov1, 200);
        emitVert(builder, x1 + bulgeX, y1, z1 + bulgeZ, x1, z1, 0.0F, cov1, 255);
        emitVert(builder, x0 + bulgeX, y, z0 + bulgeZ, x0, z0, 0.0F, cov0, 255);
    }

    private static void emitVert(
            BufferBuilder builder,
            float x,
            float y,
            float z,
            float u,
            float v,
            float edgeRound,
            int covByte,
            int skirtByte
    ) {
        int r = Math.clamp((int) (edgeRound * 255.0F + 0.5F), 0, 255);
        builder.addVertex(x, y, z).setUv(u, v).setColor(r, covByte, skirtByte, 255);
    }

    private static boolean hasNeighborTop(int wx, int wy, int wz, float refTopY) {
        float nTop = SNOW_TOPS.get(BlockPos.asLong(wx, wy, wz));
        return !Float.isNaN(nTop) && Math.abs(nTop - refTopY) <= SAME_TOP_EPS;
    }

    private static float getMatchingCover(int wx, int wy, int wz, float refTopY) {
        long key = BlockPos.asLong(wx, wy, wz);
        float nTop = SNOW_TOPS.get(key);
        if (!Float.isNaN(nTop) && Math.abs(nTop - refTopY) <= SAME_TOP_EPS) {
            return SNOW_COVER.get(key);
        }
        return -1.0F;
    }

    private static float cornerRoundAt(int vx, int wy, int vz, float refTopY) {
        int count = 0;
        if (hasNeighborTop(vx - 1, wy, vz - 1, refTopY)) {
            count++;
        }
        if (hasNeighborTop(vx, wy, vz - 1, refTopY)) {
            count++;
        }
        if (hasNeighborTop(vx - 1, wy, vz, refTopY)) {
            count++;
        }
        if (hasNeighborTop(vx, wy, vz, refTopY)) {
            count++;
        }
        return switch (count) {
            case 4 -> 1.0F;
            case 3 -> 0.78F; // Identical height across ALL 3 blocks at an inner L-corner (zero holes!)
            case 2 -> 0.44F; // Smooth rounded outer straight edge
            default -> 0.26F; // Plump rounded outer corner
        };
    }

    private static float cornerCoverageAt(int vx, int wy, int vz, float refTopY) {
        float sum = 0.0F;
        int count = 0;
        float c;
        if ((c = getMatchingCover(vx - 1, wy, vz - 1, refTopY)) >= 0.0F) {
            sum += c;
            count++;
        }
        if ((c = getMatchingCover(vx, wy, vz - 1, refTopY)) >= 0.0F) {
            sum += c;
            count++;
        }
        if ((c = getMatchingCover(vx - 1, wy, vz, refTopY)) >= 0.0F) {
            sum += c;
            count++;
        }
        if ((c = getMatchingCover(vx, wy, vz, refTopY)) >= 0.0F) {
            sum += c;
            count++;
        }
        return count > 0 ? sum / count : 0.0F;
    }

    private static float edgeRoundAt(int wx, int wy, int wz, int nx, int nz, float refTopY) {
        return hasNeighborTop(nx, wy, nz, refTopY) ? 1.0F : 0.44F;
    }

    private static float edgeCoverageAt(int wx, int wy, int wz, int nx, int nz, float refTopY, float selfCov) {
        float nCov = getMatchingCover(nx, wy, nz, refTopY);
        return nCov >= 0.0F ? (selfCov + nCov) * 0.5F : selfCov;
    }

    private static int covToByte(float cov) {
        return Math.clamp((int) (cov * 255.0F + 0.5F), 1, 255);
    }

    private static float computeCoverage(int wx, int wz, int belowRoof, boolean isLeaves) {
        if (belowRoof <= 1) {
            return isLeaves ? 0.92F : 1.0F;
        }
        // Deterministic organic wind-blown partial snow drifts underneath overhangs, ledges, and trees!
        float n1 = (float) (Math.sin(wx * 0.43 + wz * 0.29) * Math.cos(wx * 0.19 - wz * 0.47));
        float n2 = (float) Math.sin(wx * 0.91 - wz * 0.67) * 0.5F;
        float patch = 0.5F + 0.35F * n1 + 0.15F * n2;
        float depthFade = 1.0F - Mth.clamp((belowRoof - 1.5F) / 7.0F, 0.0F, 1.0F);
        float threshold = Mth.lerp(1.0F - depthFade, 0.28F, 0.58F);
        if (patch < threshold) {
            return 0.0F;
        }
        float local = Mth.clamp((patch - threshold) / (1.0F - threshold), 0.0F, 1.0F);
        return Mth.clamp((0.36F + 0.52F * local) * (0.45F + 0.55F * depthFade), 0.0F, 0.88F);
    }

    private static void releaseBuffer() {
        if (vertexBuffer != null) {
            vertexBuffer.close();
            vertexBuffer = null;
        }
    }

    public static boolean hasActiveMesh() {
        return vertexBuffer != null && indexCount > 0;
    }

    public static void close() {
        releaseBuffer();
        indexCount = 0;
        lastLevel = null;
        meshOriginX = Integer.MIN_VALUE;
        meshOriginY = Integer.MIN_VALUE;
        meshOriginZ = Integer.MIN_VALUE;
    }
}
