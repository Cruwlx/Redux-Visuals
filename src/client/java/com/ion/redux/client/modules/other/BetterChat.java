package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

public class BetterChat extends Module {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static volatile @Nullable BetterChat instance;

    private final BooleanSetting timestamps = addSetting(new BooleanSetting("Время сообщений", true));
    private final BooleanSetting noBackground = addSetting(new BooleanSetting("Без фона", false));
    private final BooleanSetting keepHistory = addSetting(new BooleanSetting("Сохранять историю", true));
    private final BooleanSetting extendedHistory = addSetting(new BooleanSetting("История 1000 строк", true));

    public BetterChat() {
        super("BetterChat", "Время в чате, прозрачный фон и расширенная история", Category.INTERFACE);
        instance = this;
    }

    public static Component decorateMessage(Component original) {
        BetterChat mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.timestamps.isEnabled()) {
            return original;
        }
        String stamp = "[" + LocalTime.now().format(TIME_FORMATTER) + "] ";
        MutableComponent prefix = Component.literal(stamp).withStyle(ChatFormatting.GRAY);
        return prefix.append(original);
    }

    public static boolean shouldRemoveBackground() {
        BetterChat mod = instance;
        return mod != null && mod.isEnabled() && mod.noBackground.isEnabled();
    }

    public static boolean shouldKeepHistory() {
        BetterChat mod = instance;
        return mod != null && mod.isEnabled() && mod.keepHistory.isEnabled();
    }

    public static int modifyHistoryLimit(int originalLimit) {
        BetterChat mod = instance;
        if (mod != null && mod.isEnabled() && mod.extendedHistory.isEnabled()) {
            return 1000;
        }
        return originalLimit;
    }
}
