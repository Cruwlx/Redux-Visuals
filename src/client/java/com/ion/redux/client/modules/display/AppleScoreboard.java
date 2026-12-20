package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public class AppleScoreboard extends Module {
    private static volatile AppleScoreboard instance;
    private static final Comparator<PlayerScoreEntry> SCORE_ORDER = Comparator
            .comparingInt(PlayerScoreEntry::value)
            .reversed()
            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private final BooleanSetting hideNumbers = addSetting(new BooleanSetting("Скрывать числа", false));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    public AppleScoreboard() {
        super("Scoreboard", "Скорборд в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static boolean shouldHideVanilla() {
        AppleScoreboard mod = instance;
        return mod != null && mod.isEnabled();
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.level == null) {
            return;
        }
        Scoreboard scoreboard = mc.level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        boolean preview = objective == null && HudDragManager.isChatOpen();
        if (objective == null && !preview) {
            return;
        }

        AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        record Row(String label, String value) {}
        String title;
        List<Row> rows = new ArrayList<>();

        if (preview) {
            title = "Scoreboard";
            rows.add(new Row("Ранг", "Elite"));
            rows.add(new Row("Баланс", "12 450"));
            rows.add(new Row("Пинг", AppleGlass.getPing(mc) + " ms"));
        } else {
            NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
            List<PlayerScoreEntry> rawEntries = scoreboard.listPlayerScores(objective).stream()
                    .filter(entry -> !entry.isHidden())
                    .sorted(SCORE_ORDER)
                    .limit(15)
                    .toList();
            if (rawEntries.isEmpty()) {
                return;
            }
            title = stripFormatting(objective.getDisplayName().getString());
            for (PlayerScoreEntry entry : rawEntries) {
                PlayerTeam team = scoreboard.getPlayerTeam(entry.owner());
                Component nameComp = PlayerTeam.formatNameForTeam(team, entry.ownerName());
                String label = stripFormatting(nameComp.getString());
                String value = hideNumbers.get() ? "" : stripFormatting(entry.formatValue(format).getString());
                rows.add(new Row(label, value));
            }
        }

        float padX = AppleGlass.PAD_CARD;
        float headerH = 20.0F;
        float rowH = AppleGlass.ROW_HEIGHT;
        float radius = AppleGlass.RADIUS_CARD;

        float maxW = AppleGlass.ICON_BOX + AppleGlass.GAP_INNER + AppleGlass.textWidth(title, AppleGlass.TEXT_BODY);
        for (Row row : rows) {
            float lineW = AppleGlass.textWidth(row.label(), AppleGlass.TEXT_LABEL);
            if (!row.value().isEmpty()) {
                lineW += 12.0F + AppleGlass.textWidth(row.value(), AppleGlass.TEXT_LABEL);
            }
            if (lineW > maxW) {
                maxW = lineW;
            }
        }

        float cardW = Math.clamp(maxW + padX * 2.0F, 96.0F, 200.0F);
        float cardH = 4.0F + headerH + 4.0F + rows.size() * rowH + 4.0F;

        float defaultX = DisplayUtil.width() - cardW - 8.0F;
        float defaultY = Math.max(AppleArrayList.getBottomEdgeY() + 8.0F, (DisplayUtil.height() - cardH) * 0.5F);
        defaultY = Math.clamp(defaultY, 8.0F, Math.max(8.0F, DisplayUtil.height() - cardH - 8.0F));

        float[] pos = HudDragManager.begin(graphics, "scoreboard", "Scoreboard", defaultX, defaultY, cardW, cardH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawCard(graphics, x, y, cardW, cardH, radius, 1.0F, strongFrost.get());

            float hcy = y + 4.0F + headerH * 0.5F;
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_TROPHY, x + padX, hcy, sync);
            AppleGlass.drawText(graphics, title, x + padX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                    hcy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);

            AppleGlass.drawDividerH(graphics, x + padX, y + 4.0F + headerH, cardW - padX * 2.0F, 1.0F);

            float ry = y + 4.0F + headerH + 4.0F;
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                float rcy = ry + rowH * 0.5F;
                if (i % 2 == 1) {
                    Render2DUtils.drawRoundedRect(graphics, x + 4.0F, ry, cardW - 8.0F, rowH, 4.0F, AppleGlass.ROW_ALT);
                }
                AppleGlass.drawText(graphics, row.label(), x + padX, rcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
                if (!row.value().isEmpty()) {
                    AppleGlass.drawTextRight(graphics, row.value(), x + cardW - padX, rcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED);
                }
                ry += rowH;
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static String stripFormatting(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
