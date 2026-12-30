package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.blur.ChinaHatBlurRenderer;
import com.ion.redux.client.render.color.ColorMath;
import net.minecraft.world.phys.Vec3;

final class RoseEffects {
    void hat(double x, double y, double z, Vec3 camera, float radius, float height,
                    double time, float alpha, float blur, float bloom, int accent) {
        int highlight = ColorMath.lerp(accent, 0xFFFFFFFF, 0.30F);
        int rimLight = ColorMath.lerp(accent, 0xFFFFFFFF, 0.62F);
        Vec3 previousOffset = null;
        int previousGlow = 0;
        double crownHeight = height * 1.48;
        Vec3 apex = new Vec3(x, y + crownHeight, z);
        Vec3 previousRim = null;
        Vec3 previousFold = null;
        int previousColor = 0;
        int previousFoldColor = 0;
        int previousMask = 0;
        for (int i = 0; i <= 96; i++) {
            double angle = 2.0 * Math.PI * (i % 96) / 96.0;
            double wave = Math.sin(angle * 5.0 - time * 2.3);
            double fine = Math.sin(angle * 23.0 + time * 4.0);
            double r = radius * (1.0 + 0.052 * wave + 0.014 * fine);
            double dx = Math.cos(angle) * r;
            double dz = Math.sin(angle) * r;
            Vec3 edge = new Vec3(x + dx, y + height * (0.13 * wave + 0.045 * fine), z + dz);
            double foldRadius = 0.64 + 0.09 * Math.sin(angle * 3.0 + time * 1.5);
            Vec3 fold = new Vec3(x + dx * foldRadius, y + crownHeight * (1.0 - foldRadius), z + dz * foldRadius);
            float flicker = (float) (0.70 + 0.21 * wave + 0.09 * fine);
            float facet = 0.5F + 0.5F * (float) Math.cos(((i % 96) / 8.0) * Math.PI / 3.0);
            int glass = ColorMath.lerp(accent, highlight, facet * 0.65F);
            int color = ColorMath.multiplyAlpha(accent, alpha * (0.90F + 0.48F * flicker));
            int foldColor = ColorMath.multiplyAlpha(glass, alpha * (0.38F + 0.32F * facet));
            int mask = ColorMath.multiplyAlpha(accent, alpha * Math.min(1.0F, blur) * (0.30F + 0.24F * flicker));
            int apexColor = ColorMath.multiplyAlpha(rimLight, alpha * 0.72F);
            if (previousRim != null) {
                Render3DUtils.drawQuad(previousRim, previousFold, fold, edge,
                        previousColor, previousFoldColor, foldColor, color, true);
                Render3DUtils.drawTriangle(apex, fold, previousFold, apexColor, foldColor, previousFoldColor, true);
                if (blur > 0.01F) {
                    int innerMask = ColorMath.multiplyAlpha(accent, alpha * Math.min(1.0F, blur) * 0.25F);
                    maskQuad(previousRim, previousFold, fold, edge, camera, previousMask, innerMask, innerMask, mask);
                }
            }
            // Follow the slope of the cone, sharing each cross-section with the next segment.
            double spread = 0.055 + 0.19 * bloom;
            Vec3 offset = new Vec3(dx, -crownHeight, dz).scale(spread);
            int glow = ColorMath.multiplyAlpha(accent, alpha * (1.0F + 0.60F * flicker));
            if (previousRim != null) {
                ChinaHatBlurRenderer.addClassicBloomSegment(previousRim.subtract(camera), edge.subtract(camera),
                        previousOffset, offset, (i - 1) / 6.0F, i / 6.0F, previousGlow, glow, bloom);
            }
            previousOffset = offset;
            previousGlow = glow;
            previousRim = edge;
            previousFold = fold;
            previousColor = color;
            previousFoldColor = foldColor;
            previousMask = mask;
        }
    }

    static void maskQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 camera, int ca, int cb, int cc, int cd) {
        ChinaHatBlurRenderer.addQuadRel(
                (float) (a.x - camera.x), (float) (a.y - camera.y), (float) (a.z - camera.z), ca,
                (float) (b.x - camera.x), (float) (b.y - camera.y), (float) (b.z - camera.z), cb,
                (float) (c.x - camera.x), (float) (c.y - camera.y), (float) (c.z - camera.z), cc,
                (float) (d.x - camera.x), (float) (d.y - camera.y), (float) (d.z - camera.z), cd
        );
    }
}
