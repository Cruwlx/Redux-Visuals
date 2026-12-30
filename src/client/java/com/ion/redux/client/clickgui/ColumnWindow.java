package com.ion.redux.client.clickgui;

import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.clickgui.settings.ColorSettingComponent;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.gui.DesignIcon;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.render.text.font.Fonts;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import com.mojang.blaze3d.platform.InputConstants;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.display.AppleStyle;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static com.ion.redux.client.gui.MenuTheme.*;

final class ColumnWindow {
    private static final float WIDTH = 110, GAP = 5, TOP = 68.5f, INSET = 3.5f, ROW_GAP = 2;
    private static final Category[] CATEGORIES = Category.values();
    private static final DesignIcon[] ICONS = {DesignIcon.COMBAT, DesignIcon.PLAYER, DesignIcon.VISUALS, DesignIcon.SCREEN, DesignIcon.MISC};
    private static final float SEARCH_TOP = SPACE_8;
    private static final float SEARCH_STEP = ModuleComponent.HEADER_HEIGHT + ROW_GAP;

    private static class Column {
        final List<ModuleComponent> items = new ArrayList<>();
        final List<ModuleComponent> visible = new ArrayList<>();
        float scroll, targetScroll, limit;
    }

    private final Column[] columns = new Column[CATEGORIES.length];
    private static final float THEME_DURATION = .76F;
    private static final float THEME_W = 2 * WIDTH + 3 * SPACE_1;
    private static final float THEME_STEP = ModuleComponent.HEADER_HEIGHT + SPACE_1;
    private static final float BRAND_W = 52;
    private final ColorSetting customAccent = new ColorSetting("Свой цвет", GuiTheme.targetAccentColor())
            .setThemeModeAllowed(false);
    private final ColorSettingComponent customAccentPicker = new ColorSettingComponent(customAccent, false);
    private float themeTransition, brandHover;
    private boolean themesOpen;
    private float x, y;
    private boolean focused;
    private String query = "";
    private final List<ModuleComponent> searchResults = new ArrayList<>();
    private static final float SEARCH_ENTER_DURATION = .30F;

    private static final class SearchAnimation {
        float elapsed, x, y;

        SearchAnimation(float elapsed, float x, float y) {
            this.elapsed = elapsed;
            this.x = x;
            this.y = y;
        }
    }

    private final Map<ModuleComponent, SearchAnimation> searchAnimations = new HashMap<>();
    private float searchScroll;
    private float targetSearchScroll;
    private ModuleComponent revealSettings;
    private ModuleComponent active;
    private ModuleComponent editing;
    private Module bindModule;
    private boolean captureBind, bindClosing;
    private float bindX, bindY, bindProgress;
    private static final float BIND_DURATION = 0.28F;
    private static final float BIND_W = 112;
    private static final float BIND_HEADER_H = SPACE_6;
    private static final float BIND_MODE_Y = INSET + BIND_HEADER_H + ROW_GAP;
    private static final float BIND_CLOSE_W = SPACE_4;
    private static final float BIND_CLOSE_X = BIND_W - INSET - BIND_CLOSE_W;
    private static final float BIND_KEY_Y = BIND_MODE_Y + ModuleComponent.HEADER_HEIGHT + ROW_GAP;
    private static final float BIND_H = BIND_KEY_Y + ModuleComponent.HEADER_HEIGHT + INSET;
    private static final float BIND_INNER_W = BIND_W - 2 * INSET;
    private static final float BIND_MODE_W = (BIND_INNER_W - ROW_GAP) / 2;
    private static final float BIND_TOGGLE_X = INSET + BIND_MODE_W + ROW_GAP;
    private float holdHover, toggleHover, keyHover, closeHover, holdSelection;

    ColumnWindow() {
        for (int i = 0; i < columns.length; i++) columns[i] = new Column();
        for (Module m : ModuleRegister.getModules()) {
            columns[m.category().ordinal()].items.add(new ModuleComponent(m));
        }
    }

    float width() { return columns.length * (WIDTH + GAP) - GAP; }
    float height() { return 340; }
    void setPosition(float left, float top) {
        x = left;
        y = top;
    }
    void onOpen() {
        mouseReleased();
        clearTextFocus();
        focused = themesOpen = false;
        themeTransition = brandHover = 0;
        revealSettings = null;
        bindModule = null;
        captureBind = bindClosing = false;
    }
    boolean hasBindMenu() { return bindModule != null; }

    boolean hasTextFocus() { return focused || editing != null; }

    void clearTextFocus() {
        if (editing != null) {
            editing.clearTextFocus();
            editing = null;
        }
    }

    private static final float TOOLBAR_W = 170.5f;

    private float toolbar() { return x + (width() - TOOLBAR_W) / 2; }
    private void panel(GuiGraphicsExtractor g, float left, float top, float w, float h) {
        Render2DUtils.blur(left, top, w, h).radius(RADIUS_SMALL)
                .type(BlurType.KAWASE).strength(AppleStyle.guiBlur())
                .tint(GuiTheme.panel(188)).alpha(GuiTheme.windowOpacity()).render(g);
    }
    private void icon(GuiGraphicsExtractor g, DesignIcon glyph, float cx, float cy) {
        glyph.draw(g, cx, cy, glyph == DesignIcon.WING ? 12 : 9, GuiTheme.accentOnSurface());
    }

    private static void transition(GuiGraphicsExtractor g, float progress, boolean closing,
                                   int index, float distance, Runnable draw) {
        if (progress >= 1) {
            draw.run();
            return;
        }
        float delay = index < 0 ? 0 : .035f * Math.abs(index - 2);
        float t = Math.clamp((progress - delay) / (1 - delay), 0f, 1f);
        if (t <= 0) return;
        float fade = Math.min(1, t * 1.65f);
        float displacement = distance * (1 - t) * (1 - t) * (1 - t);
        float exposure = distance * .12f * (1 - t) * (1 - t) * (closing ? -1 : 1);
        g.pose().pushMatrix();
        try {
            g.pose().translate(0, displacement);
            DisplayBatcher.motion(fade * fade * (3 - 2 * fade), exposure * g.pose().m11());
            draw.run();
        } finally {
            DisplayBatcher.motion(1, 0);
            g.pose().popMatrix();
        }
    }

    void render(GuiGraphicsExtractor g, float mx, float my, float dt, float progress, boolean closing) {
        GuiTheme.update(dt);
        if (!closing) {
            themeTransition = Math.clamp(themeTransition + (themesOpen ? dt : -dt) / THEME_DURATION, 0, 1);
        }
        float categories = 1 - phase(themeTransition, 0, .45F);
        float modules = 1 - phase(themeTransition, .13F, .58F);
        float themes = phase(themeTransition, .58F, 1);
        boolean brandHovered = inside(mx, my, toolbar(), y, BRAND_W, 22) && !hasBindMenu();
        brandHover = Math.clamp(brandHover + (brandHovered ? dt / .26F : -dt / .22F), 0, 1);
        transition(g, progress, closing, -1, -68, () -> drawToolbar(g));
        if (themes > 0) {
            switchPanel(g, progress, themes, -SPACE_8,
                    () -> drawThemeBackground(g));
            drawThemeCards(g, progress, themes, mx, my);
            float pickerProgress = phase(themes, .56F, 1);
            if (pickerProgress > 0) {
                switchPanel(g, progress, pickerProgress, -SPACE_4, () -> drawCustomAccent(g,
                        themes == 1 ? mx : -1000, themes == 1 ? my : -1000, dt));
            }
        }
        if (modules == 0) return;
        String filter = query.strip().toLowerCase(Locale.ROOT);
        float hoverX = hasBindMenu() || themeTransition > 0 ? -1000 : mx;
        float hoverY = hasBindMenu() || themeTransition > 0 ? -1000 : my;
        if (!filter.isEmpty()) {
            drawModulePanel(g, progress, closing, -1, -68, modules,
                    () -> drawSearchResults(g, filter, hoverX, hoverY, dt));
        } else {
            searchResults.clear();
            searchAnimations.clear();
            for (int i = 0; i < columns.length; i++) {
                Column col = columns[i];
                col.visible.clear();
                for (ModuleComponent item : col.items) {
                    if (item.module().isBlockedByServer()) continue;
                    item.updateExpansion(dt);
                    col.visible.add(item);
                }
                if (col.visible.isEmpty()) continue;
                if (col.visible.contains(revealSettings)) {
                    col.scroll = 0;
                    for (ModuleComponent item : col.visible) {
                        if (item == revealSettings) break;
                        col.scroll += item.height() + ROW_GAP;
                    }
                    col.targetScroll = col.scroll;
                    revealSettings = null;
                }
                int index = i;
                float distance = i % 2 == 0 ? -156 : 156;
                drawModulePanel(g, progress, closing, i, distance, categories, () -> drawCategory(g, index));
                drawModulePanel(g, progress, closing, i, distance, modules,
                        () -> drawColumn(g, hoverX, hoverY, dt, index));
            }
        }
        if (bindModule != null && !closing) {
            bindProgress = Math.clamp(bindProgress + (bindClosing ? -dt / .20F : dt / BIND_DURATION), 0, 1);
            if (bindClosing && bindProgress == 0) {
                bindModule = null;
                bindClosing = false;
            } else {
                drawBindMenu(g, bindClosing ? -1000 : mx, bindClosing ? -1000 : my, dt);
            }
        }
    }

    private boolean isSearching() {
        return !query.isBlank();
    }

    private float searchScrollLimit() {
        int rows = (searchResults.size() + columns.length - 1) / columns.length;
        return Math.max(0, rows * SEARCH_STEP - ROW_GAP - (height() - SEARCH_TOP));
    }

    private void drawSearchResults(GuiGraphicsExtractor g, String filter, float mx, float my, float dt) {
        searchResults.clear();
        for (Column col : columns) {
            for (ModuleComponent item : col.items) {
                if (!item.module().isBlockedByServer() && item.module().name().toLowerCase(Locale.ROOT).contains(filter)) {
                    searchResults.add(item);
                }
            }
        }
        searchAnimations.keySet().retainAll(searchResults);
        if (searchResults.isEmpty()) {
            float cx = x + width() / 2;
            panel(g, cx - 68, y + SEARCH_TOP, 136, 28);
            drawCenteredText(g, "No modules found", cx, y + SEARCH_TOP + 14, 8, GuiTheme.textSecondary());
            return;
        }

        float limit = searchScrollLimit();
        targetSearchScroll = Math.clamp(targetSearchScroll, 0, limit);
        searchScroll = smoothScroll(Math.clamp(searchScroll, 0, limit), targetSearchScroll, dt);
        float top = y + SEARCH_TOP;
        boolean hover = my >= top && my < y + height();
        g.enableScissor((int) Math.floor(x), (int) Math.floor(top),
                (int) Math.ceil(x + width()), (int) Math.ceil(y + height()));
        try {
            int newResults = 0;
            float positionStep = 1 - (float) Math.exp(-17 * dt);
            for (int i = 0; i < searchResults.size(); i++) {
                ModuleComponent item = searchResults.get(i);
                float targetX = i % columns.length * (WIDTH + GAP);
                float targetY = i / columns.length * SEARCH_STEP;
                SearchAnimation state = searchAnimations.get(item);
                if (state == null) {
                    state = new SearchAnimation(-.04F * Math.min(newResults++, 5), targetX, targetY);
                    searchAnimations.put(item, state);
                }
                state.elapsed = Math.min(SEARCH_ENTER_DURATION, state.elapsed + dt);
                state.x += (targetX - state.x) * positionStep;
                state.y += (targetY - state.y) * positionStep;
                float t = Math.clamp(state.elapsed / SEARCH_ENTER_DURATION, 0, 1);
                float alpha = t * t * (3 - 2 * t);
                float rowX = x + state.x;
                float rowY = top + state.y - searchScroll + SPACE_2 * (1 - GuiTheme.easeOut(t));
                if (alpha > .01F && rowY + ModuleComponent.HEADER_HEIGHT > top && rowY < y + height()) {
                    Render2DUtils.blur(rowX, rowY, WIDTH, ModuleComponent.HEADER_HEIGHT)
                            .radius(ModuleComponent.RADIUS).type(BlurType.KAWASE).strength(AppleStyle.guiBlur())
                            .tint(GuiTheme.panel(188)).alpha(GuiTheme.windowOpacity() * alpha).render(g);
                }
                item.renderSearchResult(g, rowX, rowY, WIDTH, hover ? mx : -1000, my, alpha, dt);
            }
        } finally {
            g.disableScissor();
        }
    }

    private boolean clickSearchResult(double mx, double my, int button) {
        if (my < y + SEARCH_TOP || my >= y + height()) return false;
        for (int i = searchResults.size() - 1; i >= 0; i--) {
            ModuleComponent item = searchResults.get(i);
            SearchAnimation state = searchAnimations.get(item);
            if (state == null || state.elapsed <= .02F || !item.isHeaderHovered(mx, my)) continue;
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                query = "";
                focused = false;
                revealSettings = item;
                item.openSettings();
                return true;
            }
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                item.toggleModule();
                return true;
            }
            if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
                openBind(item, mx, my);
                return true;
            }
            break;
        }
        return false;
    }

    private float bindTop() {
        return bindY + SPACE_2 * (1 - GuiTheme.easeOut(bindProgress));
    }

    private float bindScale() {
        return Math.max(.001F, GuiTheme.bounce(bindProgress));
    }

    private double bindLocal(double offset, float size) {
        return size / 2 + (offset - size / 2) / bindScale();
    }

    private void drawBindMenu(GuiGraphicsExtractor g, float mx, float my, float dt) {
        float top = bindTop();
        float fade = GuiTheme.easeOut(bindProgress);
        float scale = bindScale();
        float centerX = bindX + BIND_W / 2;
        float centerY = top + BIND_H / 2;
        g.pose().pushMatrix();
        g.pose().translate(centerX, centerY).scale(scale).translate(-centerX, -centerY);
        DisplayBatcher.motion(fade, (bindClosing ? -9 : 9) * (1 - bindProgress) * g.pose().m11());
        try {
            DisplayUtil.nextStratum(g);
            Render2DUtils.blur(bindX, top, BIND_W, BIND_H).radius(ModuleComponent.RADIUS)
                    .type(BlurType.KAWASE).strength(4).tint(GuiTheme.panel(188))
                    .alpha(GuiTheme.windowOpacity()).render(g);
            DisplayUtil.nextStratum(g);
            double px = bindLocal(mx - bindX, BIND_W), py = bindLocal(my - top, BIND_H);
            closeHover = GuiTheme.updateHover(closeHover, overBindClose(px, py), dt);
            drawBindHeader(g, top);
            holdSelection = GuiTheme.updateHover(holdSelection, bindModule.holdBind(), dt);
            holdHover = GuiTheme.updateHover(holdHover, overBindButton(px, py, INSET, BIND_MODE_Y, BIND_MODE_W), dt);
            toggleHover = GuiTheme.updateHover(toggleHover, overBindButton(px, py, BIND_TOGGLE_X, BIND_MODE_Y, BIND_MODE_W), dt);
            keyHover = GuiTheme.updateHover(keyHover, overBindButton(px, py, INSET, BIND_KEY_Y, BIND_INNER_W), dt);
            bindButton(g, "Hold", INSET, BIND_MODE_Y, BIND_MODE_W, holdSelection, holdHover);
            bindButton(g, "Toggle", BIND_TOGGLE_X, BIND_MODE_Y, BIND_MODE_W, 1 - holdSelection, toggleHover);
            bindButton(g, captureBind ? "Press a key" : "Key  " + formatKey(bindModule.keyCode()),
                    INSET, BIND_KEY_Y, BIND_INNER_W, 0, keyHover);
        } finally {
            DisplayBatcher.motion(1, 0);
            g.pose().popMatrix();
        }
    }

    private void drawBindHeader(GuiGraphicsExtractor g, float top) {
        float headerTop = top + INSET;
        float textX = bindX + INSET + SPACE_1;
        float textWidth = BIND_INNER_W - BIND_CLOSE_W - 2 * SPACE_1;
        float cy = headerTop + BIND_HEADER_H / 2;
        Render2DUtils.drawRoundedRect(g, bindX + INSET, headerTop, BIND_INNER_W,
                BIND_HEADER_H, ModuleComponent.RADIUS, GuiTheme.surfaceRow(false));
        drawLeftText(g, trimWithDots(bindModule.name(), 8, textWidth),
                textX, cy - SPACE_1, 8, GuiTheme.textPrimary());
        String hint = captureBind ? "Esc cancels · Del clears" : "Choose mode and key";
        drawLeftText(g, trimWithDots(hint, 6, textWidth),
                textX, cy + SPACE_1, 6, GuiTheme.textSecondary());
        float iconX = bindX + BIND_CLOSE_X + BIND_CLOSE_W / 2;
        Color ink = GuiTheme.textSecondary().lerp(GuiTheme.textPrimary(), closeHover);
        DesignIcon.CLOSE.draw(g, iconX, cy, 9, ink);
    }

    private static boolean overBindClose(double px, double py) {
        return px >= BIND_CLOSE_X && px < BIND_CLOSE_X + BIND_CLOSE_W
                && py >= INSET && py < INSET + BIND_HEADER_H;
    }

    private static boolean overBindButton(double px, double py, float x, float y, float width) {
        return px >= x && px < x + width && py >= y && py < y + ModuleComponent.HEADER_HEIGHT;
    }

    private void bindButton(GuiGraphicsExtractor g, String label, float x, float y, float w,
                            float selection, float hover) {
        float left = bindX + x, top = bindTop() + y;
        Color surface = GuiTheme.surfaceRow(false).lerp(GuiTheme.surfaceRow(true), hover)
                .multiplyAlpha(GuiTheme.windowOpacity());
        Render2DUtils.drawRoundedRect(g, left, top, w, ModuleComponent.HEADER_HEIGHT, ModuleComponent.RADIUS, surface);
        float cy = top + ModuleComponent.HEADER_HEIGHT / 2;
        float textLeft = left + ModuleComponent.PAD_X;
        float textWidth = w - 2 * ModuleComponent.PAD_X;
        Color ink = GuiTheme.textSecondary().lerp(GuiTheme.accentOnSurface(), selection);
        if (selection > .01F) {
            float size = ModuleComponent.ENABLED_ICON_SIZE;
            ModuleComponent.ENABLED_ICON.draw(g, textLeft + size / 2, cy, size, ink.multiplyAlpha(selection));
            textLeft += (size + SPACE_1) * selection;
            textWidth -= (size + SPACE_1) * selection;
        }
        drawCenteredText(g, trimWithDots(label, 7, textWidth), textLeft + textWidth / 2, cy, 7, ink);
    }

    private static String formatKey(int keyCode) {
        if (keyCode <= 0) return "None";
        return InputConstants.Type.KEYBOARD.getOrCreate(keyCode).getDisplayName().getString().toUpperCase(Locale.ROOT);
    }

    private static float phase(float value, float start, float end) {
        return Math.clamp((value - start) / (end - start), 0, 1);
    }

    private static float smooth(float progress) {
        return progress * progress * (3 - 2 * progress);
    }

    private static void drawModulePanel(GuiGraphicsExtractor g, float progress, boolean closing,
                                        int index, float openingDistance, float visibility, Runnable draw) {
        if (visibility >= 1) {
            transition(g, progress, closing, index, openingDistance, draw);
        } else if (visibility > 0) {
            switchPanel(g, progress, visibility, SPACE_8 + SPACE_6, draw);
        }
    }

    private static void switchPanel(GuiGraphicsExtractor g, float progress, float visibility,
                                    float distance, Runnable draw) {
        float position = distance < 0 ? GuiTheme.bounce(visibility) : smooth(visibility);
        g.pose().pushMatrix();
        try {
            g.pose().translate(0, distance * (1 - position));
            DisplayBatcher.motion(smooth(visibility) * smooth(progress), 0);
            draw.run();
        } finally {
            DisplayBatcher.motion(1, 0);
            g.pose().popMatrix();
        }
    }

    private float themeLeft() { return x + (width() - THEME_W) / 2; }
    private float themeCardX(int index) { return themeLeft() + SPACE_1 + index % 2 * (WIDTH + SPACE_1); }
    private float themeCardY(int index) { return y + SEARCH_TOP + SPACE_1 + index / 2 * THEME_STEP; }

    private float themeHeight() {
        int rows = (GuiTheme.PRESETS.size() + 1) / 2;
        return rows * THEME_STEP + customAccentPicker.height() + 2 * SPACE_1;
    }

    private void drawCustomAccent(GuiGraphicsExtractor g, float mx, float my, float dt) {
        float left = themeLeft() + SPACE_1;
        float top = themeCardY(GuiTheme.PRESETS.size() + GuiTheme.PRESETS.size() % 2);
        float width = THEME_W - 2 * SPACE_1;
        boolean hovered = inside(mx, my, left, top, width, customAccentPicker.height());
        Render2DUtils.drawRoundedRect(g, left, top, width, customAccentPicker.height(),
                ModuleComponent.RADIUS, GuiTheme.surfaceRow(hovered).multiplyAlpha(GuiTheme.windowOpacity()));
        customAccentPicker.render(g, left, top, width, mx, my, 1, dt);
    }

    private void drawThemeBackground(GuiGraphicsExtractor g) {
        panel(g, themeLeft(), y + SEARCH_TOP, THEME_W, themeHeight());
    }

    private void drawThemeCards(GuiGraphicsExtractor g, float progress, float themes, float mx, float my) {
        float top = y + SEARCH_TOP - SPACE_8 * (1 - GuiTheme.bounce(themes));
        g.enableScissor((int) Math.floor(themeLeft()), (int) Math.ceil(top),
                (int) Math.ceil(themeLeft() + THEME_W), (int) Math.floor(top + themeHeight()));
        try {
            for (int i = 0; i < GuiTheme.PRESETS.size(); i++) {
                int index = i;
                float cardProgress = phase(themes, .10F + .065F * i, 1);
                if (cardProgress <= 0) continue;
                boolean hovered = themes == 1 && inside(mx, my, themeCardX(i), themeCardY(i),
                        WIDTH, ModuleComponent.HEADER_HEIGHT);
                switchPanel(g, progress, cardProgress, -SPACE_4, () -> drawThemeCard(g, index, hovered));
            }
        } finally {
            g.disableScissor();
        }
    }

    private void drawThemeCard(GuiGraphicsExtractor g, int index, boolean hovered) {
        GuiTheme.ThemePreset preset = GuiTheme.PRESETS.get(index);
        float left = themeCardX(index), top = themeCardY(index);
        float center = top + ModuleComponent.HEADER_HEIGHT / 2;
        Render2DUtils.drawRoundedRect(g, left, top, WIDTH, ModuleComponent.HEADER_HEIGHT,
                ModuleComponent.RADIUS, GuiTheme.surfaceRow(hovered).multiplyAlpha(GuiTheme.windowOpacity()));
        Render2DUtils.drawRoundedRect(g, left + SPACE_2, center - SPACE_1, SPACE_2, SPACE_2,
                SPACE_1, preset.accent());
        drawLeftText(g, preset.name(), left + SPACE_5, center, 7, GuiTheme.textPrimary());
        if (preset.accent().equals(GuiTheme.targetAccentColor())) {
            GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.CHECK, left + WIDTH - SPACE_3,
                    center, SPACE_2, GuiTheme.accentOnSurface());
        }
    }

    private static boolean inside(double mx, double my, float x, float y, float width, float height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    private boolean clickThemes(double mx, double my, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (int i = 0; i < GuiTheme.PRESETS.size(); i++) {
            if (inside(mx, my, themeCardX(i), themeCardY(i), WIDTH, ModuleComponent.HEADER_HEIGHT)) {
                GuiTheme.applyPreset(GuiTheme.PRESETS.get(i));
                customAccent.set(GuiTheme.targetAccentColor());
                ConfigManager.markDirty();
                GuiSounds.themeSelect();
                return true;
            }
        }
        if (customAccentPicker.mouseClicked(mx, my, button)) {
            applyCustomAccent();
            return true;
        }
        return false;
    }

    private void applyCustomAccent() {
        Color color = customAccent.opaqueColor();
        if (!color.equals(GuiTheme.targetAccentColor())) {
            GuiTheme.setCustomAccent(color);
            ConfigManager.markDirty();
        }
    }

    private void toggleThemes() {
        mouseReleased();
        focused = false;
        themesOpen = !themesOpen;
        if (themesOpen) customAccent.set(GuiTheme.targetAccentColor());
    }

    private void drawToolbar(GuiGraphicsExtractor g) {
        float b = toolbar();
        float brandScale = 1 + .10F * GuiTheme.bounce(brandHover);
        g.pose().pushMatrix();
        try {
            g.pose().translate(b + BRAND_W, y + 11).scale(brandScale).translate(-b - BRAND_W, -y - 11);
            panel(g, b, y, BRAND_W, 22);
            icon(g, DesignIcon.WING, b + 12, y + 11);
            drawLeftText(g, "Redux", b + 22, y + 11, 8, GuiTheme.textPrimary());
        } finally {
            g.pose().popMatrix();
        }

        panel(g, b + 54.5f, y, 116, 22);
        if (focused && themeTransition == 0) {
            Render2DUtils.drawRoundedRect(g, b + 54.5f, y, 116, 22, RADIUS_SMALL,
                    GuiTheme.accentColor().multiplyAlpha(.15f * GuiTheme.windowOpacity()));
        }
        float blend = phase(themeTransition, .08F, .84F);
        float searchAlpha = 1 - smooth(blend);
        if (searchAlpha > 0) {
            float center = y + 11 + SPACE_2 * smooth(blend);
            GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.SEARCH, b + 66, center, SPACE_2,
                    GuiTheme.accentOnSurface().multiplyAlpha(searchAlpha));
            String label = query.isEmpty() && !focused ? "Search modules" : query + (focused ? "|" : "");
            Color ink = focused ? GuiTheme.textPrimary() : GuiTheme.textMuted();
            drawLeftText(g, trimWithDots(label, 7, 86), b + 75, center, 7, ink.multiplyAlpha(searchAlpha));
        }
        if (blend > 0) {
            float center = y + 11 - SPACE_2 * (1 - GuiTheme.bounce(blend));
            float alpha = smooth(blend);
            GuiIcons.drawIcon(g, GuiIcons.PALETTE, b + 66, center, SPACE_2,
                    GuiTheme.accentOnSurface().multiplyAlpha(alpha));
            drawLeftText(g, "Themes", b + 75, center, 7, GuiTheme.textPrimary().multiplyAlpha(alpha));
        }
    }

    private void drawCategory(GuiGraphicsExtractor g, int i) {
        float left = x + i * (WIDTH + GAP);
        panel(g, left, y + 36, WIDTH, 30);
        Render2DUtils.drawRoundedRect(g, left + INSET, y + 36 + INSET, WIDTH - 2 * INSET, 23, 5.5f,
                GuiTheme.surfaceRow(false).multiplyAlpha(GuiTheme.windowOpacity()));
        drawLeftText(g, CATEGORIES[i].title(), left + INSET + ModuleComponent.PAD_X, y + 51, 7.5f, GuiTheme.textPrimary());
        icon(g, ICONS[i], left + WIDTH - INSET - ModuleComponent.PAD_X - 4.5f, y + 51);
    }

    private void drawColumn(GuiGraphicsExtractor g, float mx, float my, float dt, int i) {
        Column col = columns[i];
        float left = x + i * (WIDTH + GAP);
        float content = 2 * INSET - ROW_GAP;
        for (ModuleComponent item : col.visible) content += item.height() + ROW_GAP;
        float h = Math.min(content, height() - TOP);
        col.limit = content - h;
        col.targetScroll = Math.clamp(col.targetScroll, 0, col.limit);
        col.scroll = smoothScroll(Math.clamp(col.scroll, 0, col.limit), col.targetScroll, dt);
        panel(g, left, y + TOP, WIDTH, h);
        float row = y + TOP + INSET - col.scroll;
        g.enableScissor((int) left, (int) (y + TOP + 2), (int) Math.ceil(left + WIDTH), (int) (y + TOP + h - 2));
        try {
            for (ModuleComponent item : col.visible) {
                item.render(g, left + INSET, row, WIDTH - 2 * INSET, mx, my, 1, dt);
                row += item.height() + ROW_GAP;
            }
        } finally {
            g.disableScissor();
        }
        if (col.limit > 0) {
            float track = h - 16, thumb = track * h / content;
            Render2DUtils.drawRoundedRect(g, left + WIDTH - 3, y + TOP + 8 + (track - thumb) * col.scroll / col.limit,
                    2, thumb, 1, GuiTheme.scrollbarColor());
        }
    }

    private Column column(double mx, double my) {
        if (mx < x || mx >= x + width() || my < y + TOP || my >= y + height()) return null;
        return columns[(int) ((mx - x) / (WIDTH + GAP))];
    }
    private void closeBind() {
        bindClosing = true;
        captureBind = false;
    }

    private void openBind(ModuleComponent item, double mx, double my) {
        mouseReleased();
        focused = false;
        bindModule = item.module();
        bindClosing = false;
        holdSelection = bindModule.holdBind() ? 1 : 0;
        bindProgress = holdHover = toggleHover = keyHover = closeHover = 0;
        bindX = Math.clamp((float) mx + SPACE_1, x, x + width() - BIND_W);
        bindY = Math.clamp((float) my + SPACE_1, y, y + height() - BIND_H);
    }

    boolean mouseClicked(double mx, double my, int button) {
        clearTextFocus();
        if (bindModule != null) {
            if (bindClosing) return true;
            double px = bindLocal(mx - bindX, BIND_W), py = bindLocal(my - bindTop(), BIND_H);
            if (px < 0 || px >= BIND_W || py < 0 || py >= BIND_H
                    || (button == InputConstants.MOUSE_BUTTON_LEFT && overBindClose(px, py))) {
                closeBind();
            } else if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                if (overBindButton(px, py, INSET, BIND_MODE_Y, BIND_MODE_W)) bindModule.setHoldBind(true);
                if (overBindButton(px, py, BIND_TOGGLE_X, BIND_MODE_Y, BIND_MODE_W)) bindModule.setHoldBind(false);
                if (overBindButton(px, py, INSET, BIND_KEY_Y, BIND_INNER_W)) {
                    captureBind = true;
                }
            }
            return true;
        }
        focused = false;
        double u = mx - toolbar();
        if (my >= y && my <= y + 22 && button == InputConstants.MOUSE_BUTTON_LEFT && u >= 0 && u <= TOOLBAR_W) {
            if (u < BRAND_W) toggleThemes();
            else if (!themesOpen && themeTransition == 0 && u >= 54.5) focused = true;
            return true;
        }
        if (themesOpen && themeTransition == 1) return clickThemes(mx, my, button);
        if (themesOpen || themeTransition > 0) return true;
        if (isSearching()) return clickSearchResult(mx, my, button);
        Column col = column(mx, my);
        if (col != null) for (ModuleComponent item : col.visible) {
            if (button == InputConstants.MOUSE_BUTTON_MIDDLE && item.isHeaderHovered(mx, my)) {
                openBind(item, mx, my);
                return true;
            }
            if (item.mouseClicked(mx, my, button)) {
                active = item;
                if (item.textInput() != null) editing = item;
                return true;
            }
        }
        return false;
    }
    private static float smoothScroll(float current, float target, float dt) {
        float remaining = target - current;
        if (Math.abs(remaining) < 0.05F) return target;
        return current + remaining * (1 - (float) Math.exp(-15 * dt));
    }

    boolean mouseScrolled(double mx, double my, double amount) {
        if (hasBindMenu()) return true;
        if (themesOpen || themeTransition > 0) return true;
        if (isSearching()) {
            if (my < y + SEARCH_TOP || my >= y + height() || mx < x || mx >= x + width()) return false;
            targetSearchScroll = Math.clamp(targetSearchScroll - (float) amount * SEARCH_STEP, 0, searchScrollLimit());
            return true;
        }
        Column col = column(mx, my);
        if (col == null) return false;
        col.targetScroll = Math.clamp(col.targetScroll - (float) amount * 28, 0f, col.limit);
        return true;
    }
    void mouseDragged(double mx, double my) {
        if (hasBindMenu()) return;
        if (themesOpen && themeTransition == 1) {
            customAccentPicker.mouseDragged(mx, my);
            applyCustomAccent();
        } else if (active != null) {
            active.mouseDragged(mx, my);
        }
    }
    void mouseReleased() {
        customAccentPicker.mouseReleased();
        if (active != null) active.mouseReleased();
        active = null;
    }
    boolean handleCharTyped(CharacterEvent event) {
        if (editing != null) return editing.textInput().charTyped(event);
        if (!event.isAllowedChatCharacter()) return false;
        String ch = event.codepointAsString();
        if (hasBindMenu()) return true;
        if (themesOpen || themeTransition > 0) return true;
        if (focused && query.length() < 48) {
            query += ch;
            searchScroll = targetSearchScroll = 0;
            searchResults.clear();
        }
        return focused;
    }
    boolean preeditUpdated(PreeditEvent event) {
        return editing != null && editing.textInput().preeditUpdated(event);
    }

    boolean handleKeyPressed(KeyEvent event) {
        if (editing != null) {
            if (!editing.textInput().keyPressed(event)) clearTextFocus();
            return true;
        }
        int key = event.key();
        if (themesOpen && key == InputConstants.KEY_ESCAPE) {
            toggleThemes();
            return true;
        }
        if (bindModule != null) {
            if (bindClosing) return true;
            if (captureBind) {
                if (key != InputConstants.KEY_ESCAPE) bindModule.setKeyCode(key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE ? -1 : key);
                captureBind = false;
            } else if (key == InputConstants.KEY_ESCAPE) {
                closeBind();
            }
            return true;
        }
        if (!focused) return false;
        if (key == InputConstants.KEY_BACKSPACE && !query.isEmpty()) {
            query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
            searchScroll = targetSearchScroll = 0;
            searchResults.clear();
        }
        if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN) focused = false;
        return true;
    }
}
