package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.TextSetting;
import java.util.List;
import net.minecraft.client.Minecraft;

public final class WindowName extends Module {
    private final TextSetting title = addSetting(new TextSetting("Название", "Redux"));
    private final ModeSetting animation = addSetting(new ModeSetting("Анимация", "Статичная",
            List.of("Статичная", "Typing", "Бегущая строка", "Пульс")));

    public WindowName() {
        super("WindowName", "Меняет заголовок окна Minecraft", Category.MISC);
    }

    public String title(String original) {
        if (!isEnabled()) return original;
        String value = title.get();
        int length = value.codePointCount(0, value.length());
        if (length == 0) return value;
        long frame = System.currentTimeMillis() / 150;
        return switch (animation.get()) {
            case "Typing" -> value.substring(0, value.offsetByCodePoints(0,
                    (int) Math.min(length, frame % (length + 8L))));
            case "Бегущая строка" -> {
                String padded = value + "   ";
                int offset = padded.offsetByCodePoints(0, (int) (frame % (length + 3L)));
                yield padded.substring(offset) + padded.substring(0, offset);
            }
            case "Пульс" -> frame % 12 < 8 ? value : "· " + value + " ·";
            default -> value;
        };
    }

    @Override
    protected void onDisable() {
        Minecraft.getInstance().updateTitle();
    }
}
