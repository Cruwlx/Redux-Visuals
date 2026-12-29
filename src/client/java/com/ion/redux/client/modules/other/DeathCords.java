package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

public final class DeathCords extends Module {
    private static final SystemToast.SystemToastId NOTICE = new SystemToast.SystemToastId();

    private final BooleanSetting chat = addSetting(new BooleanSetting("Сообщение в чате", true));
    private final BooleanSetting notification = addSetting(new BooleanSetting("Уведомление", true));

    public DeathCords() {
        super("DeathCords", "Показывает координаты смерти в локальном чате", Category.PLAYER);
    }

    public void record(LocalPlayer player) {
        if (!isEnabled()) return;
        var pos = player.blockPosition();
        String coordinates = "%d, %d, %d".formatted(pos.getX(), pos.getY(), pos.getZ());
        if (chat.get()) {
            player.sendSystemMessage(Component.literal("Координаты смерти: " + coordinates
                    + " (" + player.level().dimension().identifier() + ")"));
        }
        if (notification.get()) {
            SystemToast.add(Minecraft.getInstance().gui.toastManager(), NOTICE,
                    Component.literal("Координаты смерти сохранены"), Component.literal(coordinates));
        }
    }
}
