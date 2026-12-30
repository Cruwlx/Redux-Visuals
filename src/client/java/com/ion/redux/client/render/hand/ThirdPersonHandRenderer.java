package com.ion.redux.client.render.hand;

import com.ion.redux.client.modules.visuals.HandChams;
import com.ion.redux.client.modules.visuals.HandTrail;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class ThirdPersonHandRenderer {
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("redux", "core/third_person_hands");
    private static final RenderPipeline MASK_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/third_person_hands"))
                    .withVertexShader(SHADER)
                    .withFragmentShader(SHADER)
                    .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build());

    private static final PoseStack POSES = new PoseStack();
    private static final Vector4f WHITE = new Vector4f(1.0F);
    private static final Vector3f ZERO = new Vector3f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static @Nullable StagedVertexBuffer vertices;
    private static StagedVertexBuffer.@Nullable Draw arms;
    private static @Nullable Identifier skin;

    private ThirdPersonHandRenderer() {
    }

    public static void beginFrame() {
        arms = null;
        skin = null;
        if (vertices != null) {
            vertices.endFrame();
        }
    }

    public static void capture(PlayerModel model, AvatarRenderState state, PoseStack poses,
                               RenderType type, int light, int overlay) {
        Minecraft client = Minecraft.getInstance();
        if (arms != null || client.player == null || state.id != client.player.getId()
                || client.options.getCameraType().isFirstPerson() || state.isSpectator
                || state.isInvisible || !model.root().visible || type.isOutline()
                || (!HandTrail.isActive() && !HandChams.affectsThirdPersonArms())) {
            return;
        }

        if (vertices == null) {
            vertices = new StagedVertexBuffer(() -> "Redux ThirdPersonHand", 131072);
        }
        model.setupAnim(state);
        arms = vertices.appendDraw(DefaultVertexFormat.ENTITY, PrimitiveTopology.QUADS);
        skin = state.skin.body().texturePath();
        var consumer = vertices.getVertexBuilder(arms);

        POSES.pushPose();
        try {
            POSES.last().set(poses.last());
            model.root().translateAndRotate(POSES);
            model.leftArm.render(POSES, consumer, light, overlay);
            model.rightArm.render(POSES, consumer, light, overlay);
            model.leftSleeve.render(POSES, consumer, light, overlay);
            model.rightSleeve.render(POSES, consumer, light, overlay);
        } finally {
            POSES.popPose();
        }
    }

    public static void render(RenderTarget target, CameraRenderState camera) {
        if (vertices == null || arms == null || skin == null || target.getDepthTextureView() == null) {
            HandTrailRenderer.reset();
            return;
        }

        vertices.upload();
        var draw = vertices.getExecuteInfo(arms);
        if (draw == null || draw.indexCount() == 0) {
            HandTrailRenderer.reset();
            return;
        }
        var mask = HandChamsRenderer.thirdPersonMask(target);
        var texture = Minecraft.getInstance().getTextureManager().getTexture(skin);
        var transforms = RenderSystem.getDynamicUniforms()
                .writeTransform(camera.viewRotationMatrix, WHITE, ZERO, IDENTITY);
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Third-person arms mask", mask,
                Optional.of(HandChamsRenderer.ZERO_CLEAR), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(MASK_PIPELINE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
            pass.setVertexBuffer(0, draw.vertexBuffer().slice());
            pass.setIndexBuffer(draw.indexBuffer(), draw.indexType());
            pass.drawIndexed(draw.indexCount(), 1, draw.firstIndex(), draw.baseVertex(), 0);
        }
        HandChamsRenderer.compositeThirdPerson(target, camera);
    }

    public static void close() {
        if (vertices != null) {
            vertices.close();
            vertices = null;
        }
        arms = null;
        skin = null;
    }
}
