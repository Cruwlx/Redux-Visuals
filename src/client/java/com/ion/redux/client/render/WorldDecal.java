package com.ion.redux.client.render;

import com.ion.redux.client.render.color.Color;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class WorldDecal {
    private WorldDecal() {}

    public static void draw(Identifier texture, Vec3 center, double width, double length,
                            double angle, Color color, String glowMode) {
        drawCurved(texture, center, width, length, angle, 0, color, glowMode, 1);
    }

    public static void drawCurved(Identifier texture, Vec3 center, double width, double length,
                                  double angle, double bend, Color color, String glowMode, float bloomStrength) {
        boolean bloom = Render3DUtils.BLOOM.equals(glowMode);
        Identifier glow = bloom ? null : Render3DUtils.resolveGlowTexture();
        if (bloom) {
            if (bend == 0) {
                Render3DUtils.drawBloomDecal(center, width, length, angle, color.multiplyAlpha(0.65F).argb());
            } else if (bloomStrength > 0) {
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                int emission = color.multiplyAlpha(0.45F * bloomStrength).argb();
                for (int i = 0; i < 3; i++) {
                    double v = (i + 0.5) / 3;
                    double lateral = bow(v, bend);
                    double forward = (v - 0.5) * length;
                    Vec3 source = center.add(lateral * cos - forward * sin, 0, lateral * sin + forward * cos);
                    Render3DUtils.drawBloomDecal(source, width, length * 0.55, angle, emission);
                }
            }
        } else if (glow != null) {
            drawPass(glow, center, width * 1.5, length * 1.5, angle, bend, color.multiplyAlpha(0.30F).argb());
        }
        drawPass(texture, center, width, length, angle, bend, color.argb());
    }

    private static double bow(double v, double bend) {
        return 4 * v * (1 - v) * bend;
    }

    private static void drawPass(Identifier texture, Vec3 center, double width, double length,
                                 double angle, double bend, int color) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double ax = width * 0.5 * cos;
        double az = width * 0.5 * sin;
        double bx = -length * 0.5 * sin;
        double bz = length * 0.5 * cos;
        double x = center.x, y = center.y, z = center.z;
        int strips = bend == 0 ? 1 : 8;
        for (int i = 0; i < strips; i++) {
            float v0 = (float) i / strips;
            float v1 = (float) (i + 1) / strips;
            double bow0 = bow(v0, bend);
            double bow1 = bow(v1, bend);
            double x0 = x + (2 * v0 - 1) * bx + bow0 * cos;
            double z0 = z + (2 * v0 - 1) * bz + bow0 * sin;
            double x1 = x + (2 * v1 - 1) * bx + bow1 * cos;
            double z1 = z + (2 * v1 - 1) * bz + bow1 * sin;
            Render3DUtils.drawTexturedQuad(texture,
                    x0 - ax, y, z0 - az, 0, v0, color,
                    x1 - ax, y, z1 - az, 0, v1, color,
                    x1 + ax, y, z1 + az, 1, v1, color,
                    x0 + ax, y, z0 + az, 1, v0, color, true);
        }
    }
}
