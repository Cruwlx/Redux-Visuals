package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class AutoRespawn extends Module {
    private final BooleanSetting singleplayerOnly = addSetting(new BooleanSetting("Только в одиночной игре", false));

    public AutoRespawn() {
        super("AutoRespawn", "Автоматически возрождает после смерти", Category.PLAYER);
    }

    public boolean shouldRespawn(LocalPlayer player) {
        return isEnabled() && !player.level().getLevelData().isHardcore()
                && (!singleplayerOnly.get() || Minecraft.getInstance().getSingleplayerServer() != null);
    }
}
