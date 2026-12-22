package com.ion.redux.client.gui.account;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import com.mojang.blaze3d.platform.InputConstants;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class AccountSwitcherScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 148.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float CONTENT_PAD_X = MenuTheme.SPACE_6;
    private static final float MAX_CONTENT_W = 460.0F;
    private static final float PAD = MenuTheme.SPACE_2;
    private static final float GAP = MenuTheme.SPACE_1;
    private static final float INPUT_H = 24.0F;
    private static final float INPUT_FONT_SIZE = 7.0F;
    private static final float BTN_RND_W = 76.0F;
    private static final float BTN_ADD_W = 68.0F;

    private static final float CARD_RADIUS = MenuTheme.RADIUS_BUTTON;
    private static final float CARD_H = 38.0F;
    private static final float CARD_GAP = MenuTheme.SPACE_1;
    private static final float HEAD_SIZE = 22.0F;
    private static final float ACT_BTN_SIZE = 22.0F;
    private static final float ACT_ICON_SIZE = 7.5F;
    private static final float ACT_GAP = MenuTheme.SPACE_1;
    private static final float ROW_PAD_X = MenuTheme.SPACE_2;
    private static final float SECTION_HEADER_H = 16.0F;
    private static final float DATE_FONT_SIZE = 5.5F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color HAIRLINE = Color.rgba(237, 237, 237, 16);

    private static final float CHAR_ANIM_IN_DURATION = 0.26F;
    private static final float CHAR_ANIM_OUT_DURATION = 0.32F;

    private static final Color CARD_IDLE_BG = Color.rgba(255, 255, 255, 6);
    private static final Color CARD_PINNED_BG = Color.rgba(255, 255, 255, 11);
    private static final Color CARD_HOVER_BG = MenuTheme.SURFACE_CONTROL;
    private static final Color ACTION_IDLE_BG = Color.rgba(255, 255, 255, 9);
    private static final Color ACTION_HOVER_BG = MenuTheme.SURFACE_CONTROL_HOVER;
    private static final Color DANGER_ICON_HOVER = Color.rgb(245, 168, 172);
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd.MM.yyyy");

    private static final class AnimatedChar {
        final String text;
        final float advance;
        float progress;
        boolean removing;

        AnimatedChar(String text, float advance) {
            this.text = text;
            this.advance = advance;
        }
    }

    private enum FilterTab {
        ALL("Все", Fonts.ICONS2, MenuIcons.USER),
        PINNED("Закреплённые", Fonts.ICONS, GuiIcons.STAR),
        TRASH("Корзина", Fonts.ICONS2, MenuIcons.TRASH);

        final String label;
        final MsdfFont iconFont;
        final String icon;

        FilterTab(String label, MsdfFont iconFont, String icon) {
            this.label = label;
            this.iconFont = iconFont;
            this.icon = icon;
        }
    }

    private static final float NAV_ROW_H = 20.0F;
    private static final float NAV_ROW_GAP = 2.0F;

    private final @Nullable Screen parent;
    private final Map<String, Float> cardHover = new HashMap<>();
    private final Map<String, Float> cardSelect = new HashMap<>();
    private final Map<String, Float> cardPinAnim = new HashMap<>();
    private final Map<String, Float> cardAnimY = new HashMap<>();
    private final Map<String, Float> delHover = new HashMap<>();
    private final Map<String, Float> editHover = new HashMap<>();
    private final Map<String, Float> pinHover = new HashMap<>();
    private final Map<FilterTab, Float> tabHover = new HashMap<>();
    private final Map<FilterTab, Float> tabSelect = new HashMap<>();
    private final List<AnimatedChar> inputChars = new ArrayList<>();

    private FilterTab activeTab = FilterTab.ALL;
    private float tabProgress = 1.0F;
    private float pinHeaderAnim;
    private float emptyTrashHover;

    private @Nullable Account editingAccount;
    private boolean inputFocused;
    private float focusProgress;
    private float placeholderAlpha = 1.0F;
    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private long lastFrameNanos;
    private float cursorTimer;

    private float backHover;
    private float addHover;
    private float addActiveProgress;
    private float randomHover;

    public AccountSwitcherScreen(@Nullable Screen parent) {
        super(Component.literal("Аккаунты"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        AccountManager.init();
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        tabProgress = 0.0F;
        inputFocused = false;
        editingAccount = null;
        cardAnimY.clear();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
    }

    private void switchTab(FilterTab tab) {
        if (activeTab == tab) {
            return;
        }
        activeTab = tab;
        tabProgress = 0.0F;
        scrollTarget = 0.0F;
        scrollCurrent = 0.0F;
        cardAnimY.clear();
        if (tab == FilterTab.TRASH) {
            inputFocused = false;
            editingAccount = null;
            Minecraft.getInstance().onTextInputFocusChange(this, false);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        cursorTimer += dt;
        openProgress = Math.min(1.0F, openProgress + dt * 4.2F);
        tabProgress = Math.min(1.0F, tabProgress + dt * 4.2F);
        float ease = AppleGlass.easeOutCubic(openProgress);
        float tabEase = AppleGlass.easeOutCubic(tabProgress);

        focusProgress = AppleGlass.lerp(focusProgress, inputFocused ? 1.0F : 0.0F, 14.0F, dt);
        String activeInput = activeText();
        placeholderAlpha = AppleGlass.lerp(placeholderAlpha, activeInput.isEmpty() ? 1.0F : 0.0F, 14.0F, dt);
        updateAnimatedChars(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        WindowLayout l = computeLayout(uiW, uiH, (1.0F - ease) * 6.0F);
        Color sync = GuiTheme.accentColor().withAlpha(255);
        List<Account> list = AccountManager.accounts();

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            if (Minecraft.getInstance().level != null) {
                Render2DUtils.drawRect(graphics, 0.0F, 0.0F, uiW, uiH,
                        Color.rgba(6, 8, 14, Math.round(70 * ease)));
            }

            Render2DUtils.drawRect(graphics, 0.0F, 0.0F, SIDEBAR_W, uiH, SIDEBAR_BG.multiplyAlpha(ease));
            Render2DUtils.drawRect(graphics, SIDEBAR_W - 0.5F, 0.0F, 0.5F, uiH, HAIRLINE.multiplyAlpha(ease));

            float sx = SIDEBAR_PAD_X;
            float sy = MenuTheme.SPACE_3;
            boolean overBack = MenuTheme.hit(mx, my, sx, sy, 56.0F, 18.0F);
            backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
            Color backColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, backHover);
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                    sx + 4.0F, sy + 9.0F, 7.5F, backColor.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Назад", sx + 13.0F, sy + 9.0F, 6.0F,
                    backColor.multiplyAlpha(ease));
            sy += 18.0F + MenuTheme.SPACE_2;

            MenuTheme.drawLeftText(graphics, "Аккаунты", sx, sy + 9.0F, 13.0F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            sy += 18.0F + MenuTheme.SPACE_4;

            float navW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
            MenuTheme.drawLeftText(graphics, "Фильтр", sx + 2.0F, sy + 4.0F, DATE_FONT_SIZE,
                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            sy += 8.0F + MenuTheme.SPACE_1;
            for (FilterTab tab : FilterTab.values()) {
                boolean isActive = tab == activeTab;
                boolean over = MenuTheme.hit(mx, my, sx, sy, navW, NAV_ROW_H);
                float th = AppleGlass.lerp(tabHover.getOrDefault(tab, 0.0F), over ? 1.0F : 0.0F, 16.0F, dt);
                float ts = AppleGlass.lerp(tabSelect.getOrDefault(tab, isActive ? 1.0F : 0.0F),
                        isActive ? 1.0F : 0.0F, 14.0F, dt);
                tabHover.put(tab, th);
                tabSelect.put(tab, ts);

                float bgAlpha = Math.max(th * 0.65F, ts);
                if (bgAlpha > 0.01F) {
                    Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, th * (1.0F - ts));
                    Render2DUtils.drawRoundedRect(graphics, sx, sy, navW, NAV_ROW_H,
                            MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(bgAlpha * ease));
                }

                float cy = sy + NAV_ROW_H * 0.5F;
                Color iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, th).lerp(sync, ts);
                Color textColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, Math.max(th, ts));
                GuiIcons.drawIcon(graphics, tab.iconFont, tab.icon, sx + 10.0F, cy, 8.0F,
                        iconColor.multiplyAlpha(ease));
                MenuTheme.drawLeftText(graphics, tab.label, sx + 21.0F, cy, INPUT_FONT_SIZE,
                        textColor.multiplyAlpha(ease));
                sy += NAV_ROW_H + NAV_ROW_GAP;
            }

            sy += MenuTheme.SPACE_3;
            MenuTheme.drawLeftText(graphics, "Профиль", sx + 2.0F, sy + 4.0F, DATE_FONT_SIZE,
                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            sy += 8.0F + MenuTheme.SPACE_1;
            String activeName = MenuTheme.trimWithDots(AccountManager.activeUsername(), 7.0F, navW - 4.0F);
            MenuTheme.drawLeftText(graphics, activeName, sx + 2.0F, sy + 6.0F, 7.0F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));

            if (activeTab == FilterTab.TRASH) {
                List<Account> trashList = AccountManager.trash();
                float clearW = 86.0F;
                float clearX = l.listX() + l.listW() - clearW;
                MenuTheme.drawLeftText(graphics, "Корзина", l.listX() + 2.0F, l.rowY() + INPUT_H * 0.5F,
                        INPUT_FONT_SIZE, MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease * tabEase));
                boolean overClear = !trashList.isEmpty() && MenuTheme.hit(mx, my, clearX, l.rowY(), clearW, INPUT_H);
                emptyTrashHover = AppleGlass.lerp(emptyTrashHover, overClear ? 1.0F : 0.0F, 16.0F, dt);
                MenuTheme.drawButton(graphics, clearX, l.rowY(), clearW, INPUT_H, MenuTheme.RADIUS_SMALL,
                        "Очистить", Fonts.ICONS2, MenuIcons.TRASH, emptyTrashHover,
                        false, true, !trashList.isEmpty(), true, ease * tabEase);

                float contentH = trashList.isEmpty() ? 0.0F : trashList.size() * (CARD_H + CARD_GAP) - CARD_GAP;
                float maxScroll = Math.max(0.0F, contentH - l.listH());
                scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
                scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);
                float cardW = l.listW() - (maxScroll > 1.0F ? 8.0F : 0.0F);

                DisplayBatcher.flush();
                graphics.enableScissor(Math.round(l.listX() - 4.0F), Math.round(l.listTop() - 4.0F),
                        Math.round(l.listX() + l.listW() + 4.0F), Math.round(l.listTop() + l.listH() + 8.0F));
                try {
                    if (trashList.isEmpty()) {
                        MenuTheme.drawLeftText(graphics, "Корзина пуста",
                                l.listX() + 2.0F, l.listTop() + 12.0F,
                                INPUT_FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease * tabEase));
                    } else {
                        for (int i = 0; i < trashList.size(); i++) {
                            Account acc = trashList.get(i);
                            float cy = l.listTop() + i * (CARD_H + CARD_GAP) - scrollCurrent;
                            renderTrashCard(graphics, acc, l.listX(), cy, cardW, l.listTop(), l.listH(),
                                    i, mx, my, dt, ease * tabEase, sync);
                        }
                    }
                } finally {
                    DisplayBatcher.flush();
                    graphics.disableScissor();
                }
                if (maxScroll > 1.0F) {
                    float trackH = l.listH() - 4.0F;
                    float thumbH = Math.max(16.0F, trackH * (l.listH() / contentH));
                    float thumbY = l.listTop() + 2.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
                    Render2DUtils.drawRoundedRect(graphics, l.listX() + l.listW() - 2.0F, thumbY, 2.0F, thumbH, 1.0F,
                            GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
                }
                return;
            }

            String trimmedInput = activeInput.trim();
            boolean validSyntax = AccountManager.isValidUsername(trimmedInput);
            boolean canSubmit;
            String primaryLabel;
            if (editingAccount != null) {
                Account existing = AccountManager.findByName(trimmedInput);
                boolean conflict = existing != null
                        && !existing.username().equalsIgnoreCase(editingAccount.username());
                canSubmit = validSyntax && !conflict;
                primaryLabel = "Сохранить";
            } else {
                canSubmit = validSyntax;
                boolean alreadyExists = validSyntax && AccountManager.findByName(trimmedInput) != null;
                primaryLabel = alreadyExists ? "Войти" : "Создать";
            }

            Color inputFill = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, focusProgress);
            Render2DUtils.drawRoundedRect(graphics, l.inputX(), l.rowY(), l.inputW(), INPUT_H,
                    MenuTheme.RADIUS_SMALL, inputFill.multiplyAlpha(ease));

            float iconCenterY = l.rowY() + INPUT_H * 0.5F;
            Color inputIconColor = !activeInput.isEmpty() && !canSubmit
                    ? MenuTheme.DANGER
                    : MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, focusProgress);
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.USER,
                    l.inputX() + 12.0F, iconCenterY, 8.0F,
                    inputIconColor.multiplyAlpha(ease));

            renderAnimatedInput(graphics, l, iconCenterY, ease);

            boolean overRnd = MenuTheme.hit(mx, my, l.rndX(), l.rowY(), BTN_RND_W, INPUT_H);
            randomHover = AppleGlass.lerp(randomHover, overRnd ? 1.0F : 0.0F, 16.0F, dt);
            MenuTheme.drawButton(graphics, l.rndX(), l.rowY(), BTN_RND_W, INPUT_H,
                    MenuTheme.RADIUS_SMALL, "Случайно", Fonts.ICONS2, MenuIcons.REFRESH,
                    randomHover, false, false, true, true, ease);

            boolean overAdd = MenuTheme.hit(mx, my, l.addX(), l.rowY(), BTN_ADD_W, INPUT_H);
            addActiveProgress = AppleGlass.lerp(addActiveProgress, canSubmit ? 1.0F : 0.0F, 12.0F, dt);
            addHover = AppleGlass.lerp(addHover, (overAdd && canSubmit) ? 1.0F : 0.0F, 16.0F, dt);
            MenuTheme.drawPrimaryButton(graphics, l.addX(), l.rowY(), BTN_ADD_W, INPUT_H,
                    MenuTheme.RADIUS_SMALL, primaryLabel, addActiveProgress, addHover, ease);

            List<Account> pinned = new ArrayList<>();
            List<Account> regular = new ArrayList<>();
            for (Account a : list) {
                if (a.pinned()) {
                    pinned.add(a);
                } else if (activeTab == FilterTab.ALL) {
                    regular.add(a);
                }
            }

            pinHeaderAnim = AppleGlass.lerp(pinHeaderAnim, pinned.isEmpty() ? 0.0F : 1.0F, 12.0F, dt);

            float contentH = computeSectionsHeight(pinned.size(), regular.size());
            float maxScroll = Math.max(0.0F, contentH - l.listH());
            scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
            scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);

            float scrollReserve = maxScroll > 1.0F ? 8.0F : 0.0F;
            float cardW = l.listW() - scrollReserve;
            boolean canDelete = list.size() > 1;
            boolean overList = MenuTheme.hit(mx, my, l.listX(), l.listTop(), l.listW(), l.listH());

            DisplayBatcher.flush();
            graphics.enableScissor(
                    Math.round(l.listX() - 4.0F),
                    Math.round(l.listTop() - 4.0F),
                    Math.round(l.listX() + l.listW() + 4.0F),
                    Math.round(l.listTop() + l.listH() + 8.0F)
            );
            try {
                if (pinned.isEmpty() && regular.isEmpty()) {
                    String emptyMsg = activeTab == FilterTab.PINNED ? "Нет закреплённых аккаунтов" : "Список пуст";
                    MenuTheme.drawLeftText(graphics, emptyMsg,
                            l.listX() + 2.0F, l.listTop() + 12.0F,
                            INPUT_FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease * tabEase));
                } else {
                    float cursorY = l.listTop() - scrollCurrent;
                    int animIndex = 0;

                    if (!pinned.isEmpty()) {
                        float phEase = AppleGlass.easeOutCubic(Math.clamp(pinHeaderAnim, 0.0F, 1.0F));
                        drawSectionHeader(graphics, l.listX(), cursorY + (1.0F - phEase) * 4.0F,
                                Fonts.ICONS, GuiIcons.STAR, "Закреплённые",
                                sync, ease * tabEase * phEase);
                        cursorY += SECTION_HEADER_H + MenuTheme.SPACE_1;
                        for (Account acc : pinned) {
                            renderAccountCard(graphics, acc, l.listX(), cursorY, cardW, l.listTop(), l.listH(),
                                    overList, canDelete, animIndex++, mx, my, dt, ease * tabEase, sync);
                            cursorY += CARD_H + CARD_GAP;
                        }
                        if (!regular.isEmpty()) {
                            cursorY += MenuTheme.SPACE_2;
                        }
                    }

                    if (!regular.isEmpty()) {
                        drawSectionHeader(graphics, l.listX(), cursorY,
                                Fonts.ICONS2, MenuIcons.USER, "Аккаунты",
                                MenuTheme.TEXT_MUTED.lerp(sync, 0.35F), ease * tabEase);
                        cursorY += SECTION_HEADER_H + MenuTheme.SPACE_1;
                        for (Account acc : regular) {
                            renderAccountCard(graphics, acc, l.listX(), cursorY, cardW, l.listTop(), l.listH(),
                                    overList, canDelete, animIndex++, mx, my, dt, ease * tabEase, sync);
                            cursorY += CARD_H + CARD_GAP;
                        }
                    }
                }
            } finally {
                DisplayBatcher.flush();
                graphics.disableScissor();
            }

            if (maxScroll > 1.0F) {
                float trackH = l.listH() - 4.0F;
                float thumbH = Math.max(16.0F, trackH * (l.listH() / contentH));
                float thumbY = l.listTop() + 2.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
                Render2DUtils.drawRoundedRect(graphics, l.listX() + l.listW() - 2.0F, thumbY, 2.0F, thumbH, 1.0F,
                        GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
            }
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    private static float computeSectionsHeight(int pinnedCount, int regularCount) {
        if (pinnedCount == 0 && regularCount == 0) {
            return 0.0F;
        }
        float h = 0.0F;
        if (pinnedCount > 0) {
            h += SECTION_HEADER_H + MenuTheme.SPACE_1 + pinnedCount * (CARD_H + CARD_GAP) - CARD_GAP;
            if (regularCount > 0) {
                h += MenuTheme.SPACE_3;
            }
        }
        if (regularCount > 0) {
            h += SECTION_HEADER_H + MenuTheme.SPACE_1 + regularCount * (CARD_H + CARD_GAP) - CARD_GAP;
        }
        return h;
    }

    private static void drawSectionHeader(GuiGraphicsExtractor g, float x, float y,
                                          MsdfFont iconFont, String icon,
                                          String label, Color iconColor, float ease) {
        float cy = y + SECTION_HEADER_H * 0.5F;
        GuiIcons.drawIcon(g, iconFont, icon, x + 5.0F, cy, 7.5F, iconColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, label, x + 15.0F, cy, INPUT_FONT_SIZE,
                MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
    }

    private void renderTrashCard(GuiGraphicsExtractor graphics, Account acc, float cx, float cy, float cardW,
                                 float listTop, float listH, int animIndex,
                                 float mx, float my, float dt, float ease, Color sync) {
        if (cy + CARD_H < listTop - 4.0F || cy > listTop + listH + 4.0F) {
            return;
        }
        int staggerIdx = Math.min(animIndex, 6);
        float rowP = Math.clamp((tabProgress - staggerIdx * 0.05F) / 0.68F, 0.0F, 1.0F);
        float rowEase = AppleGlass.easeOutCubic(rowP);
        float rowAlpha = ease * rowEase;
        if (rowAlpha <= 0.01F) {
            return;
        }
        float drawY = cy + (1.0F - rowEase) * 5.0F;
        boolean overCard = MenuTheme.hit(mx, my, cx, cy, cardW, CARD_H);
        float h = AppleGlass.lerp(cardHover.getOrDefault("t:" + acc.username(), 0.0F), overCard ? 1.0F : 0.0F, 16.0F, dt);
        cardHover.put("t:" + acc.username(), h);

        Color cardFill = CARD_IDLE_BG.lerp(CARD_HOVER_BG, h);
        Render2DUtils.drawRoundedRect(graphics, cx, drawY, cardW, CARD_H,
                CARD_RADIUS, cardFill.multiplyAlpha(rowAlpha));

        float hx = cx + ROW_PAD_X;
        float hy = drawY + (CARD_H - HEAD_SIZE) * 0.5F;
        PlayerHead.of(hx, hy, HEAD_SIZE)
                .profile(acc.toGameProfile())
                .radius(4.0F)
                .alpha(rowAlpha * (0.6F + 0.4F * h))
                .render(graphics);

        float actY = drawY + (CARD_H - ACT_BTN_SIZE) * 0.5F;
        float hitActY = cy + (CARD_H - ACT_BTN_SIZE) * 0.5F;
        float delX = cx + cardW - ROW_PAD_X - ACT_BTN_SIZE;
        float resX = delX - ACT_GAP - ACT_BTN_SIZE;

        float textX = hx + HEAD_SIZE + MenuTheme.SPACE_2;
        float maxNameW = resX - MenuTheme.SPACE_2 - textX;
        String displayName = MenuTheme.trimWithDots(acc.username(), INPUT_FONT_SIZE, Math.max(24.0F, maxNameW));
        float centerY = drawY + CARD_H * 0.5F;
        MenuTheme.drawLeftText(graphics, displayName, textX, centerY - 4.5F, INPUT_FONT_SIZE,
                MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, h).multiplyAlpha(rowAlpha));
        String dateText = acc.lastUsed() > 0L ? DATE_FORMAT.format(new Date(acc.lastUsed())) : "—";
        MenuTheme.drawLeftText(graphics, dateText, textX, centerY + 5.0F, DATE_FONT_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));

        boolean overRes = overCard && MenuTheme.hit(mx, my, resX, hitActY, ACT_BTN_SIZE, ACT_BTN_SIZE);
        float rh = editHover.getOrDefault("tr:" + acc.username(), 0.0F);
        rh = AppleGlass.lerp(rh, overRes ? 1.0F : 0.0F, 16.0F, dt);
        editHover.put("tr:" + acc.username(), rh);
        drawRowAction(graphics, resX, actY, Fonts.ICONS2, MenuIcons.REFRESH, rh, false, false, false, true,
                sync, rowAlpha);

        boolean overDel = overCard && MenuTheme.hit(mx, my, delX, hitActY, ACT_BTN_SIZE, ACT_BTN_SIZE);
        float dh = delHover.getOrDefault("td:" + acc.username(), 0.0F);
        dh = AppleGlass.lerp(dh, overDel ? 1.0F : 0.0F, 16.0F, dt);
        delHover.put("td:" + acc.username(), dh);
        drawRowAction(graphics, delX, actY, Fonts.ICONS2, MenuIcons.TRASH, dh, false, false, true, true,
                sync, rowAlpha);
    }

    private void renderAccountCard(GuiGraphicsExtractor graphics, Account acc, float cx, float cy, float cardW,
                                   float listTop, float listH, boolean overList, boolean canDelete,
                                   int animIndex, float mx, float my, float dt, float ease, Color sync) {
        int staggerIdx = Math.min(animIndex, 6);
        float rowP = Math.clamp((Math.min(openProgress, tabProgress) - staggerIdx * 0.055F) / 0.67F, 0.0F, 1.0F);
        float rowEase = AppleGlass.easeOutCubic(rowP);
        float rowAlpha = ease * rowEase;
        if (rowAlpha <= 0.01F) {
            return;
        }
        float animY = cardAnimY.getOrDefault(acc.username(), cy);
        animY = AppleGlass.lerp(animY, cy, 14.0F, dt);
        if (Math.abs(animY - cy) < 0.1F) {
            animY = cy;
        }
        cardAnimY.put(acc.username(), animY);

        float drawY = animY + (1.0F - rowEase) * 5.0F;
        if (drawY + CARD_H < listTop - 6.0F || drawY > listTop + listH + 6.0F) {
            return;
        }

        boolean isAct = AccountManager.isActive(acc);
        boolean isPinned = acc.pinned();
        boolean isEditing = editingAccount != null
                && editingAccount.username().equalsIgnoreCase(acc.username());
        boolean overCard = overList && MenuTheme.hit(mx, my, cx, cy, cardW, CARD_H);

        float h = cardHover.getOrDefault(acc.username(), 0.0F);
        h = AppleGlass.lerp(h, overCard ? 1.0F : 0.0F, 16.0F, dt);
        cardHover.put(acc.username(), h);

        float selTarget = isAct ? 1.0F : 0.0F;
        float sel = cardSelect.getOrDefault(acc.username(), selTarget);
        sel = AppleGlass.lerp(sel, selTarget, 12.0F, dt);
        cardSelect.put(acc.username(), sel);

        float pinAnim = cardPinAnim.getOrDefault(acc.username(), isPinned ? 1.0F : 0.0F);
        pinAnim = AppleGlass.lerp(pinAnim, isPinned ? 1.0F : 0.0F, 12.0F, dt);
        cardPinAnim.put(acc.username(), pinAnim);

        Color baseIdle = CARD_IDLE_BG.lerp(CARD_PINNED_BG, pinAnim);
        Color idleFill = baseIdle.lerp(CARD_HOVER_BG, h);
        Color activeFill = sync.withAlpha(22).lerp(sync.withAlpha(34), h);
        Color cardFill = idleFill.lerp(activeFill, sel);
        Render2DUtils.drawRoundedRect(graphics, cx, drawY, cardW, CARD_H,
                CARD_RADIUS, cardFill.multiplyAlpha(rowAlpha));

        float hx = cx + ROW_PAD_X;
        float hy = drawY + (CARD_H - HEAD_SIZE) * 0.5F;
        PlayerHead.of(hx, hy, HEAD_SIZE)
                .profile(acc.toGameProfile())
                .radius(4.0F)
                .alpha(rowAlpha * (0.72F + 0.28F * Math.max(Math.max(pinAnim, sel), h)))
                .render(graphics);

        float actY = drawY + (CARD_H - ACT_BTN_SIZE) * 0.5F;
        float hitActY = cy + (CARD_H - ACT_BTN_SIZE) * 0.5F;
        float pinX = cx + cardW - ROW_PAD_X - ACT_BTN_SIZE;
        float delX = pinX - ACT_GAP - ACT_BTN_SIZE;
        float editX = delX - ACT_GAP - ACT_BTN_SIZE;

        float textX = hx + HEAD_SIZE + MenuTheme.SPACE_2;
        float maxNameW = editX - MenuTheme.SPACE_2 - textX;
        String displayName = MenuTheme.trimWithDots(acc.username(), INPUT_FONT_SIZE, Math.max(24.0F, maxNameW));
        Color nameColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, Math.max(Math.max(pinAnim, sel), h));
        float centerY = drawY + CARD_H * 0.5F;
        MenuTheme.drawLeftText(graphics, displayName, textX, centerY - 4.5F, INPUT_FONT_SIZE,
                nameColor.multiplyAlpha(rowAlpha));

        String dateText = acc.lastUsed() > 0L ? DATE_FORMAT.format(new Date(acc.lastUsed())) : "—";
        MenuTheme.drawLeftText(graphics, dateText, textX, centerY + 5.0F, DATE_FONT_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));

        boolean overEdit = overCard && MenuTheme.hit(mx, my, editX, hitActY, ACT_BTN_SIZE, ACT_BTN_SIZE);
        float eh = editHover.getOrDefault(acc.username(), 0.0F);
        eh = AppleGlass.lerp(eh, overEdit ? 1.0F : 0.0F, 16.0F, dt);
        editHover.put(acc.username(), eh);
        drawRowAction(graphics, editX, actY, Fonts.ICONS2, MenuIcons.EDIT, eh, isEditing, false, false, true,
                sync, rowAlpha);

        boolean overDel = canDelete && overCard && MenuTheme.hit(mx, my, delX, hitActY, ACT_BTN_SIZE, ACT_BTN_SIZE);
        float dh = delHover.getOrDefault(acc.username(), 0.0F);
        dh = AppleGlass.lerp(dh, overDel ? 1.0F : 0.0F, 16.0F, dt);
        delHover.put(acc.username(), dh);
        drawRowAction(graphics, delX, actY, Fonts.ICONS2, MenuIcons.TRASH, dh, false, false, true, canDelete,
                sync, rowAlpha);

        boolean overPin = overCard && MenuTheme.hit(mx, my, pinX, hitActY, ACT_BTN_SIZE, ACT_BTN_SIZE);
        float ph = pinHover.getOrDefault(acc.username(), 0.0F);
        ph = AppleGlass.lerp(ph, overPin ? 1.0F : 0.0F, 16.0F, dt);
        pinHover.put(acc.username(), ph);
        drawRowAction(graphics, pinX, actY, Fonts.ICONS, GuiIcons.STAR, ph, false, isPinned, false, true,
                sync, rowAlpha);
    }

    private static void drawRowAction(GuiGraphicsExtractor g, float x, float y,
                                      MsdfFont iconFont, String icon,
                                      float hover, boolean softActive, boolean solidAccent,
                                      boolean danger, boolean enabled, Color sync, float ease) {
        if (solidAccent) {
            Color bg = sync.lerp(sync.brighter(0.14F), hover);
            Render2DUtils.drawRoundedRect(g, x, y, ACT_BTN_SIZE, ACT_BTN_SIZE,
                    MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));
            Color iconColor = onAccentColor(bg);
            GuiIcons.drawIcon(g, iconFont, icon,
                    x + ACT_BTN_SIZE * 0.5F, y + ACT_BTN_SIZE * 0.5F,
                    ACT_ICON_SIZE, iconColor.multiplyAlpha(ease));
            return;
        }

        Color bg;
        if (softActive) {
            bg = sync.withAlpha(36).lerp(sync.withAlpha(52), hover);
        } else if (danger && enabled) {
            bg = ACTION_IDLE_BG.lerp(MenuTheme.DANGER.withAlpha(42), hover);
        } else if (enabled) {
            bg = ACTION_IDLE_BG.lerp(ACTION_HOVER_BG, hover);
        } else {
            bg = ACTION_IDLE_BG.multiplyAlpha(0.5F);
        }
        Render2DUtils.drawRoundedRect(g, x, y, ACT_BTN_SIZE, ACT_BTN_SIZE,
                MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        Color iconColor;
        float alpha = ease;
        if (!enabled) {
            iconColor = MenuTheme.TEXT_DISABLED;
            alpha *= 0.45F;
        } else if (softActive) {
            iconColor = MenuTheme.TEXT_PRIMARY;
        } else if (danger) {
            iconColor = MenuTheme.TEXT_MUTED.lerp(DANGER_ICON_HOVER, hover);
        } else {
            iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, hover);
        }
        GuiIcons.drawIcon(g, iconFont, icon,
                x + ACT_BTN_SIZE * 0.5F, y + ACT_BTN_SIZE * 0.5F,
                ACT_ICON_SIZE, iconColor.multiplyAlpha(alpha));
    }

    private static Color onAccentColor(Color bg) {
        double r = bg.red() / 255.0;
        double g = bg.green() / 255.0;
        double b = bg.blue() / 255.0;
        double lum = 0.2126 * (r <= 0.03928 ? r / 12.92 : Math.pow((r + 0.055) / 1.055, 2.4))
                + 0.7152 * (g <= 0.03928 ? g / 12.92 : Math.pow((g + 0.055) / 1.055, 2.4))
                + 0.0722 * (b <= 0.03928 ? b / 12.92 : Math.pow((b + 0.055) / 1.055, 2.4));
        return lum > 0.35 ? MenuTheme.PRIMARY_TEXT : MenuTheme.TEXT_PRIMARY;
    }

    private void renderAnimatedInput(GuiGraphicsExtractor graphics, WindowLayout l, float centerY, float ease) {
        float textLeft = l.inputX() + 24.0F;
        float textRight = l.inputX() + l.inputW() - 8.0F;
        if (textRight <= textLeft) {
            return;
        }

        DisplayBatcher.flush();
        graphics.enableScissor(
                Math.round(textLeft),
                Math.round(l.rowY()),
                Math.round(textRight),
                Math.round(l.rowY() + INPUT_H)
        );
        try {
            if (placeholderAlpha > 0.02F) {
                Text.of(MenuTheme.FONT, editingAccount != null ? "Новый ник" : "Никнейм",
                                textLeft, centerY, INPUT_FONT_SIZE)
                        .align(TextAlign.LEFT)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(MenuTheme.TEXT_MUTED.multiplyAlpha(placeholderAlpha * ease))
                        .render(graphics);
            }

            float totalW = 0.0F;
            for (int i = 0; i < inputChars.size(); i++) {
                AnimatedChar c = inputChars.get(i);
                float p = Math.clamp(c.progress, 0.0F, 1.0F);
                float widthFactor = c.removing
                        ? AppleGlass.easeOutCubic(p)
                        : Math.min(1.0F, p * 2.0F);
                totalW += c.advance * widthFactor;
            }
            float availableW = textRight - textLeft - 2.0F;
            float scrollOffset = Math.max(0.0F, totalW - availableW);

            float penX = textLeft - scrollOffset;
            for (int i = 0; i < inputChars.size(); i++) {
                AnimatedChar c = inputChars.get(i);
                float p = Math.clamp(c.progress, 0.0F, 1.0F);
                float offsetY;
                float cAlpha;
                float widthFactor;
                float blurSpread;
                if (c.removing) {
                    float inv = 1.0F - p;
                    float drop = AppleGlass.easeOutCubic(inv);
                    offsetY = drop * 6.5F;
                    cAlpha = (float) Math.pow(p, 1.35F);
                    widthFactor = AppleGlass.easeOutCubic(p);
                    blurSpread = inv * 4.2F;
                } else {
                    float slide = AppleGlass.easeOutCubic(p);
                    offsetY = (1.0F - slide) * 6.5F;
                    cAlpha = AppleGlass.easeOutCubic(p);
                    widthFactor = Math.min(1.0F, p * 2.0F);
                    blurSpread = (float) Math.pow(1.0F - p, 1.6F) * 4.6F;
                }

                if (cAlpha > 0.01F) {
                    if (blurSpread > 0.12F) {
                        if (c.removing) {
                            float[] dx = {-1.0F, 1.0F, 0.0F, 0.0F, -0.7F, 0.7F};
                            float[] dy = {0.0F, 0.0F, -0.8F, 1.15F, 0.65F, -0.65F};
                            float ghostAlpha = cAlpha * 0.24F * ease;
                            if (ghostAlpha > 0.01F) {
                                float r = blurSpread * 0.58F;
                                for (int k = 0; k < dx.length; k++) {
                                    Text.of(MenuTheme.FONT, c.text,
                                                    penX + dx[k] * r, centerY + offsetY + dy[k] * r,
                                                    INPUT_FONT_SIZE)
                                            .align(TextAlign.LEFT)
                                            .verticalAlign(VerticalAlign.MIDDLE)
                                            .color(MenuTheme.TEXT_PRIMARY.multiplyAlpha(ghostAlpha))
                                            .render(graphics);
                                }
                            }
                        } else {
                            float[] weights = {0.30F, 0.20F, 0.12F};
                            float[] steps = {0.32F, 0.66F, 1.0F};
                            for (int k = 0; k < steps.length; k++) {
                                float ghostAlpha = cAlpha * weights[k] * ease;
                                if (ghostAlpha > 0.01F) {
                                    Text.of(MenuTheme.FONT, c.text,
                                                    penX, centerY + offsetY + blurSpread * steps[k],
                                                    INPUT_FONT_SIZE)
                                            .align(TextAlign.LEFT)
                                            .verticalAlign(VerticalAlign.MIDDLE)
                                            .color(MenuTheme.TEXT_PRIMARY.multiplyAlpha(ghostAlpha))
                                            .render(graphics);
                                }
                            }
                        }
                    }
                    Text.of(MenuTheme.FONT, c.text, penX, centerY + offsetY, INPUT_FONT_SIZE)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(MenuTheme.TEXT_PRIMARY.multiplyAlpha(cAlpha * ease))
                            .render(graphics);
                }
                penX += c.advance * widthFactor;
            }

            if (inputFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                Render2DUtils.drawRoundedRect(graphics, penX + 0.6F, centerY - 4.4F, 0.85F, 8.8F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            graphics.disableScissor();
        }
    }

    private void updateAnimatedChars(float dt) {
        Iterator<AnimatedChar> it = inputChars.iterator();
        while (it.hasNext()) {
            AnimatedChar c = it.next();
            if (c.removing) {
                c.progress = Math.max(0.0F, c.progress - dt / CHAR_ANIM_OUT_DURATION);
                if (c.progress <= 0.001F) {
                    it.remove();
                }
            } else {
                c.progress = Math.min(1.0F, c.progress + dt / CHAR_ANIM_IN_DURATION);
            }
        }
    }

    private String activeText() {
        StringBuilder sb = new StringBuilder(inputChars.size());
        for (int i = 0; i < inputChars.size(); i++) {
            AnimatedChar c = inputChars.get(i);
            if (!c.removing) {
                sb.append(c.text);
            }
        }
        return sb.toString();
    }

    private void appendChar(char ch) {
        if (!isAllowedChar(ch) || activeText().length() >= 16) {
            return;
        }
        String s = String.valueOf(ch);
        float adv = MenuTheme.textWidth(s, INPUT_FONT_SIZE);
        inputChars.add(new AnimatedChar(s, adv > 0.0F ? adv : 3.5F));
    }

    private void replaceWithAnimated(String value) {
        clearAnimatedChars();
        for (int i = 0; i < value.length() && i < 16; i++) {
            char ch = value.charAt(i);
            if (!isAllowedChar(ch)) {
                continue;
            }
            String s = String.valueOf(ch);
            float adv = MenuTheme.textWidth(s, INPUT_FONT_SIZE);
            AnimatedChar ac = new AnimatedChar(s, adv > 0.0F ? adv : 3.5F);
            ac.progress = -i * 0.06F;
            inputChars.add(ac);
        }
    }

    private void clearAnimatedChars() {
        for (int i = 0; i < inputChars.size(); i++) {
            inputChars.get(i).removing = true;
        }
    }

    private void submitInput() {
        String trimmed = activeText().trim();
        if (!AccountManager.isValidUsername(trimmed)) {
            return;
        }
        if (editingAccount != null) {
            Account renamed = AccountManager.rename(editingAccount, trimmed);
            if (renamed != null) {
                editingAccount = null;
                clearAnimatedChars();
            }
            return;
        }
        Account acc = AccountManager.addOffline(trimmed);
        if (acc != null) {
            AccountManager.switchTo(acc);
            clearAnimatedChars();
            scrollTarget = 0.0F;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        float scale = uiScale();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);
        WindowLayout l = computeLayout(logicalWidth(), logicalHeight(), 0.0F);

        if (MenuTheme.hit(mx, my, SIDEBAR_PAD_X, MenuTheme.SPACE_3, 56.0F, 18.0F)) {
            onClose();
            return true;
        }
        if (mx <= SIDEBAR_W) {
            float sx = SIDEBAR_PAD_X;
            float navW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
            float sy = MenuTheme.SPACE_3 + 18.0F + MenuTheme.SPACE_2 + 18.0F + MenuTheme.SPACE_4 + 8.0F + MenuTheme.SPACE_1;
            for (FilterTab tab : FilterTab.values()) {
                if (MenuTheme.hit(mx, my, sx, sy, navW, NAV_ROW_H)) {
                    switchTab(tab);
                    return true;
                }
                sy += NAV_ROW_H + NAV_ROW_GAP;
            }
            return true;
        }

        if (activeTab == FilterTab.TRASH) {
            List<Account> trashList = AccountManager.trash();
            float clearW = 86.0F;
            float clearX = l.listX() + l.listW() - clearW;
            if (!trashList.isEmpty() && MenuTheme.hit(mx, my, clearX, l.rowY(), clearW, INPUT_H)) {
                AccountManager.emptyTrash();
                return true;
            }
            if (MenuTheme.hit(mx, my, l.listX(), l.listTop(), l.listW(), l.listH())) {
                float contentH = trashList.isEmpty() ? 0.0F : trashList.size() * (CARD_H + CARD_GAP) - CARD_GAP;
                float maxScroll = Math.max(0.0F, contentH - l.listH());
                float cardW = l.listW() - (maxScroll > 1.0F ? 8.0F : 0.0F);
                for (int i = 0; i < trashList.size(); i++) {
                    Account acc = trashList.get(i);
                    float cy = l.listTop() + i * (CARD_H + CARD_GAP) - scrollCurrent;
                    if (MenuTheme.hit(mx, my, l.listX(), cy, cardW, CARD_H)) {
                        float actY = cy + (CARD_H - ACT_BTN_SIZE) * 0.5F;
                        float delX = l.listX() + cardW - ROW_PAD_X - ACT_BTN_SIZE;
                        float resX = delX - ACT_GAP - ACT_BTN_SIZE;
                        if (MenuTheme.hit(mx, my, resX, actY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                            AccountManager.restoreFromTrash(acc);
                            return true;
                        }
                        if (MenuTheme.hit(mx, my, delX, actY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                            AccountManager.deleteForever(acc);
                            return true;
                        }
                        return true;
                    }
                }
            }
            return true;
        }

        boolean nextFocus = MenuTheme.hit(mx, my, l.inputX(), l.rowY(), l.inputW(), INPUT_H);
        if (nextFocus != inputFocused) {
            inputFocused = nextFocus;
            Minecraft.getInstance().onTextInputFocusChange(this, inputFocused);
        }
        if (nextFocus) {
            cursorTimer = 0.0F;
            return true;
        }

        if (MenuTheme.hit(mx, my, l.rndX(), l.rowY(), BTN_RND_W, INPUT_H)) {
            replaceWithAnimated(AccountManager.generateRandomName());
            inputFocused = true;
            cursorTimer = 0.0F;
            Minecraft.getInstance().onTextInputFocusChange(this, true);
            return true;
        }

        if (MenuTheme.hit(mx, my, l.addX(), l.rowY(), BTN_ADD_W, INPUT_H)) {
            submitInput();
            return true;
        }

        if (MenuTheme.hit(mx, my, l.listX(), l.listTop(), l.listW(), l.listH())) {
            List<Account> list = AccountManager.accounts();
            List<Account> pinned = new ArrayList<>();
            List<Account> regular = new ArrayList<>();
            for (Account a : list) {
                if (a.pinned()) {
                    pinned.add(a);
                } else if (activeTab == FilterTab.ALL) {
                    regular.add(a);
                }
            }
            float contentH = computeSectionsHeight(pinned.size(), regular.size());
            float maxScroll = Math.max(0.0F, contentH - l.listH());
            float scrollReserve = maxScroll > 1.0F ? 8.0F : 0.0F;
            float cardW = l.listW() - scrollReserve;
            boolean canDelete = list.size() > 1;

            float cursorY = l.listTop() - scrollCurrent;
            if (!pinned.isEmpty()) {
                cursorY += SECTION_HEADER_H + MenuTheme.SPACE_1;
                if (handleCardGroupClick(pinned, mx, my, l.listX(), cursorY, cardW, canDelete)) {
                    return true;
                }
                cursorY += pinned.size() * (CARD_H + CARD_GAP) - CARD_GAP + MenuTheme.SPACE_3;
            }
            if (!regular.isEmpty()) {
                cursorY += SECTION_HEADER_H + MenuTheme.SPACE_1;
                if (handleCardGroupClick(regular, mx, my, l.listX(), cursorY, cardW, canDelete)) {
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private boolean handleCardGroupClick(List<Account> group, float mx, float my,
                                         float cx, float startY, float cardW, boolean canDelete) {
        float cursorY = startY;
        for (Account acc : group) {
            if (MenuTheme.hit(mx, my, cx, cursorY, cardW, CARD_H)) {
                float actY = cursorY + (CARD_H - ACT_BTN_SIZE) * 0.5F;
                float pinX = cx + cardW - ROW_PAD_X - ACT_BTN_SIZE;
                float delX = pinX - ACT_GAP - ACT_BTN_SIZE;
                float editX = delX - ACT_GAP - ACT_BTN_SIZE;

                if (MenuTheme.hit(mx, my, pinX, actY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                    AccountManager.togglePin(acc);
                    return true;
                }
                if (MenuTheme.hit(mx, my, editX, actY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                    editingAccount = acc;
                    replaceWithAnimated(acc.username());
                    inputFocused = true;
                    cursorTimer = 0.0F;
                    Minecraft.getInstance().onTextInputFocusChange(this, true);
                    return true;
                }
                if (MenuTheme.hit(mx, my, delX, actY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                    if (canDelete) {
                        if (editingAccount != null && editingAccount.username().equalsIgnoreCase(acc.username())) {
                            editingAccount = null;
                            clearAnimatedChars();
                        }
                        AccountManager.remove(acc);
                    }
                    return true;
                }

                AccountManager.switchTo(acc);
                return true;
            }
            cursorY += CARD_H + CARD_GAP;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget -= (float) scrollY * 32.0F;
        return true;
    }

    @Override
    public boolean capturesInput() {
        return inputFocused;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (inputFocused) {
            String s = event.codepointAsString();
            if (s.length() == 1 && isAllowedChar(s.charAt(0))) {
                appendChar(s.charAt(0));
                cursorTimer = 0.0F;
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (inputFocused) {
            boolean ctrl = isCtrlDown();
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                if (ctrl) {
                    clearAnimatedChars();
                } else {
                    for (int i = inputChars.size() - 1; i >= 0; i--) {
                        AnimatedChar c = inputChars.get(i);
                        if (!c.removing) {
                            c.removing = true;
                            break;
                        }
                    }
                }
                cursorTimer = 0.0F;
                return true;
            }
            if (ctrl && event.key() == InputConstants.KEY_V) {
                pasteClipboard();
                cursorTimer = 0.0F;
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN) {
                submitInput();
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                if (editingAccount != null) {
                    editingAccount = null;
                    clearAnimatedChars();
                }
                inputFocused = false;
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (editingAccount != null) {
                editingAccount = null;
                clearAnimatedChars();
                return true;
            }
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        super.removed();
    }

    private void pasteClipboard() {
        try {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip == null || clip.isEmpty()) {
                return;
            }
            for (int i = 0; i < clip.length() && activeText().length() < 16; i++) {
                char c = clip.charAt(i);
                if (isAllowedChar(c)) {
                    appendChar(c);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isAllowedChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    }

    private static boolean isCtrlDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
    }

    private WindowLayout computeLayout(float uiW, float uiH, float slideY) {
        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, MAX_CONTENT_W);
        float rowY = MenuTheme.SPACE_6 + slideY;
        float inputX = areaX;
        float inputW = Math.max(80.0F, contentW - BTN_RND_W - BTN_ADD_W - GAP * 2.0F);
        float rndX = inputX + inputW + GAP;
        float addX = rndX + BTN_RND_W + GAP;
        float listTop = rowY + INPUT_H + MenuTheme.SPACE_3;
        float listH = Math.max(60.0F, uiH - MenuTheme.SPACE_6 - listTop);
        return new WindowLayout(rowY, inputX, inputW, rndX, addX,
                areaX, listTop, contentW, listH);
    }

    private record WindowLayout(
            float rowY,
            float inputX, float inputW, float rndX, float addX,
            float listX, float listTop, float listW, float listH
    ) {
    }

    private float uiScale() {
        Minecraft mc = Minecraft.getInstance();
        float baseScale = DisplayUtil.SCALE / (float) mc.getWindow().getGuiScale();
        float displayWidth = DisplayUtil.width();
        float fitScale = displayWidth < DESIGN_MIN_WIDTH ? displayWidth / DESIGN_MIN_WIDTH : 1.0F;
        return baseScale * fitScale;
    }

    private float logicalWidth() {
        return (float) Minecraft.getInstance().getWindow().getGuiScaledWidth() / uiScale();
    }

    private float logicalHeight() {
        return (float) Minecraft.getInstance().getWindow().getGuiScaledHeight() / uiScale();
    }
}
