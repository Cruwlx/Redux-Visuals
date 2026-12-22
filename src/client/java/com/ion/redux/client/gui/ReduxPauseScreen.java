package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

/**
 * In-game pause menu sliding in from the left edge, matching MainMenuScreen's sidebar style
 * with the live core/menu_bg shader behind the panel.
 */
public final class ReduxPauseScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 160.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float NAV_ROW_H = 22.0F;
    private static final float NAV_ROW_GAP = 2.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color BLUR_TINT = Color.rgba(20, 20, 24, 64);
    private static final Color DANGER_TEXT_HOVER = Color.rgb(245, 168, 172);

    private static final int BTN_RESUME = 0;
    private static final int BTN_OPTIONS = 1;
    private static final int BTN_WORLD = 2;
    private static final int BTN_QUIT = 3;

    private static final String[] GROUPS = {"Игра", "Клиент", "Система"};

    private record NavItem(int id, String group, String label, String icon, boolean danger) {
    }

    private final float[] btnHover = new float[4];
    private final List<NavItem> items = new ArrayList<>();

    private float openProgress;
    private float panelWidthFraction;
    private boolean closing;
    private long lastFrameNanos;

    public float panelWidthFraction() {
        return panelWidthFraction;
    }

    public ReduxPauseScreen() {
        super(Component.literal("Пауза"));
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        closing = false;
        Minecraft mc = Minecraft.getInstance();
        mc.onTextInputFocusChange(this, false);
        items.clear();
        items.add(new NavItem(BTN_RESUME, "Игра", "Вернуться в игру", MenuIcons.ARROW_LEFT, false));
        items.add(new NavItem(BTN_OPTIONS, "Клиент", "Настройки", MenuIcons.SETTINGS_GEAR, false));
        if (mc.isLocalServer() && mc.level != null) {
            items.add(new NavItem(BTN_WORLD, "Клиент", "Настройки мира", MenuIcons.CUBE, false));
        }
        String quitLabel = mc.isLocalServer() ? "Сохранить и выйти" : "Отключиться";
        items.add(new NavItem(BTN_QUIT, "Система", quitLabel, MenuIcons.LOGOUT, true));
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    private void startClose() {
        closing = true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        if (closing) {
            openProgress = Math.max(0.0F, openProgress - dt * 5.2F);
            if (openProgress <= 0.001F) {
                Minecraft.getInstance().gui.setScreen(null);
                return;
            }
        } else {
            openProgress = Math.min(1.0F, openProgress + dt * 4.4F);
        }
        float ease = AppleGlass.easeOutCubic(openProgress);

        GuiTheme.update(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        Color sync = GuiTheme.accentColor().withAlpha(255);

        float sidebarX = -SIDEBAR_W * (1.0F - ease);
        float panelRight = Math.max(0.0F, sidebarX + SIDEBAR_W);
        panelWidthFraction = uiW > 0.0F ? Math.clamp(panelRight / uiW, 0.0F, 1.0F) : 0.0F;
        float x = sidebarX + SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            if (uiW > panelRight) {
                Render2DUtils.blur(panelRight, 0.0F, uiW - panelRight, uiH)
                        .type(BlurType.KAWASE)
                        .strength(3)
                        .tint(BLUR_TINT)
                        .alpha(ease)
                        .render(graphics);
            }
            Render2DUtils.drawRect(graphics, sidebarX, 0.0F, SIDEBAR_W, uiH, SIDEBAR_BG);

            float y = MenuTheme.SPACE_6;
            GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, MenuIcons.BRAND,
                    x + 6.0F, y + 9.0F, 11.0F, sync.multiplyAlpha(ease));
            MenuTheme.drawLeftText(graphics, "Redux", x + 16.0F, y + 9.0F, 13.5F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            y += 18.0F + MenuTheme.SPACE_6;

            int animIdx = 0;
            for (int gi = 0; gi < GROUPS.length; gi++) {
                String group = GROUPS[gi];
                boolean hasAny = false;
                for (NavItem item : items) {
                    if (item.group.equals(group)) {
                        hasAny = true;
                        break;
                    }
                }
                if (!hasAny) {
                    continue;
                }
                if (gi > 0) {
                    y += MenuTheme.SPACE_3;
                }
                MenuTheme.drawLeftText(graphics, group, x + 2.0F, y + 4.0F, META_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
                y += 8.0F + MenuTheme.SPACE_1;

                for (NavItem item : items) {
                    if (!item.group.equals(group)) {
                        continue;
                    }
                    int staggerIdx = Math.min(animIdx++, 6);
                    float itemP = Math.clamp((openProgress - staggerIdx * 0.045F) / 0.7F, 0.0F, 1.0F);
                    float itemEase = AppleGlass.easeOutCubic(itemP);
                    float itemAlpha = ease * itemEase;

                    boolean over = !closing && MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
                    btnHover[item.id] = AppleGlass.lerp(btnHover[item.id], over ? 1.0F : 0.0F, 16.0F, dt);
                    float h = btnHover[item.id];

                    if (item.id == BTN_RESUME) {
                        Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h);
                        Render2DUtils.drawRoundedRect(graphics, x, y, rowW, NAV_ROW_H,
                                MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(itemAlpha));
                    } else if (h > 0.01F) {
                        Color hoverFill = item.danger
                                ? MenuTheme.DANGER.withAlpha(36)
                                : MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h * 0.5F);
                        Render2DUtils.drawRoundedRect(graphics, x, y, rowW, NAV_ROW_H,
                                MenuTheme.RADIUS_SMALL, hoverFill.multiplyAlpha(h * itemAlpha));
                    }

                    float cy = y + NAV_ROW_H * 0.5F;
                    Color iconColor;
                    Color textColor;
                    if (item.danger) {
                        iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.DANGER, h);
                        textColor = MenuTheme.TEXT_SECONDARY.lerp(DANGER_TEXT_HOVER, h);
                    } else if (item.id == BTN_RESUME) {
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
        if (closing || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        Minecraft mc = Minecraft.getInstance();
        float scale = uiScale();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        if (mx > SIDEBAR_W) {
            startClose();
            return true;
        }
        float x = SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
        float y = MenuTheme.SPACE_6 + 18.0F + MenuTheme.SPACE_6;

        for (int gi = 0; gi < GROUPS.length; gi++) {
            String group = GROUPS[gi];
            boolean hasAny = false;
            for (NavItem item : items) {
                if (item.group.equals(group)) {
                    hasAny = true;
                    break;
                }
            }
            if (!hasAny) {
                continue;
            }
            if (gi > 0) {
                y += MenuTheme.SPACE_3;
            }
            y += 8.0F + MenuTheme.SPACE_1;
            for (NavItem item : items) {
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

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            startClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void handleAction(Minecraft mc, int id) {
        switch (id) {
            case BTN_RESUME -> startClose();
            case BTN_OPTIONS -> mc.gui.setScreen(new ReduxSettingsScreen(this));
            case BTN_WORLD -> {
                if (mc.level != null) {
                    mc.gui.setScreen(new ReduxWorldOptionsScreen(this));
                }
            }
            case BTN_QUIT -> mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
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
