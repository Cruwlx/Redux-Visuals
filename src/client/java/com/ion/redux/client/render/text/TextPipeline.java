package com.ion.redux.client.render.text;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class TextPipeline {
    public static final RenderPipeline INSTANCE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/text"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/text"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/text"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                    .build()
    );

    private TextPipeline() {
    }

    public static void init() {
    }
}
