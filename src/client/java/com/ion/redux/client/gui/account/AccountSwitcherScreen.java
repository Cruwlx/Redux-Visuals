package com.ion.redux.client.gui.account;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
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
    private static final float WINDOW_W = 340.0F;
    private static final float WINDOW_H = 264.0F;
    private static final float PAD = 16.0F;
    private static final float ROW_H = 30.0F;
    private static final float ROW_GAP = 4.0F;
    private static final float INPUT_H = 24.0F;

    private final @Nullable Screen parent;
    private final Map<String, Float> rowHover = new HashMap<>();

    private String inputText = "";
    private boolean inputFocused;
    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private long lastFrameNanos;
    private float cursorTimer;

    private float backHover;
    private float addHover;
    private float randomHover;

    private String statusMessage = "";
    private Color statusColor = MenuTheme.SUCCESS;
    private long statusTimestamp;

    public AccountSwitcherScreen(@Nullable Screen parent) {
        super(Component.literal("Аккаунты"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        AccountManager.init();
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        inputFocused = false;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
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
        openProgress = Math.min(1.0F, openProgress + dt * 4.5F);
        float ease = AppleGlass.easeOutCubic(openProgress);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);

        float winW = Math.min(WINDOW_W, uiW - 24.0F);
        float winH = Math.min(WINDOW_H, uiH - 24.0F);
        float winX = (uiW - winW) * 0.5F;
        float winY = (uiH - winH) * 0.5F + (1.0F - ease) * 8.0F;

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            if (Minecraft.getInstance().level != null) {
                Render2DUtils.drawRect(graphics, 0.0F, 0.0F, uiW, uiH,
                        Color.rgba(6, 8, 12, Math.round(115 * ease)));
            }

            MenuTheme.drawGlassCard(graphics, winX, winY, winW, winH, MenuTheme.RADIUS_WINDOW, ease, true);

            Color sync = MenuTheme.accent();

            float headerY = winY + PAD;
            float backSize = 20.0F;
            boolean overBack = MenuTheme.hit(mx, my, winX + PAD, headerY, backSize, backSize);
            backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 14.0F, dt);
            MenuTheme.drawButton(graphics, winX + PAD, headerY, backSize, backSize, MenuTheme.RADIUS_SMALL,
                    "", Fonts.ICONS2, MenuIcons.ARROW_LEFT, backHover, false, false, true, ease);

            float titleX = winX + PAD + backSize + 8.0F;
            MenuTheme.drawLeftText(graphics, "Аккаунты", titleX, headerY + 7.0F, 10.5F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Мгновенная смена сессии", titleX, headerY + 16.5F, 6.2F,
                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));

            Account active = AccountManager.activeAccount();
            float badgePad = 6.0F;
            float headMini = 14.0F;
            float nameW = MenuTheme.textWidth(active.username(), 6.6F);
            float badgeW = badgePad + headMini + 5.0F + nameW + badgePad;
            float badgeX = winX + winW - PAD - badgeW;
            float badgeY = headerY;
            MenuTheme.drawSurfacePanel(graphics, badgeX, badgeY, badgeW, 20.0F, MenuTheme.RADIUS_SMALL,
                    Color.rgba(255, 255, 255, 10).multiplyAlpha(ease),
                    sync.withAlpha(65).multiplyAlpha(ease));
            PlayerHead.of(badgeX + badgePad, badgeY + 3.0F, headMini)
                    .profile(active.toGameProfile())
                    .radius(3.5F)
                    .alpha(ease)
                    .render(graphics);
            MenuTheme.drawLeftText(graphics, active.username(),
                    badgeX + badgePad + headMini + 5.0F, badgeY + 10.0F, 6.6F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));

            float rowY = headerY + 28.0F;
            float btnAddW = 62.0F;
            float btnRndW = 24.0F;
            float gap = 6.0F;
            float inputW = winW - PAD * 2.0F - btnAddW - btnRndW - gap * 2.0F;
            float inputX = winX + PAD;
            float rndX = inputX + inputW + gap;
            float addX = rndX + btnRndW + gap;

            boolean valid = AccountManager.isValidUsername(inputText);
            Color inputBorder = inputFocused
                    ? sync.withAlpha(145)
                    : (inputText.isEmpty() || valid ? MenuTheme.BORDER_SUBTLE : MenuTheme.DANGER.withAlpha(130));
            MenuTheme.drawSurfacePanel(graphics, inputX, rowY, inputW, INPUT_H, MenuTheme.RADIUS_BUTTON,
                    MenuTheme.SURFACE_INPUT.multiplyAlpha(ease), inputBorder.multiplyAlpha(ease));

            float iconCenterY = rowY + INPUT_H * 0.5F;
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.USER_ADD,
                    inputX + 10.0F, iconCenterY, 7.2F,
                    (inputFocused ? sync : MenuTheme.TEXT_MUTED).multiplyAlpha(ease));

            float textStartX = inputX + 20.0F;
            if (inputText.isEmpty() && !inputFocused) {
                MenuTheme.drawLeftText(graphics, "Никнейм (3-16 символов)", textStartX, iconCenterY, 7.0F,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                Text.of(MenuTheme.FONT, inputText, textStartX, iconCenterY, 7.0F)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease))
                        .render(graphics);
                if (inputFocused && ((int) (cursorTimer * 2.0F) % 2 == 0)) {
                    float cx = textStartX + MenuTheme.textWidth(inputText, 7.0F) + 1.0F;
                    Render2DUtils.drawRoundedRect(graphics, cx, iconCenterY - 5.0F, 0.9F, 10.0F, 0.4F,
                            sync.multiplyAlpha(ease));
                }
            }

            boolean overRnd = MenuTheme.hit(mx, my, rndX, rowY, btnRndW, INPUT_H);
            randomHover = AppleGlass.lerp(randomHover, overRnd ? 1.0F : 0.0F, 14.0F, dt);
            MenuTheme.drawButton(graphics, rndX, rowY, btnRndW, INPUT_H, MenuTheme.RADIUS_BUTTON,
                    "", Fonts.ICONS2, MenuIcons.REFRESH, randomHover, false, false, true, ease);

            boolean overAdd = MenuTheme.hit(mx, my, addX, rowY, btnAddW, INPUT_H);
            addHover = AppleGlass.lerp(addHover, (overAdd && valid) ? 1.0F : 0.0F, 14.0F, dt);
            MenuTheme.drawButton(graphics, addX, rowY, btnAddW, INPUT_H, MenuTheme.RADIUS_BUTTON,
                    "Войти", null, null, addHover, true, false, valid, ease);

            float listTop = rowY + INPUT_H + 10.0F;
            float footerH = 18.0F;
            float listH = winY + winH - PAD - footerH - listTop + 6.0F;
            float listX = winX + PAD;
            float listW = winW - PAD * 2.0F;

            MenuTheme.drawSurfacePanel(graphics, listX, listTop, listW, listH, MenuTheme.RADIUS_BUTTON + 2.0F,
                    MenuTheme.SURFACE_LIST.multiplyAlpha(ease), MenuTheme.BORDER_SUBTLE.multiplyAlpha(ease));

            List<Account> list = AccountManager.accounts();
            float contentH = list.size() * (ROW_H + ROW_GAP) - (list.isEmpty() ? 0.0F : ROW_GAP) + 8.0F;
            float maxScroll = Math.max(0.0F, contentH - listH);
            scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
            scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 14.0F, dt);

            float clipPad = 4.0F;
            DisplayBatcher.flush();
            graphics.enableScissor(
                    Math.round(listX + 1.0F),
                    Math.round(listTop + 1.0F),
                    Math.round(listX + listW - 1.0F),
                    Math.round(listTop + listH - 1.0F)
            );
            try {
                float y = listTop + clipPad - scrollCurrent;
                float innerX = listX + clipPad;
                float innerW = listW - clipPad * 2.0F - (maxScroll > 1.0F ? 5.0F : 0.0F);
                for (Account acc : list) {
                    if (y + ROW_H >= listTop && y <= listTop + listH) {
                        boolean isAct = AccountManager.isActive(acc);
                        boolean overRow = MenuTheme.hit(mx, my, listX, listTop, listW, listH)
                                && MenuTheme.hit(mx, my, innerX, y, innerW, ROW_H);
                        float h = rowHover.getOrDefault(acc.username(), 0.0F);
                        h = AppleGlass.lerp(h, overRow ? 1.0F : 0.0F, 14.0F, dt);
                        rowHover.put(acc.username(), h);

                        Color rowFill = isAct
                                ? sync.withAlpha(32).lerp(sync.withAlpha(46), h)
                                : Color.rgba(255, 255, 255, 0).lerp(Color.rgba(255, 255, 255, 16), h);
                        Color rowBorder = isAct
                                ? sync.withAlpha(90)
                                : Color.rgba(255, 255, 255, 0).lerp(MenuTheme.BORDER_SUBTLE, h);
                        MenuTheme.drawSurfacePanel(graphics, innerX, y, innerW, ROW_H, MenuTheme.RADIUS_SMALL,
                                rowFill.multiplyAlpha(ease), rowBorder.multiplyAlpha(ease));

                        float headSize = 20.0F;
                        float hx = innerX + 5.0F;
                        float hy = y + (ROW_H - headSize) * 0.5F;
                        PlayerHead.of(hx, hy, headSize)
                                .profile(acc.toGameProfile())
                                .radius(4.5F)
                                .alpha(ease)
                                .render(graphics);

                        float textX = hx + headSize + 8.0F;
                        MenuTheme.drawLeftText(graphics, acc.username(), textX, y + 10.5F, 7.2F,
                                (isAct ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, h)).multiplyAlpha(ease));
                        MenuTheme.drawLeftText(graphics, acc.type().label() + " | " + acc.shortUuid(),
                                textX, y + 20.5F, 5.6F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));

                        float rightEdge = innerX + innerW - 6.0F;
                        if (acc.type() != Account.Type.ORIGINAL) {
                            float delSize = 16.0F;
                            float delX = rightEdge - delSize;
                            float delY = y + (ROW_H - delSize) * 0.5F;
                            boolean overDel = overRow && MenuTheme.hit(mx, my, delX, delY, delSize, delSize);
                            Color delBg = overDel ? MenuTheme.DANGER.withAlpha(56) : Color.rgba(255, 255, 255, Math.round(10 * h));
                            Color delIcon = overDel ? Color.rgb(255, 200, 204) : MenuTheme.TEXT_MUTED.multiplyAlpha(0.35F + 0.65F * h);
                            Render2DUtils.drawRoundedRect(graphics, delX, delY, delSize, delSize, 4.0F, delBg.multiplyAlpha(ease));
                            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.TRASH,
                                    delX + delSize * 0.5F, delY + delSize * 0.5F, 6.8F, delIcon.multiplyAlpha(ease));
                            rightEdge = delX - 6.0F;
                        }

                        if (isAct) {
                            float pillW = 40.0F;
                            float pillH = 14.0F;
                            float pillX = rightEdge - pillW;
                            float pillY = y + (ROW_H - pillH) * 0.5F;
                            Render2DUtils.drawRoundedRect(graphics, pillX, pillY, pillW, pillH, 4.0F,
                                    sync.withAlpha(42).multiplyAlpha(ease));
                            MenuTheme.drawCenteredText(graphics, "Активен", pillX + pillW * 0.5F, pillY + pillH * 0.5F,
                                    5.4F, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
                        } else if (h > 0.05F) {
                            MenuTheme.drawRightText(graphics, "Войти", rightEdge, y + ROW_H * 0.5F,
                                    6.2F, sync.multiplyAlpha(ease * h));
                        }
                    }
                    y += ROW_H + ROW_GAP;
                }
                if (list.isEmpty()) {
                    MenuTheme.drawCenteredText(graphics, "Список пуст", listX + listW * 0.5F, listTop + listH * 0.5F,
                            7.0F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
                }
            } finally {
                DisplayBatcher.flush();
                graphics.disableScissor();
            }

            if (maxScroll > 1.0F) {
                float trackH = listH - 8.0F;
                float thumbH = Math.max(18.0F, trackH * (listH / contentH));
                float thumbY = listTop + 4.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
                Render2DUtils.drawRoundedRect(graphics, listX + listW - 4.5F, thumbY, 2.2F, thumbH, 1.1F,
                        Color.rgba(255, 255, 255, 76).multiplyAlpha(ease));
            }

            float footerY = winY + winH - PAD + 4.0F;
            long statusAge = now - statusTimestamp;
            if (!statusMessage.isEmpty() && statusAge < 3_000_000_000L) {
                float toastAlpha = statusAge > 2_500_000_000L
                        ? Math.clamp((3.0F - statusAge / 1.0E9F) / 0.5F, 0.0F, 1.0F)
                        : 1.0F;
                Render2DUtils.drawCircle(graphics, winX + PAD + 2.5F, footerY, 2.0F,
                        statusColor.multiplyAlpha(ease * toastAlpha));
                MenuTheme.drawLeftText(graphics, statusMessage, winX + PAD + 8.0F, footerY, 6.2F,
                        MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease * toastAlpha));
            } else {
                MenuTheme.drawLeftText(graphics, "Enter - добавить и войти | Esc - назад",
                        winX + PAD, footerY, 5.8F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            }
            MenuTheme.drawRightText(graphics, list.size() + " акк.",
                    winX + winW - PAD, footerY, 5.8F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    private void showStatus(String message, Color color) {
        this.statusMessage = message;
        this.statusColor = color;
        this.statusTimestamp = System.nanoTime();
    }

    private void submitInput() {
        String trimmed = inputText.trim();
        if (!AccountManager.isValidUsername(trimmed)) {
            showStatus("Ник должен быть 3-16 символов (A-Z, 0-9, _)", MenuTheme.DANGER);
            return;
        }
        Account acc = AccountManager.addOffline(trimmed);
        if (acc != null) {
            AccountManager.switchTo(acc);
            inputText = "";
            showStatus("Вход выполнен: " + acc.username(), MenuTheme.SUCCESS);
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
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float winW = Math.min(WINDOW_W, uiW - 24.0F);
        float winH = Math.min(WINDOW_H, uiH - 24.0F);
        float winX = (uiW - winW) * 0.5F;
        float winY = (uiH - winH) * 0.5F;

        float headerY = winY + PAD;
        if (MenuTheme.hit(mx, my, winX + PAD, headerY, 20.0F, 20.0F)) {
            onClose();
            return true;
        }

        float rowY = headerY + 28.0F;
        float btnAddW = 62.0F;
        float btnRndW = 24.0F;
        float gap = 6.0F;
        float inputW = winW - PAD * 2.0F - btnAddW - btnRndW - gap * 2.0F;
        float inputX = winX + PAD;
        float rndX = inputX + inputW + gap;
        float addX = rndX + btnRndW + gap;

        boolean nextFocus = MenuTheme.hit(mx, my, inputX, rowY, inputW, INPUT_H);
        if (nextFocus != inputFocused) {
            inputFocused = nextFocus;
            Minecraft.getInstance().onTextInputFocusChange(this, inputFocused);
        }
        if (nextFocus) {
            return true;
        }

        if (MenuTheme.hit(mx, my, rndX, rowY, btnRndW, INPUT_H)) {
            inputText = AccountManager.generateRandomName();
            inputFocused = true;
            Minecraft.getInstance().onTextInputFocusChange(this, true);
            return true;
        }

        if (MenuTheme.hit(mx, my, addX, rowY, btnAddW, INPUT_H)) {
            submitInput();
            return true;
        }

        float listTop = rowY + INPUT_H + 10.0F;
        float footerH = 18.0F;
        float listH = winY + winH - PAD - footerH - listTop + 6.0F;
        float listX = winX + PAD;
        float listW = winW - PAD * 2.0F;

        if (MenuTheme.hit(mx, my, listX, listTop, listW, listH)) {
            List<Account> list = AccountManager.accounts();
            float contentH = list.size() * (ROW_H + ROW_GAP) - (list.isEmpty() ? 0.0F : ROW_GAP) + 8.0F;
            float maxScroll = Math.max(0.0F, contentH - listH);
            float clipPad = 4.0F;
            float innerX = listX + clipPad;
            float innerW = listW - clipPad * 2.0F - (maxScroll > 1.0F ? 5.0F : 0.0F);
            float y = listTop + clipPad - scrollCurrent;
            for (Account acc : list) {
                if (MenuTheme.hit(mx, my, innerX, y, innerW, ROW_H)) {
                    float rightEdge = innerX + innerW - 6.0F;
                    if (acc.type() != Account.Type.ORIGINAL) {
                        float delSize = 16.0F;
                        float delX = rightEdge - delSize;
                        float delY = y + (ROW_H - delSize) * 0.5F;
                        if (MenuTheme.hit(mx, my, delX, delY, delSize, delSize)) {
                            if (AccountManager.remove(acc)) {
                                showStatus("Удалён: " + acc.username(), MenuTheme.TEXT_SECONDARY);
                            }
                            return true;
                        }
                    }
                    AccountManager.switchTo(acc);
                    showStatus("Вход выполнен: " + acc.username(), MenuTheme.SUCCESS);
                    return true;
                }
                y += ROW_H + ROW_GAP;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget -= (float) scrollY * 22.0F;
        return true;
    }

    @Override
    public boolean capturesInput() {
        return inputFocused;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (inputFocused && inputText.length() < 16) {
            String s = event.codepointAsString();
            if (s.length() == 1) {
                char c = s.charAt(0);
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                    inputText += c;
                    return true;
                }
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (inputFocused) {
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                if (!inputText.isEmpty()) {
                    inputText = inputText.substring(0, inputText.length() - 1);
                }
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN) {
                submitInput();
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                inputFocused = false;
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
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
