package com.ion.redux.client.render.hit;

import com.ion.redux.client.modules.visuals.HitColor;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class HitColorRenderer {
    public enum ShaderMode {
        OFF,
        PLASMA,
        AURORA
    }

    private static final int OVERLAY_ORDER = 10;
    private static final int MAX_CACHED_RENDER_TYPES = 256;
    private static final DepthStencilState OVERLAY_DEPTH = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
    private static final ColorTargetState ADDITIVE_TARGET = new ColorTargetState(new BlendFunction(
            BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE
    ));

    private static final Identifier HIT_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/hit_color");

    private static final Matrix4f TIME_MATRIX = new Matrix4f();
    private static final TextureTransform SHADER_TIME_TRANSFORM = new TextureTransform("redux_hit_time", HitColorRenderer::updateTimeMatrix);

    private static final RenderPipeline COLOR_ADDITIVE_PIPELINE = buildOverlayPipeline("hit_color_additive", null);
    private static final OitPipelineSet COLOR_ADDITIVE_OIT = buildOverlayOit("redux_hit_color_additive", null);

    private static final RenderPipeline PLASMA_ADDITIVE_PIPELINE = buildOverlayPipeline("hit_plasma_additive", "HIT_PLASMA");
    private static final OitPipelineSet PLASMA_ADDITIVE_OIT = buildOverlayOit("redux_hit_plasma_additive", "HIT_PLASMA");

    private static final RenderPipeline AURORA_ADDITIVE_PIPELINE = buildOverlayPipeline("hit_aurora_additive", "HIT_AURORA");
    private static final OitPipelineSet AURORA_ADDITIVE_OIT = buildOverlayOit("redux_hit_aurora_additive", "HIT_AURORA");

    private static final Map<ShaderMode, Map<Identifier, RenderType>> ADDITIVE_RENDER_TYPES = new EnumMap<>(ShaderMode.class);

    static {
        for (ShaderMode mode : ShaderMode.values()) {
            ADDITIVE_RENDER_TYPES.put(mode, new HashMap<>());
        }
    }

    private static @Nullable LivingEntityRenderState activeEntityState;
    private static @Nullable SubmitNodeCollector activeCollector;
    private static boolean submittingOverlay;

    private static long lastTimeNanos;
    private static float accumulatedTime;

    private HitColorRenderer() {
    }

    private static RenderPipeline buildOverlayPipeline(String name, @Nullable String shaderDefine) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                .withVertexShader(HIT_SHADER_ID)
                .withFragmentShader(HIT_SHADER_ID)
                .withDepthStencilState(OVERLAY_DEPTH)
                .withColorTargetState(ADDITIVE_TARGET)
                .withShaderDefine("HIT_ADDITIVE")
                .withCull(false);
        if (shaderDefine != null) {
            builder.withShaderDefine(shaderDefine);
        }
        return RenderPipelines.register(builder.build());
    }

    private static OitPipelineSet buildOverlayOit(String name, @Nullable String shaderDefine) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.OIT_ENTITY_SNIPPET)
                .withVertexShader(HIT_SHADER_ID)
                .withFragmentShader(HIT_SHADER_ID)
                .withShaderDefine("OIT_ADDITIVE")
                .withShaderDefine("HIT_ADDITIVE")
                .withCull(false);
        if (shaderDefine != null) {
            builder.withShaderDefine(shaderDefine);
        }
        return RenderPipelines.register(OitPipelineSet.builder(name, builder).build());
    }

    private static Matrix4f updateTimeMatrix() {
        long now = System.nanoTime();
        if (lastTimeNanos != 0L) {
            float dt = Math.clamp((now - lastTimeNanos) / 1.0E9F, 0.0F, 0.05F);
            accumulatedTime += dt * HitColor.getShaderSpeed();
        }
        lastTimeNanos = now;

        float auroraAngle = accumulatedTime * 0.06F;
        TIME_MATRIX.identity()
                .m00(accumulatedTime)
                .m11((float) Math.cos(auroraAngle))
                .m22((float) Math.sin(auroraAngle));
        return TIME_MATRIX;
    }

    public static void beginEntity(LivingEntityRenderState state, SubmitNodeCollector collector) {
        if (HitColor.shouldApply(state)) {
            activeEntityState = state;
            activeCollector = collector;
        } else {
            activeEntityState = null;
            activeCollector = null;
        }
    }

    public static void endEntity() {
        activeEntityState = null;
        activeCollector = null;
    }

    public static boolean isEntityActive() {
        return activeEntityState != null && activeCollector != null && !submittingOverlay;
    }

    public static <S> void onSubmitModel(
            Model<? super S> model,
            S state,
            PoseStack poseStack,
            RenderType originalRenderType,
            int lightCoords,
            @Nullable Object uvMapping
    ) {
        if (!isEntityActive() || originalRenderType.isOutline() || uvMapping != null) {
            return;
        }
        Identifier texture = ((RenderTypeAccessor) (Object) originalRenderType).redux$primaryTexture();
        if (texture == null || texture.getPath().contains("glint")) {
            return;
        }
        LivingEntityRenderState entityState = activeEntityState;
        SubmitNodeCollector collector = activeCollector;
        if (entityState == null || collector == null) {
            return;
        }

        Color baseColor = HitColor.getHitColor();
        if (baseColor.alpha() <= 0) {
            return;
        }

        float hitProgress = ((HitRenderStateAccessor) entityState).redux$hitProgress();
        float animAlpha = HitColor.computeAnimationAlpha(hitProgress);
        if (animAlpha <= 0.005F) {
            return;
        }

        int finalArgb = ColorMath.multiplyAlpha(baseColor.argb(), animAlpha);
        if ((finalArgb >>> 24) == 0) {
            return;
        }

        ShaderMode shaderMode = HitColor.getShaderMode();

        submittingOverlay = true;
        try {
            RenderType overlayType = getRenderType(shaderMode, texture);
            collector.order(OVERLAY_ORDER).submitModel(
                    model, state, poseStack, overlayType,
                    lightCoords, OverlayTexture.NO_OVERLAY, finalArgb,
                    null, 0
            );
        } finally {
            submittingOverlay = false;
        }
    }

    private static RenderType getRenderType(ShaderMode mode, Identifier texture) {
        Map<Identifier, RenderType> cache = ADDITIVE_RENDER_TYPES.get(mode);
        if (cache.size() > MAX_CACHED_RENDER_TYPES) {
            cache.clear();
        }
        return cache.computeIfAbsent(texture, id -> createOverlayRenderType(mode, id));
    }

    private static RenderType createOverlayRenderType(ShaderMode mode, Identifier texture) {
        RenderPipeline pipeline;
        OitPipelineSet oitSet;
        switch (mode) {
            case PLASMA -> {
                pipeline = PLASMA_ADDITIVE_PIPELINE;
                oitSet = PLASMA_ADDITIVE_OIT;
            }
            case AURORA -> {
                pipeline = AURORA_ADDITIVE_PIPELINE;
                oitSet = AURORA_ADDITIVE_OIT;
            }
            default -> {
                pipeline = COLOR_ADDITIVE_PIPELINE;
                oitSet = COLOR_ADDITIVE_OIT;
            }
        }
        return RenderType.create(
                "redux_hit_" + mode.name().toLowerCase(Locale.ROOT) + "_additive",
                RenderSetup.builder(pipeline)
                        .setOitPipelines(oitSet)
                        .withTexture("Sampler0", texture)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setTextureTransform(SHADER_TIME_TRANSFORM)
                        .sortOnUpload()
                        .createRenderSetup()
        );
    }
}
