package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.core.event.EventTarget;
import java.util.List;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.MarkerTextures;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.WorldDecal;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CombatRipples extends Module {
    private static final Identifier RIPPLE = Identifier.fromNamespaceAndPath("redux", "textures/effects/combat_ripple.png");
    private static final String DEFAULT_TEXTURE = "Собственная";
    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ModeSetting texture = addSetting(new ModeSetting("Текстура", DEFAULT_TEXTURE,
            MarkerTextures.withDefault(DEFAULT_TEXTURE)));
    private final SliderSetting radius = addSetting(new SliderSetting("Радиус волны", 1.2F, 0.5F, 2.5F, 0.05F));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность, с", 0.63F, 0.3F, 2.5F, 0.01F));
    private final SliderSetting waveCount = addSetting(new SliderSetting("Количество волн", 2, 1, 4, 1));
    private final SliderSetting rotation = addSetting(new SliderSetting("Вращение", 1, 0, 3, 0.05F));
    private final ArrayDeque<Ripple> ripples = new ArrayDeque<>();

    private record Ripple(Level level, Vec3 pos, long born) {}

    public CombatRipples() {
        super("Combat Ripples", "Расходящиеся световые волны под целью", Category.COMBAT);
    }

    @Override
    protected void onDisable() {
        ripples.clear();
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        if (!(event.target() instanceof LivingEntity target) || !target.isAlive()) return;
        if (ripples.size() >= 24) ripples.removeFirst();
        ripples.addLast(new Ripple(target.level(), target.position().add(0, 0.018, 0), System.nanoTime()));
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        long now = System.nanoTime();
        Level level = Minecraft.getInstance().level;
        float lifetime = duration.floatValue();
        long lifetimeNanos = Math.round(lifetime * 1.0E9);
        ripples.removeIf(ripple -> ripple.level() != level || now - ripple.born() >= lifetimeNanos);
        if (ripples.isEmpty()) return;
        var accent = MenuTheme.accent().withAlpha(255);
        Identifier marker = MarkerTextures.resolve(texture.get());
        Identifier sprite = marker == null ? RIPPLE : marker;
        int count = Math.round(waveCount.floatValue());
        for (Ripple ripple : ripples) {
            float age = (now - ripple.born()) / 1.0E9F / lifetime;
            for (int wave = 0; wave < count; wave++) {
                float delay = wave * 0.22F;
                float t = (age - delay) / (1 - delay);
                if (t < 0) continue;
                float size = radius.floatValue() * 2 * (0.22F + 0.78F * (1 - (1 - t) * (1 - t)));
                float waveLifetime = lifetime * (1 - delay);
                float opacity = TargetESP.hitAlpha(t * waveLifetime, waveLifetime);
                WorldDecal.draw(sprite, ripple.pos().add(0, wave * 0.004, 0),
                        size, size, (wave % 2 == 0 ? 1 : -1) * t * rotation.floatValue(), accent.multiplyAlpha(opacity), glowStyle.get());
            }
        }
    }
}
