package com.ion.redux.client.core.command;

import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class CommandManager {
    public static final String PREFIX = ".";

    private static final String CMD_FAKEPLAYER = "fakeplayer";
    private static final List<String> SUBCOMMANDS = List.of("add", "delete");

    private CommandManager() {
    }

    public static boolean handleChat(String rawMessage) {
        if (rawMessage == null || !rawMessage.startsWith(PREFIX)) {
            return false;
        }
        String body = rawMessage.substring(PREFIX.length()).strip();
        if (body.isEmpty()) {
            sendInfo("Команды: .fakeplayer add [имя] | .fakeplayer delete [имя]");
            return true;
        }
        String[] parts = body.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        if (CMD_FAKEPLAYER.equals(cmd)) {
            handleFakePlayer(parts);
            return true;
        }
        sendInfo("Неизвестная команда. Доступно: .fakeplayer add/delete");
        return true;
    }

    private static void handleFakePlayer(String[] parts) {
        if (parts.length < 2) {
            sendInfo("Использование: .fakeplayer add [имя] | .fakeplayer delete [имя]");
            return;
        }
        String sub = parts[1].toLowerCase(Locale.ROOT);
        if ("add".equals(sub)) {
            String name = parts.length >= 3 ? parts[2] : "FakePlayer";
            RemotePlayer fake = FakePlayerManager.add(name);
            if (fake != null) {
                sendInfo("Фейковый игрок '" + fake.getName().getString() + "' заспавнен.");
            } else {
                sendInfo("Не удалось заспавнить фейкового игрока.");
            }
        } else if ("delete".equals(sub) || "del".equals(sub) || "remove".equals(sub)) {
            String name = parts.length >= 3 ? parts[2] : null;
            int removed = FakePlayerManager.delete(name);
            if (removed > 0) {
                sendInfo(name == null
                        ? ("Удалено фейковых игроков: " + removed + ".")
                        : ("Фейковый игрок '" + name + "' удалён."));
            } else {
                sendInfo("Фейковый игрок не найден.");
            }
        } else {
            sendInfo("Использование: .fakeplayer add [имя] | .fakeplayer delete [имя]");
        }
    }

    public static @Nullable Suggestions buildSuggestions(String inputText, int cursor) {
        if (inputText == null || !inputText.startsWith(PREFIX)) {
            return null;
        }
        int safeCursor = Math.clamp(cursor, 0, inputText.length());
        String beforeCursor = inputText.substring(0, safeCursor);
        String afterPrefix = beforeCursor.substring(PREFIX.length());

        List<Suggestion> list = new ArrayList<>();
        int firstSpace = afterPrefix.indexOf(' ');
        if (firstSpace < 0) {
            String typed = afterPrefix.toLowerCase(Locale.ROOT);
            if (CMD_FAKEPLAYER.startsWith(typed)) {
                StringRange range = StringRange.between(PREFIX.length(), safeCursor);
                list.add(new Suggestion(range, CMD_FAKEPLAYER));
            }
        } else {
            String cmd = afterPrefix.substring(0, firstSpace).toLowerCase(Locale.ROOT);
            if (!CMD_FAKEPLAYER.equals(cmd)) {
                return null;
            }
            int subStart = PREFIX.length() + firstSpace + 1;
            String rest = beforeCursor.substring(Math.min(subStart, beforeCursor.length()));
            int secondSpace = rest.indexOf(' ');
            if (secondSpace < 0) {
                String typedSub = rest.toLowerCase(Locale.ROOT);
                StringRange range = StringRange.between(subStart, safeCursor);
                for (String sub : SUBCOMMANDS) {
                    if (sub.startsWith(typedSub)) {
                        list.add(new Suggestion(range, sub));
                    }
                }
            } else {
                String sub = rest.substring(0, secondSpace).toLowerCase(Locale.ROOT);
                if ("delete".equals(sub) || "del".equals(sub) || "remove".equals(sub)) {
                    int nameStart = subStart + secondSpace + 1;
                    String typedName = beforeCursor.substring(Math.min(nameStart, beforeCursor.length())).toLowerCase(Locale.ROOT);
                    StringRange range = StringRange.between(nameStart, safeCursor);
                    for (String name : FakePlayerManager.getNames()) {
                        if (name.toLowerCase(Locale.ROOT).startsWith(typedName)) {
                            list.add(new Suggestion(range, name));
                        }
                    }
                }
            }
        }
        return Suggestions.create(inputText, list);
    }

    private static void sendInfo(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("§b[Redux] §f" + text));
        }
    }
}
