package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.TextSetting;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

public final class NameProtect extends Module {
    private static volatile NameProtect instance;
    private final TextSetting alias = addSetting(new TextSetting("Псевдоним", "Player"));
    private String cachedName = "";
    private Pattern pattern;

    public NameProtect() {
        super("NameProtect", "Заменяет имя аккаунта в отображаемом тексте", Category.MISC);
        instance = this;
    }

    private static NameProtect active() {
        NameProtect module = instance;
        return module != null && module.isEnabled() ? module : null;
    }

    private Matcher matcher(String text) {
        String name = Minecraft.getInstance().getUser().getName();
        if (name.isEmpty()) return Pattern.compile("(?!)").matcher(text);
        if (!name.equals(cachedName) || pattern == null) {
            cachedName = name;
            pattern = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])",
                    Pattern.CASE_INSENSITIVE);
        }
        return pattern.matcher(text);
    }

    public static String mask(String text) {
        NameProtect module = active();
        return module == null || text == null ? text
                : module.matcher(text).replaceAll(Matcher.quoteReplacement(module.alias.get()));
    }

    public static FormattedCharSequence mask(FormattedCharSequence text) {
        NameProtect module = active();
        if (module == null || text == null) return text;
        StringBuilder plain = new StringBuilder();
        var styles = new ArrayList<Style>();
        text.accept((index, style, codepoint) -> {
            plain.appendCodePoint(codepoint);
            for (int i = 0; i < Character.charCount(codepoint); i++) styles.add(style);
            return true;
        });
        Matcher matches = module.matcher(plain.toString());
        if (!matches.find()) return text;
        var segments = new ArrayList<FormattedCharSequence>();
        int cursor = 0;
        do {
            append(segments, plain, styles, cursor, matches.start());
            segments.add(FormattedCharSequence.forward(module.alias.get(), styles.get(matches.start())));
            cursor = matches.end();
        } while (matches.find());
        append(segments, plain, styles, cursor, plain.length());
        return FormattedCharSequence.composite(segments);
    }

    private static void append(ArrayList<FormattedCharSequence> segments, StringBuilder text,
                               ArrayList<Style> styles, int start, int end) {
        while (start < end) {
            Style style = styles.get(start);
            int next = start + 1;
            while (next < end && style.equals(styles.get(next))) next++;
            segments.add(FormattedCharSequence.forward(text.substring(start, next), style));
            start = next;
        }
    }
}
