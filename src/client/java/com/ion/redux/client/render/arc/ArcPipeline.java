package com.ion.redux.client.render.arc;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class ArcPipeline {
    public static final float PADDING = 1.5F;

    public static final RenderPipeline INSTANCE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/arc"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/arc"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/arc"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                    .build()
    );

    public static final RenderPipeline ADDITIVE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/arc_additive"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/arc"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/arc"))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                    .build()
    );

    private ArcPipeline() {
    }

    public static void init() {
    }
}
