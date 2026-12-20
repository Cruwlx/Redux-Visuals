package com.ion.redux.client.render.killeffect;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.hit.RenderTypeAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class BlackHoleSuctionGhost {
    private static final Map<Integer, List<CapturedPart>> CAPTURED = new HashMap<>();
    private static final PoseStack TEMP_POSE = new PoseStack();
    private static final Matrix4f INV_ROOT = new Matrix4f();
    private static final Matrix4f LOCAL_MAT = new Matrix4f();
    private static final Vector3f V_TMP = new Vector3f();
    private static final Vector3f DIR_TMP = new Vector3f();
    private static final Quaternionf Q_ALIGN = new Quaternionf();
    private static final Quaternionf Q_SPIN = new Quaternionf();

    private static int activeEntityId = -1;
    private static boolean capturing;

    private BlackHoleSuctionGhost() {
    }

    public static void clear() {
        CAPTURED.clear();
        activeEntityId = -1;
        capturing = false;
    }

    public static void removeEntity(int entityId) {
        CAPTURED.remove(entityId);
    }

    public static void beginEntityCapture(int entityId, PoseStack transformedPoseStack) {
        activeEntityId = entityId;
        if (CAPTURED.containsKey(entityId)) {
            capturing = false;
            return;
        }
        INV_ROOT.set(transformedPoseStack.last().pose()).invert();
        capturing = true;
    }

    public static void endEntityCapture() {
        capturing = false;
        activeEntityId = -1;
    }

    public static <S> void onSubmitModel(
            Model<? super S> model,
            S state,
            PoseStack poseStack,
            RenderType originalRenderType,
            @Nullable Object uvMapping
    ) {
        if (!capturing || activeEntityId == -1 || originalRenderType.isOutline() || uvMapping != null) {
            return;
        }
        Identifier texture = ((RenderTypeAccessor) (Object) originalRenderType).redux$primaryTexture();
        if (texture == null || texture.getPath().contains("glint")) {
            return;
        }
        LOCAL_MAT.set(INV_ROOT).mul(poseStack.last().pose());
        TEMP_POSE.last().pose().set(LOCAL_MAT);
        TEMP_POSE.last().normal().set(poseStack.last().normal());

        CaptureConsumer consumer = new CaptureConsumer();
        model.setupAnim(state);
        model.renderToBuffer(TEMP_POSE, consumer, 0x00F000F0, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        consumer.flush();
        if (consumer.vertexCount >= 4) {
            List<CapturedPart> parts = CAPTURED.computeIfAbsent(activeEntityId, k -> new ArrayList<>());
            if (parts.size() < 8) {
                parts.add(new CapturedPart(
                        texture,
                        Arrays.copyOf(consumer.data, consumer.vertexCount * 5),
                        consumer.vertexCount - (consumer.vertexCount % 4)
                ));
            }
        }
    }

    public static void applySuctionTransform(PoseStack poseStack, BlackHoleSuctionData s) {
        poseStack.translate(s.offsetX(), s.offsetY() + s.centerHeight(), s.offsetZ());

        float dLen = (float) Math.sqrt(s.dirX() * s.dirX() + s.dirY() * s.dirY() + s.dirZ() * s.dirZ());
        if (dLen > 1.0E-4F) {
            DIR_TMP.set(s.dirX() / dLen, s.dirY() / dLen, s.dirZ() / dLen);
            Q_ALIGN.identity().rotationTo(0.0F, 1.0F, 0.0F, DIR_TMP.x, DIR_TMP.y, DIR_TMP.z);
            poseStack.last().pose().rotate(Q_ALIGN);
            poseStack.last().normal().rotate(Q_ALIGN);
        }

        Q_SPIN.identity()
                .rotateY(s.spinAngle())
                .rotateX(s.tiltAngle());
        poseStack.last().pose().rotate(Q_SPIN);
        poseStack.last().normal().rotate(Q_SPIN);

        float sx = s.squash() * s.overallScale();
        float sy = s.stretch() * s.overallScale();
        poseStack.scale(sx, sy, sx);

        poseStack.translate(0.0F, -s.centerHeight(), 0.0F);
    }

    public static void renderGhost(int entityId, double baseX, double baseY, double baseZ,
                                   BlackHoleSuctionData s, int tintArgb) {
        List<CapturedPart> parts = CAPTURED.get(entityId);
        if (parts == null || parts.isEmpty() || s.isSwallowed() || (tintArgb >>> 24) == 0) {
            return;
        }
        LOCAL_MAT.identity();
        LOCAL_MAT.translate(s.offsetX(), s.offsetY() + s.centerHeight(), s.offsetZ());
        float dLen = (float) Math.sqrt(s.dirX() * s.dirX() + s.dirY() * s.dirY() + s.dirZ() * s.dirZ());
        if (dLen > 1.0E-4F) {
            DIR_TMP.set(s.dirX() / dLen, s.dirY() / dLen, s.dirZ() / dLen);
            Q_ALIGN.identity().rotationTo(0.0F, 1.0F, 0.0F, DIR_TMP.x, DIR_TMP.y, DIR_TMP.z);
            LOCAL_MAT.rotate(Q_ALIGN);
        }
        Q_SPIN.identity().rotateY(s.spinAngle()).rotateX(s.tiltAngle());
        LOCAL_MAT.rotate(Q_SPIN);
        float sx = s.squash() * s.overallScale();
        float sy = s.stretch() * s.overallScale();
        LOCAL_MAT.scale(sx, sy, sx);
        LOCAL_MAT.translate(0.0F, -s.centerHeight(), 0.0F);

        for (CapturedPart part : parts) {
            float[] data = part.data;
            int count = part.vertexCount;
            for (int i = 0; i < count; i += 4) {
                int d0 = i * 5;
                int d1 = d0 + 5;
                int d2 = d1 + 5;
                int d3 = d2 + 5;

                V_TMP.set(data[d0], data[d0 + 1], data[d0 + 2]).mulPosition(LOCAL_MAT);
                double x0 = baseX + V_TMP.x, y0 = baseY + V_TMP.y, z0 = baseZ + V_TMP.z;
                V_TMP.set(data[d1], data[d1 + 1], data[d1 + 2]).mulPosition(LOCAL_MAT);
                double x1 = baseX + V_TMP.x, y1 = baseY + V_TMP.y, z1 = baseZ + V_TMP.z;
                V_TMP.set(data[d2], data[d2 + 1], data[d2 + 2]).mulPosition(LOCAL_MAT);
                double x2 = baseX + V_TMP.x, y2 = baseY + V_TMP.y, z2 = baseZ + V_TMP.z;
                V_TMP.set(data[d3], data[d3 + 1], data[d3 + 2]).mulPosition(LOCAL_MAT);
                double x3 = baseX + V_TMP.x, y3 = baseY + V_TMP.y, z3 = baseZ + V_TMP.z;

                Render3DUtils.drawTexturedQuad(
                        part.texture,
                        x0, y0, z0, data[d0 + 3], data[d0 + 4], tintArgb,
                        x1, y1, z1, data[d1 + 3], data[d1 + 4], tintArgb,
                        x2, y2, z2, data[d2 + 3], data[d2 + 4], tintArgb,
                        x3, y3, z3, data[d3 + 3], data[d3 + 4], tintArgb,
                        false
                );
            }
        }
    }

    private record CapturedPart(Identifier texture, float[] data, int vertexCount) {
    }

    private static final class CaptureConsumer implements VertexConsumer {
        float[] data = new float[256 * 5];
        int vertexCount;
        float cx, cy, cz, cu, cv;
        boolean hasCurrent;

        private void flush() {
            if (!hasCurrent) {
                return;
            }
            if (vertexCount * 5 >= data.length) {
                data = Arrays.copyOf(data, data.length << 1);
            }
            int d = vertexCount * 5;
            data[d] = cx;
            data[d + 1] = cy;
            data[d + 2] = cz;
            data[d + 3] = cu;
            data[d + 4] = cv;
            vertexCount++;
            hasCurrent = false;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            cx = x;
            cy = y;
            cz = z;
            cu = 0.0F;
            cv = 0.0F;
            hasCurrent = true;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            cu = u;
            cv = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v,
                              int overlay, int light, float nx, float ny, float nz) {
            addVertex(x, y, z);
            cu = u;
            cv = v;
            flush();
        }
    }
}
