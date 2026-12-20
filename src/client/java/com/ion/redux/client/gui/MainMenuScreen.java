package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.account.Account;
import com.ion.redux.client.gui.account.AccountManager;
import com.ion.redux.client.gui.account.AccountSwitcherScreen;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class MainMenuScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 560.0F;

    private static final float NAV_W = 204.0F;
    private static final float ACC_W = 152.0F;
    private static final float COLUMN_GAP = 16.0F;
    private static final float CARD_PAD = 8.0F;
    private static final float BTN_GAP = 6.0F;

    private static final int BTN_SINGLE = 0;
    private static final int BTN_MULTI = 1;
    private static final int BTN_OPTIONS = 2;
    private static final int BTN_PACKS = 3;
    private static final int BTN_LANG = 4;
    private static final int BTN_QUIT = 5;
    private static final int BTN_ACCOUNT = 6;

    private final float[] btnHover = new float[7];
    private final float[] quickHover = new float[3];

    private float openProgress;
    private long lastFrameNanos;
    private String toastText = "";
    private long toastTime;

    public MainMenuScreen() {
        super(Component.literal("Redux"));
    }

    @Override
    protected void init() {
        AccountManager.init();
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        openProgress = Math.min(1.0F, openProgress + dt * 3.6F);
        float ease = AppleGlass.easeOutCubic(openProgress);

        GuiTheme.update(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        float slideY = (1.0F - ease) * 8.0F;

        Color sync = MenuTheme.accent();
        String mcVersion = SharedConstants.getCurrentVersion().name();

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            boolean stacked = uiW < (NAV_W + ACC_W + COLUMN_GAP + 48.0F);
            float navCardH = CARD_PAD * 2.0F + 26.0F + BTN_GAP + 24.0F + BTN_GAP + 22.0F + BTN_GAP + 22.0F;
            List<Account> recent = AccountManager.recentOthers(3);
            float accCardH = computeAccountCardHeight(recent.size());

            float navX;
            float navY;
            float accX;
            float accY;

            if (stacked) {
                float totalH = 38.0F + navCardH + 12.0F + accCardH;
                float startY = Math.max(24.0F, (uiH - totalH) * 0.5F) + slideY;
                navX = (uiW - NAV_W) * 0.5F;
                navY = startY + 38.0F;
                accX = (uiW - NAV_W) * 0.5F;
                accY = navY + navCardH + 12.0F;
            } else {
                float totalW = NAV_W + COLUMN_GAP + ACC_W;
                float startX = (uiW - totalW) * 0.5F;
                float heroBlockH = 38.0F + navCardH;
                float heroTop = Math.max(24.0F, (uiH - heroBlockH) * 0.5F) + slideY;
                navX = startX;
                navY = heroTop + 38.0F;
                accX = startX + NAV_W + COLUMN_GAP;
                accY = navY + navCardH - accCardH;
            }

            float accWidth = stacked ? NAV_W : ACC_W;

            float titleTop = navY - 38.0F;
            GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, MenuIcons.BRAND,
                    navX + 8.0F, titleTop + 11.0F, 14.0F, sync.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Redux", navX + 20.0F, titleTop + 11.0F, 18.0F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Minecraft " + mcVersion + " - Визуальный клиент",
                    navX + 1.0F, titleTop + 26.5F, 6.8F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));

            MenuTheme.drawGlassCard(graphics, navX, navY, NAV_W, navCardH, MenuTheme.RADIUS_WINDOW, ease, true);

            float ix = navX + CARD_PAD;
            float iw = NAV_W - CARD_PAD * 2.0F;
            float cy = navY + CARD_PAD;

            drawNavButton(graphics, BTN_SINGLE, ix, cy, iw, 26.0F, "Одиночная игра",
                    Fonts.ICONS3, MenuIcons.HOME, true, false, mx, my, dt, ease);
            cy += 26.0F + BTN_GAP;

            drawNavButton(graphics, BTN_MULTI, ix, cy, iw, 24.0F, "Сетевая игра",
                    Fonts.ICONS3, MenuIcons.GLOBE, false, false, mx, my, dt, ease);
            cy += 24.0F + BTN_GAP;

            float halfW = (iw - BTN_GAP) * 0.5F;
            drawNavButton(graphics, BTN_OPTIONS, ix, cy, halfW, 22.0F, "Настройки",
                    Fonts.ICONS3, MenuIcons.SLIDERS, false, false, mx, my, dt, ease);
            drawNavButton(graphics, BTN_PACKS, ix + halfW + BTN_GAP, cy, halfW, 22.0F, "Ресурспаки",
                    Fonts.ICONS3, MenuIcons.LAYERS, false, false, mx, my, dt, ease);
            cy += 22.0F + BTN_GAP;

            drawNavButton(graphics, BTN_LANG, ix, cy, halfW, 22.0F, "Языки",
                    Fonts.ICONS3, MenuIcons.GLOBE, false, false, mx, my, dt, ease);
            drawNavButton(graphics, BTN_QUIT, ix + halfW + BTN_GAP, cy, halfW, 22.0F, "Выход",
                    Fonts.ICONS3, MenuIcons.EXIT, false, true, mx, my, dt, ease);

            renderAccountCard(graphics, accX, accY, accWidth, accCardH, recent, mx, my, sync, ease, dt);

            renderBottomBar(graphics, uiW, uiH, mcVersion, now, ease);
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    private float computeAccountCardHeight(int recentCount) {
        float pad = 10.0F;
        float h = pad + 10.0F + 28.0F + 8.0F + 22.0F + pad;
        if (recentCount > 0) {
            h += 8.0F + 10.0F + recentCount * 20.0F + (recentCount - 1) * 3.0F;
        }
        return h;
    }

    private void renderAccountCard(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                   List<Account> recent, float mx, float my, Color sync, float ease, float dt) {
        MenuTheme.drawGlassCard(g, x, y, w, h, MenuTheme.RADIUS_WINDOW, ease, true);

        float pad = 10.0F;
        float innerX = x + pad;
        float innerW = w - pad * 2.0F;
        float cy = y + pad;

        Account active = AccountManager.activeAccount();

        MenuTheme.drawLeftText(g, "Аккаунт", innerX, cy + 3.5F, 5.8F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        Render2DUtils.drawCircle(g, x + w - pad - 2.5F, cy + 3.5F, 2.0F, MenuTheme.SUCCESS.multiplyAlpha(ease));
        cy += 10.0F;

        float headSize = 28.0F;
        PlayerHead.of(innerX, cy, headSize)
                .profile(active.toGameProfile())
                .radius(6.0F)
                .alpha(ease)
                .render(g);

        float infoX = innerX + headSize + 8.0F;
        float maxNameW = innerW - headSize - 8.0F;
        String trimmedName = MenuTheme.FONT.trim(active.username(), 7.8F, Math.max(24.0F, maxNameW));
        MenuTheme.drawLeftText(g, trimmedName, infoX, cy + 9.5F, 7.8F, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, active.type().label(), infoX, cy + 19.5F, 5.8F,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        cy += headSize + 8.0F;

        boolean overSwitch = MenuTheme.hit(mx, my, innerX, cy, innerW, 22.0F);
        btnHover[BTN_ACCOUNT] = AppleGlass.lerp(btnHover[BTN_ACCOUNT], overSwitch ? 1.0F : 0.0F, 14.0F, dt);
        MenuTheme.drawButton(g, innerX, cy, innerW, 22.0F, MenuTheme.RADIUS_BUTTON,
                "Сменить аккаунт", Fonts.ICONS2, MenuIcons.USER_ADD, btnHover[BTN_ACCOUNT],
                false, false, true, ease);
        cy += 22.0F;

        if (!recent.isEmpty()) {
            cy += 4.0F;
            AppleGlass.drawDividerH(g, innerX, cy, innerW, ease);
            cy += 4.0F;
            MenuTheme.drawLeftText(g, "Недавние", innerX, cy + 3.5F, 5.6F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            cy += 10.0F;

            for (int i = 0; i < recent.size(); i++) {
                Account acc = recent.get(i);
                float rowH = 20.0F;
                boolean over = MenuTheme.hit(mx, my, innerX, cy, innerW, rowH);
                quickHover[i] = AppleGlass.lerp(quickHover[i], over ? 1.0F : 0.0F, 14.0F, dt);

                if (quickHover[i] > 0.01F) {
                    Render2DUtils.drawRoundedRect(g, innerX, cy, innerW, rowH, 5.0F,
                            Color.rgba(255, 255, 255, Math.round(14 * quickHover[i] * ease)));
                }

                float mini = 13.0F;
                PlayerHead.of(innerX + 3.5F, cy + (rowH - mini) * 0.5F, mini)
                        .profile(acc.toGameProfile())
                        .radius(3.0F)
                        .alpha(ease)
                        .render(g);

                String nm = MenuTheme.FONT.trim(acc.username(), 6.4F, innerW - 34.0F);
                MenuTheme.drawLeftText(g, nm, innerX + 21.0F, cy + rowH * 0.5F, 6.4F,
                        MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, quickHover[i]).multiplyAlpha(ease));

                if (quickHover[i] > 0.05F) {
                    GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_RIGHT,
                            innerX + innerW - 7.5F, cy + rowH * 0.5F, 6.0F,
                            sync.multiplyAlpha(ease * quickHover[i]));
                }
                cy += rowH + 3.0F;
            }
        }
    }

    private void renderBottomBar(GuiGraphicsExtractor g, float uiW, float uiH, String mcVersion,
                                 long now, float ease) {
        float y = uiH - 14.0F;
        long age = now - toastTime;
        if (!toastText.isEmpty() && age < 2_600_000_000L) {
            float alpha = age > 2_100_000_000L
                    ? Math.clamp((2.6F - age / 1.0E9F) / 0.5F, 0.0F, 1.0F)
                    : 1.0F;
            Render2DUtils.drawCircle(g, 16.5F, y, 2.0F, MenuTheme.accent().multiplyAlpha(ease * alpha));
            MenuTheme.drawLeftText(g, toastText, 22.0F, y, 6.2F, MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease * alpha));
        } else {
            MenuTheme.drawLeftText(g, "Redux Client", 14.0F, y, 6.0F, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        }
        MenuTheme.drawRightText(g, "Fabric | " + mcVersion, uiW - 14.0F, y, 6.0F,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
    }

    private void drawNavButton(GuiGraphicsExtractor g, int id, float x, float y, float w, float h,
                               String label, MsdfFont iconFont, String icon, boolean primary, boolean danger,
                               float mx, float my, float dt, float ease) {
        boolean over = MenuTheme.hit(mx, my, x, y, w, h);
        btnHover[id] = AppleGlass.lerp(btnHover[id], over ? 1.0F : 0.0F, 14.0F, dt);
        MenuTheme.drawButton(g, x, y, w, h, MenuTheme.RADIUS_BUTTON,
                label, iconFont, icon, btnHover[id], primary, danger, true, ease);
    }

    private void showToast(String text) {
        this.toastText = text;
        this.toastTime = System.nanoTime();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        Minecraft mc = Minecraft.getInstance();
        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        boolean stacked = uiW < (NAV_W + ACC_W + COLUMN_GAP + 48.0F);
        float navCardH = CARD_PAD * 2.0F + 26.0F + BTN_GAP + 24.0F + BTN_GAP + 22.0F + BTN_GAP + 22.0F;
        List<Account> recent = AccountManager.recentOthers(3);
        float accCardH = computeAccountCardHeight(recent.size());

        float navX;
        float navY;
        float accX;
        float accY;

        if (stacked) {
            float totalH = 38.0F + navCardH + 12.0F + accCardH;
            float startY = Math.max(24.0F, (uiH - totalH) * 0.5F);
            navX = (uiW - NAV_W) * 0.5F;
            navY = startY + 38.0F;
            accX = (uiW - NAV_W) * 0.5F;
            accY = navY + navCardH + 12.0F;
        } else {
            float totalW = NAV_W + COLUMN_GAP + ACC_W;
            float startX = (uiW - totalW) * 0.5F;
            float heroBlockH = 38.0F + navCardH;
            float heroTop = Math.max(24.0F, (uiH - heroBlockH) * 0.5F);
            navX = startX;
            navY = heroTop + 38.0F;
            accX = startX + NAV_W + COLUMN_GAP;
            accY = navY + navCardH - accCardH;
        }
        float accWidth = stacked ? NAV_W : ACC_W;

        float ix = navX + CARD_PAD;
        float iw = NAV_W - CARD_PAD * 2.0F;
        float halfW = (iw - BTN_GAP) * 0.5F;
        float cy = navY + CARD_PAD;

        if (MenuTheme.hit(mx, my, ix, cy, iw, 26.0F)) {
            mc.gui.setScreen(new SelectWorldScreen(this));
            return true;
        }
        cy += 26.0F + BTN_GAP;

        if (MenuTheme.hit(mx, my, ix, cy, iw, 24.0F)) {
            mc.gui.setScreen(new JoinMultiplayerScreen(this));
            return true;
        }
        cy += 24.0F + BTN_GAP;

        if (MenuTheme.hit(mx, my, ix, cy, halfW, 22.0F)) {
            mc.gui.setScreen(new OptionsScreen(this, mc.options));
            return true;
        }
        if (MenuTheme.hit(mx, my, ix + halfW + BTN_GAP, cy, halfW, 22.0F)) {
            mc.gui.setScreen(new PackSelectionScreen(
                    mc.getResourcePackRepository(),
                    repo -> {
                        mc.options.updateResourcePacks(repo);
                        mc.gui.setScreen(this);
                    },
                    mc.getResourcePackDirectory(),
                    Component.translatable("resourcePack.title")
            ));
            return true;
        }
        cy += 22.0F + BTN_GAP;

        if (MenuTheme.hit(mx, my, ix, cy, halfW, 22.0F)) {
            mc.gui.setScreen(new LanguageSelectScreen(this, mc.options, mc.getLanguageManager()));
            return true;
        }
        if (MenuTheme.hit(mx, my, ix + halfW + BTN_GAP, cy, halfW, 22.0F)) {
            mc.stop();
            return true;
        }

        float pad = 10.0F;
        float aInnerX = accX + pad;
        float aInnerW = accWidth - pad * 2.0F;
        float ay = accY + pad + 10.0F + 28.0F + 8.0F;

        if (MenuTheme.hit(mx, my, aInnerX, ay, aInnerW, 22.0F)) {
            mc.gui.setScreen(new AccountSwitcherScreen(this));
            return true;
        }
        ay += 22.0F;

        if (!recent.isEmpty()) {
            ay += 4.0F + 4.0F + 10.0F;
            for (Account acc : recent) {
                if (MenuTheme.hit(mx, my, aInnerX, ay, aInnerW, 20.0F)) {
                    AccountManager.switchTo(acc);
                    showToast("Аккаунт: " + acc.username());
                    return true;
                }
                ay += 23.0F;
            }
        }

        return super.mouseClicked(event, doubleClick);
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
