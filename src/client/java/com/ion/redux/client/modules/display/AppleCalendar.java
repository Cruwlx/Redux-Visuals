package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleCalendar extends Module {
    private static final String[] MONTHS_RU = {
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    };
    private static final String[] MONTHS_GEN_RU = {
            "янв", "фев", "мар", "апр", "мая", "июн",
            "июл", "авг", "сен", "окт", "ноя", "дек"
    };
    private static final String[] WEEKDAYS_SHORT = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final BooleanSetting showClock = addSetting(new BooleanSetting("Показывать время", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    public AppleCalendar() {
        super("Calendar", "Виджет календаря в стиле Apple Liquid Glass", Category.DISPLAY);
        setEnabled(true);
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) {
            return;
        }
        AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        LocalDate today = LocalDate.now();
        YearMonth ym = YearMonth.from(today);
        int startCol = ym.atDay(1).getDayOfWeek().getValue() - 1;
        int daysInMonth = ym.lengthOfMonth();
        int prevMonthDays = ym.minusMonths(1).lengthOfMonth();
        int rows = (int) Math.ceil((startCol + daysInMonth) / 7.0);

        float cardW = 120.0F;
        float padX = AppleGlass.PAD_CARD;
        float headerH = 20.0F;
        float weekdayH = AppleGlass.ROW_HEIGHT;
        float cellW = (cardW - padX * 2.0F) / 7.0F;
        float cellH = AppleGlass.ROW_HEIGHT;
        float gridH = rows * cellH;
        boolean clock = showClock.get();
        float footerH = clock ? 16.0F : 0.0F;
        float cardH = 4.0F + headerH + 4.0F + weekdayH + gridH + (clock ? 4.0F + footerH : 6.0F);
        float radius = AppleGlass.RADIUS_CARD;

        float[] pos = HudDragManager.begin(graphics, "calendar", "Calendar", 8.0F, 36.0F, cardW, cardH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawCard(graphics, x, y, cardW, cardH, radius, 1.0F, strongFrost.get());

            float headerCy = y + 4.0F + headerH * 0.5F;
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_CALENDAR, x + padX, headerCy, sync);
            String title = MONTHS_RU[today.getMonthValue() - 1] + " " + today.getYear();
            AppleGlass.drawText(graphics, title, x + padX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                    headerCy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY);
            AppleGlass.drawTextRight(graphics, WEEKDAYS_SHORT[today.getDayOfWeek().getValue() - 1],
                    x + cardW - padX, headerCy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED);

            float divY = y + 4.0F + headerH;
            AppleGlass.drawDividerH(graphics, x + padX, divY, cardW - padX * 2.0F, 1.0F);

            float wdY = divY + 4.0F + weekdayH * 0.5F;
            for (int col = 0; col < 7; col++) {
                float cx = x + padX + (col + 0.5F) * cellW;
                AppleGlass.drawTextCentered(graphics, WEEKDAYS_SHORT[col], cx, wdY,
                        AppleGlass.TEXT_MICRO, AppleGlass.TEXT_MUTED);
            }

            float gridTop = divY + 4.0F + weekdayH;
            for (int i = 0; i < rows * 7; i++) {
                int col = i % 7;
                int row = i / 7;
                float cx = x + padX + (col + 0.5F) * cellW;
                float cy = gridTop + (row + 0.5F) * cellH;

                int dayNum = i - startCol + 1;
                boolean inMonth = dayNum >= 1 && dayNum <= daysInMonth;
                int displayDay;
                boolean isToday = false;
                Color textColor;

                if (dayNum < 1) {
                    displayDay = prevMonthDays + dayNum;
                    textColor = AppleGlass.TEXT_MUTED.multiplyAlpha(0.32F);
                } else if (dayNum > daysInMonth) {
                    displayDay = dayNum - daysInMonth;
                    textColor = AppleGlass.TEXT_MUTED.multiplyAlpha(0.32F);
                } else {
                    displayDay = dayNum;
                    isToday = dayNum == today.getDayOfMonth();
                    textColor = isToday ? AppleGlass.TEXT_PRIMARY : AppleGlass.TEXT_SECONDARY;
                }

                if (isToday && inMonth) {
                    float d = 11.0F;
                    AppleGlass.drawAccentGlass(graphics, cx - d * 0.5F, cy - d * 0.5F, d, d, AppleGlass.RADIUS_SMALL, 1.0F);
                }
                AppleGlass.drawTextCentered(graphics, String.valueOf(displayDay), cx, cy, AppleGlass.TEXT_LABEL, textColor);
            }

            if (clock) {
                float fy = gridTop + gridH + 2.0F;
                AppleGlass.drawDividerH(graphics, x + padX, fy, cardW - padX * 2.0F, 1.0F);
                float fcy = fy + footerH * 0.5F + 1.0F;

                AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_CLOCK, x + padX, fcy, sync);
                String dateLabel = today.getDayOfMonth() + " " + MONTHS_GEN_RU[today.getMonthValue() - 1];
                AppleGlass.drawText(graphics, dateLabel, x + padX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                        fcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY);
                AppleGlass.drawTextRight(graphics, LocalTime.now().format(CLOCK_FMT),
                        x + cardW - padX, fcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_PRIMARY);
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }
}
