package com.ion.redux.client.script;

import com.google.gson.JsonArray;
import com.ion.redux.client.core.event.impl.EventRender3D;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class ScriptProjection {
    private static final float[] VIEW_MATRIX = new float[16];
    private static final float[] PROJ_MATRIX = new float[16];
    private static volatile boolean valid;
    private static volatile double camX;
    private static volatile double camY;
    private static volatile double camZ;
    private static volatile float camYaw;
    private static volatile float camPitch;
    private static volatile float partialTicks = 1.0F;

    private ScriptProjection() {
    }

    public static void capture(EventRender3D event) {
        Vec3 pos = event.cameraPos();
        camX = pos.x;
        camY = pos.y;
        camZ = pos.z;
        camYaw = event.camera().yRot;
        camPitch = event.camera().xRot;
        partialTicks = event.partialTicks();

        Matrix4f view = event.camera().viewRotationMatrix;
        Matrix4f proj = event.camera().projectionMatrix;
        if (view != null && proj != null) {
            view.get(VIEW_MATRIX);
            proj.get(PROJ_MATRIX);
            valid = true;
        } else {
            valid = false;
        }
    }

    public static void reset() {
        valid = false;
    }

    public static boolean isValid() {
        return valid;
    }

    public static double camX() {
        return camX;
    }

    public static double camY() {
        return camY;
    }

    public static double camZ() {
        return camZ;
    }

    public static float camYaw() {
        return camYaw;
    }

    public static float camPitch() {
        return camPitch;
    }

    public static float partialTicks() {
        return partialTicks;
    }

    public static JsonArray viewMatrixJson() {
        JsonArray arr = new JsonArray(16);
        for (int i = 0; i < 16; i++) {
            arr.add(VIEW_MATRIX[i]);
        }
        return arr;
    }

    public static JsonArray projMatrixJson() {
        JsonArray arr = new JsonArray(16);
        for (int i = 0; i < 16; i++) {
            arr.add(PROJ_MATRIX[i]);
        }
        return arr;
    }
}
