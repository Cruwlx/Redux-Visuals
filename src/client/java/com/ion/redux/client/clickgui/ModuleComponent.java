package com.ion.redux.client.clickgui;

import com.ion.redux.client.clickgui.settings.TextSettingComponent;
import com.ion.redux.client.clickgui.settings.SettingComponent;
import com.ion.redux.client.clickgui.settings.SettingComponentFactory;
import com.ion.redux.client.clickgui.settings.SettingUiHelper;
import com.ion.redux.client.gui.DesignIcon;
import com.ion.redux.client.gui.MenuIcons;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.display.HudPreviewable;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ModuleComponent {
    public static final float HEADER_HEIGHT = 23.0F;
    public static final float TITLE_SIZE = 7.0F;
    static final float PAD_X = 6.0F;
    static final float RADIUS = 5.5F;
    static final DesignIcon ENABLED_ICON = DesignIcon.CHECK;
    static final float ENABLED_ICON_SIZE = 6.5F;
    private static final float ARROW_SIZE = 6.5F;
    private static final float ARROW_GAP = 4.0F;
    private static final float DIVIDER_H = 1.0F;
    private static final float SETTINGS_TOP_PAD = 4.0F;
    private static final float SETTINGS_BOTTOM_PAD = 4.0F;
    private static final float PREVIEW_TOP_PAD = 3.0F;
    private static final float PREVIEW_BOTTOM_PAD = 4.0F;
    private static final float PREVIEW_RADIUS = 5.0F;

    private final Module module;
    private final List<SettingComponent<?>> settingComponents = new ArrayList<>();
    private final SettingUiHelper.ScrollState nameScroll = new SettingUiHelper.ScrollState();
    private float toggleProgress;
    private float hoverProgress;
    private static final float EXPAND_DURATION = 0.30F;
    private static final float SETTING_DURATION = GuiTheme.SETTING_TRANSITION_SECONDS;
    private static final float SETTING_STAGGER = 0.04F;

    private float expandTime;
    private float expandProgress;

    private float layoutTime = EXPAND_DURATION;
    private float layoutStart;

    void updateExpansion(float dt) {
        expandTime = Math.clamp(expandTime + (expanded ? dt : -dt), 0.0F, EXPAND_DURATION);
        layoutTime = Math.min(EXPAND_DURATION, layoutTime + dt);
        float eased = GuiTheme.easeOut(layoutTime / EXPAND_DURATION);
        float target = expanded ? 1.0F : 0.0F;
        expandProgress = layoutStart + (target - layoutStart) * eased;
        for (SettingComponent<?> component : settingComponents) {
            component.updateVisibility(dt, expandProgress > 0.001F);
        }
        if (textInput != null && !textInput.setting().isVisible()) clearTextFocus();
    }

    void openSettings() {
        if (!expanded) toggleSettings();
    }

    void toggleModule() {
        module.toggle();
        GuiSounds.moduleToggle(module.isEnabled());
    }

    private void toggleSettings() {
        expanded = !expanded;
        layoutStart = expandProgress;
        layoutTime = 0.0F;
        GuiSounds.settingsToggle(expanded);
    }

    private float settingProgress(int order) {
        float delay = Math.min(order * SETTING_STAGGER, EXPAND_DURATION - SETTING_DURATION);
        if (!expanded) {
            return Math.min(expandTime / EXPAND_DURATION, GuiTheme.easeOut(
                    Math.clamp((expandTime - delay) / SETTING_DURATION, 0.0F, 1.0F)));
        }
        return GuiTheme.easeOut(Math.clamp((expandTime - delay) / SETTING_DURATION, 0.0F, 1.0F));
    }

    private boolean expanded;
    private TextSettingComponent textInput;
    private float x;
    private float y;
    private float width;

    public ModuleComponent(Module module) {
        this.module = module;
        this.toggleProgress = module.isEnabled() ? 1.0F : 0.0F;
        for (Setting<?> setting : module.settings()) {
            SettingComponent<?> component = SettingComponentFactory.create(setting);
            if (component != null) {
                settingComponents.add(component);
            }
        }
    }

    public Module module() {
        return module;
    }

    public float height() {
        if (expandProgress <= 0.001F) {
            return HEADER_HEIGHT;
        }
        return HEADER_HEIGHT + settingsTotalHeight() * expandProgress;
    }

    private float settingsTotalHeight() {
        float sum = SETTINGS_TOP_PAD + SETTINGS_BOTTOM_PAD;
        if (module instanceof HudPreviewable previewable) {
            sum += PREVIEW_TOP_PAD + previewable.previewHeight() + PREVIEW_BOTTOM_PAD;
        }
        for (SettingComponent<?> component : settingComponents) {
            sum += component.layoutHeight();
        }
        return sum;
    }

    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float cardAlpha, float dt) {
        renderCard(graphics, x, y, width, mouseX, mouseY, cardAlpha, dt, true);
    }

    void renderSearchResult(GuiGraphicsExtractor graphics, float x, float y, float width,
                            float mouseX, float mouseY, float alpha, float dt) {
        renderCard(graphics, x, y, width, mouseX, mouseY, alpha, dt, false);
    }

    private void renderCard(GuiGraphicsExtractor graphics, float x, float y, float width,
                            float mouseX, float mouseY, float cardAlpha, float dt, boolean showSettings) {
        this.x = x;
        this.y = y;
        this.width = width;

        boolean headerHovered = isHeaderHovered(mouseX, mouseY);
        float target = module.isEnabled() ? 1.0F : 0.0F;
        float step = dt / SETTING_DURATION;
        toggleProgress += Math.clamp(target - toggleProgress, -step, step);

        if (cardAlpha <= 0.01F) {
            return;
        }

        float totalHeight = showSettings ? height() : HEADER_HEIGHT;
        float masterAlpha = cardAlpha;
        hoverProgress = GuiTheme.updateHover(hoverProgress, headerHovered, dt);
        Color surface = GuiTheme.surfaceRow(false).lerp(GuiTheme.surfaceRow(true), hoverProgress);
        Render2DUtils.drawRoundedRect(graphics, x, y, width, totalHeight, RADIUS, surface.multiplyAlpha(cardAlpha * GuiTheme.windowOpacity()));
        float cy = y + HEADER_HEIGHT / 2;
        Color disabledGray = GuiTheme.textSecondary();
        float selection = toggleProgress * toggleProgress * (3.0F - 2.0F * toggleProgress);
        Color ink = disabledGray.lerp(GuiTheme.accentOnSurface(), selection).multiplyAlpha(cardAlpha);

        float arrowCenterX = x + width - PAD_X - ARROW_SIZE * 0.5F;
        float maxNameW = Math.max(10.0F, (arrowCenterX - ARROW_SIZE * 0.5F - ARROW_GAP) - (x + PAD_X));
        float nameX = x + PAD_X;
        if (selection > 0.0F) {
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.CHECK,
                    nameX + ENABLED_ICON_SIZE / 2, cy, ENABLED_ICON_SIZE * selection,
                    ink.multiplyAlpha(selection));
            float iconSpace = (ENABLED_ICON_SIZE + MenuTheme.SPACE_1) * selection;
            nameX += iconSpace;
            maxNameW = Math.max(0, maxNameW - iconSpace);
        }
        nameScroll.draw(graphics, module.name(), nameX, y, maxNameW, HEADER_HEIGHT, cy, TITLE_SIZE, ink, TextAlign.LEFT, dt);
        float rotation = showSettings ? expandProgress * (float) Math.PI : 0.0F;
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(arrowCenterX, cy).rotate(rotation);
            GuiIcons.drawIcon(graphics, Fonts.ICONS2, MenuIcons.CHEVRON_DOWN, 0, 0, ARROW_SIZE, ink);
        } finally {
            pose.popMatrix();
        }
        if (!showSettings) return;

        if (expandProgress > 0.08F) {
            float dividerAlpha = Math.clamp((expandProgress - 0.08F) / 0.45F, 0.0F, 1.0F) * masterAlpha;
            Render2DUtils.drawRoundedRect(
                    graphics,
                    x + PAD_X, y + HEADER_HEIGHT,
                    Math.max(0.0F, width - PAD_X * 2.0F), DIVIDER_H, 0.5F,
                    GuiTheme.textMuted().multiplyAlpha(0.35F * dividerAlpha)
            );
        }

        int clipTop = (int) Math.ceil(y + HEADER_HEIGHT);
        int clipBottom = (int) Math.floor(y + totalHeight);
        if (clipBottom <= clipTop) return;

        boolean settingsReady = expanded && expandTime >= EXPAND_DURATION;
        float settingsMouseX = settingsReady ? mouseX : -1000;
        float settingsMouseY = settingsReady ? mouseY : -1000;
        float sy = y + HEADER_HEIGHT + SETTINGS_TOP_PAD;
        int order = 0;
        graphics.enableScissor((int) Math.floor(x), clipTop, (int) Math.ceil(x + width), clipBottom);
        try {
            if (module instanceof HudPreviewable previewable) {
                float progress = settingProgress(order++);
                float previewH = previewable.previewHeight();
                if (progress > 0) {
                    renderPreviewBox(graphics, previewable, x + PAD_X,
                            sy + PREVIEW_TOP_PAD + MenuTheme.SPACE_2 * (1 - progress),
                            Math.max(10.0F, width - PAD_X * 2.0F), previewH, progress * cardAlpha, dt);
                }
                sy += PREVIEW_TOP_PAD + previewH + PREVIEW_BOTTOM_PAD;
            }

            for (SettingComponent<?> component : settingComponents) {
                float rowHeight = component.layoutHeight();
                if (rowHeight <= 0.0F) continue;
                float progress = settingProgress(order++);
                if (progress > 0 && sy < clipBottom) {
                    component.renderInLayout(graphics, x, sy, width, settingsMouseX, settingsMouseY,
                            progress * cardAlpha, dt, MenuTheme.SPACE_2 * (1 - progress));
                }
                sy += rowHeight;
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void renderPreviewBox(GuiGraphicsExtractor graphics, HudPreviewable previewable,
                                  float px, float py, float pw, float ph, float alpha, float dt) {
        Color accent = GuiTheme.accentColor();
        boolean light = GuiTheme.isLight();
        Color bgTop = (light ? Color.rgba(222, 226, 234, 210) : Color.rgba(10, 12, 18, 136)).multiplyAlpha(alpha);
        Color bgBot = (light ? Color.rgba(212, 217, 228, 220) : Color.rgba(14, 18, 28, 152))
                .lerp(accent.withAlpha(light ? 220 : 152), 0.10F).multiplyAlpha(alpha);
        Render2DUtils.drawRoundedRectVertical(graphics, px, py, pw, ph, PREVIEW_RADIUS, bgTop, bgBot);
        Render2DUtils.drawRoundedOutline(graphics, px, py, pw, ph, PREVIEW_RADIUS, 0.5F,
                GuiTheme.hairline().multiplyAlpha(alpha));

        int sx0 = (int) Math.floor(px);
        int sy0 = (int) Math.floor(py);
        int sx1 = (int) Math.ceil(px + pw);
        int sy1 = (int) Math.ceil(py + ph);
        if (sx1 > sx0 && sy1 > sy0) {
            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                // Subtle dot-grid backdrop so glass refraction and blur read clearly
                Color dotClr = (light ? Color.rgba(0, 0, 0, 18) : Color.rgba(255, 255, 255, 14)).multiplyAlpha(alpha);
                for (float gx = px + 8.0F; gx < px + pw - 4.0F; gx += 12.0F) {
                    for (float gy = py + 8.0F; gy < py + ph - 4.0F; gy += 12.0F) {
                        Render2DUtils.drawCircle(graphics, gx, gy, 0.65F, dotClr);
                    }
                }
                Render2DUtils.drawCircle(graphics, px + pw * 0.22F, py + ph * 0.35F, Math.min(pw, ph) * 0.36F,
                        accent.withAlpha(light ? 36 : 22).multiplyAlpha(alpha));
                Render2DUtils.drawCircle(graphics, px + pw * 0.78F, py + ph * 0.70F, Math.min(pw, ph) * 0.30F,
                        GuiTheme.secondaryColor().withAlpha(light ? 26 : 16).multiplyAlpha(alpha));

                previewable.renderPreview(graphics, px, py, pw, ph, alpha, dt);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isHeaderHovered(mouseX, mouseY)) {
            float arrowLeft = x + width - PAD_X - ARROW_SIZE - 4.0F;
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                if (mouseX < arrowLeft) {
                    toggleModule();
                    return true;
                }
                toggleSettings();
                return true;
            }
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                toggleSettings();
                return true;
            }
            return false;
        }
        if (expanded && expandTime >= EXPAND_DURATION && isInsideBody(mouseX, mouseY)) {
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> component = settingComponents.get(i);
                if (component.acceptsInput() && component.mouseClicked(mouseX, mouseY, button)) {
                    if (component instanceof TextSettingComponent input) textInput = input;
                    return true;
                }
            }
        }
        return false;
    }

    TextSettingComponent textInput() {
        return textInput;
    }

    void clearTextFocus() {
        if (textInput != null) {
            textInput.blur();
            textInput = null;
        }
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (expanded) {
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> component = settingComponents.get(i);
                if (component.acceptsInput()) {
                    component.mouseDragged(mouseX, mouseY);
                }
            }
        }
    }

    public void mouseReleased() {
        for (int i = 0; i < settingComponents.size(); i++) {
            settingComponents.get(i).mouseReleased();
        }
    }

    public boolean isHovered(double mouseX, double mouseY) {
        return isHeaderHovered(mouseX, mouseY) || (expanded && isInsideBody(mouseX, mouseY));
    }

    boolean isHeaderHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + HEADER_HEIGHT;
    }

    private boolean isInsideBody(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y + HEADER_HEIGHT && mouseY <= y + height();
    }
}
