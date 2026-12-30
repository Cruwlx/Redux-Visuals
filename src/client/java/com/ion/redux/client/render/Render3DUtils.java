package com.ion.redux.client.render;

import com.ion.redux.client.core.event.impl.EventRender3D;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.hit.HitBlurRenderer;
import com.ion.redux.client.render.killeffect.BlackHoleRenderer;
import com.ion.redux.client.render.worldshader.WorldShaderRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class Render3DUtils {
    private static final QuadBatch[] OPAQUE_QUAD_SLOTS = {new QuadBatch(256), new QuadBatch(256)};
    private static final QuadBatch[] QUAD_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final QuadBatch[] ADDITIVE_QUAD_SLOTS = {new QuadBatch(512), new QuadBatch(512)};
    private static final LineBatch[] LINE_SLOTS = {new LineBatch(256), new LineBatch(256)};
    private static final LineBatch[] ADDITIVE_LINE_SLOTS = {new LineBatch(256), new LineBatch(256)};
    private static final TexturedQuadBatch[] ELECTRIC_GLOW_SLOTS = {new TexturedQuadBatch(512), new TexturedQuadBatch(512)};
    private static final NormalQuadBatch[] RIM_GLOW_SLOTS = {new NormalQuadBatch(4096), new NormalQuadBatch(4096)};
    @SuppressWarnings("unchecked")
    private static final Map<Identifier, BillboardBatch>[] BILLBOARD_SLOTS = new Map[]{new LinkedHashMap<>(), new LinkedHashMap<>()};
    @SuppressWarnings("unchecked")
    private static final Map<Identifier, BillboardBatch>[] ADDITIVE_BILLBOARD_SLOTS = new Map[]{new LinkedHashMap<>(), new LinkedHashMap<>()};
    @SuppressWarnings("unchecked")
    private static final Map<Identifier, TexturedQuadBatch>[] TEXTURED_QUAD_SLOTS = new Map[]{new LinkedHashMap<>(), new LinkedHashMap<>()};
    @SuppressWarnings("unchecked")
    private static final Map<Identifier, TexturedQuadBatch>[] ADDITIVE_TEXTURED_QUAD_SLOTS = new Map[]{new LinkedHashMap<>(), new LinkedHashMap<>()};

    private static final Map<Identifier, RenderType> NORMAL_RENDER_TYPES = new HashMap<>();
    private static final Map<Identifier, RenderType> ADDITIVE_RENDER_TYPES = new HashMap<>();
    private static final Map<String, Identifier> ASSET_TEXTURES = new HashMap<>();

    private static final Identifier WORLD_BILLBOARD_FSH =
            Identifier.fromNamespaceAndPath("redux", "core/world_billboard");

    private static final RenderPipeline ADDITIVE_BILLBOARD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.WORLD_TEXT_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/additive_billboard"))
                    .withFragmentShader(WORLD_BILLBOARD_FSH)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build()
    );

    private static final OitPipelineSet ADDITIVE_BILLBOARD_OIT = RenderPipelines.register(
            OitPipelineSet.builder("redux_additive_billboard",
                            RenderPipeline.builder(RenderPipelines.WORLD_TEXT_SNIPPET)
                                    .withFragmentShader(WORLD_BILLBOARD_FSH)
                                    .withShaderDefine("OIT_ADDITIVE")
                                    .withCull(false))
                    .build()
    );

    private static final RenderPipeline NORMAL_BILLBOARD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.WORLD_TEXT_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/normal_billboard"))
                    .withFragmentShader(WORLD_BILLBOARD_FSH)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build()
    );

    private static final OitPipelineSet NORMAL_BILLBOARD_OIT = RenderPipelines.register(
            OitPipelineSet.builder("redux_normal_billboard",
                            RenderPipeline.builder(RenderPipelines.WORLD_TEXT_SNIPPET)
                                    .withFragmentShader(WORLD_BILLBOARD_FSH)
                                    .withCull(false))
                    .build()
    );

    private static final RenderPipeline OPAQUE_QUADS_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/opaque_quads"))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
                    .withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build()
    );

    private static final RenderType OPAQUE_QUADS_RENDER_TYPE = RenderType.create(
            "redux_opaque_quads",
            RenderSetup.builder(OPAQUE_QUADS_PIPELINE)
                    .createRenderSetup()
    );

    private static final RenderPipeline ADDITIVE_QUADS_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/additive_quads"))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build()
    );

    private static final OitPipelineSet ADDITIVE_QUADS_OIT = RenderPipelines.register(
            OitPipelineSet.builder("redux_additive_quads",
                            RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)
                                    .withShaderDefine("OIT_ADDITIVE")
                                    .withCull(false)
                                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                                    .withPrimitiveTopology(PrimitiveTopology.QUADS))
                    .build()
    );

    private static final RenderType ADDITIVE_QUADS_RENDER_TYPE = RenderType.create(
            "redux_additive_quads",
            RenderSetup.builder(ADDITIVE_QUADS_PIPELINE)
                    .setOitPipelines(ADDITIVE_QUADS_OIT)
                    .createRenderSetup()
    );

    private static final RenderPipeline ADDITIVE_LINES_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/additive_lines"))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .build()
    );

    private static final OitPipelineSet ADDITIVE_LINES_OIT = RenderPipelines.register(
            OitPipelineSet.builder("redux_additive_lines",
                            RenderPipeline.builder(RenderPipelines.OIT_LINES_SNIPPET)
                                    .withShaderDefine("OIT_ADDITIVE"))
                    .build()
    );

    private static final RenderType ADDITIVE_LINES_RENDER_TYPE = RenderType.create(
            "redux_additive_lines",
            RenderSetup.builder(ADDITIVE_LINES_PIPELINE)
                    .setOitPipelines(ADDITIVE_LINES_OIT)
                    .createRenderSetup()
    );

    private static final Identifier ELECTRIC_GLOW_SHADER =
            Identifier.fromNamespaceAndPath("redux", "core/electric_glow");
    private static final Matrix4f ELECTRIC_TIME_MATRIX = new Matrix4f();
    private static final TextureTransform ELECTRIC_TIME_TRANSFORM =
            new TextureTransform("redux_electric_time", Render3DUtils::updateElectricTimeMatrix);

    private static final RenderType ELECTRIC_GLOW_RENDER_TYPE = createGlowType("electric_glow");

    private static RenderType createGlowType(String name) {
        Identifier shader = Identifier.fromNamespaceAndPath("redux", "core/" + name);
        RenderPipeline pipeline = RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                        .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                        .withVertexShader(ELECTRIC_GLOW_SHADER)
                        .withFragmentShader(shader)
                        .withColorTargetState(new ColorTargetState(new BlendFunction(
                                BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                        .withCull(false)
                        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                        .withPrimitiveTopology(PrimitiveTopology.QUADS)
                        .build()
        );

        OitPipelineSet oit = RenderPipelines.register(
                OitPipelineSet.builder("redux_" + name,
                                RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)
                                        .withVertexShader(ELECTRIC_GLOW_SHADER)
                                        .withFragmentShader(shader)
                                        .withShaderDefine("OIT_ADDITIVE")
                                        .withCull(false)
                                        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                                        .withPrimitiveTopology(PrimitiveTopology.QUADS))
                        .build()
        );

        return RenderType.create(
                "redux_" + name,
                RenderSetup.builder(pipeline)
                        .setOitPipelines(oit)
                        .setTextureTransform(ELECTRIC_TIME_TRANSFORM)
                        .createRenderSetup()
        );
    }

    private static final Identifier RIM_GLOW_SHADER =
            Identifier.fromNamespaceAndPath("redux", "core/rim_glow");

    private static final RenderPipeline RIM_GLOW_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/rim_glow"))
                    .withVertexShader(RIM_GLOW_SHADER)
                    .withFragmentShader(RIM_GLOW_SHADER)
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(true)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build()
    );

    private static final OitPipelineSet RIM_GLOW_OIT = RenderPipelines.register(
            OitPipelineSet.builder("redux_rim_glow",
                            RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)
                                    .withVertexShader(RIM_GLOW_SHADER)
                                    .withFragmentShader(RIM_GLOW_SHADER)
                                    .withShaderDefine("OIT_ADDITIVE")
                                    .withCull(true)
                                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL)
                                    .withPrimitiveTopology(PrimitiveTopology.QUADS))
                    .build()
    );

    private static final RenderType RIM_GLOW_RENDER_TYPE = RenderType.create(
            "redux_rim_glow",
            RenderSetup.builder(RIM_GLOW_PIPELINE)
                    .setOitPipelines(RIM_GLOW_OIT)
                    .createRenderSetup()
    );

    private static Matrix4f updateElectricTimeMatrix() {
        float t = (System.nanoTime() % 1_000_000_000_000L) / 1.0E9F;
        return ELECTRIC_TIME_MATRIX.identity().m00(t);
    }

    private static final Quaternionf SCRATCH_ORIENT = new Quaternionf();
    private static final Vector3f SCRATCH_RIGHT = new Vector3f();
    private static final Vector3f SCRATCH_UP = new Vector3f();

    private static final SubmitNodeStorage DEFERRED_STORAGE = new SubmitNodeStorage();
    private static final PoseStack DEFERRED_POSE = new PoseStack();
    private static final Quaternionf DEFERRED_ORIENT = new Quaternionf();
    private static int deferredSlot;
    private static boolean deferringThisFrame;
    private static boolean hasDeferredGeometry;

    private static int slot;
    private static boolean submittingAfterTerrain;
    private static @Nullable EventRender3D activeEvent;
    private static @Nullable Matrix4f geometryTransform;
    private static final Vector3f transformedVertex = new Vector3f();

    public static void setGeometryTransform(@Nullable Matrix4f transform) {
        geometryTransform = transform;
    }

    private static void transformVertices(float[] vertices, int offset, int count, boolean normals) {
        if (geometryTransform == null) {
            return;
        }
        int stride = normals ? 6 : 3;
        for (int end = offset + count * stride; offset < end; offset += stride) {
            geometryTransform.transformPosition(vertices[offset], vertices[offset + 1], vertices[offset + 2], transformedVertex);
            vertices[offset] = transformedVertex.x;
            vertices[offset + 1] = transformedVertex.y;
            vertices[offset + 2] = transformedVertex.z;
            if (normals) {
                geometryTransform.transformDirection(vertices[offset + 3], vertices[offset + 4], vertices[offset + 5], transformedVertex);
                vertices[offset + 3] = transformedVertex.x;
                vertices[offset + 4] = transformedVertex.y;
                vertices[offset + 5] = transformedVertex.z;
            }
        }
    }

    private static double camX;
    private static double camY;
    private static double camZ;

    private Render3DUtils() {
    }

    public static boolean isSubmittingAfterTerrain() {
        return submittingAfterTerrain;
    }

    public static SubmitNodeCollector activeCollector(EventRender3D event) {
        return deferringThisFrame ? DEFERRED_STORAGE : event.collector();
    }

    public static void clearDeferred() {
        deferringThisFrame = false;
        hasDeferredGeometry = false;
        DEFERRED_STORAGE.getSubmitsPerOrder().clear();
    }

    public static void init() {
        HitBlurRenderer.init();
        ChinaHatBlurRenderer.init();
    }

    public static void begin(EventRender3D event) {
        slot = (slot + 1) & 1;
        resetSlot(slot);
        activeEvent = event;
        deferringThisFrame = WorldShaderRenderer.isDeferring3D();
        if (deferringThisFrame) {
            hasDeferredGeometry = false;
            DEFERRED_STORAGE.getSubmitsPerOrder().clear();
        }
        Vec3 cam = event.cameraPos();
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        BlackHoleRenderer.begin(event);
    }

    private static void resetSlot(int s) {
        OPAQUE_QUAD_SLOTS[s].count = 0;
        QUAD_SLOTS[s].count = 0;
        ADDITIVE_QUAD_SLOTS[s].count = 0;
        LINE_SLOTS[s].count = 0;
        ADDITIVE_LINE_SLOTS[s].count = 0;
        ELECTRIC_GLOW_SLOTS[s].count = 0;
        RIM_GLOW_SLOTS[s].count = 0;
        resetBillboardMap(BILLBOARD_SLOTS[s]);
        resetBillboardMap(ADDITIVE_BILLBOARD_SLOTS[s]);
        resetTexturedQuadMap(TEXTURED_QUAD_SLOTS[s]);
        resetTexturedQuadMap(ADDITIVE_TEXTURED_QUAD_SLOTS[s]);
    }

    private static void resetBillboardMap(Map<Identifier, BillboardBatch> map) {
        if (map.isEmpty()) {
            return;
        }
        for (BillboardBatch batch : map.values()) {
            batch.count = 0;
        }
    }

    private static void resetTexturedQuadMap(Map<Identifier, TexturedQuadBatch> map) {
        if (map.isEmpty()) {
            return;
        }
        for (TexturedQuadBatch batch : map.values()) {
            batch.count = 0;
        }
    }

    public static void end() {
        EventRender3D event = activeEvent;
        activeEvent = null;
        int s = slot;
        if (event == null) {
            resetSlot(s);
            return;
        }

        if (deferringThisFrame) {
            DEFERRED_POSE.last().set(event.poseStack().last());
            DEFERRED_ORIENT.set(event.camera().orientation);
            deferredSlot = s;
            hasDeferredGeometry = true;
            return;
        }

        flushAll(event.collector(), event.poseStack(), event.camera().orientation, s);
    }

    public static void flushDeferred(RenderTarget mainTarget, CameraRenderState camera, FeatureRenderDispatcher dispatcher) {
        if (!hasDeferredGeometry && DEFERRED_STORAGE.getSubmitsPerOrder().isEmpty() && DEFERRED_STORAGE.seeThrough().isEmpty()) {
            return;
        }
        if (mainTarget.getColorTextureView() == null || mainTarget.getDepthTextureView() == null) {
            clearDeferred();
            return;
        }
        if (hasDeferredGeometry) {
            flushAll(DEFERRED_STORAGE, DEFERRED_POSE, DEFERRED_ORIENT, deferredSlot);
            hasDeferredGeometry = false;
        }
        deferringThisFrame = false;
        if (DEFERRED_STORAGE.getSubmitsPerOrder().isEmpty() && DEFERRED_STORAGE.seeThrough().isEmpty()) {
            return;
        }
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.mul(camera.viewRotationMatrix);
            try (FeatureRenderDispatcher.PreparedFrame prepared = dispatcher.prepareFrame(DEFERRED_STORAGE)) {
                if (!prepared.isEmpty()) {
                    try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                            () -> "Redux 3D Overlay",
                            mainTarget.getColorTextureView(),
                            Optional.empty(),
                            mainTarget.getDepthTextureView(),
                            OptionalDouble.empty()
                    )) {
                        RenderSystem.bindDefaultUniforms(pass);
                        FeatureRenderDispatcher.renderAllFeatures(pass, prepared);
                    }
                }
            }
        } finally {
            modelView.popMatrix();
        }
        DEFERRED_STORAGE.getSubmitsPerOrder().clear();
    }

    private static void flushAll(SubmitNodeCollector collector, PoseStack poseStack, Quaternionf cameraOrient, int s) {
        submittingAfterTerrain = true;
        try {
            flushQuads(collector, poseStack, OPAQUE_QUAD_SLOTS[s], OPAQUE_QUADS_RENDER_TYPE);
            flushQuads(collector, poseStack, QUAD_SLOTS[s], RenderTypes.debugQuads());
            flushQuads(collector, poseStack, ADDITIVE_QUAD_SLOTS[s], ADDITIVE_QUADS_RENDER_TYPE);
            flushLines(collector, poseStack, LINE_SLOTS[s], RenderTypes.linesTranslucentNoDepthWrite());
            flushLines(collector, poseStack, ADDITIVE_LINE_SLOTS[s], ADDITIVE_LINES_RENDER_TYPE);

            Map<Identifier, BillboardBatch> normalBillboards = BILLBOARD_SLOTS[s];
            Map<Identifier, BillboardBatch> additiveBillboards = ADDITIVE_BILLBOARD_SLOTS[s];
            if (hasAnyBillboards(normalBillboards) || hasAnyBillboards(additiveBillboards)) {
                SCRATCH_ORIENT.set(cameraOrient);
                SCRATCH_RIGHT.set(1.0F, 0.0F, 0.0F).rotate(SCRATCH_ORIENT);
                SCRATCH_UP.set(0.0F, 1.0F, 0.0F).rotate(SCRATCH_ORIENT);
                float rxBase = SCRATCH_RIGHT.x;
                float ryBase = SCRATCH_RIGHT.y;
                float rzBase = SCRATCH_RIGHT.z;
                float uxBase = SCRATCH_UP.x;
                float uyBase = SCRATCH_UP.y;
                float uzBase = SCRATCH_UP.z;

                flushBillboards(collector, poseStack, normalBillboards, rxBase, ryBase, rzBase, uxBase, uyBase, uzBase, false);
                flushBillboards(collector, poseStack, additiveBillboards, rxBase, ryBase, rzBase, uxBase, uyBase, uzBase, true);
            }

            flushTexturedQuads(collector, poseStack, TEXTURED_QUAD_SLOTS[s], false);
            flushTexturedQuads(collector, poseStack, ADDITIVE_TEXTURED_QUAD_SLOTS[s], true);
            flushGlow(collector, poseStack, ELECTRIC_GLOW_SLOTS[s], ELECTRIC_GLOW_RENDER_TYPE);
            flushRimGlow(collector, poseStack, RIM_GLOW_SLOTS[s]);
            BlackHoleRenderer.flush(collector, poseStack, s);
        } finally {
            submittingAfterTerrain = false;
        }
    }

    private static boolean hasAnyBillboards(Map<Identifier, BillboardBatch> batches) {
        if (batches.isEmpty()) {
            return false;
        }
        for (BillboardBatch batch : batches.values()) {
            if (batch.count > 0) {
                return true;
            }
        }
        return false;
    }

    private static void flushQuads(SubmitNodeCollector collector, PoseStack poseStack, QuadBatch batch, RenderType renderType) {
        int count = batch.count;
        if (count == 0) {
            return;
        }
        float[] xyz = batch.xyz;
        int[] argb = batch.argb;
        collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
            for (int i = 0; i < count; i++) {
                int p = i * 3;
                int c = argb[i];
                consumer.addVertex(pose, xyz[p], xyz[p + 1], xyz[p + 2])
                        .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
            }
        });
    }

    private static void flushLines(SubmitNodeCollector collector, PoseStack poseStack, LineBatch batch, RenderType renderType) {
        int count = batch.count;
        if (count == 0) {
            return;
        }
        float[] data = batch.data;
        int[] argb = batch.argb;
        collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
            for (int i = 0; i < count; i++) {
                int d = i * 7;
                int c = argb[i];
                consumer.addVertex(pose, data[d], data[d + 1], data[d + 2])
                        .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF)
                        .setNormal(pose, data[d + 3], data[d + 4], data[d + 5])
                        .setLineWidth(data[d + 6]);
            }
        });
    }

    private static void flushBillboards(SubmitNodeCollector collector, PoseStack poseStack,
                                        Map<Identifier, BillboardBatch> batches,
                                        float baseRx, float baseRy, float baseRz,
                                        float baseUx, float baseUy, float baseUz,
                                        boolean additive) {
        if (batches.isEmpty()) {
            return;
        }
        for (Map.Entry<Identifier, BillboardBatch> entry : batches.entrySet()) {
            BillboardBatch batch = entry.getValue();
            int count = batch.count;
            if (count == 0) {
                continue;
            }
            RenderType renderType = getBillboardRenderType(entry.getKey(), additive);
            float[] data = batch.data;
            int[] argb1Arr = batch.argb;
            int[] argb2Arr = batch.argb2;
            collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
                for (int i = 0; i < count; i++) {
                    int d = i * 5;
                    float bx = data[d];
                    float by = data[d + 1];
                    float bz = data[d + 2];
                    float halfSize = data[d + 3];
                    float roll = data[d + 4];
                    int c1 = argb1Arr[i];
                    int c2 = argb2Arr[i];

                    float cos;
                    float sin;
                    float rx;
                    float ry;
                    float rz;
                    float ux;
                    float uy;
                    float uz;
                    if (roll == 0.0F) {
                        cos = 1.0F;
                        sin = 0.0F;
                        rx = baseRx * halfSize;
                        ry = baseRy * halfSize;
                        rz = baseRz * halfSize;
                        ux = baseUx * halfSize;
                        uy = baseUy * halfSize;
                        uz = baseUz * halfSize;
                    } else {
                        cos = (float) Math.cos(roll);
                        sin = (float) Math.sin(roll);
                        rx = (baseRx * cos + baseUx * sin) * halfSize;
                        ry = (baseRy * cos + baseUy * sin) * halfSize;
                        rz = (baseRz * cos + baseUz * sin) * halfSize;
                        ux = (baseUx * cos - baseRx * sin) * halfSize;
                        uy = (baseUy * cos - baseRy * sin) * halfSize;
                        uz = (baseUz * cos - baseRz * sin) * halfSize;
                    }

                    if (c1 == c2) {
                        int a = (c1 >>> 24) & 0xFF;
                        int r = (c1 >>> 16) & 0xFF;
                        int g = (c1 >>> 8) & 0xFF;
                        int b = c1 & 0xFF;
                        consumer.addVertex(pose, bx - rx + ux, by - ry + uy, bz - rz + uz)
                                .setColor(r, g, b, a).setUv(0.0F, 0.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx - rx - ux, by - ry - uy, bz - rz - uz)
                                .setColor(r, g, b, a).setUv(0.0F, 1.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx + rx - ux, by + ry - uy, bz + rz - uz)
                                .setColor(r, g, b, a).setUv(1.0F, 1.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx + rx + ux, by + ry + uy, bz + rz + uz)
                                .setColor(r, g, b, a).setUv(1.0F, 0.0F).setLight(0x00F000F0);
                    } else {
                        float invNorm = 0.5F / (Math.abs(sin) + Math.abs(cos));
                        float s = sin * invNorm;
                        float c = cos * invNorm;
                        float t0 = 0.5F - s + c;
                        float t1 = 0.5F - s - c;
                        float t2 = 0.5F + s - c;
                        float t3 = 0.5F + s + c;

                        int a1 = (c1 >>> 24) & 0xFF;
                        int r1 = (c1 >>> 16) & 0xFF;
                        int g1 = (c1 >>> 8) & 0xFF;
                        int b1 = c1 & 0xFF;
                        int a2 = (c2 >>> 24) & 0xFF;
                        int r2 = (c2 >>> 16) & 0xFF;
                        int g2 = (c2 >>> 8) & 0xFF;
                        int b2 = c2 & 0xFF;

                        consumer.addVertex(pose, bx - rx + ux, by - ry + uy, bz - rz + uz)
                                .setColor(Math.round(r1 + (r2 - r1) * t0), Math.round(g1 + (g2 - g1) * t0),
                                        Math.round(b1 + (b2 - b1) * t0), Math.round(a1 + (a2 - a1) * t0))
                                .setUv(0.0F, 0.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx - rx - ux, by - ry - uy, bz - rz - uz)
                                .setColor(Math.round(r1 + (r2 - r1) * t1), Math.round(g1 + (g2 - g1) * t1),
                                        Math.round(b1 + (b2 - b1) * t1), Math.round(a1 + (a2 - a1) * t1))
                                .setUv(0.0F, 1.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx + rx - ux, by + ry - uy, bz + rz - uz)
                                .setColor(Math.round(r1 + (r2 - r1) * t2), Math.round(g1 + (g2 - g1) * t2),
                                        Math.round(b1 + (b2 - b1) * t2), Math.round(a1 + (a2 - a1) * t2))
                                .setUv(1.0F, 1.0F).setLight(0x00F000F0);
                        consumer.addVertex(pose, bx + rx + ux, by + ry + uy, bz + rz + uz)
                                .setColor(Math.round(r1 + (r2 - r1) * t3), Math.round(g1 + (g2 - g1) * t3),
                                        Math.round(b1 + (b2 - b1) * t3), Math.round(a1 + (a2 - a1) * t3))
                                .setUv(1.0F, 0.0F).setLight(0x00F000F0);
                    }
                }
            });
        }
    }

    private static void flushTexturedQuads(SubmitNodeCollector collector, PoseStack poseStack,
                                           Map<Identifier, TexturedQuadBatch> batches, boolean additive) {
        if (batches.isEmpty()) {
            return;
        }
        for (Map.Entry<Identifier, TexturedQuadBatch> entry : batches.entrySet()) {
            TexturedQuadBatch batch = entry.getValue();
            int count = batch.count;
            if (count == 0) {
                continue;
            }
            RenderType renderType = getBillboardRenderType(entry.getKey(), additive);
            float[] data = batch.data;
            int[] argb = batch.argb;
            collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
                for (int i = 0; i < count; i++) {
                    int d = i * 5;
                    int c = argb[i];
                    consumer.addVertex(pose, data[d], data[d + 1], data[d + 2])
                            .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF)
                            .setUv(data[d + 3], data[d + 4])
                            .setLight(0x00F000F0);
                }
            });
        }
    }

    private static RenderType getBillboardRenderType(Identifier textureId, boolean additive) {
        Map<Identifier, RenderType> cache = additive ? ADDITIVE_RENDER_TYPES : NORMAL_RENDER_TYPES;
        RenderType existing = cache.get(textureId);
        if (existing != null) {
            return existing;
        }
        RenderType created = additive
                ? RenderType.create(
                        "redux_additive_billboard",
                        RenderSetup.builder(ADDITIVE_BILLBOARD_PIPELINE)
                                .setOitPipelines(ADDITIVE_BILLBOARD_OIT)
                                .withTexture("Sampler0", textureId, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                                .useLightmap()
                                .createRenderSetup())
                : RenderType.create(
                        "redux_normal_billboard",
                        RenderSetup.builder(NORMAL_BILLBOARD_PIPELINE)
                                .setOitPipelines(NORMAL_BILLBOARD_OIT)
                                .withTexture("Sampler0", textureId, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                                .useLightmap()
                                .sortOnUpload()
                                .createRenderSetup());
        cache.put(textureId, created);
        return created;
    }


    private static void flushGlow(SubmitNodeCollector collector, PoseStack poseStack, TexturedQuadBatch batch, RenderType type) {
        int count = batch.count;
        if (count == 0) {
            return;
        }
        float[] data = batch.data;
        int[] argb = batch.argb;
        collector.submitCustomGeometry(poseStack, type, (pose, consumer) -> {
            for (int i = 0; i < count; i++) {
                int d = i * 5;
                int c = argb[i];
                consumer.addVertex(pose, data[d], data[d + 1], data[d + 2])
                        .setUv(data[d + 3], data[d + 4])
                        .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
            }
        });
    }

    private static void flushRimGlow(SubmitNodeCollector collector, PoseStack poseStack, NormalQuadBatch batch) {
        int count = batch.count;
        if (count == 0) {
            return;
        }
        float[] data = batch.data;
        int[] argb = batch.argb;
        collector.submitCustomGeometry(poseStack, RIM_GLOW_RENDER_TYPE, (pose, consumer) -> {
            for (int i = 0; i < count; i++) {
                int d = i * 6;
                int c = argb[i];
                consumer.addVertex(pose, data[d], data[d + 1], data[d + 2])
                        .setColor((c >>> 16) & 0xFF, (c >>> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF)
                        .setNormal(pose, data[d + 3], data[d + 4], data[d + 5]);
            }
        });
    }

    public static void drawRimGlowQuad(
            double x0, double y0, double z0, float nx0, float ny0, float nz0, int c0,
            double x1, double y1, double z1, float nx1, float ny1, float nz1, int c1,
            double x2, double y2, double z2, float nx2, float ny2, float nz2, int c2,
            double x3, double y3, double z3, float nx3, float ny3, float nz3, int c3
    ) {
        if (activeEvent == null) {
            return;
        }
        NormalQuadBatch batch = RIM_GLOW_SLOTS[slot];
        batch.ensureCapacity(4);
        batch.addQuadUnchecked(
                (float) (x0 - camX), (float) (y0 - camY), (float) (z0 - camZ), nx0, ny0, nz0, c0,
                (float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), nx1, ny1, nz1, c1,
                (float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), nx2, ny2, nz2, c2,
                (float) (x3 - camX), (float) (y3 - camY), (float) (z3 - camZ), nx3, ny3, nz3, c3
        );
    }

    public static void drawLine(Vec3 start, Vec3 end, Color color, float lineWidth) {
        drawLine(start.x, start.y, start.z, end.x, end.y, end.z, color.argb(), color.argb(), lineWidth);
    }

    public static void drawLine(Vec3 start, Vec3 end, int color, float lineWidth) {
        drawLine(start.x, start.y, start.z, end.x, end.y, end.z, color, color, lineWidth, false);
    }

    public static void drawLine(Vec3 start, Vec3 end, int color, float lineWidth, boolean additive) {
        drawLine(start.x, start.y, start.z, end.x, end.y, end.z, color, color, lineWidth, additive);
    }

    public static void drawLine(Vec3 start, Vec3 end, int startColor, int endColor, float lineWidth) {
        drawLine(start.x, start.y, start.z, end.x, end.y, end.z, startColor, endColor, lineWidth, false);
    }

    public static void drawLine(double x1, double y1, double z1, double x2, double y2, double z2, int color, float lineWidth) {
        drawLine(x1, y1, z1, x2, y2, z2, color, color, lineWidth, false);
    }

    public static void drawLine(double x1, double y1, double z1, double x2, double y2, double z2,
                                int startColor, int endColor, float lineWidth) {
        drawLine(x1, y1, z1, x2, y2, z2, startColor, endColor, lineWidth, false);
    }

    public static void drawLine(double x1, double y1, double z1, double x2, double y2, double z2,
                                int startColor, int endColor, float lineWidth, boolean additive) {
        if (activeEvent == null) {
            return;
        }
        float rx1 = (float) (x1 - camX);
        float ry1 = (float) (y1 - camY);
        float rz1 = (float) (z1 - camZ);
        float rx2 = (float) (x2 - camX);
        float ry2 = (float) (y2 - camY);
        float rz2 = (float) (z2 - camZ);

        float dx = rx2 - rx1;
        float dy = ry2 - ry1;
        float dz = rz2 - rz1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len > 1.0E-5F ? dx / len : 0.0F;
        float ny = len > 1.0E-5F ? dy / len : 1.0F;
        float nz = len > 1.0E-5F ? dz / len : 0.0F;

        LineBatch batch = additive ? ADDITIVE_LINE_SLOTS[slot] : LINE_SLOTS[slot];
        batch.add(rx1, ry1, rz1, nx, ny, nz, lineWidth, startColor);
        batch.add(rx2, ry2, rz2, nx, ny, nz, lineWidth, endColor);
    }

    public static void drawTriangle(Vec3 p1, Vec3 p2, Vec3 p3, int color) {
        drawTriangle(p1, p2, p3, color, color, color, false);
    }

    public static void drawTriangle(Vec3 p1, Vec3 p2, Vec3 p3, int c1, int c2, int c3) {
        drawTriangle(p1, p2, p3, c1, c2, c3, false);
    }

    public static void drawTriangle(Vec3 p1, Vec3 p2, Vec3 p3, int c1, int c2, int c3, boolean additive) {
        drawTriangle(p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, c1, c2, c3, additive);
    }

    public static void drawOpaqueTriangle(double x1, double y1, double z1,
                                          double x2, double y2, double z2,
                                          double x3, double y3, double z3,
                                          int c1, int c2, int c3) {
        if (activeEvent == null) {
            return;
        }
        QuadBatch batch = OPAQUE_QUAD_SLOTS[slot];
        batch.add((float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), c1 | 0xFF000000);
        batch.add((float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), c2 | 0xFF000000);
        float rx3 = (float) (x3 - camX);
        float ry3 = (float) (y3 - camY);
        float rz3 = (float) (z3 - camZ);
        int opaqueC3 = c3 | 0xFF000000;
        batch.add(rx3, ry3, rz3, opaqueC3);
        batch.add(rx3, ry3, rz3, opaqueC3);
    }

    public static void drawTriangle(double x1, double y1, double z1,
                                    double x2, double y2, double z2,
                                    double x3, double y3, double z3,
                                    int c1, int c2, int c3, boolean additive) {
        if (activeEvent == null) {
            return;
        }
        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.add((float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), c1);
        batch.add((float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), c2);
        float rx3 = (float) (x3 - camX);
        float ry3 = (float) (y3 - camY);
        float rz3 = (float) (z3 - camZ);
        batch.add(rx3, ry3, rz3, c3);
        batch.add(rx3, ry3, rz3, c3);
    }

    public static void drawQuad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int color) {
        drawQuad(p1, p2, p3, p4, color, color, color, color, false);
    }

    public static void drawQuad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int c1, int c2, int c3, int c4) {
        drawQuad(p1, p2, p3, p4, c1, c2, c3, c4, false);
    }

    public static void drawQuad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int c1, int c2, int c3, int c4, boolean additive) {
        drawQuad(p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, p4.x, p4.y, p4.z, c1, c2, c3, c4, additive);
    }

    public static void drawQuad(double x1, double y1, double z1,
                                double x2, double y2, double z2,
                                double x3, double y3, double z3,
                                double x4, double y4, double z4,
                                int color, boolean additive) {
        drawQuad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, color, color, color, color, additive);
    }

    public static void drawQuad(double x1, double y1, double z1,
                                double x2, double y2, double z2,
                                double x3, double y3, double z3,
                                double x4, double y4, double z4,
                                int c1, int c2, int c3, int c4, boolean additive) {
        if (activeEvent == null) {
            return;
        }
        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.addQuad(
                (float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), c1,
                (float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), c2,
                (float) (x3 - camX), (float) (y3 - camY), (float) (z3 - camZ), c3,
                (float) (x4 - camX), (float) (y4 - camY), (float) (z4 - camZ), c4
        );
    }

    public static void drawQuadGridRel(float[] relXyz, int stride, int segs, int color, boolean additive) {
        if (activeEvent == null || segs <= 0) {
            return;
        }
        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.ensureCapacity(segs * segs * 4);
        for (int j = 0; j < segs; j++) {
            int row0 = j * stride;
            int row1 = (j + 1) * stride;
            for (int i = 0; i < segs; i++) {
                int p00 = (row0 + i) * 3;
                int p10 = (row0 + i + 1) * 3;
                int p11 = (row1 + i + 1) * 3;
                int p01 = (row1 + i) * 3;
                batch.addQuadUnchecked(
                        relXyz[p00], relXyz[p00 + 1], relXyz[p00 + 2], color,
                        relXyz[p10], relXyz[p10 + 1], relXyz[p10 + 2], color,
                        relXyz[p11], relXyz[p11 + 1], relXyz[p11 + 2], color,
                        relXyz[p01], relXyz[p01 + 1], relXyz[p01 + 2], color
                );
            }
        }
    }

    public static void drawTexturedQuad(Identifier texture,
                                        double x1, double y1, double z1, float u1, float v1, int c1,
                                        double x2, double y2, double z2, float u2, float v2, int c2,
                                        double x3, double y3, double z3, float u3, float v3, int c3,
                                        double x4, double y4, double z4, float u4, float v4, int c4,
                                        boolean additive) {
        drawTexturedQuadRel(
                texture,
                (float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), u1, v1, c1,
                (float) (x2 - camX), (float) (y2 - camY), (float) (z2 - camZ), u2, v2, c2,
                (float) (x3 - camX), (float) (y3 - camY), (float) (z3 - camZ), u3, v3, c3,
                (float) (x4 - camX), (float) (y4 - camY), (float) (z4 - camZ), u4, v4, c4,
                additive
        );
    }

    public static void drawTexturedQuadRel(Identifier texture,
                                           float x1, float y1, float z1, float u1, float v1, int c1,
                                           float x2, float y2, float z2, float u2, float v2, int c2,
                                           float x3, float y3, float z3, float u3, float v3, int c3,
                                           float x4, float y4, float z4, float u4, float v4, int c4,
                                           boolean additive) {
        if (activeEvent == null) {
            return;
        }
        TexturedQuadBatch batch = resolveTexturedQuadBatch(texture, additive);
        batch.addQuad(
                x1, y1, z1, u1, v1, c1,
                x2, y2, z2, u2, v2, c2,
                x3, y3, z3, u3, v3, c3,
                x4, y4, z4, u4, v4, c4
        );
    }

    public static @Nullable TexturedQuadBatch getTexturedQuadBatch(Identifier texture, boolean additive) {
        if (activeEvent == null) {
            return null;
        }
        return resolveTexturedQuadBatch(texture, additive);
    }

    public static @Nullable TexturedQuadBatch getElectricGlowBatch() {
        if (activeEvent == null) {
            return null;
        }
        return ELECTRIC_GLOW_SLOTS[slot];
    }

    private static TexturedQuadBatch resolveTexturedQuadBatch(Identifier texture, boolean additive) {
        Map<Identifier, TexturedQuadBatch> target = additive ? ADDITIVE_TEXTURED_QUAD_SLOTS[slot] : TEXTURED_QUAD_SLOTS[slot];
        TexturedQuadBatch batch = target.get(texture);
        if (batch == null) {
            batch = new TexturedQuadBatch(256);
            target.put(texture, batch);
        }
        return batch;
    }

    public static void drawCircleOutline(Vec3 center, Vec3 normal, float radius, int segments, int color, float lineWidth) {
        drawCircleOutline(center, normal, radius, segments, color, lineWidth, false);
    }

    public static void drawCircleOutline(Vec3 center, Vec3 normal, float radius, int segments,
                                         int color, float lineWidth, boolean additive) {
        if (activeEvent == null || segments < 3 || radius <= 0.0F) {
            return;
        }
        double nl = normal.lengthSqr();
        double nx = nl > 1.0E-8 ? normal.x / Math.sqrt(nl) : 0.0;
        double ny = nl > 1.0E-8 ? normal.y / Math.sqrt(nl) : 1.0;
        double nz = nl > 1.0E-8 ? normal.z / Math.sqrt(nl) : 0.0;

        double upX = Math.abs(ny) < 0.99 ? 0.0 : 1.0;
        double upY = Math.abs(ny) < 0.99 ? 1.0 : 0.0;
        double ux = ny * 0.0 - nz * upY;
        double uy = nz * upX - nx * 0.0;
        double uz = nx * upY - ny * upX;
        double uInv = 1.0 / Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux *= uInv;
        uy *= uInv;
        uz *= uInv;

        double vx = ny * uz - nz * uy;
        double vy = nz * ux - nx * uz;
        double vz = nx * uy - ny * ux;

        double step = (Math.PI * 2.0) / segments;
        double cosStep = Math.cos(step);
        double sinStep = Math.sin(step);
        double c = 1.0;
        double s = 0.0;

        float rcx = (float) (center.x - camX);
        float rcy = (float) (center.y - camY);
        float rcz = (float) (center.z - camZ);
        float prevX = (float) (rcx + ux * radius);
        float prevY = (float) (rcy + uy * radius);
        float prevZ = (float) (rcz + uz * radius);

        LineBatch batch = additive ? ADDITIVE_LINE_SLOTS[slot] : LINE_SLOTS[slot];
        batch.ensureCapacity(segments * 2);
        for (int i = 1; i <= segments; i++) {
            double nextC = i == segments ? 1.0 : c * cosStep - s * sinStep;
            double nextS = i == segments ? 0.0 : s * cosStep + c * sinStep;
            c = nextC;
            s = nextS;

            float nextX = (float) (rcx + (ux * c + vx * s) * radius);
            float nextY = (float) (rcy + (uy * c + vy * s) * radius);
            float nextZ = (float) (rcz + (uz * c + vz * s) * radius);
            float dx = nextX - prevX;
            float dy = nextY - prevY;
            float dz = nextZ - prevZ;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float lnx = len > 1.0E-5F ? dx / len : 0.0F;
            float lny = len > 1.0E-5F ? dy / len : 1.0F;
            float lnz = len > 1.0E-5F ? dz / len : 0.0F;
            batch.addUnchecked(prevX, prevY, prevZ, lnx, lny, lnz, lineWidth, color);
            batch.addUnchecked(nextX, nextY, nextZ, lnx, lny, lnz, lineWidth, color);
            prevX = nextX;
            prevY = nextY;
            prevZ = nextZ;
        }
    }

    public static void drawRing(Vec3 center, Vec3 normal, float innerRadius, float outerRadius, int segments,
                                int innerColor, int outerColor) {
        drawRing(center, normal, innerRadius, outerRadius, segments, innerColor, outerColor, false);
    }

    public static void drawRing(Vec3 center, Vec3 normal, float innerRadius, float outerRadius, int segments,
                                int innerColor, int outerColor, boolean additive) {
        if (activeEvent == null || segments < 3 || outerRadius <= 0.0F) {
            return;
        }
        double nl = normal.lengthSqr();
        double nx = nl > 1.0E-8 ? normal.x / Math.sqrt(nl) : 0.0;
        double ny = nl > 1.0E-8 ? normal.y / Math.sqrt(nl) : 1.0;
        double nz = nl > 1.0E-8 ? normal.z / Math.sqrt(nl) : 0.0;

        double upX = Math.abs(ny) < 0.99 ? 0.0 : 1.0;
        double upY = Math.abs(ny) < 0.99 ? 1.0 : 0.0;
        double ux = -nz * upY;
        double uy = nz * upX;
        double uz = nx * upY - ny * upX;
        double uInv = 1.0 / Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux *= uInv;
        uy *= uInv;
        uz *= uInv;

        double vx = ny * uz - nz * uy;
        double vy = nz * ux - nx * uz;
        double vz = nx * uy - ny * ux;

        double step = (Math.PI * 2.0) / segments;
        double cosStep = Math.cos(step);
        double sinStep = Math.sin(step);
        double c = 1.0;
        double s = 0.0;

        float prevInX = (float) (center.x - camX + ux * innerRadius);
        float prevInY = (float) (center.y - camY + uy * innerRadius);
        float prevInZ = (float) (center.z - camZ + uz * innerRadius);
        float prevOutX = (float) (center.x - camX + ux * outerRadius);
        float prevOutY = (float) (center.y - camY + uy * outerRadius);
        float prevOutZ = (float) (center.z - camZ + uz * outerRadius);

        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.ensureCapacity(segments * 4);
        double relCx = center.x - camX;
        double relCy = center.y - camY;
        double relCz = center.z - camZ;

        for (int i = 1; i <= segments; i++) {
            double nextC = i == segments ? 1.0 : c * cosStep - s * sinStep;
            double nextS = i == segments ? 0.0 : s * cosStep + c * sinStep;
            c = nextC;
            s = nextS;

            double dirX = ux * c + vx * s;
            double dirY = uy * c + vy * s;
            double dirZ = uz * c + vz * s;
            float nextInX = (float) (relCx + dirX * innerRadius);
            float nextInY = (float) (relCy + dirY * innerRadius);
            float nextInZ = (float) (relCz + dirZ * innerRadius);
            float nextOutX = (float) (relCx + dirX * outerRadius);
            float nextOutY = (float) (relCy + dirY * outerRadius);
            float nextOutZ = (float) (relCz + dirZ * outerRadius);

            batch.addQuadUnchecked(
                    prevInX, prevInY, prevInZ, innerColor,
                    prevOutX, prevOutY, prevOutZ, outerColor,
                    nextOutX, nextOutY, nextOutZ, outerColor,
                    nextInX, nextInY, nextInZ, innerColor
            );

            prevInX = nextInX;
            prevInY = nextInY;
            prevInZ = nextInZ;
            prevOutX = nextOutX;
            prevOutY = nextOutY;
            prevOutZ = nextOutZ;
        }
    }

    public static void drawFilledCircle(Vec3 center, Vec3 normal, float radius, int segments, int centerColor, int edgeColor) {
        drawFilledCircle(center, normal, radius, segments, centerColor, edgeColor, false);
    }

    public static void drawFilledCircle(Vec3 center, Vec3 normal, float radius, int segments,
                                        int centerColor, int edgeColor, boolean additive) {
        if (activeEvent == null || segments < 3 || radius <= 0.0F) {
            return;
        }
        double nl = normal.lengthSqr();
        double nx = nl > 1.0E-8 ? normal.x / Math.sqrt(nl) : 0.0;
        double ny = nl > 1.0E-8 ? normal.y / Math.sqrt(nl) : 1.0;
        double nz = nl > 1.0E-8 ? normal.z / Math.sqrt(nl) : 0.0;

        double upX = Math.abs(ny) < 0.99 ? 0.0 : 1.0;
        double upY = Math.abs(ny) < 0.99 ? 1.0 : 0.0;
        double ux = -nz * upY;
        double uy = nz * upX;
        double uz = nx * upY - ny * upX;
        double uInv = 1.0 / Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux *= uInv;
        uy *= uInv;
        uz *= uInv;

        double vx = ny * uz - nz * uy;
        double vy = nz * ux - nx * uz;
        double vz = nx * uy - ny * ux;

        double step = (Math.PI * 2.0) / segments;
        double cosStep = Math.cos(step);
        double sinStep = Math.sin(step);
        double c = 1.0;
        double s = 0.0;

        float rcx = (float) (center.x - camX);
        float rcy = (float) (center.y - camY);
        float rcz = (float) (center.z - camZ);
        float prevX = (float) (rcx + ux * radius);
        float prevY = (float) (rcy + uy * radius);
        float prevZ = (float) (rcz + uz * radius);

        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.ensureCapacity(segments * 4);
        for (int i = 1; i <= segments; i++) {
            double nextC = i == segments ? 1.0 : c * cosStep - s * sinStep;
            double nextS = i == segments ? 0.0 : s * cosStep + c * sinStep;
            c = nextC;
            s = nextS;

            float nextX = (float) (rcx + (ux * c + vx * s) * radius);
            float nextY = (float) (rcy + (uy * c + vy * s) * radius);
            float nextZ = (float) (rcz + (uz * c + vz * s) * radius);

            batch.addQuadUnchecked(
                    rcx, rcy, rcz, centerColor,
                    prevX, prevY, prevZ, edgeColor,
                    nextX, nextY, nextZ, edgeColor,
                    nextX, nextY, nextZ, edgeColor
            );

            prevX = nextX;
            prevY = nextY;
            prevZ = nextZ;
        }
    }

    public static void drawFilledBox(AABB box, Color color) {
        drawFilledBox(box, color.argb(), false);
    }

    public static void drawFilledBox(AABB box, Color color, boolean additive) {
        drawFilledBox(box, color.argb(), additive);
    }

    public static void drawFilledBox(AABB box, int color) {
        drawFilledBox(box, color, false);
    }

    public static void drawFilledBox(AABB box, int color, boolean additive) {
        drawFilledBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, color, additive);
    }

    public static void drawFilledBox(double minX, double minY, double minZ,
                                     double maxX, double maxY, double maxZ,
                                     int color, boolean additive) {
        drawFilledBoxRel(
                (float) (minX - camX), (float) (minY - camY), (float) (minZ - camZ),
                (float) (maxX - camX), (float) (maxY - camY), (float) (maxZ - camZ),
                color, additive
        );
    }

    public static void drawFilledBoxRel(float x0, float y0, float z0,
                                        float x1, float y1, float z1,
                                        int color, boolean additive) {
        if (activeEvent == null) {
            return;
        }
        QuadBatch batch = additive ? ADDITIVE_QUAD_SLOTS[slot] : QUAD_SLOTS[slot];
        batch.ensureCapacity(24);
        batch.addQuadUnchecked(x0, y0, z0, color, x1, y0, z0, color, x1, y0, z1, color, x0, y0, z1, color);
        batch.addQuadUnchecked(x0, y1, z0, color, x0, y1, z1, color, x1, y1, z1, color, x1, y1, z0, color);
        batch.addQuadUnchecked(x0, y0, z0, color, x0, y1, z0, color, x1, y1, z0, color, x1, y0, z0, color);
        batch.addQuadUnchecked(x0, y0, z1, color, x1, y0, z1, color, x1, y1, z1, color, x0, y1, z1, color);
        batch.addQuadUnchecked(x0, y0, z0, color, x0, y0, z1, color, x0, y1, z1, color, x0, y1, z0, color);
        batch.addQuadUnchecked(x1, y0, z0, color, x1, y1, z0, color, x1, y1, z1, color, x1, y0, z1, color);
    }

    public static void drawBoxOutline(AABB box, Color color, float lineWidth) {
        drawBoxOutline(box, color.argb(), lineWidth, false);
    }

    public static void drawBoxOutline(AABB box, Color color, float lineWidth, boolean additive) {
        drawBoxOutline(box, color.argb(), lineWidth, additive);
    }

    public static void drawBoxOutline(AABB box, int color, float lineWidth) {
        drawBoxOutline(box, color, lineWidth, false);
    }

    public static void drawBoxOutline(AABB box, int color, float lineWidth, boolean additive) {
        drawBoxOutline(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, color, lineWidth, additive);
    }

    public static void drawBoxOutline(double x0, double y0, double z0,
                                      double x1, double y1, double z1,
                                      int color, float lineWidth, boolean additive) {
        if (activeEvent == null) {
            return;
        }
        float rx0 = (float) (x0 - camX);
        float ry0 = (float) (y0 - camY);
        float rz0 = (float) (z0 - camZ);
        float rx1 = (float) (x1 - camX);
        float ry1 = (float) (y1 - camY);
        float rz1 = (float) (z1 - camZ);

        float sx = rx1 >= rx0 ? 1.0F : -1.0F;
        float sy = ry1 >= ry0 ? 1.0F : -1.0F;
        float sz = rz1 >= rz0 ? 1.0F : -1.0F;

        LineBatch batch = additive ? ADDITIVE_LINE_SLOTS[slot] : LINE_SLOTS[slot];
        batch.ensureCapacity(24);

        batch.addUnchecked(rx0, ry0, rz0, sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz0, sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz0, 0.0F, 0.0F, sz, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz1, 0.0F, 0.0F, sz, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz1, -sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry0, rz1, -sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry0, rz1, 0.0F, 0.0F, -sz, lineWidth, color);
        batch.addUnchecked(rx0, ry0, rz0, 0.0F, 0.0F, -sz, lineWidth, color);

        batch.addUnchecked(rx0, ry1, rz0, sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz0, sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz0, 0.0F, 0.0F, sz, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz1, 0.0F, 0.0F, sz, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz1, -sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry1, rz1, -sx, 0.0F, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry1, rz1, 0.0F, 0.0F, -sz, lineWidth, color);
        batch.addUnchecked(rx0, ry1, rz0, 0.0F, 0.0F, -sz, lineWidth, color);

        batch.addUnchecked(rx0, ry0, rz0, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry1, rz0, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz0, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz0, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry0, rz1, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx1, ry1, rz1, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry0, rz1, 0.0F, sy, 0.0F, lineWidth, color);
        batch.addUnchecked(rx0, ry1, rz1, 0.0F, sy, 0.0F, lineWidth, color);
    }


    public static final String BLOOM = "Bloom";
    private static final Identifier BLOOM_SPRITE = Identifier.fromNamespaceAndPath("redux", "core/bloom_emission");

    public static @Nullable Identifier resolveGlowTexture(String mode) {
        return BLOOM.equals(mode) ? BLOOM_SPRITE : resolveGlowTexture();
    }

    public static void drawBloomDecal(Vec3 center, double width, double length, double angle, int color) {
        if (activeEvent == null || (color >>> 24) == 0) return;
        Vec3 right = new Vec3(Math.cos(angle) * width * 0.75, 0, Math.sin(angle) * width * 0.75);
        Vec3 up = new Vec3(-Math.sin(angle) * length * 0.75, 0, Math.cos(angle) * length * 0.75);
        ChinaHatBlurRenderer.addBloomSprite(center.subtract(camX, camY, camZ), right, up, color, color);
    }

    public static @Nullable Identifier resolveGlowTexture() {
        Identifier cached = ASSET_TEXTURES.get("world_glow");
        if (cached != null) {
            return cached;
        }
        final int size = 256;
        NativeImage image = new NativeImage(size, size, false);
        float invHalf = 2.0F / (size - 1);
        for (int y = 0; y < size; y++) {
            float dy = y * invHalf - 1.0F;
            float dy2 = dy * dy;
            for (int x = 0; x < size; x++) {
                float dx = x * invHalf - 1.0F;
                float d2 = dx * dx + dy2;
                int alpha = 0;
                if (d2 < 1.0F) {
                    float ndv = (float) Math.sqrt(1.0F - d2);
                    float edgeT = Math.clamp(ndv / 0.36F, 0.0F, 1.0F);
                    float edgeFade = edgeT * edgeT * (3.0F - 2.0F * edgeT);
                    float glow = (float) Math.exp(-d2 * 6.8) * edgeFade;
                    int hash = ((x * 374761393 + y * 668265263) ^ (x * y * 1274126177)) & 0xFF;
                    float dither = (hash / 255.0F - 0.5F) * 0.004F;
                    alpha = Math.clamp(Math.round((glow + dither * glow) * 255.0F), 0, 255);
                }
                image.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("redux", "world/world_glow");
        DynamicTexture dynamicTexture = new DynamicTexture(() -> "redux_world_glow", image);
        Minecraft.getInstance().getTextureManager().register(id, dynamicTexture);
        ASSET_TEXTURES.put("world_glow", id);
        return id;
    }

    public static @Nullable Identifier resolveAssetTexture(String key, String... resourcePaths) {
        String cleanKey = key.toLowerCase(java.util.Locale.ROOT);
        Identifier cached = ASSET_TEXTURES.get(cleanKey);
        if (cached != null) {
            return cached;
        }
        for (String path : resourcePaths) {
            try (InputStream stream = Render3DUtils.class.getResourceAsStream(path)) {
                if (stream == null) {
                    continue;
                }
                NativeImage image = NativeImage.read(stream);
                Identifier id = Identifier.fromNamespaceAndPath("redux", "world/" + cleanKey);
                DynamicTexture dynamicTexture = new DynamicTexture(() -> "redux_" + cleanKey, image);
                Minecraft.getInstance().getTextureManager().register(id, dynamicTexture);
                ASSET_TEXTURES.put(cleanKey, id);
                return id;
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    public static void drawTexturedBillboard(Identifier texture, Vec3 worldPos, float size, float rollRad, int argb) {
        drawTexturedBillboard(texture, worldPos.x, worldPos.y, worldPos.z, size, rollRad, argb, false);
    }

    public static void drawTexturedBillboard(Identifier texture, Vec3 worldPos, float size,
                                             float rollRad, int argb, boolean additive) {
        drawTexturedBillboard(texture, worldPos.x, worldPos.y, worldPos.z, size, rollRad, argb, additive);
    }

    public static void drawTexturedBillboard(Identifier texture, double wx, double wy, double wz, float size,
                                             float rollRad, int argb, boolean additive) {
        drawTexturedBillboard(texture, wx, wy, wz, size, rollRad, argb, argb, 0.0F, additive);
    }

    public static void drawTexturedBillboard(Identifier texture, double wx, double wy, double wz, float size,
                                             float rollRad, int argb1, int argb2, float gradPhase, boolean additive) {
        if (activeEvent == null || size <= 0.0F || ((argb1 >>> 24) == 0 && (argb2 >>> 24) == 0)) {
            return;
        }
        if (BLOOM_SPRITE.equals(texture)) {
            Quaternionf rotation = new Quaternionf(activeEvent.camera().orientation).rotateZ(rollRad);
            Vector3f right = rotation.transform(new Vector3f(size * 0.5F, 0, 0));
            Vector3f up = rotation.transform(new Vector3f(0, size * 0.5F, 0));
            ChinaHatBlurRenderer.addBloomSprite(new Vec3(wx - camX, wy - camY, wz - camZ),
                    new Vec3(right.x, right.y, right.z), new Vec3(up.x, up.y, up.z), argb1, argb2);
            return;
        }
        Map<Identifier, BillboardBatch> target = additive ? ADDITIVE_BILLBOARD_SLOTS[slot] : BILLBOARD_SLOTS[slot];
        BillboardBatch batch = target.get(texture);
        if (batch == null) {
            batch = new BillboardBatch(64);
            target.put(texture, batch);
        }
        batch.add(
                (float) (wx - camX),
                (float) (wy - camY),
                (float) (wz - camZ),
                size * 0.5F,
                rollRad,
                argb1,
                argb2
        );
    }

    public static void drawBox(AABB box, int fillColor, int outlineColor, float lineWidth) {
        drawBox(box, fillColor, outlineColor, lineWidth, false);
    }

    public static void drawBox(AABB box, int fillColor, int outlineColor, float lineWidth, boolean additive) {
        drawFilledBox(box, fillColor, additive);
        drawBoxOutline(box, outlineColor, lineWidth, additive);
    }

    private static final class QuadBatch {
        float[] xyz;
        int[] argb;
        int count;

        QuadBatch(int initialVertices) {
            this.xyz = new float[initialVertices * 3];
            this.argb = new int[initialVertices];
        }

        void ensureCapacity(int additionalVertices) {
            int required = count + additionalVertices;
            if (required <= argb.length) {
                return;
            }
            int nextCap = Math.max(argb.length << 1, required);
            xyz = Arrays.copyOf(xyz, nextCap * 3);
            argb = Arrays.copyOf(argb, nextCap);
        }

        void add(float x, float y, float z, int color) {
            ensureCapacity(1);
            int idx = count;
            int p = idx * 3;
            xyz[p] = x;
            xyz[p + 1] = y;
            xyz[p + 2] = z;
            transformVertices(xyz, p, 1, false);
            argb[idx] = color;
            count = idx + 1;
        }

        void addQuad(float x0, float y0, float z0, int c0,
                     float x1, float y1, float z1, int c1,
                     float x2, float y2, float z2, int c2,
                     float x3, float y3, float z3, int c3) {
            ensureCapacity(4);
            addQuadUnchecked(x0, y0, z0, c0, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
        }

        void addQuadUnchecked(float x0, float y0, float z0, int c0,
                              float x1, float y1, float z1, int c1,
                              float x2, float y2, float z2, int c2,
                              float x3, float y3, float z3, int c3) {
            int idx = count;
            int p = idx * 3;
            xyz[p] = x0; xyz[p + 1] = y0; xyz[p + 2] = z0;
            xyz[p + 3] = x1; xyz[p + 4] = y1; xyz[p + 5] = z1;
            xyz[p + 6] = x2; xyz[p + 7] = y2; xyz[p + 8] = z2;
            xyz[p + 9] = x3; xyz[p + 10] = y3; xyz[p + 11] = z3;
            transformVertices(xyz, p, 4, false);
            argb[idx] = c0;
            argb[idx + 1] = c1;
            argb[idx + 2] = c2;
            argb[idx + 3] = c3;
            count = idx + 4;
        }
    }

    private static final class LineBatch {
        float[] data;
        int[] argb;
        int count;

        LineBatch(int initialVertices) {
            this.data = new float[initialVertices * 7];
            this.argb = new int[initialVertices];
        }

        void ensureCapacity(int additionalVertices) {
            int required = count + additionalVertices;
            if (required <= argb.length) {
                return;
            }
            int nextCap = Math.max(argb.length << 1, required);
            data = Arrays.copyOf(data, nextCap * 7);
            argb = Arrays.copyOf(argb, nextCap);
        }

        void add(float x, float y, float z, float nx, float ny, float nz, float width, int color) {
            ensureCapacity(1);
            addUnchecked(x, y, z, nx, ny, nz, width, color);
        }

        void addUnchecked(float x, float y, float z, float nx, float ny, float nz, float width, int color) {
            int idx = count;
            int d = idx * 7;
            data[d] = x;
            data[d + 1] = y;
            data[d + 2] = z;
            data[d + 3] = nx;
            data[d + 4] = ny;
            data[d + 5] = nz;
            data[d + 6] = width;
            argb[idx] = color;
            count = idx + 1;
        }
    }

    private static final class BillboardBatch {
        float[] data;
        int[] argb;
        int[] argb2;
        int count;

        BillboardBatch(int initialQuads) {
            this.data = new float[initialQuads * 5];
            this.argb = new int[initialQuads];
            this.argb2 = new int[initialQuads];
        }

        void add(float x, float y, float z, float halfSize, float roll, int color1, int color2) {
            int idx = count;
            if (idx == argb.length) {
                int nextCap = argb.length << 1;
                data = Arrays.copyOf(data, nextCap * 5);
                argb = Arrays.copyOf(argb, nextCap);
                argb2 = Arrays.copyOf(argb2, nextCap);
            }
            int d = idx * 5;
            data[d] = x;
            data[d + 1] = y;
            data[d + 2] = z;
            data[d + 3] = halfSize;
            data[d + 4] = roll;
            argb[idx] = color1;
            argb2[idx] = color2;
            count = idx + 1;
        }
    }

    public static final class TexturedQuadBatch {
        float[] data;
        int[] argb;
        int count;

        TexturedQuadBatch(int initialVertices) {
            this.data = new float[initialVertices * 5];
            this.argb = new int[initialVertices];
        }

        public void ensureCapacity(int additionalVertices) {
            int required = count + additionalVertices;
            if (required <= argb.length) {
                return;
            }
            int nextCap = Math.max(argb.length << 1, required);
            data = Arrays.copyOf(data, nextCap * 5);
            argb = Arrays.copyOf(argb, nextCap);
        }

        public void addQuad(float x0, float y0, float z0, float u0, float v0, int c0,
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

        public void addQuadUnchecked(float x0, float y0, float z0, float u0, float v0, int c0,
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

    private static final class NormalQuadBatch {
        float[] data;
        int[] argb;
        int count;

        NormalQuadBatch(int initialVertices) {
            this.data = new float[initialVertices * 6];
            this.argb = new int[initialVertices];
        }

        void ensureCapacity(int additionalVertices) {
            int required = count + additionalVertices;
            if (required <= argb.length) {
                return;
            }
            int nextCap = Math.max(argb.length << 1, required);
            data = Arrays.copyOf(data, nextCap * 6);
            argb = Arrays.copyOf(argb, nextCap);
        }

        void addQuadUnchecked(
                float x0, float y0, float z0, float nx0, float ny0, float nz0, int c0,
                float x1, float y1, float z1, float nx1, float ny1, float nz1, int c1,
                float x2, float y2, float z2, float nx2, float ny2, float nz2, int c2,
                float x3, float y3, float z3, float nx3, float ny3, float nz3, int c3
        ) {
            int idx = count;
            int d = idx * 6;
            data[d] = x0; data[d + 1] = y0; data[d + 2] = z0; data[d + 3] = nx0; data[d + 4] = ny0; data[d + 5] = nz0;
            data[d + 6] = x1; data[d + 7] = y1; data[d + 8] = z1; data[d + 9] = nx1; data[d + 10] = ny1; data[d + 11] = nz1;
            data[d + 12] = x2; data[d + 13] = y2; data[d + 14] = z2; data[d + 15] = nx2; data[d + 16] = ny2; data[d + 17] = nz2;
            data[d + 18] = x3; data[d + 19] = y3; data[d + 20] = z3; data[d + 21] = nx3; data[d + 22] = ny3; data[d + 23] = nz3;
            transformVertices(data, d, 4, true);
            argb[idx] = c0;
            argb[idx + 1] = c1;
            argb[idx + 2] = c2;
            argb[idx + 3] = c3;
            count = idx + 4;
        }
    }
}
