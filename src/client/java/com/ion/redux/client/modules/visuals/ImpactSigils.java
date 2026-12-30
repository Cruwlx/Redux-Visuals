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
import com.ion.redux.client.render.EffectSprite;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class ImpactSigils extends Module {
    private static final Identifier SIGIL = Identifier.fromNamespaceAndPath("redux", "textures/effects/impact_sigil.png");
    private static final String DEFAULT_TEXTURE = "Собственная";
    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ModeSetting texture = addSetting(new ModeSetting("Текстура", DEFAULT_TEXTURE,
            MarkerTextures.withDefault(DEFAULT_TEXTURE)));
    private final SliderSetting size = addSetting(new SliderSetting("Размер", 0.8F, 0.3F, 1.5F, 0.05F));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность, с", 0.42F, 0.2F, 1.5F, 0.01F));
    private final SliderSetting rotation = addSetting(new SliderSetting("Вращение", 0.8F, 0, 3.2F, 0.05F));
    private final ArrayDeque<Impact> impacts = new ArrayDeque<>();

    private record Impact(Level level, Vec3 pos, float turn, long born) {}

    public ImpactSigils() {
        super("Impact Sigils", "Вспышка из граней в точке удара", Category.COMBAT);
    }

    @Override
    protected void onDisable() {
        impacts.clear();
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        if (!(event.target() instanceof LivingEntity target) || !target.isAlive()) return;
        long now = System.nanoTime();
        if (impacts.size() >= 20) impacts.removeFirst();
        float turn = (now % 1_000_000_000L) / 1.0E9F;
        impacts.addLast(new Impact(target.level(), event.hitPos(), turn, now));
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        long now = System.nanoTime();
        Level level = Minecraft.getInstance().level;
        float lifetime = duration.floatValue();
        long lifetimeNanos = Math.round(lifetime * 1.0E9);
        impacts.removeIf(impact -> impact.level() != level || now - impact.born() >= lifetimeNanos);
        if (impacts.isEmpty()) return;
        var accent = MenuTheme.accent().withAlpha(255);
        Identifier marker = MarkerTextures.resolve(texture.get());
        Identifier sprite = marker == null ? SIGIL : marker;
        for (Impact impact : impacts) {
            float seconds = (now - impact.born()) / 1.0E9F;
            float t = seconds / lifetime;
            float eased = 1 - (1 - t) * (1 - t) * (1 - t);
            float alpha = TargetESP.hitAlpha(seconds, lifetime);
            Vec3 pos = impact.pos().lerp(event.cameraPos(), 0.025);
            EffectSprite.billboard(sprite, pos, size.floatValue() * (0.32F + eased),
                    impact.turn() + t * rotation.floatValue(), accent.multiplyAlpha(alpha), glowStyle.get());
        }
    }
}
