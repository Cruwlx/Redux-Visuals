package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class BabyBoy extends Module {
    private final SliderSetting size = addSetting(new SliderSetting("Масштаб", 0.53F, 0.3F, 0.95F, 0.01F, "x"));

    public BabyBoy() {
        super("BabyBoy", "Уменьшает отображаемую модель своего персонажа", Category.PLAYER);
    }

    public static float scale(Entity entity) {
        BabyBoy module = ModuleRegister.get(BabyBoy.class);
        return entity == Minecraft.getInstance().player && module != null && module.isEnabled() ? module.size.floatValue() : 1.0F;
    }
}
