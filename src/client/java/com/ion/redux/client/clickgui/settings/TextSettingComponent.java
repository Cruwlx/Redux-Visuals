package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.ModuleComponent;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.mixin.gui.EditBoxSelectionAccessor;
import com.ion.redux.client.modules.settings.TextSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;

public final class TextSettingComponent extends SettingComponent<TextSetting> {
    private static final float FONT_SIZE = ModuleComponent.TITLE_SIZE;
    private static final float FIELD_HEIGHT = MenuTheme.SPACE_4;
    private final EditBox input;
    private float scroll;
    private float hoverProgress;
    private String composition = "";
    private long blinkStart;
    private long insertedAt;
    private int insertedFrom;
    private int insertedTo;

    TextSettingComponent(TextSetting setting) {
        super(setting);
        input = new EditBox(Minecraft.getInstance().font, Component.literal(setting.name()));
        input.setBordered(false);
        input.setWidth(100);
        input.setMaxLength(1024);
        input.setValue(setting.get());
        input.setResponder(setting::set);
    }

    @Override
    public float height() {
        return FIELD_HEIGHT + MenuTheme.SPACE_1;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;
        float left = x + MenuTheme.SPACE_1;
        float fieldWidth = width - MenuTheme.SPACE_2;
        float textX = x + MenuTheme.SPACE_2;
        float textWidth = Math.max(1, width - MenuTheme.SPACE_4);
        float cy = y + FIELD_HEIGHT * 0.5F;
        boolean focused = input.isFocused();
        hoverProgress = GuiTheme.updateHover(hoverProgress, isHovered(mouseX, mouseY), dt);
        var fill = focused ? MenuTheme.SURFACE_INPUT_FOCUS
                : MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_CONTROL_HOVER, hoverProgress);
        Render2DUtils.drawRoundedRect(graphics, left, y, fieldWidth, FIELD_HEIGHT,
                MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(alpha));

        if (!focused && !input.getValue().equals(setting.get())) input.setValue(setting.get());
        String value = input.getValue();
        int cursor = input.getCursorPosition();
        int anchor = ((EditBoxSelectionAccessor) input).redux$selectionAnchor();
        int start = Math.min(cursor, anchor);
        int end = Math.max(cursor, anchor);
        // Keep the entire value in the editor even while only its visible slice fits in the row.
        String visible = composition.isEmpty() ? value : value.substring(0, start) + composition + value.substring(end);
        float caret = measure(visible.substring(0, composition.isEmpty() ? cursor : start + composition.length()));
        if (focused) {
            scroll = Math.clamp(scroll, 0, Math.max(0, measure(visible) - textWidth + 1));
            if (caret < scroll) scroll = caret;
            if (caret - scroll > textWidth - 1) scroll = caret - textWidth + 1;
        } else {
            scroll = 0;
        }
        float origin = textX - scroll;
        graphics.enableScissor((int) Math.floor(textX), (int) Math.floor(y),
                (int) Math.ceil(textX + textWidth), (int) Math.ceil(y + FIELD_HEIGHT));
        try {
            if (focused && composition.isEmpty() && start != end) {
                float a = measure(value.substring(0, start));
                float b = measure(value.substring(0, end));
                Render2DUtils.drawRoundedRect(graphics, origin + a, cy - 6, b - a, 12, 2,
                        MenuTheme.accent().multiplyAlpha(alpha * 0.32F));
            }
            if (visible.isEmpty()) {
                MenuTheme.drawLeftText(graphics, setting.name(), textX, cy, FONT_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(alpha));
            } else {
                drawValue(graphics, visible, origin, cy, alpha);
            }
            if (!composition.isEmpty()) {
                float a = measure(value.substring(0, start));
                Render2DUtils.drawRoundedRect(graphics, origin + a, cy + 6, Math.max(1, caret - a), 1, 0,
                        MenuTheme.accent().multiplyAlpha(alpha));
            }
            if (focused && (System.nanoTime() - blinkStart) / 500_000_000L % 2 == 0) {
                Render2DUtils.drawRoundedRect(graphics, origin + caret, cy - 5, 1, 10, 0,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(alpha));
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void drawValue(GuiGraphicsExtractor graphics, String value, float x, float y, float alpha) {
        float t = Math.clamp((System.nanoTime() - insertedAt) / 155_000_000.0F, 0, 1);
        var ink = MenuTheme.TEXT_PRIMARY.multiplyAlpha(alpha);
        if (!composition.isEmpty() || t >= 1 || insertedFrom >= insertedTo || insertedTo > value.length()) {
            MenuTheme.drawLeftText(graphics, value, x, y, FONT_SIZE, ink);
            return;
        }

        float eased = 1 - (1 - t) * (1 - t) * (1 - t);
        String before = value.substring(0, insertedFrom);
        String inserted = value.substring(insertedFrom, insertedTo);
        String after = value.substring(insertedTo);
        MenuTheme.drawLeftText(graphics, before, x, y, FONT_SIZE, ink);
        MenuTheme.drawLeftText(graphics, inserted, x + measure(before), y + 3 * (1 - eased),
                FONT_SIZE, ink.multiplyAlpha(0.28F + 0.72F * eased));
        MenuTheme.drawLeftText(graphics, after, x + measure(value.substring(0, insertedTo)), y, FONT_SIZE, ink);
    }

    private void animateChange(String before) {
        String after = input.getValue();
        if (before.equals(after)) return;
        int prefix = 0;
        while (prefix < before.length() && prefix < after.length()) {
            int codePoint = before.codePointAt(prefix);
            if (codePoint != after.codePointAt(prefix)) break;
            prefix += Character.charCount(codePoint);
        }
        int oldEnd = before.length();
        int newEnd = after.length();
        while (oldEnd > prefix && newEnd > prefix) {
            int codePoint = before.codePointBefore(oldEnd);
            if (codePoint != after.codePointBefore(newEnd)) break;
            int width = Character.charCount(codePoint);
            oldEnd -= width;
            newEnd -= width;
        }
        insertedFrom = prefix;
        insertedTo = newEnd;
        insertedAt = System.nanoTime();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) return false;
        input.setFocused(true);
        moveCursor(mouseX, false);
        return true;
    }

    @Override
    public void mouseDragged(double mouseX, double mouseY) {
        if (input.isFocused()) moveCursor(mouseX, true);
    }

    private void moveCursor(double mouseX, boolean selecting) {
        String value = input.getValue();
        double target = mouseX - x - MenuTheme.SPACE_2 + scroll;
        int offset = 0;
        float previous = 0;
        while (offset < value.length()) {
            int next = value.offsetByCodePoints(offset, 1);
            float edge = measure(value.substring(0, next));
            if (target < (previous + edge) * 0.5F) break;
            previous = edge;
            offset = next;
        }
        input.moveCursorTo(offset, selecting);
        blinkStart = System.nanoTime();
    }

    private static float measure(String text) {
        return MenuTheme.textWidth(text, FONT_SIZE);
    }

    public void blur() {
        input.setFocused(false);
        composition = "";
    }

    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_RETURN
                || event.key() == InputConstants.KEY_NUMPADENTER || event.key() == InputConstants.KEY_TAB) {
            blur();
            return false;
        }
        String before = input.getValue();
        input.keyPressed(event);
        animateChange(before);
        blinkStart = System.nanoTime();
        return true;
    }

    public boolean charTyped(CharacterEvent event) {
        String before = input.getValue();
        if (!input.charTyped(event)) return false;
        animateChange(before);
        composition = "";
        blinkStart = System.nanoTime();
        return true;
    }

    public boolean preeditUpdated(PreeditEvent event) {
        composition = event == null ? "" : event.fullText();
        blinkStart = System.nanoTime();
        return input.preeditUpdated(event);
    }
}
