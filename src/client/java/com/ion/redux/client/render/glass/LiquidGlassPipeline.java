package com.ion.redux.client.render.glass;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class LiquidGlassPipeline {
    public static final float PADDING = 2.0F;

    public static final RenderPipeline INSTANCE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/liquid_glass"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/liquid_glass"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/liquid_glass"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                    .build()
    );

    private LiquidGlassPipeline() {
    }

    public static void init() {
    }
}
