package com.ion.redux.client.render;

import com.ion.redux.client.render.color.Color;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class WorldDecal {
    private WorldDecal() {}

    public static void draw(Identifier texture, Vec3 center, double width, double length,
                            double angle, Color color) {
        Identifier glow = Render3DUtils.resolveGlowTexture();
        if (glow != null) {
            drawPass(glow, center, width * 1.5, length * 1.5, angle, color.multiplyAlpha(0.30F).argb());
        }
        drawPass(texture, center, width, length, angle, color.argb());
    }

    private static void drawPass(Identifier texture, Vec3 center, double width, double length,
                                 double angle, int color) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double ax = width * 0.5 * cos;
        double az = width * 0.5 * sin;
        double bx = -length * 0.5 * sin;
        double bz = length * 0.5 * cos;
        double x = center.x, y = center.y, z = center.z;
        Render3DUtils.drawTexturedQuad(texture,
                x - ax - bx, y, z - az - bz, 0, 0, color,
                x - ax + bx, y, z - az + bz, 0, 1, color,
                x + ax + bx, y, z + az + bz, 1, 1, color,
                x + ax - bx, y, z + az - bz, 1, 0, color, true);
    }
}
