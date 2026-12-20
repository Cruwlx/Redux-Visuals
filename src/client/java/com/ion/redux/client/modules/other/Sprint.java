package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

public class Sprint extends Module {
    private static volatile @Nullable Sprint instance;
    private static boolean forcedSprintKey;

    private final BooleanSetting inWater = addSetting(new BooleanSetting("В воде", true));
    private final BooleanSetting whileSneaking = addSetting(new BooleanSetting("В приседе", false));

    public Sprint() {
        super("Sprint", "Автоматический спринт (как ванильный Toggle Sprint)", Category.OTHER);
        instance = this;
    }

    @Override
    protected void onDisable() {
        Minecraft mc = Minecraft.getInstance();
        if (forcedSprintKey) {
            restoreSprintKey(mc);
            forcedSprintKey = false;
        }
    }

    public static void tick(Minecraft mc) {
        Sprint mod = instance;
        if (mod == null || !mod.isEnabled()) {
            if (forcedSprintKey) {
                restoreSprintKey(mc);
                forcedSprintKey = false;
            }
            return;
        }

        LocalPlayer player = mc.player;
        if (player == null || mc.gui.screen() != null) {
            if (forcedSprintKey) {
                mc.options.keySprint.setDown(false);
                forcedSprintKey = false;
            }
            return;
        }

        boolean movingForward = mc.options.keyUp.isDown() && !mc.options.keyDown.isDown();
        boolean waterOk = mod.inWater.isEnabled() || !player.isInWater();
        boolean sneakOk = mod.whileSneaking.isEnabled() || !player.isShiftKeyDown();
        boolean canSprint = movingForward && waterOk && sneakOk && !player.isUsingItem();

        if (canSprint) {
            mc.options.keySprint.setDown(true);
            forcedSprintKey = true;
        } else if (forcedSprintKey) {
            restoreSprintKey(mc);
            forcedSprintKey = false;
        }
    }

    private static void restoreSprintKey(Minecraft mc) {
        boolean physicallyDown = false;
        try {
            InputConstants.Key key = InputConstants.getKey(mc.options.keySprint.saveString());
            if (key.getType() == InputConstants.Type.KEYBOARD && key.getValue() > 0 && mc.getWindow() != null) {
                physicallyDown = InputConstants.isKeyDown(key.getValue());
            }
        } catch (Throwable ignored) {
        }
        mc.options.keySprint.setDown(physicallyDown);
    }
}
