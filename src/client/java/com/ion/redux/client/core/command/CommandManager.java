package com.ion.redux.client.core.command;

import com.ion.redux.client.core.liteapi.FeatureControlPayload;
import com.ion.redux.client.core.liteapi.LiteApiClient;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class CommandManager {
    public static final String PREFIX = ".";

    private static final String CMD_FAKEPLAYER = "fakeplayer";
    private static final String CMD_LITEAPI = "liteapi";
    private static final boolean DEV_ENV = FabricLoader.getInstance().isDevelopmentEnvironment();
    private static final List<String> SUBCOMMANDS = List.of("add", "delete");
    private static final List<String> LITEAPI_SUBCOMMANDS = DEV_ENV
            ? List.of("status", "check", "test", "clear")
            : List.of("status", "check");

    private CommandManager() {
    }

    public static boolean handleChat(String rawMessage) {
        if (rawMessage == null || !rawMessage.startsWith(PREFIX)) {
            return false;
        }
        String body = rawMessage.substring(PREFIX.length()).strip();
        if (body.isEmpty()) {
            sendInfo(DEV_ENV
                    ? "Команды: .fakeplayer add/delete | .liteapi status/check/test/clear"
                    : "Команды: .fakeplayer add/delete | .liteapi status/check");
            return true;
        }
        String[] parts = body.split("\\s+");
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        if (CMD_FAKEPLAYER.equals(cmd)) {
            handleFakePlayer(parts);
            return true;
        }
        if (CMD_LITEAPI.equals(cmd)) {
            handleLiteApi(parts);
            return true;
        }
        sendInfo("Неизвестная команда. Доступно: .fakeplayer | .liteapi");
        return true;
    }

    private static void handleLiteApi(String[] parts) {
        String usage = DEV_ENV
                ? "Использование: .liteapi status | check | test <id...> | clear"
                : "Использование: .liteapi status | check";
        if (parts.length < 2) {
            sendInfo(usage);
            return;
        }
        String sub = parts[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> {
                List<String> blocked = LiteApiClient.blockedModuleNames();
                String err = LiteApiClient.lastError();
                sendInfo("LiteAPI (" + FeatureControlPayload.CHANNEL_ID + "): connected="
                        + LiteApiClient.isConnected()
                        + ", channel=" + LiteApiClient.isChannelDetected()
                        + ", sent=" + LiteApiClient.isRequestSent()
                        + ", waiting=" + LiteApiClient.isAwaitingResponse()
                        + ", blocked=" + (blocked.isEmpty() ? "[]" : blocked)
                        + (err != null ? (", lastError=" + err) : ""));
            }
            case "check" -> {
                if (LiteApiClient.requestManualCheck()) {
                    sendInfo("Запрос checkFeatures отправлен на сервер.");
                } else {
                    String err = LiteApiClient.lastError();
                    sendInfo("Не удалось отправить checkFeatures: " + (err != null ? err : "неизвестно"));
                }
            }
            case "test" -> {
                if (!DEV_ENV) {
                    sendInfo(usage);
                    return;
                }
                if (parts.length < 3) {
                    sendInfo("Использование: .liteapi test <feature1> [feature2...] (например: .liteapi test fullbright targetesp scripts)");
                    return;
                }
                List<String> ids = Arrays.asList(parts).subList(2, parts.length);
                LiteApiClient.applyBlocklist(ids);
                sendInfo("Тестовый blocklist применён. Скрыты модули: " + LiteApiClient.blockedModuleNames()
                        + (LiteApiClient.isFeatureBlocked("scripts") ? ", scripts" : ""));
            }
            case "clear" -> {
                if (!DEV_ENV) {
                    sendInfo(usage);
                    return;
                }
                LiteApiClient.clearRestrictions();
                sendInfo("Ограничения LiteAPI сброшены (модули снова видны и восстановлены).");
            }
            default -> sendInfo(usage);
        }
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
            StringRange range = StringRange.between(PREFIX.length(), safeCursor);
            if (CMD_FAKEPLAYER.startsWith(typed)) {
                list.add(new Suggestion(range, CMD_FAKEPLAYER));
            }
            if (CMD_LITEAPI.startsWith(typed)) {
                list.add(new Suggestion(range, CMD_LITEAPI));
            }
        } else {
            String cmd = afterPrefix.substring(0, firstSpace).toLowerCase(Locale.ROOT);
            if (!CMD_FAKEPLAYER.equals(cmd) && !CMD_LITEAPI.equals(cmd)) {
                return null;
            }
            int subStart = PREFIX.length() + firstSpace + 1;
            String rest = beforeCursor.substring(Math.min(subStart, beforeCursor.length()));
            int secondSpace = rest.indexOf(' ');
            if (secondSpace < 0) {
                String typedSub = rest.toLowerCase(Locale.ROOT);
                StringRange range = StringRange.between(subStart, safeCursor);
                List<String> subs = CMD_LITEAPI.equals(cmd) ? LITEAPI_SUBCOMMANDS : SUBCOMMANDS;
                for (String sub : subs) {
                    if (sub.startsWith(typedSub)) {
                        list.add(new Suggestion(range, sub));
                    }
                }
            } else if (CMD_FAKEPLAYER.equals(cmd)) {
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
