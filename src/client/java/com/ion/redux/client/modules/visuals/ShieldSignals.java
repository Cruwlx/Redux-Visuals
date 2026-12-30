package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.core.event.EventTarget;
import java.util.List;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.EffectSprite;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public final class ShieldSignals extends Module {
    private static final Identifier SHIELD = Identifier.fromNamespaceAndPath("redux", "textures/effects/shield_signal.png");

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final SliderSetting size = addSetting(new SliderSetting("Размер значка", 0.45F, 0.2F, 1.1F, 0.05F));
    private final SliderSetting range = addSetting(new SliderSetting("Дистанция", 24, 6, 48, 1));
    private final BooleanSetting pulsing = addSetting(new BooleanSetting("Пульсация", true));

    public ShieldSignals() {
        super("Shield Signals", "Значок над игроком, который блокирует щитом", Category.COMBAT);
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        float pulse = 0.87F + 0.13F * (float) Math.sin(System.nanoTime() % 1_300_000_000L * Math.TAU / 1_300_000_000L);
        var ink = MenuTheme.accent().multiplyAlpha(pulsing.get() ? pulse : 1);
        float maxDistance = range.floatValue();
        for (Player player : client.level.players()) {
            if (player == client.player || !player.isAlive() || player.isInvisible() || !player.isBlocking()
                    || player.distanceToSqr(client.player) > maxDistance * maxDistance) continue;
            var pos = player.getPosition(event.partialTicks()).add(0, player.getBbHeight() + 0.41, 0);
            EffectSprite.billboard(SHIELD, pos, size.floatValue(), 0, ink, glowStyle.get());
        }
    }
}
