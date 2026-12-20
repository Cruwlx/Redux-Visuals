package com.ion.redux.client.render.sky;

import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class SkyShaderRenderer {
    public enum Mode {
        OFF,
        PLASMA,
        AURORA
    }

    private static final Identifier SKY_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/sky_shader");

    private static final ColorTargetState ADDITIVE_TARGET = new ColorTargetState(new BlendFunction(
            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
    ));

    private static final RenderPipeline PLASMA_ADDITIVE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/sky_shader_plasma_additive"))
                    .withVertexShader(SKY_SHADER_ID)
                    .withFragmentShader(SKY_SHADER_ID)
                    .withShaderDefine("SKY_PLASMA")
                    .withShaderDefine("SKY_ADDITIVE")
                    .withVertexBinding(0, DefaultVertexFormat.POSITION)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(ADDITIVE_TARGET)
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline AURORA_ADDITIVE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/sky_shader_aurora_additive"))
                    .withVertexShader(SKY_SHADER_ID)
                    .withFragmentShader(SKY_SHADER_ID)
                    .withShaderDefine("SKY_AURORA")
                    .withShaderDefine("SKY_ADDITIVE")
                    .withVertexBinding(0, DefaultVertexFormat.POSITION)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(ADDITIVE_TARGET)
                    .withCull(false)
                    .build()
    );

    private static final long START_NANOS = System.nanoTime();
    private static final Matrix4f IDENTITY_TEX_MAT = new Matrix4f();
    private static final Vector4f COLOR_MODULATOR = new Vector4f();
    private static final Vector3f MODEL_OFFSET = new Vector3f();

    private static @Nullable GpuBuffer skyCubeBuffer;

    private SkyShaderRenderer() {
    }

    public static void init() {
    }

    public static void render(RenderTarget renderTarget, GpuBufferSlice fogBuffer, Mode mode, Color color) {
        if (mode == Mode.OFF) {
            return;
        }

        RenderPipeline pipeline = switch (mode) {
            case PLASMA -> PLASMA_ADDITIVE_PIPELINE;
            case AURORA -> AURORA_ADDITIVE_PIPELINE;
            case OFF -> null;
        };
        if (pipeline == null) {
            return;
        }

        GpuBuffer vertexBuffer = ensureCubeBuffer();
        RenderSystem.AutoStorageIndexBuffer quadIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = quadIndices.getBuffer(36);

        float timeSec = (float) ((System.nanoTime() - START_NANOS) / 1.0E9);
        COLOR_MODULATOR.set(
                color.red() / 255.0F,
                color.green() / 255.0F,
                color.blue() / 255.0F,
                color.alpha() / 255.0F
        );
        float auroraAngle = timeSec * 0.06F;
        MODEL_OFFSET.set(timeSec, (float) Math.cos(auroraAngle), (float) Math.sin(auroraAngle));
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(RenderSystem.getModelViewMatrixCopy(), COLOR_MODULATOR, MODEL_OFFSET, IDENTITY_TEX_MAT);

        RenderSystem.setShaderFog(fogBuffer);
        GpuTextureView colorView = renderTarget.getColorTextureView();
        GpuTextureView depthView = renderTarget.getDepthTextureView();

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "SkyShader",
                colorView,
                Optional.empty(),
                depthView,
                OptionalDouble.empty()
        )) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setVertexBuffer(0, vertexBuffer.slice());
            pass.setIndexBuffer(indexBuffer, quadIndices.type());
            pass.drawIndexed(36, 1, 0, 0, 0);
        }
    }

    private static GpuBuffer ensureCubeBuffer() {
        if (skyCubeBuffer != null && !skyCubeBuffer.isClosed()) {
            return skyCubeBuffer;
        }
        int vertexSize = DefaultVertexFormat.POSITION.getVertexSize();
        try (ByteBufferBuilder allocator = ByteBufferBuilder.exactlySized(24 * vertexSize)) {
            BufferBuilder builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
            for (int face = 0; face < 6; face++) {
                Matrix4f rot = new Matrix4f();
                switch (face) {
                    case 1 -> rot.rotationX((float) (Math.PI * 0.5));
                    case 2 -> rot.rotationX((float) (-Math.PI * 0.5));
                    case 3 -> rot.rotationX((float) Math.PI);
                    case 4 -> rot.rotationZ((float) (Math.PI * 0.5));
                    case 5 -> rot.rotationZ((float) (-Math.PI * 0.5));
                    default -> {
                    }
                }
                builder.addVertex(rot, -10.0F, -10.0F, -10.0F);
                builder.addVertex(rot, -10.0F, -10.0F, 10.0F);
                builder.addVertex(rot, 10.0F, -10.0F, 10.0F);
                builder.addVertex(rot, 10.0F, -10.0F, -10.0F);
            }
            try (MeshData mesh = builder.buildOrThrow()) {
                skyCubeBuffer = RenderSystem.getDevice().createBuffer(
                        () -> "SkyShader cube vertex buffer",
                        GpuBuffer.USAGE_VERTEX,
                        mesh.vertexBuffer()
                );
            }
        }
        return skyCubeBuffer;
    }
}
