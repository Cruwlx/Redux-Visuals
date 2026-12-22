package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleCalendar extends Module implements HudPreviewable {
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

    private static volatile AppleCalendar instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showClock = addSetting(new BooleanSetting("Показывать время", true));
    private final BooleanSetting showWeekdays = addSetting(new BooleanSetting("Дни недели", true));
    private final BooleanSetting showAdjacentDays = addSetting(new BooleanSetting("Соседние месяцы", true));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));

    private float bottomEdgeY = 8.0F;

    public AppleCalendar() {
        super("Calendar", "Виджет календаря в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static float getBottomEdgeY() {
        AppleCalendar mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return AppleWatermark.getBottomEdgeY();
        }
        return mod.bottomEdgeY;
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

        boolean clock = showClock.get();
        boolean weekdays = showWeekdays.get();
        boolean adjacent = showAdjacentDays.get();
        boolean icons = showIcons.get();
        float cardW = 120.0F;
        float cardH = computeCardHeight(rows, clock, weekdays);
        float scale = scaleSetting.floatValue();
        float scaledW = cardW * scale;
        float scaledH = cardH * scale;
        float radius = AppleGlass.RADIUS_CARD;

        float defaultY = AppleWatermark.getBottomEdgeY() + AppleGlass.GAP_OUTER;
        float[] pos = HudDragManager.begin(graphics, "calendar", "Calendar", 8.0F, defaultY, scaledW, scaledH, radius * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                renderCard(graphics, 0.0F, 0.0F, cardW, cardH, today, startCol, daysInMonth, prevMonthDays, rows,
                        clock, weekdays, adjacent, icons, 1.0F);
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static float computeCardHeight(int rows, boolean clock, boolean weekdays) {
        float headerH = 20.0F;
        float weekdayH = weekdays ? AppleGlass.ROW_HEIGHT : 0.0F;
        float gridH = rows * AppleGlass.ROW_HEIGHT;
        float footerH = clock ? 16.0F : 0.0F;
        return 4.0F + headerH + 4.0F + weekdayH + gridH + (clock ? 4.0F + footerH : 6.0F);
    }

    private void renderCard(GuiGraphicsExtractor graphics, float x, float y, float cardW, float cardH,
                            LocalDate today, int startCol, int daysInMonth, int prevMonthDays, int rows,
                            boolean clock, boolean weekdays, boolean adjacent, boolean icons, float alpha) {
        float padX = AppleGlass.PAD_CARD;
        float headerH = 20.0F;
        float weekdayH = weekdays ? AppleGlass.ROW_HEIGHT : 0.0F;
        float cellW = (cardW - padX * 2.0F) / 7.0F;
        float cellH = AppleGlass.ROW_HEIGHT;
        float gridH = rows * cellH;
        float footerH = clock ? 16.0F : 0.0F;
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);

        AppleGlass.drawCard(graphics, x, y, cardW, cardH, AppleGlass.RADIUS_CARD, alpha, false);

        float headerCy = y + 4.0F + headerH * 0.5F;
        float titleX = x + padX;
        if (icons) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_CALENDAR, titleX, headerCy, sync);
            titleX += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        }
        String title = MONTHS_RU[today.getMonthValue() - 1] + " " + today.getYear();
        AppleGlass.drawText(graphics, title, titleX, headerCy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
        AppleGlass.drawTextRight(graphics, WEEKDAYS_SHORT[today.getDayOfWeek().getValue() - 1],
                x + cardW - padX, headerCy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));

        float divY = y + 4.0F + headerH;
        AppleGlass.drawDividerH(graphics, x + padX, divY, cardW - padX * 2.0F, alpha);

        if (weekdays) {
            float wdY = divY + 4.0F + weekdayH * 0.5F;
            for (int col = 0; col < 7; col++) {
                float cx = x + padX + (col + 0.5F) * cellW;
                AppleGlass.drawTextCentered(graphics, WEEKDAYS_SHORT[col], cx, wdY,
                        AppleGlass.TEXT_MICRO, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
            }
        }

        float gridTop = divY + 4.0F + weekdayH;
        for (int i = 0; i < rows * 7; i++) {
            int col = i % 7;
            int row = i / 7;
            float cx = x + padX + (col + 0.5F) * cellW;
            float cy = gridTop + (row + 0.5F) * cellH;

            int dayNum = i - startCol + 1;
            boolean inMonth = dayNum >= 1 && dayNum <= daysInMonth;
            if (!inMonth && !adjacent) {
                continue;
            }
            int displayDay;
            boolean isToday = false;
            Color textColor;

            if (dayNum < 1) {
                displayDay = prevMonthDays + dayNum;
                textColor = AppleGlass.TEXT_MUTED.multiplyAlpha(0.32F * alpha);
            } else if (dayNum > daysInMonth) {
                displayDay = dayNum - daysInMonth;
                textColor = AppleGlass.TEXT_MUTED.multiplyAlpha(0.32F * alpha);
            } else {
                displayDay = dayNum;
                isToday = dayNum == today.getDayOfMonth();
                textColor = (isToday ? AppleGlass.TEXT_PRIMARY : AppleGlass.TEXT_SECONDARY).multiplyAlpha(alpha);
            }

            if (isToday && inMonth) {
                float d = 11.0F;
                AppleGlass.drawAccentGlass(graphics, cx - d * 0.5F, cy - d * 0.5F, d, d, AppleGlass.RADIUS_SMALL, alpha);
            }
            AppleGlass.drawTextCentered(graphics, String.valueOf(displayDay), cx, cy, AppleGlass.TEXT_LABEL, textColor);
        }

        if (clock) {
            float fy = gridTop + gridH + 2.0F;
            AppleGlass.drawDividerH(graphics, x + padX, fy, cardW - padX * 2.0F, alpha);
            float fcy = fy + footerH * 0.5F + 1.0F;

            float dateX = x + padX;
            if (icons) {
                AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_CLOCK, dateX, fcy, sync);
                dateX += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            }
            String dateLabel = today.getDayOfMonth() + " " + MONTHS_GEN_RU[today.getMonthValue() - 1];
            AppleGlass.drawText(graphics, dateLabel, dateX, fcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));
            AppleGlass.drawTextRight(graphics, LocalTime.now().format(CLOCK_FMT),
                    x + cardW - padX, fcy, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
        }
    }

    @Override
    public float previewHeight() {
        return 76.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        LocalDate today = LocalDate.now();
        YearMonth ym = YearMonth.from(today);
        int startCol = ym.atDay(1).getDayOfWeek().getValue() - 1;
        int daysInMonth = ym.lengthOfMonth();
        int prevMonthDays = ym.minusMonths(1).lengthOfMonth();
        int rows = (int) Math.ceil((startCol + daysInMonth) / 7.0);
        boolean clock = showClock.get();
        boolean weekdays = showWeekdays.get();
        boolean adjacent = showAdjacentDays.get();
        boolean icons = showIcons.get();
        float cardW = 120.0F;
        float cardH = computeCardHeight(rows, clock, weekdays);
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, cardW, cardH, 5.0F, 0.9F, () ->
                renderCard(graphics, 0.0F, 0.0F, cardW, cardH, today, startCol, daysInMonth, prevMonthDays, rows,
                        clock, weekdays, adjacent, icons, alpha));
    }
}
