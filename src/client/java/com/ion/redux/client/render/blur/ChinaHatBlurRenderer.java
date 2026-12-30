package com.ion.redux.client.render.blur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class ChinaHatBlurRenderer {
    private static final Identifier MASK_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/chinahat_blur_mask");
    private static final Identifier COMPOSITE_FRAGMENT_ID = Identifier.fromNamespaceAndPath("redux", "core/chinahat_blur_composite");
    private static final Identifier SCREENQUAD_VERTEX_ID = Identifier.withDefaultNamespace("core/screenquad");
    private static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final RenderPipeline MASK_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/chinahat_blur_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO
                    )))
                    .withCull(true)
                    .build()
    );

    private static final RenderPipeline MASK_TWOSIDED_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/trails_blur_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO
                    )))
                    .withCull(false)
                    .build()
    );

    private static final GpuFormat BLOOM_EMISSION_FORMAT = GpuFormat.RGBA16_FLOAT;
    private static final RenderPipeline BLOOM_EMISSION_PIPELINE = createEmissionPipeline("bloom_emission", true);
    private static final RenderPipeline HAND_BLOOM_EMISSION_PIPELINE = createEmissionPipeline("hand_bloom_emission", false);

    private static RenderPipeline createEmissionPipeline(String name, boolean world) {
        var builder = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/electric_glow"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/bloom_emission"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE)),
                            BLOOM_EMISSION_FORMAT, ColorTargetState.WRITE_ALL))
                    .withCull(false);
        if (world) {
            builder.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
        }
        return RenderPipelines.register(builder.build());
    }

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/chinahat_blur_composite"))
                    .withVertexShader(SCREENQUAD_VERTEX_ID)
                    .withFragmentShader(COMPOSITE_FRAGMENT_ID)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline BLOOM_BLUR_PIPELINE = createBloomPipeline("bloom_blur",
            new ColorTargetState(Optional.empty(), BLOOM_EMISSION_FORMAT, ColorTargetState.WRITE_ALL));
    private static final RenderPipeline BLOOM_COMPOSITE_PIPELINE = createBloomPipeline("bloom_composite",
            new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)));

    private static RenderPipeline createBloomPipeline(String name, ColorTargetState targetState) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                .withVertexShader(SCREENQUAD_VERTEX_ID)
                .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/bloom_composite"))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                .withColorTargetState(targetState)
                .withCull(false)
                .build());
    }

    private record EmissionQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                float startArc, float endArc, float lowV, float highV,
                                int startColor, int endColor) {}

    private static final List<EmissionQuad> emissionQuads = new ArrayList<>();
    private static float classicBloomStrength;
    private static @Nullable TextureTarget bloomEmissionTarget;
    private static @Nullable TextureTarget bloomBlurHorizontal;
    private static @Nullable TextureTarget bloomBlurVertical;

    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector4f SCRATCH_PARAMS = new Vector4f();

    private static float[] triPositions = new float[256 * 9];
    private static int[] triColors = new int[256 * 3];
    private static int triCount;

    private static float[] quadPositions = new float[256 * 12];
    private static int[] quadColors = new int[256 * 4];
    private static int quadCount;

    private static float maxBlurStrength;
    private static float maxBloomStrength;
    private static boolean renderedThisFrame;

    private static @Nullable StagedVertexBuffer stagedVertexBuffer;
    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private ChinaHatBlurRenderer() {
    }

    public static void init() {
    }

    public static void beginFrame() {
        triCount = 0;
        quadCount = 0;
        emissionQuads.clear();
        classicBloomStrength = 0.0F;
        maxBlurStrength = 0.0F;
        maxBloomStrength = 0.0F;
        renderedThisFrame = false;
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.endFrame();
        }
    }

    public static void registerEffectParams(float blurStrength, float bloomStrength) {
        if (blurStrength > maxBlurStrength) {
            maxBlurStrength = blurStrength;
        }
        if (bloomStrength > maxBloomStrength) {
            maxBloomStrength = bloomStrength;
        }
    }

    private static Matrix4f geometryTransform;
    private static final Vector3f transformedVertex = new Vector3f();

    public static void setGeometryTransform(Matrix4f transform) {
        geometryTransform = transform;
    }

    private static void transformVertices(float[] vertices, int offset, int count) {
        if (geometryTransform == null) {
            return;
        }
        for (int end = offset + count * 3; offset < end; offset += 3) {
            geometryTransform.transformPosition(vertices[offset], vertices[offset + 1], vertices[offset + 2], transformedVertex);
            vertices[offset] = transformedVertex.x;
            vertices[offset + 1] = transformedVertex.y;
            vertices[offset + 2] = transformedVertex.z;
        }
    }

    public static void addTriangleRel(
            float x1, float y1, float z1, int c1,
            float x2, float y2, float z2, int c2,
            float x3, float y3, float z3, int c3
    ) {
        int idx = triCount;
        int pOff = idx * 9;
        int cOff = idx * 3;
        if (pOff + 9 > triPositions.length) {
            triPositions = Arrays.copyOf(triPositions, triPositions.length << 1);
            triColors = Arrays.copyOf(triColors, triColors.length << 1);
        }
        triPositions[pOff] = x1;
        triPositions[pOff + 1] = y1;
        triPositions[pOff + 2] = z1;
        triPositions[pOff + 3] = x2;
        triPositions[pOff + 4] = y2;
        triPositions[pOff + 5] = z2;
        triPositions[pOff + 6] = x3;
        triPositions[pOff + 7] = y3;
        triPositions[pOff + 8] = z3;
        transformVertices(triPositions, pOff, 3);
        triColors[cOff] = c1;
        triColors[cOff + 1] = c2;
        triColors[cOff + 2] = c3;
        triCount = idx + 1;
    }

    public static void addQuadRel(
            float x1, float y1, float z1, int c1,
            float x2, float y2, float z2, int c2,
            float x3, float y3, float z3, int c3,
            float x4, float y4, float z4, int c4
    ) {
        int idx = quadCount;
        int pOff = idx * 12;
        int cOff = idx * 4;
        if (pOff + 12 > quadPositions.length) {
            quadPositions = Arrays.copyOf(quadPositions, quadPositions.length << 1);
            quadColors = Arrays.copyOf(quadColors, quadColors.length << 1);
        }
        quadPositions[pOff] = x1;
        quadPositions[pOff + 1] = y1;
        quadPositions[pOff + 2] = z1;
        quadPositions[pOff + 3] = x2;
        quadPositions[pOff + 4] = y2;
        quadPositions[pOff + 5] = z2;
        quadPositions[pOff + 6] = x3;
        quadPositions[pOff + 7] = y3;
        quadPositions[pOff + 8] = z3;
        quadPositions[pOff + 9] = x4;
        quadPositions[pOff + 10] = y4;
        quadPositions[pOff + 11] = z4;
        transformVertices(quadPositions, pOff, 4);
        quadColors[cOff] = c1;
        quadColors[cOff + 1] = c2;
        quadColors[cOff + 2] = c3;
        quadColors[cOff + 3] = c4;
        quadCount = idx + 1;
    }

    public static void addClassicBloomSegment(Vec3 start, Vec3 end, Vec3 startOffset, Vec3 endOffset,
                                              float startArc, float endArc, int startColor, int endColor,
                                              float bloom) {
        addClassicBloomQuad(start.subtract(startOffset), start.add(startOffset),
                end.add(endOffset), end.subtract(endOffset), startArc, endArc, startColor, endColor, bloom);
    }

    /** Submits a camera-relative surface with U along its length and V across the emission profile. */
    public static void addClassicBloomQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                           float startU, float endU, int startColor, int endColor, float bloom) {
        classicBloomStrength = Math.max(classicBloomStrength, Math.clamp(bloom, 0.0F, 2.0F));
        emissionQuads.add(new EmissionQuad(transformEmissionPoint(a), transformEmissionPoint(b),
                transformEmissionPoint(c), transformEmissionPoint(d), startU, endU, 9.0F, 11.0F, startColor, endColor));
    }

    private static Vec3 transformEmissionPoint(Vec3 point) {
        if (geometryTransform == null) {
            return point;
        }
        geometryTransform.transformPosition((float) point.x, (float) point.y, (float) point.z, transformedVertex);
        return new Vec3(transformedVertex.x, transformedVertex.y, transformedVertex.z);
    }

    public static void addBloomSprite(Vec3 center, Vec3 right, Vec3 up, int first, int second) {
        emissionQuads.add(new EmissionQuad(center.subtract(right).subtract(up), center.subtract(right).add(up),
                center.add(right).add(up), center.add(right).subtract(up), -1.0F, 1.0F, 2.0F, 4.0F, first, second));
    }

    public static void render(RenderTarget mainTarget, CameraRenderState camera) {
        boolean hasBlur = (triCount != 0 || quadCount != 0) && maxBlurStrength > 0.01F;
        if (renderedThisFrame || (!hasBlur && emissionQuads.isEmpty())) {
            return;
        }
        renderedThisFrame = true;

        ensureTargets(mainTarget);
        if (maskTarget == null) {
            return;
        }

        StagedVertexBuffer buffer = ensureVertexBuffer();
        StagedVertexBuffer.Draw trailDraw = null;
        if (hasBlur && quadCount > 0) {
            trailDraw = buffer.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS);
            VertexConsumer consumer = buffer.getVertexBuilder(trailDraw);
            for (int i = 0; i < quadCount; i++) {
                int p = i * 12;
                int c = i * 4;
                emitVertex(consumer, quadPositions[p], quadPositions[p + 1], quadPositions[p + 2], quadColors[c]);
                emitVertex(consumer, quadPositions[p + 3], quadPositions[p + 4], quadPositions[p + 5], quadColors[c + 1]);
                emitVertex(consumer, quadPositions[p + 6], quadPositions[p + 7], quadPositions[p + 8], quadColors[c + 2]);
                emitVertex(consumer, quadPositions[p + 9], quadPositions[p + 10], quadPositions[p + 11], quadColors[c + 3]);
            }
        }

        StagedVertexBuffer.Draw hatDraw = null;
        if (hasBlur && triCount > 0) {
            hatDraw = buffer.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.QUADS);
            VertexConsumer consumer = buffer.getVertexBuilder(hatDraw);
            for (int i = 0; i < triCount; i++) {
                int p = i * 9;
                int c = i * 3;
                emitTriAsQuad(
                        consumer,
                        triPositions[p], triPositions[p + 1], triPositions[p + 2], triColors[c],
                        triPositions[p + 6], triPositions[p + 7], triPositions[p + 8], triColors[c + 2],
                        triPositions[p + 3], triPositions[p + 4], triPositions[p + 5], triColors[c + 1]
                );
            }
            for (int i = 0; i < triCount; i++) {
                int p = i * 9;
                int c = i * 3;
                emitTriAsQuad(
                        consumer,
                        triPositions[p], triPositions[p + 1], triPositions[p + 2], triColors[c],
                        triPositions[p + 3], triPositions[p + 4], triPositions[p + 5], triColors[c + 1],
                        triPositions[p + 6], triPositions[p + 7], triPositions[p + 8], triColors[c + 2]
                );
            }
        }
        StagedVertexBuffer.Draw emissionDraw = null;
        if (!emissionQuads.isEmpty()) {
            emissionDraw = buffer.appendDraw(DefaultVertexFormat.POSITION_TEX_COLOR, PrimitiveTopology.QUADS);
            VertexConsumer consumer = buffer.getVertexBuilder(emissionDraw);
            for (EmissionQuad quad : emissionQuads) {
                emitBloomVertex(consumer, quad.a(), quad.startArc(), quad.lowV(), quad.startColor());
                emitBloomVertex(consumer, quad.b(), quad.startArc(), quad.highV(), quad.startColor());
                emitBloomVertex(consumer, quad.c(), quad.endArc(), quad.highV(), quad.endColor());
                emitBloomVertex(consumer, quad.d(), quad.endArc(), quad.lowV(), quad.endColor());
            }
        }
        buffer.upload();

        StagedVertexBuffer.ExecuteInfo trailInfo = trailDraw != null ? buffer.getExecuteInfo(trailDraw) : null;
        StagedVertexBuffer.ExecuteInfo hatInfo = hatDraw != null ? buffer.getExecuteInfo(hatDraw) : null;
        boolean hasTrail = trailInfo != null && trailInfo.indexCount() > 0 && trailInfo.indexBuffer() != null;
        boolean hasHat = hatInfo != null && hatInfo.indexCount() > 0 && hatInfo.indexBuffer() != null;
        if (hasTrail || hasHat) {
            TextureTarget blurTarget = SharedPostTargets.captureWorldBlur(mainTarget, maxBlurStrength >= 0.55F, true);
            if (blurTarget != null) {
                renderMaskPass(camera.viewRotationMatrix, mainTarget.getDepthTextureView(), hasTrail ? trailInfo : null, hasHat ? hatInfo : null, MASK_TWOSIDED_PIPELINE, maskTarget, IDENTITY_MAT);
                renderCompositePass(mainTarget, blurTarget, maxBlurStrength, maxBloomStrength);
            }
        }

        StagedVertexBuffer.ExecuteInfo emissionInfo = emissionDraw != null ? buffer.getExecuteInfo(emissionDraw) : null;
        if (emissionInfo != null && emissionInfo.indexCount() > 0 && emissionInfo.indexBuffer() != null) {
            renderBloom(mainTarget, camera.viewRotationMatrix, emissionInfo, classicBloomStrength, false);
        }
    }

    public static void renderHandBloom(RenderTarget mainTarget, StagedVertexBuffer.ExecuteInfo emissionInfo,
                                       float strength) {
        ensureTargets(mainTarget);
        renderBloom(mainTarget, IDENTITY_MAT, emissionInfo, strength, true);
    }

    private static void renderBloom(RenderTarget mainTarget, Matrix4f viewRotation,
                                    StagedVertexBuffer.ExecuteInfo emissionInfo, float strength, boolean hand) {
        if (bloomEmissionTarget == null) {
            bloomEmissionTarget = new TextureTarget("bloom_emission", baseWidth, baseHeight, BLOOM_EMISSION_FORMAT, null);
        }
        if (bloomBlurHorizontal == null || bloomBlurVertical == null) {
            int width = Math.max(1, (baseWidth + 1) / 2);
            int height = Math.max(1, (baseHeight + 1) / 2);
            bloomBlurHorizontal = new TextureTarget("bloom_horizontal", width, height, BLOOM_EMISSION_FORMAT, null);
            bloomBlurVertical = new TextureTarget("bloom_vertical", width, height, BLOOM_EMISSION_FORMAT, null);
        }

        double phase = (System.nanoTime() % 24_000_000_000L) / 24_000_000_000.0 * Math.TAU;
        SCRATCH_PARAMS.set((float) Math.cos(phase), (float) Math.sin(phase), strength, hand ? 1.0F : 0.0F);
        renderMaskPass(viewRotation, hand ? null : mainTarget.getDepthTextureView(), emissionInfo, null,
                hand ? HAND_BLOOM_EMISSION_PIPELINE : BLOOM_EMISSION_PIPELINE, bloomEmissionTarget,
                SCRATCH_MAT.identity().setColumn(0, SCRATCH_PARAMS));
        GpuTextureView emission = bloomEmissionTarget.getColorTextureView();
        GpuTextureView horizontal = bloomBlurHorizontal.getColorTextureView();
        GpuTextureView vertical = bloomBlurVertical.getColorTextureView();
        float sigma = Math.clamp(baseHeight / 360.0F, 2.3F, 3.2F);
        bloomPass(BLOOM_BLUR_PIPELINE, horizontal, emission, emission, sigma / baseWidth, 0.0F, 0.0F);
        bloomPass(BLOOM_BLUR_PIPELINE, vertical, horizontal, emission, 0.0F, sigma / baseHeight, 0.0F);
        bloomPass(BLOOM_COMPOSITE_PIPELINE, mainTarget.getColorTextureView(), vertical, emission, 0.0F, 0.0F, 1.0F);
    }

    private static void bloomPass(RenderPipeline pipeline, GpuTextureView destination,
                                       GpuTextureView source, GpuTextureView mask,
                                       float stepX, float stepY, float stage) {
        SCRATCH_PARAMS.set(stepX, stepY, stage, 0.0F);
        SCRATCH_MAT.identity().setColumn(0, SCRATCH_PARAMS);
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Bloom", destination, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            pass.setUniform("Sampler0", source, sampler);
            pass.setUniform("Sampler1", mask, sampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void emitBloomVertex(VertexConsumer consumer, Vec3 point, float u, float v, int argb) {
        consumer.addVertex((float) point.x, (float) point.y, (float) point.z)
                .setUv(u, v)
                .setColor((argb >>> 16) & 0xFF, (argb >>> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    private static void emitVertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(
                (argb >>> 16) & 0xFF,
                (argb >>> 8) & 0xFF,
                argb & 0xFF,
                (argb >>> 24) & 0xFF
        );
    }

    private static void emitTriAsQuad(
            VertexConsumer consumer,
            float x1, float y1, float z1, int c1,
            float x2, float y2, float z2, int c2,
            float x3, float y3, float z3, int c3
    ) {
        emitVertex(consumer, x1, y1, z1, c1);
        emitVertex(consumer, x2, y2, z2, c2);
        emitVertex(consumer, x3, y3, z3, c3);
        emitVertex(consumer, x3, y3, z3, c3);
    }

    private static void renderMaskPass(
            Matrix4f viewRotation,
            @Nullable GpuTextureView depthView,
            StagedVertexBuffer.@Nullable ExecuteInfo trailInfo,
            StagedVertexBuffer.@Nullable ExecuteInfo hatInfo,
            RenderPipeline trailPipeline,
            @Nullable TextureTarget target,
            Matrix4f textureTransform
    ) {
        if (target == null) {
            return;
        }
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(viewRotation, ONE_COLOR, ZERO_OFFSET, textureTransform);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WorldEffectBlur Mask",
                target.getColorTextureView(),
                Optional.of(ZERO_CLEAR),
                depthView,
                OptionalDouble.empty()
        )) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);

            if (trailInfo != null) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(trailPipeline));
                pass.setVertexBuffer(0, trailInfo.vertexBuffer().slice());
                pass.setIndexBuffer(trailInfo.indexBuffer(), trailInfo.indexType());
                pass.drawIndexed(trailInfo.indexCount(), 1, trailInfo.firstIndex(), trailInfo.baseVertex(), 0);
            }
            if (hatInfo != null) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
                pass.setVertexBuffer(0, hatInfo.vertexBuffer().slice());
                pass.setIndexBuffer(hatInfo.indexBuffer(), hatInfo.indexType());
                pass.drawIndexed(hatInfo.indexCount(), 1, hatInfo.firstIndex(), hatInfo.baseVertex(), 0);
            }
        }
    }

    private static void renderCompositePass(RenderTarget mainTarget, TextureTarget blurOut, float blurStrength, float bloomStrength) {
        if (maskTarget == null) {
            return;
        }
        SCRATCH_MAT.identity();
        SCRATCH_PARAMS.set(blurStrength, bloomStrength, 0.0F, 0.0F);
        SCRATCH_MAT.setColumn(0, SCRATCH_PARAMS);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, ONE_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "WorldEffectBlur Composite",
                mainTarget.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setUniform("Sampler0", blurOut.getColorTextureView(), linearSampler);
            pass.setUniform("Sampler1", maskTarget.getColorTextureView(), linearSampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static StagedVertexBuffer ensureVertexBuffer() {
        if (stagedVertexBuffer == null) {
            stagedVertexBuffer = new StagedVertexBuffer(() -> "Redux WorldEffectBlur", 131072);
        }
        return stagedVertexBuffer;
    }

    private static void ensureTargets(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && maskTarget != null) {
            return;
        }
        destroyTargets();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        maskTarget = new TextureTarget("chinahat_blur_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
    }

    private static void destroyTargets() {
        maskTarget = closeTarget(maskTarget);
        bloomEmissionTarget = closeTarget(bloomEmissionTarget);
        bloomBlurHorizontal = closeTarget(bloomBlurHorizontal);
        bloomBlurVertical = closeTarget(bloomBlurVertical);
        baseWidth = 0;
        baseHeight = 0;
    }

    private static @Nullable TextureTarget closeTarget(@Nullable TextureTarget target) {
        if (target != null) {
            target.destroyBuffers();
        }
        return null;
    }

    public static void close() {
        triCount = 0;
        quadCount = 0;
        emissionQuads.clear();
        classicBloomStrength = 0.0F;
        maxBlurStrength = 0.0F;
        maxBloomStrength = 0.0F;
        destroyTargets();
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.close();
            stagedVertexBuffer = null;
        }
    }
}
