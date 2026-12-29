package com.ion.redux.client.render.glass;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class LiquidGlassPipeline {
    public static final float PADDING = 2.0F;

    public static final RenderPipeline INSTANCE = create(false);
    public static final RenderPipeline REFRACTION = create(true);

    private static RenderPipeline create(boolean sharp) {
        RenderPipeline.Builder builder =
            RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", sharp ? "pipeline/liquid_refraction" : "pipeline/liquid_glass"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("redux", "core/liquid_glass"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("redux", "core/liquid_glass"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR);
        if (sharp) builder.withShaderDefine("SHARP_REFRACTION");
        return RenderPipelines.register(builder.build());
    }

    private LiquidGlassPipeline() {
    }

    public static void init() {
    }
}
