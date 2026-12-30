package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.WorldDecal;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public final class GlowFootsteps extends Module {
    private static final Identifier FOOTPRINT = Identifier.fromNamespaceAndPath("redux", "textures/effects/footstep_arrow.png");
    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", Render3DUtils.BLOOM, List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting duration = addSetting(new SliderSetting("Затухание, с", 1.8F, 0.5F, 4, 0.1F));
    private final SliderSetting size = addSetting(new SliderSetting("Размер стрелок", 1, 0.5F, 2.5F, 0.05F, "x"));
    private final SliderSetting spacing = addSetting(new SliderSetting("Расстояние между следами", 0.48F, 0.25F, 1.25F, 0.01F));
    private final SliderSetting opacity = addSetting(new SliderSetting("Плотность цвета", 0.9F, 0.1F, 1, 0.05F));
    private final ArrayDeque<Print> prints = new ArrayDeque<>();
    private LocalPlayer lastPlayer;
    private Vec3 anchor;
    private boolean right;

    private static float smoothStep(float progress) {
        float t = Math.clamp(progress, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private record Print(Vec3 pos, double angle, boolean right, long born) {}

    public GlowFootsteps() {
        super("Glow Footsteps", "Светящиеся следы на земле при ходьбе", Category.WORLD);
    }

    @Override
    protected void onDisable() {
        prints.clear();
        lastPlayer = null;
        anchor = null;
        right = false;
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != lastPlayer) {
            onDisable();
            lastPlayer = player;
        }
        if (player == null) return;

        long now = System.nanoTime();
        Vec3 pos = player.getPosition(event.partialTicks());
        if (!player.onGround() || player.isPassenger() || player.isSpectator() || player.isInWater()) {
            anchor = null;
        } else if (anchor == null || anchor.distanceToSqr(pos) > 4) {
            anchor = pos;
        } else {
            double dx = pos.x - anchor.x;
            double dz = pos.z - anchor.z;
            double distance = Math.hypot(dx, dz);
            if (distance >= spacing.floatValue()) {
                double lateral = right ? 0.13 : -0.13;
                Vec3 mark = pos.add(lateral * dz / distance, 0.012, -lateral * dx / distance);
                if (prints.size() >= 48) prints.removeFirst();
                prints.addLast(new Print(mark, Math.atan2(dx, -dz), right, now));
                anchor = pos;
                right = !right;
            }
        }

        long lifespan = (long) (duration.floatValue() * 1.0E9);
        while (!prints.isEmpty() && now - prints.getFirst().born() >= lifespan) prints.removeFirst();
        var ink = MenuTheme.accent();
        for (Print print : prints) {
            float t = (now - print.born()) / (float) lifespan;
            float in = smoothStep(t / 0.18F);
            float out = 1 - smoothStep((t - 0.42F) / 0.58F);
            float scale = size.floatValue() * (0.72F + 0.28F * in) * (0.82F + 0.18F * out);
            WorldDecal.drawCurved(FOOTPRINT, print.pos(), 0.29 * scale, 0.45 * scale, print.angle(),
                    (print.right() ? 0.105 : -0.105) * scale,
                    ink.multiplyAlpha(opacity.floatValue() * in * out), glowStyle.get(), bloomStrength.floatValue());
        }
    }
}
