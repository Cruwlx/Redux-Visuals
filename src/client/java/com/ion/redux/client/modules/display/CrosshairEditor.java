package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.clickgui.ModuleComponent;
import com.ion.redux.client.gui.DesignIcon;
import com.ion.redux.client.gui.MenuTheme;
import com.mojang.blaze3d.platform.InputConstants;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.TextSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import java.util.BitSet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class CrosshairEditor extends Screen {
    static final int GRID = 17;
    static final int CENTER = GRID / 2;
    static final int CELLS = GRID * GRID;
    private static final String TITLE = "Редактор прицела";
    private static final float PANEL_WIDTH = 184.0F;
    private static final float INSET = MenuTheme.SPACE_1;
    private static final float GAP = MenuTheme.SPACE_1;
    private static final float HEADER_HEIGHT = MenuTheme.SPACE_6;
    private static final float BUTTON_HEIGHT = ModuleComponent.HEADER_HEIGHT;
    private static final float INNER_WIDTH = PANEL_WIDTH - 2 * INSET;
    private static final float HALF_BUTTON = (INNER_WIDTH - GAP) * 0.5F;
    private static final float CLOSE_WIDTH = MenuTheme.SPACE_5;
    private final Screen parent;
    private final TextSetting pattern;
    private final ColorSetting ink;
    private final BitSet pixels;
    private boolean mirror = true;

    CrosshairEditor(Screen parent, TextSetting pattern, ColorSetting ink) {
        super(Component.literal(TITLE));
        this.parent = parent;
        this.pattern = pattern;
        this.ink = ink;
        pixels = decode(pattern.get());
    }

    static BitSet decode(String value) {
        var result = new BitSet(CELLS);
        if (value.length() != CELLS) {
            for (int i = 3; i <= 6; i++) {
                result.set(CENTER * GRID + CENTER - i);
                result.set(CENTER * GRID + CENTER + i);
                result.set((CENTER - i) * GRID + CENTER);
                result.set((CENTER + i) * GRID + CENTER);
            }
            return result;
        }
        for (int i = 0; i < CELLS; i++) result.set(i, value.charAt(i) == '1');
        return result;
    }

    private int cellSize() {
        return height < 240 ? (int) MenuTheme.SPACE_1 : (int) MenuTheme.SPACE_2;
    }

    private int left() {
        return (width - cellSize() * GRID) / 2;
    }

    private float panelX() {
        return (width - PANEL_WIDTH) * 0.5F;
    }

    private float panelHeight() {
        return cellSize() * GRID + HEADER_HEIGHT + 2 * BUTTON_HEIGHT + 2 * INSET + 4 * GAP;
    }

    private float panelY() {
        return (height - panelHeight()) * 0.5F;
    }

    private float top() {
        return panelY() + INSET + HEADER_HEIGHT + 2 * GAP;
    }

    private float buttonsY() {
        return top() + cellSize() * GRID + GAP;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float dt) {
        int cell = cellSize();
        int gridWidth = cell * GRID;
        float x = left();
        float y = top();
        float buttonY = buttonsY();
        float innerX = panelX() + INSET;
        float headerY = panelY() + INSET;
        Color pixelColor = ink.get();

        parent.extractRenderState(graphics, -1000, -1000, dt);
        Render2DUtils.nextStratum(graphics);
        Render2DUtils.blur(panelX(), panelY(), PANEL_WIDTH, panelHeight())
                .radius(MenuTheme.RADIUS_SMALL).type(BlurType.KAWASE).strength(4)
                .tint(GuiTheme.panel(188)).alpha(GuiTheme.windowOpacity()).render(graphics);
        Render2DUtils.nextStratum(graphics);

        Render2DUtils.drawRoundedRect(graphics, innerX, headerY, INNER_WIDTH, HEADER_HEIGHT,
                MenuTheme.RADIUS_SMALL, GuiTheme.surfaceRow(false));
        float headerCenter = headerY + HEADER_HEIGHT * 0.5F;
        MenuTheme.drawLeftText(graphics, TITLE, innerX + MenuTheme.SPACE_2, headerCenter - 4, 8, GuiTheme.textPrimary());
        MenuTheme.drawLeftText(graphics, "ЛКМ рисует · ПКМ стирает", innerX + MenuTheme.SPACE_2, headerCenter + 4,
                6, GuiTheme.textSecondary());
        float closeX = innerX + INNER_WIDTH - CLOSE_WIDTH;
        DesignIcon.CLOSE.draw(graphics, closeX + CLOSE_WIDTH * 0.5F, headerCenter, 9,
                hit(mouseX, mouseY, closeX, headerY, CLOSE_WIDTH, HEADER_HEIGHT)
                        ? Color.WHITE : GuiTheme.textSecondary());
        Render2DUtils.drawRoundedRect(graphics, innerX, y - GAP, INNER_WIDTH, gridWidth + 2 * GAP,
                MenuTheme.RADIUS_SMALL, MenuTheme.SURFACE_LIST);
        for (int i = 0; i < CELLS; i++) {
            int col = i % GRID;
            int row = i / GRID;
            Color color = pixels.get(i) ? pixelColor : col == CENTER || row == CENTER
                    ? MenuTheme.SURFACE_CONTROL_HOVER : MenuTheme.SURFACE_CONTROL;
            Render2DUtils.drawRoundedRect(graphics, x + col * cell, y + row * cell, cell - 1, cell - 1, 0, color);
        }
        drawButton(graphics, "Симметрия", innerX, buttonY, HALF_BUTTON, mirror, mouseX, mouseY);
        drawButton(graphics, "Сброс", innerX + HALF_BUTTON + GAP, buttonY, HALF_BUTTON, false, mouseX, mouseY);
        drawButton(graphics, "Сохранить", innerX, buttonY + BUTTON_HEIGHT + GAP, INNER_WIDTH, false, mouseX, mouseY);
    }

    private static void drawButton(GuiGraphicsExtractor g, String label, float x, float y, float width,
                                   boolean checked, int mouseX, int mouseY) {
        boolean hover = hit(mouseX, mouseY, x, y, width, BUTTON_HEIGHT);
        Render2DUtils.drawRoundedRect(g, x, y, width, BUTTON_HEIGHT, MenuTheme.RADIUS_SMALL,
                GuiTheme.surfaceRow(hover).multiplyAlpha(GuiTheme.windowOpacity()));
        float cy = y + BUTTON_HEIGHT * 0.5F;
        float centerX = x + width * 0.5F;
        if (checked) {
            float textWidth = MenuTheme.textWidth(label, ModuleComponent.TITLE_SIZE);
            DesignIcon.CHECK.draw(g, centerX - textWidth * 0.5F - 2, cy, 6, GuiTheme.accentOnSurface());
            centerX += MenuTheme.SPACE_1;
        }
        MenuTheme.drawCenteredText(g, label, centerX, cy, ModuleComponent.TITLE_SIZE, Color.WHITE);
    }

    private static boolean hit(double x, double y, float left, float top, float width, float height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (draw(event)) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x = event.x();
        double y = event.y();
        float left = panelX() + INSET;
        if (!hit(x, y, panelX(), panelY(), PANEL_WIDTH, panelHeight())
                || hit(x, y, left + INNER_WIDTH - CLOSE_WIDTH, panelY() + INSET, CLOSE_WIDTH, HEADER_HEIGHT)) {
            onClose();
        } else if (hit(x, y, left, buttonsY(), HALF_BUTTON, BUTTON_HEIGHT)) {
            mirror = !mirror;
        } else if (hit(x, y, left + HALF_BUTTON + GAP, buttonsY(), HALF_BUTTON, BUTTON_HEIGHT)) {
            pixels.clear();
            pixels.or(decode(""));
        } else if (hit(x, y, left, buttonsY() + BUTTON_HEIGHT + GAP, INNER_WIDTH, BUTTON_HEIGHT)) {
            StringBuilder value = new StringBuilder(CELLS);
            for (int i = 0; i < CELLS; i++) value.append(pixels.get(i) ? '1' : '0');
            pattern.set(value.toString());
            onClose();
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return draw(event);
    }

    private boolean draw(MouseButtonEvent event) {
        double x = event.x() - left();
        double y = event.y() - top();
        if (x < 0 || y < 0 || x >= GRID * cellSize() || y >= GRID * cellSize()
                || event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT) return false;
        int col = (int) x / cellSize();
        int row = (int) y / cellSize();
        boolean ink = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        pixels.set(row * GRID + col, ink);
        if (mirror) {
            int oppositeX = GRID - 1 - col;
            int oppositeY = GRID - 1 - row;
            pixels.set(row * GRID + oppositeX, ink);
            pixels.set(oppositeY * GRID + col, ink);
            pixels.set(oppositeY * GRID + oppositeX, ink);
        }
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
