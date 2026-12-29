package com.ion.redux.client.modules.other;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;

public final class HitSound extends Module {
    private static final SoundEvent BELL = hit("bell");
    private static final SoundEvent CLICK = hit("click");
    private static final SoundEvent CRYSTAL = hit("crystal");
    private static final SoundEvent METAL = hit("metal");
    private static final SoundEvent PULSE = hit("pulse");

    private final ModeSetting sound = addSetting(new ModeSetting("Звук", "Колокольчик",
            List.of("Колокольчик", "Клик", "Кристалл", "Металл", "Импульс")));
    private final SliderSetting volume = addSetting(new SliderSetting("Громкость", 0.55F, 0.0F, 1.0F, 0.05F));

    public HitSound() {
        super("HitSound", "Звук при атаке на живую цель", Category.COMBAT);
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || player.isSpectator() || !(event.target() instanceof LivingEntity living) || !living.isAlive()) return;
        var selected = switch (sound.get()) {
            case "Клик" -> CLICK;
            case "Кристалл" -> CRYSTAL;
            case "Металл" -> METAL;
            case "Импульс" -> PULSE;
            default -> BELL;
        };
        client.getSoundManager().play(SimpleSoundInstance.forUI(selected, 1, volume.floatValue()));
    }

    private static SoundEvent hit(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("redux", "hit." + name));
    }
}
