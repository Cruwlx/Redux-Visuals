package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.particles.WorldParticleSystem;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

public class AttackParticles extends Module {
    private final MultiModeSetting textures = addSetting(new MultiModeSetting(
            "Текстура",
            WorldParticleSystem.TEXTURE_NAMES,
            Set.of("Star")
    ));
    private final MultiModeSetting proceduralModes = addSetting(new MultiModeSetting(
            "3D режимы",
            WorldParticleSystem.PROCEDURAL_MODES,
            Set.of()
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting size = addSetting(new SliderSetting("Размер", 0.22F, 0.08F, 0.50F, 0.01F));
    private final SliderSetting count = addSetting(new SliderSetting("Количество", 8.0F, 1.0F, 24.0F, 1.0F));
    private final SliderSetting spreadForce = addSetting(new SliderSetting("Сила разлёта", 1.00F, 0.10F, 3.50F, 0.05F, "x"));
    private final SliderSetting spreadSpeed = addSetting(new SliderSetting("Скорость разлёта", 1.00F, 0.25F, 3.00F, 0.05F, "x"));
    private final SliderSetting lifetime = addSetting(new SliderSetting("Время жизни", 0.90F, 0.30F, 2.50F, 0.05F, "с"));
    private final SliderSetting gravity = addSetting(new SliderSetting("Гравитация", 1.65F, 0.00F, 10.00F, 0.05F));

    private final WorldParticleSystem particleSystem = new WorldParticleSystem();
    private @Nullable ClientLevel lastLevel;
    private long lastFrameNanos;

    public AttackParticles() {
        super("AttackParticles", "Красивые 3D партиклы и процедурные эффекты при ударе", Category.COMBAT);
    }

    @Override
    protected void onEnable() {
        lastFrameNanos = System.nanoTime();
        lastLevel = Minecraft.getInstance().level;
    }

    @Override
    protected void onDisable() {
        particleSystem.clear();
        lastLevel = null;
    }

    int primaryArgb() {
        return color.get().argb();
    }

    int secondaryArgb(int primary) {
        return GuiTheme.isTwoColorMode() ? GuiTheme.resolveSecondaryArgb(color, 1.0F) : primary;
    }

    static float lighting(float partialTicks) {
        return Math.max(Ambience.getSkyBrightnessFactor(partialTicks), 0.88F);
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        int primaryArgb = primaryArgb();
        boolean twoColor = GuiTheme.isTwoColorMode();
        int secondaryArgb = secondaryArgb(primaryArgb);
        float particleSize = size.floatValue() * (1.0F + 2.0F * size.normalized());
        particleSystem.spawnAttackBurst(
                event.target(),
                textures.get(),
                proceduralModes.get(),
                particleSize,
                Math.round(count.floatValue()),
                lifetime.floatValue(),
                primaryArgb,
                secondaryArgb,
                twoColor
        );
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != lastLevel) {
            particleSystem.clear();
            lastLevel = mc.level;
        }
        if (particleSystem.isEmpty()) {
            return;
        }

        float skyBrightness = lighting(event.partialTicks());
        particleSystem.updateAndRender(
                mc.level,
                event.cameraPos(),
                dt,
                spreadForce.floatValue(),
                spreadSpeed.floatValue(),
                gravity.floatValue(),
                skyBrightness,
                true, null
        );
    }
}
