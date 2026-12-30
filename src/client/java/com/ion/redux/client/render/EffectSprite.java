package com.ion.redux.client.render;

import com.ion.redux.client.render.color.Color;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class EffectSprite {
    private EffectSprite() {}

    public static void billboard(Identifier texture, Vec3 pos, float size, float roll, Color color, String glowMode) {
        Identifier glow = Render3DUtils.resolveGlowTexture(glowMode);
        if (glow != null) {
            Render3DUtils.drawTexturedBillboard(glow, pos, size * 1.5F, roll * 0.4F,
                    color.multiplyAlpha(0.30F).argb(), true);
        }
        Render3DUtils.drawTexturedBillboard(texture, pos, size, roll, color.argb(), true);
    }
}
