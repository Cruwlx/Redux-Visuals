package com.ion.redux.client.render.hit;

import com.ion.redux.client.modules.visuals.HitEffect;
import com.ion.redux.client.render.blur.SharedPostTargets;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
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
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class HitBlurRenderer {
    private static final Identifier MASK_SHADER_ID = Identifier.fromNamespaceAndPath("redux", "core/hit_blur_mask");
    private static final Identifier COMPOSITE_FRAGMENT_ID = Identifier.fromNamespaceAndPath("redux", "core/hit_blur_composite");
    private static final Identifier SCREENQUAD_VERTEX_ID = Identifier.withDefaultNamespace("core/screenquad");
    private static final Vector4fc ZERO_CLEAR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final Vector4f ONE_COLOR = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_MAT = new Matrix4f();

    private static final RenderPipeline MASK_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hit_blur_mask"))
                    .withVertexShader(MASK_SHADER_ID)
                    .withFragmentShader(MASK_SHADER_ID)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(new ColorTargetState(new BlendFunction(
                            BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ZERO
                    )))
                    .withCull(false)
                    .build()
    );

    private static final RenderPipeline COMPOSITE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/hit_blur_composite"))
                    .withVertexShader(SCREENQUAD_VERTEX_ID)
                    .withFragmentShader(COMPOSITE_FRAGMENT_ID)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build()
    );

    private static final PoseStack TEMP_POSE_STACK = new PoseStack();
    private static final Matrix4f SCRATCH_MV = new Matrix4f();
    private static final Matrix4f SCRATCH_MAT = new Matrix4f();
    private static final Vector3f SCRATCH_ROOT = new Vector3f();
    private static final Vector3f SCRATCH_OFFSET = new Vector3f();
    private static final Vector4f SCRATCH_COLOR = new Vector4f();
    private static final Vector4f SCRATCH_COL = new Vector4f();

    private static final List<EntitySubmission> SUBMISSIONS = new ArrayList<>();
    private static @Nullable HitBlurRenderData activeData;
    private static @Nullable EntitySubmission activeSubmission;

    private static @Nullable StagedVertexBuffer stagedVertexBuffer;
    private static boolean renderedThisFrame;

    private static int baseWidth;
    private static int baseHeight;
    private static @Nullable TextureTarget maskTarget;

    private HitBlurRenderer() {
    }

    public static void init() {
    }

    public static void beginFrame() {
        SUBMISSIONS.clear();
        activeData = null;
        activeSubmission = null;
        renderedThisFrame = false;
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.endFrame();
        }
    }

    public static void beginEntity(LivingEntityRenderState state, PoseStack poseStack) {
        if (!HitEffect.isBlurModeActive()) {
            activeData = null;
            activeSubmission = null;
            return;
        }
        HitBlurRenderData data = ((HitBlurStateAccessor) state).redux$hitBlurData();
        if (data != null) {
            poseStack.last().pose().getTranslation(SCRATCH_ROOT);
            activeData = data;
            activeSubmission = new EntitySubmission(data, SCRATCH_ROOT.x, SCRATCH_ROOT.y, SCRATCH_ROOT.z);
        } else {
            activeData = null;
            activeSubmission = null;
        }
    }

    public static void endEntity() {
        if (activeSubmission != null && !activeSubmission.parts.isEmpty()) {
            SUBMISSIONS.add(activeSubmission);
        }
        activeData = null;
        activeSubmission = null;
    }

    public static <S> void onSubmitModel(
            Model<? super S> model,
            S state,
            PoseStack poseStack,
            RenderType originalRenderType,
            int lightCoords,
            @Nullable Object uvMapping
    ) {
        EntitySubmission submission = activeSubmission;
        if (submission == null || activeData == null || originalRenderType.isOutline() || uvMapping != null) {
            return;
        }
        Identifier texture = ((RenderTypeAccessor) (Object) originalRenderType).redux$primaryTexture();
        if (texture == null || texture.getPath().contains("glint")) {
            return;
        }

        StagedVertexBuffer buffer = ensureVertexBuffer();
        StagedVertexBuffer.Draw draw = buffer.appendDraw(DefaultVertexFormat.ENTITY, PrimitiveTopology.QUADS);
        VertexConsumer consumer = buffer.getVertexBuilder(draw);
        TEMP_POSE_STACK.last().set(poseStack.last());
        model.setupAnim(state);
        model.renderToBuffer(TEMP_POSE_STACK, consumer, lightCoords, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        submission.parts.add(new DrawPart(draw, texture));
    }

    public static void render(RenderTarget mainTarget, CameraRenderState camera) {
        if (renderedThisFrame || SUBMISSIONS.isEmpty() || stagedVertexBuffer == null) {
            return;
        }
        renderedThisFrame = true;

        if (!HitEffect.isBlurModeActive()) {
            return;
        }
        stagedVertexBuffer.upload();

        ensureTargets(mainTarget);
        if (maskTarget == null) {
            return;
        }

        float blurStrength = HitEffect.getBlurStrength();
        TextureTarget blurTarget = SharedPostTargets.captureWorldBlur(mainTarget, blurStrength >= 0.85F, false);
        if (blurTarget == null) {
            return;
        }
        renderMaskPass(mainTarget, camera);
        renderCompositePass(mainTarget, blurTarget, blurStrength);
    }

    private static void renderMaskPass(RenderTarget mainTarget, CameraRenderState camera) {
        if (maskTarget == null || stagedVertexBuffer == null) {
            return;
        }
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        GpuSampler fallbackSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        SCRATCH_MV.set(camera.viewRotationMatrix);
        var layeringMod = LayeringTransform.VIEW_OFFSET_Z_LAYERING.getModifier();
        if (layeringMod != null) {
            layeringMod.accept(SCRATCH_MV);
        }

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HitBlur Mask",
                maskTarget.getColorTextureView(),
                Optional.of(ZERO_CLEAR),
                mainTarget.getDepthTextureView(),
                OptionalDouble.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);

            for (int i = 0; i < SUBMISSIONS.size(); i++) {
                EntitySubmission sub = SUBMISSIONS.get(i);
                HitBlurRenderData.Wave w0 = sub.data.wave0();
                HitBlurRenderData.Wave w1 = sub.data.wave1();

                SCRATCH_OFFSET.set(
                        sub.rootX + w0.localX(),
                        sub.rootY + w0.localY(),
                        sub.rootZ + w0.localZ()
                );
                SCRATCH_MAT.identity();
                SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(w0.radius(), w0.softness(), w0.alpha(), w0.waveWidth()));
                if (w1 != null) {
                    SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(
                            sub.rootX + w1.localX(),
                            sub.rootY + w1.localY(),
                            sub.rootZ + w1.localZ(),
                            w1.radius()
                    ));
                    SCRATCH_MAT.setColumn(2, SCRATCH_COL.set(w1.softness(), w1.alpha(), w1.waveWidth(), w0.seed()));
                    SCRATCH_MAT.setColumn(3, SCRATCH_COL.set(w0.aspectX(), w0.aspectY(), w0.rotRad(), w1.seed()));
                } else {
                    SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(0.0F, 0.0F, 0.0F, 0.0F));
                    SCRATCH_MAT.setColumn(2, SCRATCH_COL.set(0.0F, 0.0F, 0.0F, w0.seed()));
                    SCRATCH_MAT.setColumn(3, SCRATCH_COL.set(w0.aspectX(), w0.aspectY(), w0.rotRad(), 0.0F));
                }

                GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                        .writeTransform(SCRATCH_MV, ONE_COLOR, SCRATCH_OFFSET, SCRATCH_MAT);
                pass.setUniform("DynamicTransforms", dynamicTransforms);

                for (int p = 0; p < sub.parts.size(); p++) {
                    DrawPart part = sub.parts.get(p);
                    StagedVertexBuffer.ExecuteInfo info = stagedVertexBuffer.getExecuteInfo(part.draw);
                    if (info == null || info.indexCount() <= 0 || info.indexBuffer() == null) {
                        continue;
                    }
                    AbstractTexture tex = textureManager.getTexture(part.texture);
                    GpuTextureView texView = tex.getTextureView();
                    if (texView == null) {
                        continue;
                    }
                    GpuSampler texSampler = tex.getSampler() != null ? tex.getSampler() : fallbackSampler;
                    pass.setUniform("Sampler0", texView, texSampler);
                    pass.setVertexBuffer(0, info.vertexBuffer().slice());
                    pass.setIndexBuffer(info.indexBuffer(), info.indexType());
                    pass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
                }
            }
        }
    }

    private static void renderCompositePass(RenderTarget mainTarget, TextureTarget blurOut, float blurStrength) {
        if (maskTarget == null) {
            return;
        }
        Color fillCol = HitEffect.getBlurFillColor();
        Color secondaryCol = HitEffect.getBlurSecondaryColor();
        Color outCol = HitEffect.getBlurOutlineColor();
        boolean outlineOn = HitEffect.isOutlineEnabled();
        float outlinePx = HitEffect.getOutlineWidth();
        float timeSec = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1.0E9);

        SCRATCH_COLOR.set(
                fillCol.red() / 255.0F,
                fillCol.green() / 255.0F,
                fillCol.blue() / 255.0F,
                fillCol.alpha() / 255.0F
        );
        SCRATCH_MAT.identity();
        SCRATCH_MAT.setColumn(0, SCRATCH_COL.set(
                outCol.red() / 255.0F,
                outCol.green() / 255.0F,
                outCol.blue() / 255.0F,
                Math.max(0.25F, outCol.alpha() / 255.0F)
        ));
        SCRATCH_MAT.setColumn(1, SCRATCH_COL.set(
                outlineOn ? 1.0F : 0.0F,
                outlinePx,
                blurStrength,
                timeSec
        ));
        SCRATCH_MAT.setColumn(2, SCRATCH_COL.set(
                secondaryCol.red() / 255.0F,
                secondaryCol.green() / 255.0F,
                secondaryCol.blue() / 255.0F,
                secondaryCol.alpha() / 255.0F
        ));

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MAT, SCRATCH_COLOR, ZERO_OFFSET, SCRATCH_MAT);
        GpuSampler linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "HitBlur Composite",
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
            stagedVertexBuffer = new StagedVertexBuffer(() -> "Redux HitBlur", 131072);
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
        maskTarget = new TextureTarget("hit_blur_mask", baseWidth, baseHeight, GpuFormat.RGBA8_UNORM, null);
    }

    private static void destroyTargets() {
        maskTarget = closeTarget(maskTarget);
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
        SUBMISSIONS.clear();
        activeData = null;
        activeSubmission = null;
        destroyTargets();
        if (stagedVertexBuffer != null) {
            stagedVertexBuffer.close();
            stagedVertexBuffer = null;
        }
    }

    private static final class EntitySubmission {
        final HitBlurRenderData data;
        final float rootX;
        final float rootY;
        final float rootZ;
        final List<DrawPart> parts = new ArrayList<>(4);

        EntitySubmission(HitBlurRenderData data, float rootX, float rootY, float rootZ) {
            this.data = data;
            this.rootX = rootX;
            this.rootY = rootY;
            this.rootZ = rootZ;
        }
    }

    private record DrawPart(StagedVertexBuffer.Draw draw, Identifier texture) {
    }
}
