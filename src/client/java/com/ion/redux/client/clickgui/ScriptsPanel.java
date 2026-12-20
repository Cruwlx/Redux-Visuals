package com.ion.redux.client.clickgui;

import com.ion.redux.client.clickgui.settings.SettingComponent;
import com.ion.redux.client.clickgui.settings.SettingComponentFactory;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.script.ScriptInfo;
import com.ion.redux.client.script.ScriptManager;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

public final class ScriptsPanel {
    // Same entrance timing & easing as CsGuiWindow module cards
    private static final float STAGGER_DELAY = 0.036F;
    private static final float ITEM_ANIM_DURATION = 0.28F;

    // 4px spacing scale & nested radii
    private static final float GAP_SM = 4.0F;
    private static final float GAP_MD = 8.0F;
    private static final float COLUMN_GAP = 8.0F;
    private static final float CARD_GAP = 6.0F;
    private static final float TOOLBAR_H = 22.0F;
    private static final float EDITOR_BTN_H = 20.0F;
    private static final float ICON_BTN_W = 20.0F;
    private static final float CARD_RADIUS = 6.0F;
    private static final float CONTROL_RADIUS = 4.0F;
    private static final float ICON_SIZE = 7.2F;

    // Exact ModuleComponent layout constants
    private static final float HEADER_HEIGHT = ModuleComponent.HEADER_HEIGHT;
    private static final float PAD_X = 8.0F;
    private static final float SETTINGS_BOTTOM_PAD = 4.0F;
    private static final float SWITCH_WIDTH = 21.0F;
    private static final float SWITCH_HEIGHT = 9.0F;
    private static final float KNOB_WIDTH = 9.6F;
    private static final float KNOB_HEIGHT = 6.2F;
    private static final float DESC_ICON_SIZE = 6.8F;
    private static final float CODE_BTN_W = 14.0F;
    private static final float CODE_BTN_H = 14.0F;
    private static final float CODE_BTN_GAP = 4.0F;

    private static final float CODE_FONT_SIZE = 6.6F;
    private static final float LINE_H = 9.6F;
    private static final float GUTTER_PAD = 4.0F;

    // Match Redux module card palette & surface steps (zero outlines)
    private static final Color SURFACE_CTRL_HOVER = Color.rgba(255, 255, 255, 18);
    private static final Color SURFACE_GUTTER = Color.rgba(0, 0, 0, 38);
    private static final Color SURFACE_EDITOR_CARET_LINE = Color.rgba(255, 255, 255, 10);

    // Three text roles aligned with GuiTheme
    private static final Color TEXT_PRIMARY = GuiTheme.MODULE_TEXT_ON_COLOR;
    private static final Color TEXT_SECONDARY = GuiTheme.MODULE_TEXT_OFF_COLOR;
    private static final Color TEXT_MUTED = GuiTheme.DESCRIPTION_COLOR;

    // Toned-down semantic colors
    private static final Color STATUS_OK = Color.rgb(94, 198, 136);
    private static final Color STATUS_ERR = Color.rgb(228, 108, 108);
    private static final Color STATUS_WAIT = Color.rgb(218, 178, 92);

    // Muted Python syntax colors
    private static final Color SYN_DEFAULT = Color.rgb(226, 230, 238);
    private static final Color SYN_KEYWORD = Color.rgb(186, 160, 232);
    private static final Color SYN_API = Color.rgb(138, 198, 232);
    private static final Color SYN_STRING = Color.rgb(148, 202, 158);
    private static final Color SYN_COMMENT = Color.rgb(108, 118, 132);
    private static final Color SYN_NUMBER = Color.rgb(232, 182, 132);

    private static final Set<String> PY_KEYWORDS = Set.of(
            "def", "class", "import", "from", "as", "return", "if", "elif", "else",
            "for", "while", "in", "not", "and", "or", "is", "try", "except", "finally",
            "with", "pass", "break", "continue", "lambda", "global", "nonlocal",
            "True", "False", "None", "yield", "raise", "assert"
    );

    private static final Set<String> PY_API = Set.of(
            "r2d", "r3d", "ctx", "math", "rgb", "rgba", "argb", "hsb", "hex_color",
            "with_alpha", "lerp_color", "print", "range", "len", "int", "float",
            "str", "abs", "min", "max", "round", "enumerate", "zip", "list", "dict",
            "set", "tuple", "bool", "isinstance", "on_enable", "on_disable", "on_tick",
            "on_update", "on_render_2d", "on_render_3d", "on_attack", "SETTINGS",
            "setting_bool", "setting_slider", "setting_mode", "setting_multi",
            "setting_color", "setting_group"
    );

    private enum Focus {
        NONE,
        NEW_NAME,
        EDITOR
    }

    @FunctionalInterface
    private interface EntranceDraw {
        void draw(float alpha);
    }

    private final class ScriptCard {
        final String id;
        final List<SettingComponent<?>> settingComponents = new ArrayList<>();
        int syncedVersion = -1;
        float toggleProgress;
        float expandProgress;
        float descScrollTimer;
        float descScrollOffset;
        float codeHover;
        boolean expanded;
        float x;
        float y;
        float width;

        ScriptCard(ScriptInfo info) {
            this.id = info.id();
            this.toggleProgress = info.isEnabled() ? 1.0F : 0.0F;
            syncSettings(info);
        }

        void syncSettings(ScriptInfo info) {
            if (syncedVersion == info.settingsVersion()) {
                return;
            }
            syncedVersion = info.settingsVersion();
            settingComponents.clear();
            for (Setting<?> setting : info.settings()) {
                SettingComponent<?> comp = SettingComponentFactory.create(setting);
                if (comp != null) {
                    settingComponents.add(comp);
                }
            }
            if (settingComponents.isEmpty()) {
                expanded = false;
                expandProgress = 0.0F;
            }
        }

        float height() {
            if (settingComponents.isEmpty() || expandProgress <= 0.001F) {
                return HEADER_HEIGHT;
            }
            return HEADER_HEIGHT + settingsTotalHeight() * expandProgress;
        }

        private float settingsTotalHeight() {
            float sum = SETTINGS_BOTTOM_PAD;
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> comp = settingComponents.get(i);
                if (!comp.setting().isVisible()) {
                    continue;
                }
                sum += comp.height();
            }
            return sum;
        }

        float codeBtnX() {
            float switchX = x + width - PAD_X - SWITCH_WIDTH;
            return switchX - CODE_BTN_GAP - CODE_BTN_W;
        }

        float codeBtnY() {
            return y + (HEADER_HEIGHT - CODE_BTN_H) * 0.5F;
        }

        boolean isHeaderHovered(double mx, double my) {
            return mx >= x && mx <= x + width && my >= y && my <= y + HEADER_HEIGHT;
        }

        boolean isCodeBtnHovered(double mx, double my) {
            float cx = codeBtnX();
            float cy = codeBtnY();
            return mx >= cx - 1.0F && mx <= cx + CODE_BTN_W + 1.0F
                    && my >= cy - 2.0F && my <= cy + CODE_BTN_H + 2.0F;
        }

        boolean isInsideBody(double mx, double my) {
            return mx >= x && mx <= x + width && my >= y + HEADER_HEIGHT && my <= y + height();
        }

        void render(GuiGraphicsExtractor graphics, ScriptInfo info,
                    float x, float y, float width,
                    float mouseX, float mouseY, float cardAlpha, float dt) {
            syncSettings(info);
            this.x = x;
            this.y = y;
            this.width = width;

            boolean headerHovered = isHeaderHovered(mouseX, mouseY);
            boolean codeHovered = isCodeBtnHovered(mouseX, mouseY);
            float speed = Math.min(1.0F, dt * 14.0F);
            toggleProgress += ((info.isEnabled() ? 1.0F : 0.0F) - toggleProgress) * speed;
            expandProgress += ((expanded && !settingComponents.isEmpty() ? 1.0F : 0.0F) - expandProgress) * speed;
            codeHover += ((codeHovered ? 1.0F : 0.0F) - codeHover) * speed;

            if (!headerHovered) {
                descScrollTimer = 0.0F;
            }
            if (cardAlpha <= 0.01F) {
                return;
            }

            float totalHeight = height();
            float masterAlpha = GuiTheme.MODULE_OPACITY * cardAlpha;
            Color cardOff = GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY * masterAlpha);
            Color cardOn = GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY * masterAlpha);
            Color bg = cardOff.lerp(cardOn, toggleProgress);

            Render2DUtils.drawRoundedRect(graphics, x, y, width, totalHeight, CARD_RADIUS, bg);

            if (expandProgress > 0.02F) {
                Render2DUtils.rect(x, y, width, HEADER_HEIGHT)
                        .radius(CARD_RADIUS, CARD_RADIUS, 0.0F, 0.0F)
                        .color(GuiTheme.MODULE_HEADER_COLOR.multiplyAlpha(expandProgress * masterAlpha * GuiTheme.MODULE_HEADER_OPACITY))
                        .render(graphics);
            }

            float topRowY = y + 10.5F;
            boolean hasErr = info.error() != null && !info.error().isBlank();
            Color titleColor = hasErr
                    ? STATUS_ERR.multiplyAlpha(masterAlpha)
                    : GuiTheme.MODULE_TEXT_OFF_COLOR.lerp(GuiTheme.MODULE_TEXT_ON_COLOR, toggleProgress)
                    .multiplyAlpha(masterAlpha);
            float switchX = x + width - PAD_X - SWITCH_WIDTH;
            float codeX = codeBtnX();
            float codeY = codeBtnY();

            // Clip title before code button
            int tx0 = (int) Math.floor(x + PAD_X);
            int ty0 = (int) Math.floor(y);
            int tx1 = (int) Math.ceil(codeX - 4.0F);
            int ty1 = (int) Math.ceil(y + 18.0F);
            if (tx1 > tx0 && ty1 > ty0) {
                graphics.enableScissor(tx0, ty0, tx1, ty1);
                try {
                    Render2DUtils.text(Fonts.MEDIUM, info.name(), x + PAD_X, topRowY, 8.0F)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(titleColor)
                            .render(graphics);
                } finally {
                    graphics.disableScissor();
                }
            }

            // Code icon button (borderless, right beside switch)
            if (codeHover > 0.02F) {
                Render2DUtils.drawRoundedRect(graphics, codeX, codeY, CODE_BTN_W, CODE_BTN_H, 3.5F,
                        SURFACE_CTRL_HOVER.multiplyAlpha(codeHover * masterAlpha));
            }
            Color codeClr = TEXT_MUTED.lerp(TEXT_PRIMARY, codeHover).multiplyAlpha(masterAlpha);
            Render2DUtils.text(Fonts.MEDIUM, "</>", codeX + CODE_BTN_W * 0.5F, codeY + CODE_BTN_H * 0.5F, 5.6F)
                    .centered()
                    .color(codeClr)
                    .render(graphics);

            // Exact ModuleComponent switch
            float switchY = y + (HEADER_HEIGHT - SWITCH_HEIGHT) * 0.5F;
            drawToggle(graphics, switchX, switchY, toggleProgress, cardAlpha);

            // Play icon + scrolling description from script metadata
            float descRowY = y + 22.5F;
            float dAlpha = GuiTheme.DESCRIPTION_OPACITY * masterAlpha;
            Color descColor = (hasErr ? STATUS_ERR : GuiTheme.DESCRIPTION_COLOR).multiplyAlpha(dAlpha);
            String descText = hasErr
                    ? info.error()
                    : (info.description().isEmpty() ? info.fileName() : info.description());

            float descIconX = x + PAD_X + DESC_ICON_SIZE * 0.5F;
            GuiIcons.drawIcon(graphics, GuiIcons.PLAY, descIconX, descRowY, DESC_ICON_SIZE, descColor);

            float descTextX = x + PAD_X + DESC_ICON_SIZE + 4.0F;
            float descClipRight = codeX - 4.0F;
            float availableDescWidth = Math.max(10.0F, descClipRight - descTextX);
            float fullDescWidth = Fonts.MEDIUM.width(descText, 6.8F);
            float overflow = Math.max(0.0F, fullDescWidth - availableDescWidth);

            float targetScroll = 0.0F;
            if (headerHovered && overflow > 1.0F) {
                descScrollTimer += dt;
                float travelTime = Math.max(0.65F, overflow / 24.0F);
                float pauseStart = 0.35F;
                float pauseEnd = 0.55F;
                float cycle = pauseStart + travelTime + pauseEnd + travelTime;
                float t = descScrollTimer % cycle;
                if (t <= pauseStart) {
                    targetScroll = 0.0F;
                } else if (t <= pauseStart + travelTime) {
                    targetScroll = overflow * smoothStep((t - pauseStart) / travelTime);
                } else if (t <= pauseStart + travelTime + pauseEnd) {
                    targetScroll = overflow;
                } else {
                    targetScroll = overflow * (1.0F - smoothStep((t - pauseStart - travelTime - pauseEnd) / travelTime));
                }
            }
            descScrollOffset += (targetScroll - descScrollOffset) * Math.min(1.0F, dt * 12.0F);
            if (!headerHovered && descScrollOffset < 0.05F) {
                descScrollOffset = 0.0F;
            }

            int dx0 = (int) Math.floor(descTextX);
            int dy0 = (int) Math.floor(y + 15.0F);
            int dx1 = (int) Math.ceil(descClipRight);
            int dy1 = (int) Math.ceil(y + HEADER_HEIGHT);
            if (dx1 > dx0 && dy1 > dy0) {
                graphics.enableScissor(dx0, dy0, dx1, dy1);
                try {
                    Render2DUtils.text(Fonts.MEDIUM, descText, descTextX - descScrollOffset, descRowY, 6.8F)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(descColor)
                            .render(graphics);
                } finally {
                    graphics.disableScissor();
                }
            }

            // Expandable settings section (identical to ModuleComponent)
            if (!settingComponents.isEmpty() && expandProgress > 0.2F) {
                float settingsAlpha = Math.clamp((expandProgress - 0.2F) / 0.8F, 0.0F, 1.0F)
                        * Math.max(0.35F, masterAlpha);
                float sy = y + HEADER_HEIGHT + 2.0F;
                for (int i = 0; i < settingComponents.size(); i++) {
                    SettingComponent<?> comp = settingComponents.get(i);
                    if (!comp.setting().isVisible()) {
                        continue;
                    }
                    if (sy + comp.height() <= y + totalHeight + 1.0F) {
                        comp.render(graphics, x, sy, width, mouseX, mouseY, settingsAlpha, dt);
                    }
                    sy += comp.height();
                }
            }
        }

        boolean mouseClicked(ScriptInfo info, double mx, double my, int button) {
            if (isHeaderHovered(mx, my)) {
                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    if (isCodeBtnHovered(mx, my)) {
                        openEditor(info);
                        return true;
                    }
                    ScriptManager.toggleScript(info.id());
                    GuiSounds.moduleToggle(info.isEnabled());
                    return true;
                }
                if (button == InputConstants.MOUSE_BUTTON_RIGHT && !settingComponents.isEmpty()) {
                    expanded = !expanded;
                    GuiSounds.settingsToggle(expanded);
                    return true;
                }
                return false;
            }
            if (expanded && isInsideBody(mx, my)) {
                for (int i = 0; i < settingComponents.size(); i++) {
                    SettingComponent<?> comp = settingComponents.get(i);
                    if (comp.setting().isVisible() && comp.mouseClicked(mx, my, button)) {
                        ScriptManager.saveSettings();
                        return true;
                    }
                }
            }
            return false;
        }

        void mouseDragged(double mx, double my) {
            if (expanded) {
                for (int i = 0; i < settingComponents.size(); i++) {
                    SettingComponent<?> comp = settingComponents.get(i);
                    if (comp.setting().isVisible()) {
                        comp.mouseDragged(mx, my);
                    }
                }
            }
        }

        void mouseReleased() {
            boolean anyExpanded = expanded;
            for (int i = 0; i < settingComponents.size(); i++) {
                settingComponents.get(i).mouseReleased();
            }
            if (anyExpanded) {
                ScriptManager.saveSettings();
            }
        }
    }

    private final Map<String, ScriptCard> cards = new HashMap<>();
    private final Map<String, Float> hoverAnim = new HashMap<>();

    private Focus focus = Focus.NONE;
    private String newScriptName = "";
    private @Nullable String editingScriptId;
    private String editorText = "";
    private int caret;
    private int selAnchor = -1;
    private boolean draggingSelection;

    private float viewAnimTime;
    private float listScrollTarget;
    private float listScrollSmooth;
    private float editorScrollYTarget;
    private float editorScrollYSmooth;
    private float editorScrollXTarget;
    private float editorScrollXSmooth;

    private float cursorTimer;
    private String statusFlash = "";
    private Color statusFlashColor = STATUS_OK;
    private float statusFlashTimer;

    private float lastEditorX;
    private float lastEditorY;
    private float lastEditorW;
    private float lastEditorH;
    private float lastGutterW = 24.0F;

    public void onTabOpen() {
        ScriptManager.rescan();
        ScriptManager.inspectUnloadedIfNeeded();
        viewAnimTime = 0.0F;
        cursorTimer = 0.0F;
    }

    public boolean hasTextFocus() {
        return focus != Focus.NONE;
    }

    public void clearFocus() {
        focus = Focus.NONE;
        draggingSelection = false;
    }

    public void mouseReleased() {
        draggingSelection = false;
        for (ScriptCard card : cards.values()) {
            card.mouseReleased();
        }
    }

    private ScriptCard cardFor(ScriptInfo info) {
        ScriptCard card = cards.get(info.id());
        if (card == null) {
            card = new ScriptCard(info);
            cards.put(info.id(), card);
        } else {
            card.syncSettings(info);
        }
        return card;
    }

    private void flash(String msg, Color color) {
        statusFlash = msg;
        statusFlashColor = color;
        statusFlashTimer = 2.4F;
    }

    private void openEditor(ScriptInfo info) {
        editingScriptId = info.id();
        editorText = normalizeText(info.code());
        caret = editorText.length();
        selAnchor = -1;
        editorScrollYTarget = 0.0F;
        editorScrollYSmooth = 0.0F;
        editorScrollXTarget = 0.0F;
        editorScrollXSmooth = 0.0F;
        viewAnimTime = 0.0F;
        focus = Focus.EDITOR;
        cursorTimer = 0.0F;
        GuiSounds.settingsToggle(true);
    }

    private void closeEditor() {
        editingScriptId = null;
        focus = Focus.NONE;
        draggingSelection = false;
        selAnchor = -1;
        viewAnimTime = 0.0F;
        GuiSounds.settingsToggle(false);
    }

    private void openFolder() {
        if (ScriptManager.openScriptsFolder()) {
            flash("Папка открыта", TEXT_SECONDARY);
            GuiSounds.action();
        } else {
            flash("Не удалось открыть папку", STATUS_ERR);
            GuiSounds.delete();
        }
    }

    private float stepHover(String key, boolean hovered, float dt) {
        float cur = hoverAnim.getOrDefault(key, 0.0F);
        float next = cur + ((hovered ? 1.0F : 0.0F) - cur) * Math.min(1.0F, dt * 16.0F);
        hoverAnim.put(key, next);
        return next;
    }

    private void withEntrance(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                              int orderIndex, EntranceDraw draw) {
        float delay = orderIndex * STAGGER_DELAY;
        float localT = Math.clamp((viewAnimTime - delay) / ITEM_ANIM_DURATION, 0.0F, 1.0F);
        if (localT <= 0.001F) {
            return;
        }
        float bounce = easeOutBack(localT);
        float scale = Math.max(0.01F, 0.86F + 0.14F * bounce);
        float slideY = (1.0F - bounce) * 10.0F;
        float itemAlpha = Math.clamp(localT * 1.55F, 0.0F, 1.0F);

        float anchorX = x + w * 0.5F;
        float anchorY = y + h * 0.5F;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(anchorX, anchorY + slideY);
            graphics.pose().scale(scale);
            graphics.pose().translate(-anchorX, -anchorY);
            draw.draw(itemAlpha);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static float smoothStep(float t) {
        float x = Math.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static float easeOutBack(float t) {
        float c1 = 1.45F;
        float c3 = c1 + 1.0F;
        float x = t - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static String normalizeText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
    }

    private static String getClipboard() {
        try {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            return clip == null ? "" : clip;
        } catch (Exception e) {
            return "";
        }
    }

    private static void setClipboard(String text) {
        try {
            Minecraft.getInstance().keyboardHandler.setClipboard(text == null ? "" : text);
        } catch (Exception ignored) {
        }
    }

    public void render(GuiGraphicsExtractor graphics, String query,
                       float bodyX, float bodyTop, float bodyW, float bodyH,
                       float mouseX, float mouseY, float panelOpacity, Color accent,
                       float tabAnimTime, float dt) {
        viewAnimTime += dt;
        cursorTimer += dt;
        if (statusFlashTimer > 0.0F) {
            statusFlashTimer = Math.max(0.0F, statusFlashTimer - dt);
        }

        if (editingScriptId != null) {
            ScriptInfo info = ScriptManager.getScript(editingScriptId);
            if (info == null) {
                editingScriptId = null;
                viewAnimTime = 0.0F;
            } else {
                renderEditor(graphics, info, bodyX, bodyTop, bodyW, bodyH, mouseX, mouseY, panelOpacity, accent, dt);
                return;
            }
        }

        renderList(graphics, query, bodyX, bodyTop, bodyW, bodyH, mouseX, mouseY, panelOpacity, accent, dt);
    }

    private record ListLayout(float inputX, float inputW, float createX, float createW,
                              float folderX, float refreshX,
                              float iconW, float listTop, float listH) {}

    private static ListLayout listLayout(float bodyX, float bodyTop, float bodyW, float bodyH) {
        float iconW = TOOLBAR_H;
        float createW = 52.0F;
        float inputW = Math.max(56.0F, bodyW - createW - iconW * 2.0F - GAP_SM * 3.0F);
        float createX = bodyX + inputW + GAP_SM;
        float folderX = createX + createW + GAP_SM;
        float refreshX = folderX + iconW + GAP_SM;
        float listTop = bodyTop + TOOLBAR_H + GAP_MD;
        float listH = Math.max(24.0F, bodyTop + bodyH - listTop);
        return new ListLayout(bodyX, inputW, createX, createW, folderX, refreshX, iconW, listTop, listH);
    }

    private static Color moduleCardBg(float activeProgress, float alpha) {
        float masterAlpha = GuiTheme.MODULE_OPACITY * alpha;
        Color off = GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY * masterAlpha);
        Color on = GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY * masterAlpha);
        return off.lerp(on, Math.clamp(activeProgress, 0.0F, 1.0F));
    }

    private static Color controlBg(float hover, float alpha) {
        float masterAlpha = GuiTheme.MODULE_OPACITY * alpha;
        Color base = GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY * masterAlpha);
        Color hov = GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY * masterAlpha)
                .lerp(SURFACE_CTRL_HOVER.multiplyAlpha(alpha), 0.35F);
        return base.lerp(hov, Math.clamp(hover, 0.0F, 1.0F));
    }

    private float scriptsContentHeight(List<ScriptInfo> scripts, int cols) {
        if (scripts.isEmpty()) {
            return 84.0F;
        }
        float[] colH = new float[cols];
        for (int i = 0; i < scripts.size(); i++) {
            int c = i % cols;
            if (colH[c] > 0.0F) {
                colH[c] += CARD_GAP;
            }
            colH[c] += cardFor(scripts.get(i)).height();
        }
        float max = 0.0F;
        for (int c = 0; c < cols; c++) {
            max = Math.max(max, colH[c]);
        }
        return max + 4.0F;
    }

    private void renderList(GuiGraphicsExtractor graphics, String query,
                            float bodyX, float bodyTop, float bodyW, float bodyH,
                            float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        ListLayout l = listLayout(bodyX, bodyTop, bodyW, bodyH);
        float surfaceAlpha = Math.max(0.48F, panelOpacity);

        // Name input (module card tone, no border)
        boolean nameFocus = focus == Focus.NEW_NAME;
        float nameHover = stepHover("list_name", hit(mouseX, mouseY, l.inputX, bodyTop, l.inputW, TOOLBAR_H), dt);
        withEntrance(graphics, l.inputX, bodyTop, l.inputW, TOOLBAR_H, 0, alpha -> {
            Color bg = controlBg(nameFocus ? 1.0F : nameHover * 0.7F, surfaceAlpha * alpha);
            Render2DUtils.drawRoundedRect(graphics, l.inputX, bodyTop, l.inputW, TOOLBAR_H, CONTROL_RADIUS, bg);

            String display = newScriptName.isEmpty() ? "Имя скрипта" : newScriptName;
            Color textClr = (newScriptName.isEmpty() ? TEXT_MUTED : TEXT_PRIMARY).multiplyAlpha(alpha);
            float ty = bodyTop + TOOLBAR_H * 0.5F;
            int nx0 = (int) Math.floor(l.inputX + 6.0F);
            int nx1 = (int) Math.ceil(l.inputX + l.inputW - 6.0F);
            if (nx1 > nx0) {
                graphics.enableScissor(nx0, (int) Math.floor(bodyTop), nx1, (int) Math.ceil(bodyTop + TOOLBAR_H));
                try {
                    Render2DUtils.text(Fonts.MEDIUM, display, l.inputX + 8.0F, ty, 6.9F)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(textClr)
                            .render(graphics);
                    if (nameFocus && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                        float cw = newScriptName.isEmpty() ? 0.0F : Fonts.MEDIUM.width(newScriptName, 6.9F);
                        Render2DUtils.drawRect(graphics, l.inputX + 8.5F + cw, ty - 4.0F, 0.75F, 8.0F,
                                accent.multiplyAlpha(alpha));
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
        });

        // Create button
        float createHover = stepHover("list_create", hit(mouseX, mouseY, l.createX, bodyTop, l.createW, TOOLBAR_H), dt);
        withEntrance(graphics, l.createX, bodyTop, l.createW, TOOLBAR_H, 1, alpha ->
                drawPrimaryButton(graphics, l.createX, bodyTop, l.createW, TOOLBAR_H, "Новый", accent, createHover, alpha, 6.8F));

        // Open scripts folder button
        float folderHover = stepHover("list_folder", hit(mouseX, mouseY, l.folderX, bodyTop, l.iconW, TOOLBAR_H), dt);
        withEntrance(graphics, l.folderX, bodyTop, l.iconW, TOOLBAR_H, 2, alpha ->
                drawIconButton(graphics, l.folderX, bodyTop, l.iconW, TOOLBAR_H, Fonts.ICONS, GuiIcons.FOLDER, folderHover, alpha));

        // Refresh button
        float refreshHover = stepHover("list_refresh", hit(mouseX, mouseY, l.refreshX, bodyTop, l.iconW, TOOLBAR_H), dt);
        withEntrance(graphics, l.refreshX, bodyTop, l.iconW, TOOLBAR_H, 3, alpha ->
                drawIconButton(graphics, l.refreshX, bodyTop, l.iconW, TOOLBAR_H, Fonts.ICONS2, GuiIcons.ICONS2_REFRESH, refreshHover, alpha));

        List<ScriptInfo> all = ScriptManager.listScripts();
        List<ScriptInfo> scripts = filterScripts(all, query);
        cards.keySet().removeIf(id -> ScriptManager.getScript(id) == null);

        int cols = bodyW >= 245.0F ? 2 : 1;
        float contentH = scriptsContentHeight(scripts, cols);
        float maxScroll = Math.max(0.0F, contentH - l.listH);

        listScrollTarget = Math.clamp(listScrollTarget, 0.0F, maxScroll);
        listScrollSmooth += (listScrollTarget - listScrollSmooth) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(listScrollTarget - listScrollSmooth) < 0.05F) {
            listScrollSmooth = listScrollTarget;
        }

        boolean insideList = mouseX >= bodyX && mouseX <= bodyX + bodyW
                && mouseY >= l.listTop && mouseY <= l.listTop + l.listH;
        float mx = insideList ? mouseX : -99999.0F;
        float my = insideList ? mouseY : -99999.0F;

        float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
        float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;

        int sx0 = (int) Math.floor(bodyX);
        int sy0 = (int) Math.floor(l.listTop - 2.0F);
        int sx1 = (int) Math.ceil(bodyX + bodyW);
        int sy1 = (int) Math.ceil(l.listTop + l.listH);
        if (sx1 <= sx0 || sy1 <= sy0) {
            return;
        }

        graphics.enableScissor(sx0, sy0, sx1, sy1);
        try {
            if (scripts.isEmpty()) {
                float emptyY = l.listTop + 8.0F;
                float emptyH = 72.0F;
                withEntrance(graphics, bodyX, emptyY, bodyW, emptyH, 4, alpha -> {
                    Render2DUtils.drawRoundedRect(graphics, bodyX, emptyY, bodyW, emptyH, CARD_RADIUS,
                            moduleCardBg(0.0F, surfaceAlpha * alpha));
                    Render2DUtils.text(Fonts.MEDIUM, query.isEmpty() ? "Нет Python-скриптов" : "Ничего не найдено",
                                    bodyX + bodyW * 0.5F, emptyY + 20.0F, 7.8F)
                            .centered()
                            .color(TEXT_PRIMARY.multiplyAlpha(alpha))
                            .render(graphics);
                    Render2DUtils.text(Fonts.MEDIUM, "Создайте новый скрипт или добавьте .py в папку",
                                    bodyX + bodyW * 0.5F, emptyY + 34.0F, 6.2F)
                            .centered()
                            .color(TEXT_MUTED.multiplyAlpha(alpha))
                            .render(graphics);
                    float btnW = 96.0F;
                    float btnH = 20.0F;
                    float btnX = bodyX + (bodyW - btnW) * 0.5F;
                    float btnY = emptyY + 44.0F;
                    float h = stepHover("empty_demo", hit(mouseX, mouseY, btnX, btnY, btnW, btnH), dt);
                    drawPrimaryButton(graphics, btnX, btnY, btnW, btnH, "Создать пример", accent, h, alpha, 6.6F);
                });
                return;
            }

            float[] colY = new float[cols];
            for (int c = 0; c < cols; c++) {
                colY[c] = l.listTop - listScrollSmooth;
            }

            for (int i = 0; i < scripts.size(); i++) {
                ScriptInfo info = scripts.get(i);
                ScriptCard card = cardFor(info);
                int c = i % cols;
                float cx = bodyX + c * (colW + COLUMN_GAP);
                float cy = colY[c];
                float ch = card.height();

                if (cy + ch >= l.listTop - 6.0F && cy <= l.listTop + l.listH + 6.0F) {
                    withEntrance(graphics, cx, cy, colW, ch, 4 + i, itemAlpha ->
                            card.render(graphics, info, cx, cy, colW, mx, my, itemAlpha, dt));
                }

                colY[c] += ch + CARD_GAP;
            }
        } finally {
            graphics.disableScissor();
        }

        if (maxScroll > 0.5F) {
            drawScrollbar(graphics, bodyX + bodyW - 2.0F, l.listTop + 2.0F, l.listH - 4.0F,
                    contentH, l.listH, listScrollSmooth, maxScroll);
        }
    }

    private record EditorLayout(float backX, float backW, float titleX, float titleMaxW,
                                float folderX, float pasteX, float pasteW,
                                float clearX, float clearW, float saveX, float saveW,
                                float runX, float runW,
                                float edX, float edY, float edW, float edH) {}

    private static EditorLayout editorLayout(float bodyX, float bodyTop, float bodyW, float bodyH) {
        float backW = 44.0F;
        float runW = 54.0F;
        float saveW = 50.0F;
        float clearW = 44.0F;
        float pasteW = 48.0F;
        float right = bodyX + bodyW;

        float runX = right - runW;
        float saveX = runX - GAP_SM - saveW;
        float clearX = saveX - GAP_SM - clearW;
        float pasteX = clearX - GAP_SM - pasteW;
        float folderX = pasteX - GAP_SM - ICON_BTN_W;

        float titleX = bodyX + backW + GAP_MD;
        float titleMaxW = Math.max(10.0F, folderX - titleX - GAP_SM);

        float edY = bodyTop + EDITOR_BTN_H + GAP_MD;
        float edH = Math.max(40.0F, bodyTop + bodyH - edY);

        return new EditorLayout(bodyX, backW, titleX, titleMaxW, folderX, pasteX, pasteW,
                clearX, clearW, saveX, saveW, runX, runW, bodyX, edY, bodyW, edH);
    }

    private void renderEditor(GuiGraphicsExtractor graphics, ScriptInfo info,
                              float bodyX, float bodyTop, float bodyW, float bodyH,
                              float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        EditorLayout e = editorLayout(bodyX, bodyTop, bodyW, bodyH);
        lastEditorX = e.edX;
        lastEditorY = e.edY;
        lastEditorW = e.edW;
        lastEditorH = e.edH;

        float surfaceAlpha = Math.max(0.55F, panelOpacity);

        float backHover = stepHover("ed_back", hit(mouseX, mouseY, e.backX, bodyTop, e.backW, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.backX, bodyTop, e.backW, EDITOR_BTN_H, 0, alpha ->
                drawNeutralButton(graphics, e.backX, bodyTop, e.backW, EDITOR_BTN_H, "Назад", backHover, alpha, 6.4F));

        withEntrance(graphics, e.titleX, bodyTop, e.titleMaxW, EDITOR_BTN_H, 1, alpha -> {
            int tx0 = (int) Math.floor(e.titleX);
            int tx1 = (int) Math.ceil(e.titleX + e.titleMaxW);
            if (tx1 > tx0) {
                graphics.enableScissor(tx0, (int) Math.floor(bodyTop), tx1, (int) Math.ceil(bodyTop + EDITOR_BTN_H));
                try {
                    Render2DUtils.text(Fonts.MEDIUM, info.fileName(), e.titleX, bodyTop + EDITOR_BTN_H * 0.5F, 7.0F)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(TEXT_PRIMARY.multiplyAlpha(alpha))
                            .render(graphics);
                } finally {
                    graphics.disableScissor();
                }
            }
        });

        float folderHover = stepHover("ed_folder", hit(mouseX, mouseY, e.folderX, bodyTop, ICON_BTN_W, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.folderX, bodyTop, ICON_BTN_W, EDITOR_BTN_H, 2, alpha ->
                drawIconButton(graphics, e.folderX, bodyTop, ICON_BTN_W, EDITOR_BTN_H, Fonts.ICONS, GuiIcons.FOLDER, folderHover, alpha));

        float pasteHover = stepHover("ed_paste", hit(mouseX, mouseY, e.pasteX, bodyTop, e.pasteW, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.pasteX, bodyTop, e.pasteW, EDITOR_BTN_H, 3, alpha ->
                drawNeutralButton(graphics, e.pasteX, bodyTop, e.pasteW, EDITOR_BTN_H, "Вставить", pasteHover, alpha, 6.3F));

        float clearHover = stepHover("ed_clear", hit(mouseX, mouseY, e.clearX, bodyTop, e.clearW, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.clearX, bodyTop, e.clearW, EDITOR_BTN_H, 4, alpha ->
                drawNeutralButton(graphics, e.clearX, bodyTop, e.clearW, EDITOR_BTN_H, "Очистить", clearHover, alpha, 6.2F));

        float saveHover = stepHover("ed_save", hit(mouseX, mouseY, e.saveX, bodyTop, e.saveW, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.saveX, bodyTop, e.saveW, EDITOR_BTN_H, 5, alpha ->
                drawNeutralButton(graphics, e.saveX, bodyTop, e.saveW, EDITOR_BTN_H, "Сохранить", saveHover, alpha, 6.2F));

        float runHover = stepHover("ed_run", hit(mouseX, mouseY, e.runX, bodyTop, e.runW, EDITOR_BTN_H), dt);
        withEntrance(graphics, e.runX, bodyTop, e.runW, EDITOR_BTN_H, 6, alpha ->
                drawPrimaryButton(graphics, e.runX, bodyTop, e.runW, EDITOR_BTN_H, "Запустить", accent, runHover, alpha, 6.3F));

        String[] lines = editorText.split("\n", -1);
        int digits = Math.max(2, String.valueOf(lines.length).length());
        float gutterW = digits * 4.2F + GUTTER_PAD * 2.0F + 4.0F;
        lastGutterW = gutterW;

        float contentH = lines.length * LINE_H + 8.0F;
        float maxScrollY = Math.max(0.0F, contentH - e.edH);
        editorScrollYTarget = Math.clamp(editorScrollYTarget, 0.0F, maxScrollY);
        editorScrollYSmooth += (editorScrollYTarget - editorScrollYSmooth) * Math.min(1.0F, dt * 18.0F);
        if (Math.abs(editorScrollYTarget - editorScrollYSmooth) < 0.05F) {
            editorScrollYSmooth = editorScrollYTarget;
        }

        float maxLineW = 0.0F;
        for (String line : lines) {
            float lw = Fonts.MEDIUM.width(line, CODE_FONT_SIZE);
            if (lw > maxLineW) {
                maxLineW = lw;
            }
        }
        float codeViewW = Math.max(20.0F, e.edW - gutterW - 12.0F);
        float maxScrollX = Math.max(0.0F, maxLineW + 16.0F - codeViewW);
        editorScrollXTarget = Math.clamp(editorScrollXTarget, 0.0F, maxScrollX);
        editorScrollXSmooth += (editorScrollXTarget - editorScrollXSmooth) * Math.min(1.0F, dt * 18.0F);
        if (Math.abs(editorScrollXTarget - editorScrollXSmooth) < 0.05F) {
            editorScrollXSmooth = editorScrollXTarget;
        }

        int[] caretLC = lineColOf(lines, caret);
        int selStart = hasSelection() ? Math.min(caret, selAnchor) : -1;
        int selEnd = hasSelection() ? Math.max(caret, selAnchor) : -1;

        withEntrance(graphics, e.edX, e.edY, e.edW, e.edH, 7, itemAlpha -> {
            Render2DUtils.drawRoundedRect(graphics, e.edX, e.edY, e.edW, e.edH, CARD_RADIUS,
                    moduleCardBg(1.0F, surfaceAlpha * itemAlpha));
            Render2DUtils.drawRoundedRect(graphics, e.edX, e.edY, gutterW, e.edH,
                    CARD_RADIUS, 0.0F, 0.0F, CARD_RADIUS, SURFACE_GUTTER.multiplyAlpha(itemAlpha));

            int ex0 = (int) Math.floor(e.edX + 1.0F);
            int ey0 = (int) Math.floor(e.edY + 2.0F);
            int ex1 = (int) Math.ceil(e.edX + e.edW - 2.0F);
            int ey1 = (int) Math.ceil(e.edY + e.edH - 2.0F);
            if (ex1 > ex0 && ey1 > ey0) {
                graphics.enableScissor(ex0, ey0, ex1, ey1);
                try {
                    int firstLine = Math.max(0, (int) Math.floor((editorScrollYSmooth - 4.0F) / LINE_H));
                    int lastLine = Math.min(lines.length - 1, (int) Math.ceil((editorScrollYSmooth + e.edH) / LINE_H));
                    float codeOriginX = e.edX + gutterW + 6.0F;

                    for (int i = firstLine; i <= lastLine; i++) {
                        float ly = e.edY + 4.0F + i * LINE_H - editorScrollYSmooth;
                        float cy = ly + LINE_H * 0.5F;
                        boolean isCaretLine = focus == Focus.EDITOR && i == caretLC[0];
                        if (isCaretLine) {
                            Render2DUtils.drawRect(graphics, e.edX + gutterW, ly, e.edW - gutterW, LINE_H,
                                    SURFACE_EDITOR_CARET_LINE.multiplyAlpha(itemAlpha));
                        }
                        Render2DUtils.text(Fonts.MEDIUM, String.valueOf(i + 1), e.edX + gutterW - GUTTER_PAD, cy, 5.9F)
                                .align(TextAlign.RIGHT)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color((isCaretLine ? TEXT_SECONDARY : TEXT_MUTED).multiplyAlpha(itemAlpha))
                                .render(graphics);
                    }

                    int cx0 = (int) Math.floor(e.edX + gutterW + 1.0F);
                    if (ex1 > cx0) {
                        graphics.enableScissor(cx0, ey0, ex1, ey1);
                        try {
                            int offset = 0;
                            for (int i = 0; i < firstLine; i++) {
                                offset += lines[i].length() + 1;
                            }
                            for (int i = firstLine; i <= lastLine; i++) {
                                String line = lines[i];
                                float ly = e.edY + 4.0F + i * LINE_H - editorScrollYSmooth;
                                float cy = ly + LINE_H * 0.5F;
                                float drawX = codeOriginX - editorScrollXSmooth;

                                int lineStart = offset;
                                int lineEnd = offset + line.length();

                                if (selStart >= 0 && selEnd > lineStart && selStart <= lineEnd) {
                                    int localS = Math.max(0, selStart - lineStart);
                                    int localE = Math.min(line.length(), selEnd - lineStart);
                                    float sx = drawX + Fonts.MEDIUM.width(line.substring(0, localS), CODE_FONT_SIZE);
                                    float sw = Fonts.MEDIUM.width(line.substring(localS, localE), CODE_FONT_SIZE);
                                    if (selEnd > lineEnd) {
                                        sw += 3.5F;
                                    }
                                    if (sw > 0.2F) {
                                        Render2DUtils.drawRect(graphics, sx, ly, sw, LINE_H,
                                                accent.multiplyAlpha(0.28F * itemAlpha));
                                    }
                                }

                                renderHighlightedLine(graphics, line, drawX, cy, itemAlpha);

                                if (focus == Focus.EDITOR && i == caretLC[0] && Math.sin(cursorTimer * 6.0F) > -0.15F) {
                                    int col = Math.clamp(caretLC[1], 0, line.length());
                                    float caretX = drawX + Fonts.MEDIUM.width(line.substring(0, col), CODE_FONT_SIZE);
                                    Render2DUtils.drawRect(graphics, caretX, ly + 1.0F, 0.85F, LINE_H - 2.0F,
                                            accent.multiplyAlpha(itemAlpha));
                                }

                                offset += line.length() + 1;
                            }
                        } finally {
                            graphics.disableScissor();
                        }
                    }
                } finally {
                    graphics.disableScissor();
                }
            }

            if (maxScrollY > 0.5F) {
                drawScrollbar(graphics, e.edX + e.edW - 2.4F, e.edY + 4.0F, e.edH - 8.0F,
                        contentH, e.edH, editorScrollYSmooth, maxScrollY, itemAlpha);
            }
        });
    }

    private void renderHighlightedLine(GuiGraphicsExtractor graphics, String line, float x, float centerY, float alpha) {
        if (line.isEmpty()) {
            return;
        }
        float penX = x;
        int n = line.length();
        int i = 0;
        while (i < n) {
            char ch = line.charAt(i);
            if (ch == '#') {
                Render2DUtils.text(Fonts.MEDIUM, line.substring(i), penX, centerY, CODE_FONT_SIZE)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(SYN_COMMENT.multiplyAlpha(alpha))
                        .render(graphics);
                return;
            }
            if (ch == '"' || ch == '\'') {
                int j = scanString(line, i + 1, ch);
                penX = drawToken(graphics, line.substring(i, j), penX, centerY, SYN_STRING.multiplyAlpha(alpha));
                i = j;
                continue;
            }
            if ((ch == 'f' || ch == 'F' || ch == 'r' || ch == 'R') && i + 1 < n
                    && (line.charAt(i + 1) == '"' || line.charAt(i + 1) == '\'')) {
                int j = scanString(line, i + 2, line.charAt(i + 1));
                penX = drawToken(graphics, line.substring(i, j), penX, centerY, SYN_STRING.multiplyAlpha(alpha));
                i = j;
                continue;
            }
            if (Character.isDigit(ch)) {
                int j = i + 1;
                while (j < n) {
                    char cj = line.charAt(j);
                    if (Character.isDigit(cj) || cj == '.' || cj == 'x' || cj == 'X'
                            || (cj >= 'a' && cj <= 'f') || (cj >= 'A' && cj <= 'F') || cj == '_') {
                        j++;
                    } else {
                        break;
                    }
                }
                penX = drawToken(graphics, line.substring(i, j), penX, centerY, SYN_NUMBER.multiplyAlpha(alpha));
                i = j;
                continue;
            }
            if (Character.isLetter(ch) || ch == '_') {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(line.charAt(j)) || line.charAt(j) == '_')) {
                    j++;
                }
                String tok = line.substring(i, j);
                Color clr = PY_KEYWORDS.contains(tok)
                        ? SYN_KEYWORD
                        : (PY_API.contains(tok) ? SYN_API : SYN_DEFAULT);
                penX = drawToken(graphics, tok, penX, centerY, clr.multiplyAlpha(alpha));
                i = j;
                continue;
            }
            int j = i + 1;
            while (j < n) {
                char cj = line.charAt(j);
                if (cj == '#' || cj == '"' || cj == '\'' || Character.isLetterOrDigit(cj) || cj == '_') {
                    break;
                }
                j++;
            }
            penX = drawToken(graphics, line.substring(i, j), penX, centerY, SYN_DEFAULT.multiplyAlpha(alpha));
            i = j;
        }
    }

    private static int scanString(String line, int start, char quote) {
        int n = line.length();
        int j = start;
        while (j < n) {
            char cj = line.charAt(j);
            if (cj == '\\' && j + 1 < n) {
                j += 2;
                continue;
            }
            j++;
            if (cj == quote) {
                break;
            }
        }
        return j;
    }

    private static float drawToken(GuiGraphicsExtractor graphics, String tok, float x, float cy, Color color) {
        Render2DUtils.text(Fonts.MEDIUM, tok, x, cy, CODE_FONT_SIZE)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color)
                .render(graphics);
        return x + Fonts.MEDIUM.width(tok, CODE_FONT_SIZE);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, String query,
                                float bodyX, float bodyTop, float bodyW, float bodyH) {
        if (editingScriptId != null) {
            return mouseClickedEditor(mouseX, mouseY, button, bodyX, bodyTop, bodyW, bodyH);
        }
        return mouseClickedList(mouseX, mouseY, button, query, bodyX, bodyTop, bodyW, bodyH);
    }

    private boolean mouseClickedList(double mouseX, double mouseY, int button, String query,
                                     float bodyX, float bodyTop, float bodyW, float bodyH) {
        ListLayout l = listLayout(bodyX, bodyTop, bodyW, bodyH);

        if (hit(mouseX, mouseY, l.inputX, bodyTop, l.inputW, TOOLBAR_H)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                focus = Focus.NEW_NAME;
                cursorTimer = 0.0F;
                GuiSounds.focus();
            } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                newScriptName = "";
                GuiSounds.delete();
            }
            return true;
        }
        focus = Focus.NONE;

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (hit(mouseX, mouseY, l.createX, bodyTop, l.createW, TOOLBAR_H)) {
                ScriptInfo created = ScriptManager.createScript(newScriptName, ScriptManager.TEMPLATE_SCRIPT_CODE);
                if (created != null) {
                    newScriptName = "";
                    openEditor(created);
                    flash("Создан " + created.fileName(), STATUS_OK);
                }
                return true;
            }
            if (hit(mouseX, mouseY, l.folderX, bodyTop, l.iconW, TOOLBAR_H)) {
                openFolder();
                return true;
            }
            if (hit(mouseX, mouseY, l.refreshX, bodyTop, l.iconW, TOOLBAR_H)) {
                ScriptManager.rescan();
                if (!ScriptManager.isPythonReady()) {
                    ScriptManager.retryRuntime();
                } else {
                    ScriptManager.inspectUnloadedIfNeeded();
                }
                flash("Список обновлён", STATUS_OK);
                GuiSounds.action();
                return true;
            }
        }

        List<ScriptInfo> scripts = filterScripts(ScriptManager.listScripts(), query);
        if (scripts.isEmpty()) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                float emptyY = l.listTop + 8.0F;
                float btnW = 96.0F;
                float btnH = 20.0F;
                float btnX = bodyX + (bodyW - btnW) * 0.5F;
                float btnY = emptyY + 44.0F;
                if (hit(mouseX, mouseY, btnX, btnY, btnW, btnH)) {
                    ScriptInfo created = ScriptManager.createScript("demo_render", ScriptManager.DEMO_SCRIPT_CODE);
                    if (created != null) {
                        ScriptManager.inspectUnloadedIfNeeded();
                        flash("Создан demo_render.py", STATUS_OK);
                        GuiSounds.action();
                    }
                }
            }
            return true;
        }

        if (mouseY >= l.listTop && mouseY <= l.listTop + l.listH) {
            for (int i = 0; i < scripts.size(); i++) {
                ScriptInfo info = scripts.get(i);
                if (cardFor(info).mouseClicked(info, mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        return true;
    }

    private boolean mouseClickedEditor(double mouseX, double mouseY, int button,
                                       float bodyX, float bodyTop, float bodyW, float bodyH) {
        ScriptInfo info = editingScriptId != null ? ScriptManager.getScript(editingScriptId) : null;
        if (info == null) {
            closeEditor();
            return true;
        }
        EditorLayout e = editorLayout(bodyX, bodyTop, bodyW, bodyH);

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (hit(mouseX, mouseY, e.backX, bodyTop, e.backW, EDITOR_BTN_H)) {
                closeEditor();
                return true;
            }
            if (hit(mouseX, mouseY, e.folderX, bodyTop, ICON_BTN_W, EDITOR_BTN_H)) {
                openFolder();
                return true;
            }
            if (hit(mouseX, mouseY, e.runX, bodyTop, e.runW, EDITOR_BTN_H)) {
                saveCurrent(true);
                return true;
            }
            if (hit(mouseX, mouseY, e.saveX, bodyTop, e.saveW, EDITOR_BTN_H)) {
                saveCurrent(false);
                return true;
            }
            if (hit(mouseX, mouseY, e.clearX, bodyTop, e.clearW, EDITOR_BTN_H)) {
                editorText = "";
                caret = 0;
                selAnchor = -1;
                editorScrollYTarget = 0.0F;
                editorScrollXTarget = 0.0F;
                focus = Focus.EDITOR;
                flash("Редактор очищен", TEXT_MUTED);
                GuiSounds.delete();
                return true;
            }
            if (hit(mouseX, mouseY, e.pasteX, bodyTop, e.pasteW, EDITOR_BTN_H)) {
                String clip = normalizeText(getClipboard());
                if (clip.isEmpty()) {
                    flash("Буфер обмена пуст", STATUS_WAIT);
                    GuiSounds.delete();
                } else {
                    editorText = clip;
                    caret = editorText.length();
                    selAnchor = -1;
                    editorScrollYTarget = 0.0F;
                    editorScrollXTarget = 0.0F;
                    focus = Focus.EDITOR;
                    flash("Вставлено строк: " + editorText.split("\n", -1).length, STATUS_OK);
                    GuiSounds.action();
                }
                return true;
            }
        }

        if (hit(mouseX, mouseY, e.edX, e.edY, e.edW, e.edH)) {
            focus = Focus.EDITOR;
            cursorTimer = 0.0F;
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                int idx = indexAtPoint(mouseX, mouseY);
                if (isShiftDown()) {
                    if (selAnchor < 0) {
                        selAnchor = caret;
                    }
                    caret = idx;
                } else {
                    caret = idx;
                    selAnchor = idx;
                    draggingSelection = true;
                }
            }
            return true;
        }
        focus = Focus.NONE;
        return true;
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (draggingSelection && editingScriptId != null && focus == Focus.EDITOR) {
            caret = indexAtPoint(mouseX, mouseY);
            ensureCaretVisible();
            return;
        }
        if (editingScriptId == null) {
            for (ScriptCard card : cards.values()) {
                card.mouseDragged(mouseX, mouseY);
            }
        }
    }

    public boolean mouseScrolled(double scrollY, String query, float bodyH) {
        if (editingScriptId != null) {
            if (isShiftDown()) {
                editorScrollXTarget = Math.max(0.0F, editorScrollXTarget - (float) scrollY * 24.0F);
            } else {
                String[] lines = editorText.split("\n", -1);
                float contentH = lines.length * LINE_H + 8.0F;
                float maxScrollY = Math.max(0.0F, contentH - lastEditorH);
                editorScrollYTarget = Math.clamp(editorScrollYTarget - (float) scrollY * (LINE_H * 3.0F), 0.0F, maxScrollY);
            }
            return true;
        }
        List<ScriptInfo> scripts = filterScripts(ScriptManager.listScripts(), query);
        float listTopOffset = TOOLBAR_H + GAP_MD;
        float listH = Math.max(24.0F, bodyH - listTopOffset);
        int cols = 2;
        float contentH = scriptsContentHeight(scripts, cols);
        float maxScroll = Math.max(0.0F, contentH - listH);
        if (maxScroll > 0.0F) {
            listScrollTarget = Math.clamp(listScrollTarget - (float) scrollY * 18.0F, 0.0F, maxScroll);
        }
        return true;
    }

    public boolean handleCharTyped(String ch) {
        if (ch == null || ch.isEmpty()) {
            return false;
        }
        if (isCtrlDown()) {
            return focus != Focus.NONE;
        }
        if (focus == Focus.NEW_NAME) {
            String clean = ScriptManager.sanitizeId(ch);
            if (!clean.isEmpty() && newScriptName.length() < 28) {
                newScriptName += clean;
            }
            return true;
        }
        if (focus == Focus.EDITOR && editingScriptId != null) {
            insertText(ch);
            return true;
        }
        return false;
    }

    public boolean handleKeyPressed(int keyCode) {
        if (focus == Focus.NEW_NAME) {
            if (keyCode == InputConstants.KEY_BACKSPACE) {
                if (!newScriptName.isEmpty()) {
                    newScriptName = newScriptName.substring(0, newScriptName.length() - 1);
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                focus = Focus.NONE;
                return true;
            }
            if (keyCode == InputConstants.KEY_RETURN) {
                ScriptInfo created = ScriptManager.createScript(newScriptName, ScriptManager.TEMPLATE_SCRIPT_CODE);
                if (created != null) {
                    newScriptName = "";
                    openEditor(created);
                }
                return true;
            }
            if (isCtrlDown() && keyCode == InputConstants.KEY_V) {
                String clean = ScriptManager.sanitizeId(getClipboard());
                if (!clean.isEmpty()) {
                    newScriptName = (newScriptName + clean).substring(0, Math.min(28, newScriptName.length() + clean.length()));
                }
                return true;
            }
            return true;
        }

        if (editingScriptId != null && focus == Focus.EDITOR) {
            boolean ctrl = isCtrlDown();
            boolean shift = isShiftDown();
            cursorTimer = 0.0F;

            if (ctrl) {
                switch (keyCode) {
                    case InputConstants.KEY_V -> {
                        String clip = normalizeText(getClipboard());
                        if (!clip.isEmpty()) {
                            insertText(clip);
                            flash("Вставлено из буфера", STATUS_OK);
                        }
                        return true;
                    }
                    case InputConstants.KEY_C -> {
                        setClipboard(hasSelection() ? selectedText() : editorText);
                        flash("Скопировано", TEXT_SECONDARY);
                        return true;
                    }
                    case InputConstants.KEY_X -> {
                        if (hasSelection()) {
                            setClipboard(selectedText());
                            deleteSelection();
                            ensureCaretVisible();
                            flash("Вырезано", TEXT_SECONDARY);
                        }
                        return true;
                    }
                    case InputConstants.KEY_A -> {
                        selAnchor = 0;
                        caret = editorText.length();
                        return true;
                    }
                    case InputConstants.KEY_S -> {
                        saveCurrent(true);
                        return true;
                    }
                    default -> {
                        return true;
                    }
                }
            }

            switch (keyCode) {
                case InputConstants.KEY_ESCAPE -> {
                    focus = Focus.NONE;
                    return true;
                }
                case InputConstants.KEY_BACKSPACE -> {
                    if (hasSelection()) {
                        deleteSelection();
                    } else if (caret > 0) {
                        editorText = editorText.substring(0, caret - 1) + editorText.substring(caret);
                        caret--;
                    }
                    ensureCaretVisible();
                    return true;
                }
                case InputConstants.KEY_DELETE -> {
                    if (hasSelection()) {
                        deleteSelection();
                    } else if (caret < editorText.length()) {
                        editorText = editorText.substring(0, caret) + editorText.substring(caret + 1);
                    }
                    ensureCaretVisible();
                    return true;
                }
                case InputConstants.KEY_RETURN -> {
                    insertText("\n" + computeNewLineIndent());
                    return true;
                }
                case InputConstants.KEY_TAB -> {
                    insertText("    ");
                    return true;
                }
                case InputConstants.KEY_LEFT -> {
                    moveCaretHorizontal(-1, shift);
                    return true;
                }
                case InputConstants.KEY_RIGHT -> {
                    moveCaretHorizontal(1, shift);
                    return true;
                }
                case InputConstants.KEY_UP -> {
                    moveCaretVertical(-1, shift);
                    return true;
                }
                case InputConstants.KEY_DOWN -> {
                    moveCaretVertical(1, shift);
                    return true;
                }
                case InputConstants.KEY_HOME -> {
                    moveCaretHomeEnd(true, shift);
                    return true;
                }
                case InputConstants.KEY_END -> {
                    moveCaretHomeEnd(false, shift);
                    return true;
                }
                case InputConstants.KEY_PAGEUP -> {
                    moveCaretVertical(-8, shift);
                    return true;
                }
                case InputConstants.KEY_PAGEDOWN -> {
                    moveCaretVertical(8, shift);
                    return true;
                }
                default -> {
                    return true;
                }
            }
        }

        if (editingScriptId != null && keyCode == InputConstants.KEY_ESCAPE) {
            closeEditor();
            return true;
        }
        return false;
    }

    private void saveCurrent(boolean runAfterSave) {
        if (editingScriptId == null) {
            return;
        }
        boolean ok = ScriptManager.saveScript(editingScriptId, editorText, runAfterSave);
        ScriptInfo info = ScriptManager.getScript(editingScriptId);
        if (!ok || (info != null && info.error() != null)) {
            flash(info != null && info.error() != null ? "Ошибка Python" : "Ошибка сохранения", STATUS_ERR);
            GuiSounds.delete();
        } else {
            flash(runAfterSave ? "Сохранено и запущено" : "Сохранено", STATUS_OK);
            GuiSounds.action();
        }
    }

    private String computeNewLineIndent() {
        String[] lines = editorText.split("\n", -1);
        int[] lc = lineColOf(lines, caret);
        String curLine = lines[lc[0]];
        String before = curLine.substring(0, Math.min(lc[1], curLine.length()));
        StringBuilder indent = new StringBuilder();
        for (int i = 0; i < before.length(); i++) {
            if (before.charAt(i) == ' ') {
                indent.append(' ');
            } else {
                break;
            }
        }
        if (before.stripTrailing().endsWith(":")) {
            indent.append("    ");
        }
        return indent.toString();
    }

    private void insertText(String text) {
        if (hasSelection()) {
            deleteSelection();
        }
        int pos = Math.clamp(caret, 0, editorText.length());
        editorText = editorText.substring(0, pos) + text + editorText.substring(pos);
        caret = pos + text.length();
        selAnchor = -1;
        ensureCaretVisible();
    }

    private boolean hasSelection() {
        return selAnchor >= 0 && selAnchor != caret;
    }

    private String selectedText() {
        int s = Math.clamp(Math.min(caret, selAnchor), 0, editorText.length());
        int e = Math.clamp(Math.max(caret, selAnchor), 0, editorText.length());
        return editorText.substring(s, e);
    }

    private void deleteSelection() {
        if (!hasSelection()) {
            return;
        }
        int s = Math.clamp(Math.min(caret, selAnchor), 0, editorText.length());
        int e = Math.clamp(Math.max(caret, selAnchor), 0, editorText.length());
        editorText = editorText.substring(0, s) + editorText.substring(e);
        caret = s;
        selAnchor = -1;
    }

    private void moveCaretHorizontal(int delta, boolean shift) {
        if (!shift && hasSelection()) {
            caret = delta < 0 ? Math.min(caret, selAnchor) : Math.max(caret, selAnchor);
            selAnchor = -1;
        } else {
            if (shift && selAnchor < 0) {
                selAnchor = caret;
            } else if (!shift) {
                selAnchor = -1;
            }
            caret = Math.clamp(caret + delta, 0, editorText.length());
        }
        ensureCaretVisible();
    }

    private void moveCaretVertical(int lineDelta, boolean shift) {
        String[] lines = editorText.split("\n", -1);
        int[] lc = lineColOf(lines, caret);
        int nextLine = Math.clamp(lc[0] + lineDelta, 0, lines.length - 1);
        int nextCol = Math.min(lc[1], lines[nextLine].length());
        if (shift && selAnchor < 0) {
            selAnchor = caret;
        } else if (!shift) {
            selAnchor = -1;
        }
        caret = indexOfLineCol(lines, nextLine, nextCol);
        ensureCaretVisible();
    }

    private void moveCaretHomeEnd(boolean home, boolean shift) {
        String[] lines = editorText.split("\n", -1);
        int[] lc = lineColOf(lines, caret);
        int targetCol = home ? 0 : lines[lc[0]].length();
        if (shift && selAnchor < 0) {
            selAnchor = caret;
        } else if (!shift) {
            selAnchor = -1;
        }
        caret = indexOfLineCol(lines, lc[0], targetCol);
        ensureCaretVisible();
    }

    private void ensureCaretVisible() {
        String[] lines = editorText.split("\n", -1);
        int[] lc = lineColOf(lines, caret);
        float caretY = 4.0F + lc[0] * LINE_H;
        float visibleH = Math.max(LINE_H, lastEditorH - 6.0F);
        if (caretY < editorScrollYTarget) {
            editorScrollYTarget = Math.max(0.0F, caretY - 4.0F);
        } else if (caretY + LINE_H > editorScrollYTarget + visibleH) {
            editorScrollYTarget = caretY + LINE_H - visibleH + 4.0F;
        }
        String line = lines[lc[0]];
        float caretX = Fonts.MEDIUM.width(line.substring(0, Math.min(lc[1], line.length())), CODE_FONT_SIZE);
        float visibleW = Math.max(20.0F, lastEditorW - lastGutterW - 14.0F);
        if (caretX < editorScrollXTarget) {
            editorScrollXTarget = Math.max(0.0F, caretX - 8.0F);
        } else if (caretX > editorScrollXTarget + visibleW) {
            editorScrollXTarget = caretX - visibleW + 10.0F;
        }
    }

    private int indexAtPoint(double mouseX, double mouseY) {
        String[] lines = editorText.split("\n", -1);
        int lineIdx = Math.clamp((int) Math.floor((mouseY - lastEditorY - 4.0F + editorScrollYSmooth) / LINE_H), 0, lines.length - 1);
        String line = lines[lineIdx];
        float relX = (float) mouseX - (lastEditorX + lastGutterW + 6.0F) + editorScrollXSmooth;
        if (relX <= 0.0F) {
            return indexOfLineCol(lines, lineIdx, 0);
        }
        int bestCol = line.length();
        float prevW = 0.0F;
        for (int c = 1; c <= line.length(); c++) {
            float w = Fonts.MEDIUM.width(line.substring(0, c), CODE_FONT_SIZE);
            if (relX < (prevW + w) * 0.5F) {
                bestCol = c - 1;
                break;
            }
            prevW = w;
        }
        return indexOfLineCol(lines, lineIdx, bestCol);
    }

    private static int[] lineColOf(String[] lines, int index) {
        int clamped = Math.max(0, index);
        int offset = 0;
        for (int i = 0; i < lines.length; i++) {
            int len = lines[i].length();
            if (clamped <= offset + len) {
                return new int[]{i, clamped - offset};
            }
            offset += len + 1;
        }
        int last = lines.length - 1;
        return new int[]{last, lines[last].length()};
    }

    private static int indexOfLineCol(String[] lines, int line, int col) {
        int idx = 0;
        for (int i = 0; i < line && i < lines.length; i++) {
            idx += lines[i].length() + 1;
        }
        return idx + Math.clamp(col, 0, lines[Math.clamp(line, 0, lines.length - 1)].length());
    }

    private static List<ScriptInfo> filterScripts(List<ScriptInfo> all, String query) {
        if (query == null || query.isBlank()) {
            return all;
        }
        String q = query.toLowerCase(Locale.ROOT);
        List<ScriptInfo> result = new ArrayList<>();
        for (ScriptInfo s : all) {
            if (s.name().toLowerCase(Locale.ROOT).contains(q)
                    || s.fileName().toLowerCase(Locale.ROOT).contains(q)
                    || s.description().toLowerCase(Locale.ROOT).contains(q)) {
                result.add(s);
            }
        }
        return result;
    }

    private static void drawNeutralButton(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                          String label, float hover, float alpha, float fontSize) {
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, CONTROL_RADIUS, controlBg(hover, alpha));
        Render2DUtils.text(Fonts.MEDIUM, label, x + w * 0.5F, y + h * 0.5F, fontSize)
                .centered()
                .color(TEXT_SECONDARY.lerp(TEXT_PRIMARY, hover).multiplyAlpha(alpha))
                .render(graphics);
    }

    private static void drawPrimaryButton(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                          String label, Color accent, float hover, float alpha, float fontSize) {
        Color bg = accent.lerp(accent.brighter(0.14F), hover).multiplyAlpha((0.86F + 0.14F * hover) * alpha);
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, CONTROL_RADIUS, bg);
        Render2DUtils.text(Fonts.MEDIUM, label, x + w * 0.5F, y + h * 0.5F, fontSize)
                .centered()
                .color(Color.WHITE.multiplyAlpha(alpha))
                .render(graphics);
    }

    private static void drawIconButton(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                       com.ion.redux.client.render.text.font.MsdfFont font, String icon,
                                       float hover, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, CONTROL_RADIUS, controlBg(hover, alpha));
        GuiIcons.drawIcon(graphics, font, icon, x + w * 0.5F, y + h * 0.5F, ICON_SIZE,
                TEXT_SECONDARY.lerp(TEXT_PRIMARY, hover).multiplyAlpha(alpha));
    }

    private static void drawToggle(GuiGraphicsExtractor graphics, float x, float y,
                                   float anim, float alpha) {
        float t = Math.clamp(anim, 0.0F, 1.0F);
        float masterAlpha = GuiTheme.MODULE_OPACITY * alpha;
        float swAlpha = GuiTheme.SWITCH_OPACITY * masterAlpha;
        Color track = GuiTheme.SWITCH_OFF_COLOR.lerp(GuiTheme.switchOnColor(), t).multiplyAlpha(swAlpha);
        Render2DUtils.drawRoundedRect(graphics, x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT * 0.5F, track);

        float knobMargin = (SWITCH_HEIGHT - KNOB_HEIGHT) * 0.5F;
        float knobTravel = SWITCH_WIDTH - knobMargin * 2.0F - KNOB_WIDTH;
        float knobX = x + knobMargin + knobTravel * t;
        float knobY = y + knobMargin;
        float kbAlpha = GuiTheme.KNOB_OPACITY * masterAlpha;
        Color knob = GuiTheme.KNOB_OFF_COLOR.lerp(GuiTheme.KNOB_ON_COLOR, t).multiplyAlpha(kbAlpha);
        Render2DUtils.drawRoundedRect(graphics, knobX, knobY, KNOB_WIDTH, KNOB_HEIGHT, KNOB_HEIGHT * 0.5F, knob);
    }

    private static void drawScrollbar(GuiGraphicsExtractor graphics, float barX, float trackTop, float trackHeight,
                                      float contentH, float visibleH, float scroll, float maxScroll) {
        drawScrollbar(graphics, barX, trackTop, trackHeight, contentH, visibleH, scroll, maxScroll, 1.0F);
    }

    private static void drawScrollbar(GuiGraphicsExtractor graphics, float barX, float trackTop, float trackHeight,
                                      float contentH, float visibleH, float scroll, float maxScroll, float alpha) {
        if (trackHeight <= 4.0F || maxScroll <= 0.0F) {
            return;
        }
        float barAlpha = GuiTheme.SCROLLBAR_OPACITY * alpha;
        if (barAlpha <= 0.01F) {
            return;
        }
        float thumbH = Math.max(12.0F, trackHeight * (visibleH / Math.max(visibleH, contentH)));
        float thumbY = trackTop + (trackHeight - thumbH) * (scroll / maxScroll);
        Render2DUtils.drawRoundedRect(graphics, barX, thumbY, 1.6F, thumbH, 0.8F,
                GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(barAlpha));
    }

    private static boolean hit(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static boolean isCtrlDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
    }

    private static boolean isShiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }
}
