package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.account.AccountManager;
import com.ion.redux.client.gui.account.AccountSwitcherScreen;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class MainMenuScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 160.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float NAV_ROW_H = 22.0F;
    private static final float NAV_ROW_GAP = 2.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color HAIRLINE = Color.rgba(237, 237, 237, 16);
    private static final Color DANGER_TEXT_HOVER = Color.rgb(245, 168, 172);

    private record NavItem(int id, String group, String label, String icon, boolean danger) {
    }

    private static final String[] GROUPS = {"Игра", "Клиент", "Система"};

    private static final int BTN_SINGLE = 0;
    private static final int BTN_MULTI = 1;
    private static final int BTN_ACCOUNTS = 2;
    private static final int BTN_OPTIONS = 3;
    private static final int BTN_PACKS = 4;
    private static final int BTN_LANG = 5;
    private static final int BTN_QUIT = 6;

    private static final NavItem[] ITEMS = {
            new NavItem(BTN_SINGLE, "Игра", "Одиночная игра", MenuIcons.CUBE, false),
            new NavItem(BTN_MULTI, "Игра", "Сетевая игра", MenuIcons.SERVER, false),
            new NavItem(BTN_ACCOUNTS, "Игра", "Аккаунты", MenuIcons.USER, false),
            new NavItem(BTN_OPTIONS, "Клиент", "Настройки", MenuIcons.SETTINGS_GEAR, false),
            new NavItem(BTN_PACKS, "Клиент", "Ресурспаки", MenuIcons.LAYERS_LINE, false),
            new NavItem(BTN_LANG, "Клиент", "Языки", MenuIcons.CHAT, false),
            new NavItem(BTN_QUIT, "Система", "Выход", MenuIcons.LOGOUT, true)
    };

    private final float[] btnHover = new float[ITEMS.length];

    private float openProgress;
    private long lastFrameNanos;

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
        openProgress = Math.min(1.0F, openProgress + dt * 4.0F);
        float ease = AppleGlass.easeOutCubic(openProgress);

        GuiTheme.update(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        Color sync = GuiTheme.accentColor().withAlpha(255);

        float sidebarX = uiW - SIDEBAR_W;
        float x = sidebarX + SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            Render2DUtils.drawRect(graphics, sidebarX, 0.0F, SIDEBAR_W, uiH, SIDEBAR_BG.multiplyAlpha(ease));
            Render2DUtils.drawRect(graphics, sidebarX, 0.0F, 0.5F, uiH, HAIRLINE.multiplyAlpha(ease));

            float y = MenuTheme.SPACE_6;
            GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, MenuIcons.BRAND,
                    x + 6.0F, y + 9.0F, 11.0F, sync.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Redux", x + 16.0F, y + 9.0F, 13.5F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            y += 18.0F + MenuTheme.SPACE_6;

            int animIdx = 0;
            for (int gi = 0; gi < GROUPS.length; gi++) {
                String group = GROUPS[gi];
                if (gi > 0) {
                    y += MenuTheme.SPACE_3;
                }
                MenuTheme.drawLeftText(graphics, group, x + 2.0F, y + 4.0F, META_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
                y += 8.0F + MenuTheme.SPACE_1;

                for (NavItem item : ITEMS) {
                    if (!item.group.equals(group)) {
                        continue;
                    }
                    int staggerIdx = Math.min(animIdx++, 6);
                    float itemP = Math.clamp((openProgress - staggerIdx * 0.05F) / 0.68F, 0.0F, 1.0F);
                    float itemEase = AppleGlass.easeOutCubic(itemP);
                    float itemAlpha = ease * itemEase;
                    float drawY = y + (1.0F - itemEase) * 5.0F;

                    boolean over = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
                    btnHover[item.id] = AppleGlass.lerp(btnHover[item.id], over ? 1.0F : 0.0F, 16.0F, dt);
                    float h = btnHover[item.id];

                    if (item.id == BTN_SINGLE) {
                        Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h);
                        Render2DUtils.drawRoundedRect(graphics, x, drawY, rowW, NAV_ROW_H,
                                MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(itemAlpha));
                    } else if (h > 0.01F) {
                        Color hoverFill = item.danger
                                ? MenuTheme.DANGER.withAlpha(36)
                                : MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h * 0.5F);
                        Render2DUtils.drawRoundedRect(graphics, x, drawY, rowW, NAV_ROW_H,
                                MenuTheme.RADIUS_SMALL, hoverFill.multiplyAlpha(h * itemAlpha));
                    }

                    float cy = drawY + NAV_ROW_H * 0.5F;
                    Color iconColor;
                    Color textColor;
                    if (item.danger) {
                        iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.DANGER, h);
                        textColor = MenuTheme.TEXT_SECONDARY.lerp(DANGER_TEXT_HOVER, h);
                    } else if (item.id == BTN_SINGLE) {
                        iconColor = sync;
                        textColor = MenuTheme.TEXT_PRIMARY;
                    } else {
                        iconColor = MenuTheme.TEXT_MUTED.lerp(sync, h);
                        textColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, h);
                    }

                    GuiIcons.drawIcon(graphics, Fonts.ICONS2, item.icon, x + 10.0F, cy, 8.0F,
                            iconColor.multiplyAlpha(itemAlpha));
                    MenuTheme.drawLeftText(graphics, item.label, x + 21.0F, cy, FONT_SIZE,
                            textColor.multiplyAlpha(itemAlpha));

                    y += NAV_ROW_H + NAV_ROW_GAP;
                }
            }
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        Minecraft mc = Minecraft.getInstance();
        float scale = uiScale();
        float uiW = logicalWidth();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        float sidebarX = uiW - SIDEBAR_W;
        if (mx < sidebarX) {
            return super.mouseClicked(event, doubleClick);
        }
        float x = sidebarX + SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
        float y = MenuTheme.SPACE_6 + 18.0F + MenuTheme.SPACE_6;

        for (int gi = 0; gi < GROUPS.length; gi++) {
            String group = GROUPS[gi];
            if (gi > 0) {
                y += MenuTheme.SPACE_3;
            }
            y += 8.0F + MenuTheme.SPACE_1;
            for (NavItem item : ITEMS) {
                if (!item.group.equals(group)) {
                    continue;
                }
                if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                    handleAction(mc, item.id);
                    return true;
                }
                y += NAV_ROW_H + NAV_ROW_GAP;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void handleAction(Minecraft mc, int id) {
        switch (id) {
            case BTN_SINGLE -> mc.gui.setScreen(new ReduxSingleplayerScreen(this));
            case BTN_MULTI -> mc.gui.setScreen(new ReduxMultiplayerScreen(this));
            case BTN_ACCOUNTS -> mc.gui.setScreen(new AccountSwitcherScreen(this));
            case BTN_OPTIONS -> mc.gui.setScreen(new OptionsScreen(this, mc.options));
            case BTN_PACKS -> mc.gui.setScreen(new ReduxResourcePacksScreen(this));
            case BTN_LANG -> mc.gui.setScreen(new LanguageSelectScreen(this, mc.options, mc.getLanguageManager()));
            case BTN_QUIT -> mc.stop();
            default -> {
            }
        }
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
