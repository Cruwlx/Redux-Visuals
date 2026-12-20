package com.ion.redux.client.render.head;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class PlayerHeadPipeline {
    public static final float PADDING = 1.0F;

    public static final RenderPipeline INSTANCE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/player_head"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/head"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/head"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                    .build()
    );

    private PlayerHeadPipeline() {
    }

    public static void init() {
    }
}
