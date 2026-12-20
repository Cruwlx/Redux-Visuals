package com.ion.redux.client.clickgui;

import com.ion.redux.client.clickgui.settings.ColorSettingComponent;
import com.ion.redux.client.clickgui.settings.ModeSettingComponent;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.display.AppleStyle;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.glass.LiquidGlass;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

public final class CsGuiWindow {
    public static final float DEFAULT_WIDTH = 480.0F;
    public static final float DEFAULT_HEIGHT = 300.0F;

    private static final float WINDOW_RADIUS = 10.0F;
    private static final float TOP_BAR_HEIGHT = 38.0F;
    private static final float HEADER_CLIP_TOP_OFFSET = 30.0F;
    private static final float OUTER_PAD = 8.0F;
    private static final float COLUMN_GAP = 8.0F;
    private static final float CARD_GAP = 6.0F;

    private static final float SEARCH_WIDTH = 124.0F;
    private static final float SEARCH_HEIGHT = 22.0F;
    private static final float SEARCH_FONT_SIZE = 7.5F;

    private static final float SIDEBAR_HEADER_HEIGHT = TOP_BAR_HEIGHT;
    private static final float SIDEBAR_TOP_PAD = SIDEBAR_HEADER_HEIGHT + 2.0F;
    private static final float SECTION_LABEL_HEIGHT = 14.0F;
    private static final float SECTION_GAP = 10.0F;
    private static final float TAB_HEIGHT = 18.0F;
    private static final float TAB_GAP = 2.0F;
    private static final float TAB_PAD_X = 8.0F;
    private static final float TAB_ICON_SIZE = 7.8F;
    private static final float USER_CARD_HEIGHT = 28.0F;
    private static final float USER_CARD_GAP = 6.0F;

    private static final float MIN_WIDTH = 320.0F;
    private static final float MIN_HEIGHT = 200.0F;
    private static final float MAX_WIDTH = 860.0F;
    private static final float MAX_HEIGHT = 560.0F;
    private static final float CORNER_GRAB_OUTER = 5.0F;
    private static final float CORNER_GRAB_INNER = 14.0F;
    private static final float CORNER_BORDER_SPAN = 16.0F;
    private static final float CORNER_BORDER_THICKNESS = 1.5F;

    private static final float RESET_BTN_WIDTH = 46.0F;
    private static final float RESET_BTN_HEIGHT = 14.0F;
    private static final float RESET_BTN_GAP = 6.0F;

    private static final float STAGGER_DELAY = 0.036F;
    private static final float ITEM_ANIM_DURATION = 0.28F;
    private static final float TITLE_ANIM_DURATION = 0.26F;
    private static final float CHAR_ANIM_IN_DURATION = 0.22F;
    private static final float CHAR_ANIM_OUT_DURATION = 0.18F;

    private static final Color BLUR_TINT = Color.rgba(14, 16, 24, 140);
    private static final Color SIDEBAR_BG = Color.rgba(255, 255, 255, 16);
    private static final Color SHADOW = Color.rgba(0, 0, 0, 125);
    private static final Color TITLE_COLOR = Color.rgb(245, 247, 252);
    private static final Color SECTION_COLOR = Color.rgb(122, 128, 138);
    private static final Color TAB_ACTIVE_PILL = Color.rgba(255, 255, 255, 6);
    private static final Color TAB_HOVER_PILL = Color.rgba(255, 255, 255, 4);
    private static final Color TAB_ICON_OFF = Color.rgb(132, 138, 150);
    private static final Color TAB_TEXT_OFF = Color.rgb(156, 162, 174);
    private static final Color TAB_TEXT_ON = Color.rgb(245, 247, 252);
    private static final Color MUTED_COLOR = Color.rgb(148, 156, 170);
    private static final Color SEARCH_BG = Color.rgba(255, 255, 255, 14);
    private static final Color SEARCH_BG_FOCUS = Color.rgba(255, 255, 255, 22);
    private static final Color CARD_BG = Color.rgba(22, 24, 32, 135);
    private static final Color CARD_HOVER_BG = Color.rgba(255, 255, 255, 22);
    private static final Color DEFAULT_ACCENT = Color.rgb(52, 199, 89);
    private static final Color SCROLLBAR_COLOR = Color.rgba(255, 255, 255, 70);

    private enum SidebarSection {
        MAIN("Main"),
        OTHER("Client");

        final String title;

        SidebarSection(String title) {
            this.title = title;
        }
    }

    private enum SidebarTab {
        EFFECTS(SidebarSection.MAIN, "Effects", "Визуальные эффекты мира", GuiIcons.SPARKLES, Category.EFFECTS),
        DISPLAY(SidebarSection.MAIN, "Display", "Элементы интерфейса", GuiIcons.EYE, Category.DISPLAY),
        OTHER(SidebarSection.MAIN, "Other", "Полезные разрешённые функции", GuiIcons.CUBE, Category.OTHER),
        CONFIG(SidebarSection.OTHER, "Config", "Профили и автосохранение", GuiIcons.FOLDER, null),
        BINDS(SidebarSection.OTHER, "Binds", "Привязка клавиш", GuiIcons.KEYBOARD, null),
        THEMES(SidebarSection.OTHER, "Themes", "Цветовой акцент интерфейса", GuiIcons.PALETTE, null);

        final SidebarSection section;
        final String title;
        final String subtitle;
        final String icon;
        final @Nullable Category category;

        SidebarTab(SidebarSection section, String title, String subtitle, String icon, @Nullable Category category) {
            this.section = section;
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.category = category;
        }
    }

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

    private enum InputTarget {
        NONE,
        SEARCH,
        CONFIG_NAME
    }

    private final Map<Category, List<ModuleComponent>> byCategory = new EnumMap<>(Category.class);
    private final List<ModuleComponent> allModuleComponents = new ArrayList<>();
    private final List<AnimatedChar> searchChars = new ArrayList<>();
    private final List<AnimatedChar> configNameChars = new ArrayList<>();
    private final float[] tabHover = new float[SidebarTab.values().length];
    private final float[] themeSelectProgress = new float[GuiTheme.PRESETS.size()];
    private final ModeSetting themeColorModeSetting = new ModeSetting(
            "Режим цвета",
            GuiTheme.isTwoColorMode() ? "Два цвета" : "Один цвет",
            List.of("Два цвета", "Один цвет")
    );
    private final ModeSettingComponent themeColorModeComponent = new ModeSettingComponent(themeColorModeSetting);
    private final ColorSetting customThemeSetting = new ColorSetting("Свой акцент", GuiTheme.accentColor())
            .setThemeModeAllowed(false);
    private final ColorSettingComponent customThemeComponent = new ColorSettingComponent(customThemeSetting);
    private final ColorSetting customSecondarySetting = new ColorSetting("Второй цвет", GuiTheme.targetSwitchOnColor())
            .setThemeModeAllowed(false);
    private final ColorSettingComponent customSecondaryComponent = new ColorSettingComponent(customSecondarySetting);

    private SidebarTab activeTab = SidebarTab.EFFECTS;
    private @Nullable String prevTitle;
    private @Nullable String prevSubtitle;
    private float titleAnimProgress = 1.0F;
    private @Nullable Module listeningBindModule;

    private InputTarget inputTarget = InputTarget.NONE;
    private float searchFocusProgress;
    private float placeholderAlpha = 1.0F;
    private float configInputFocusProgress;
    private float configPlaceholderAlpha = 1.0F;

    private float x;
    private float y;
    private float targetX;
    private float targetY;
    private float curWidth = DEFAULT_WIDTH;
    private float curHeight = DEFAULT_HEIGHT;
    private float targetWidth = DEFAULT_WIDTH;
    private float targetHeight = DEFAULT_HEIGHT;
    private boolean dragging;
    private float dragOffsetX;
    private float dragOffsetY;

    private boolean resizingCorner;
    private boolean hoveringResizeCorner;
    private float resizeCornerHover;
    private float resizeStartMouseX;
    private float resizeStartMouseY;
    private float resizeStartW;
    private float resizeStartH;

    private float resetReveal;
    private float resetHover;

    private float indicatorY;
    private boolean indicatorInitialized;
    private float tabAnimTime;
    private float cursorTimer;

    private float targetScroll;
    private float smoothScroll;
    private float targetSidebarScroll;
    private float smoothSidebarScroll;

    private boolean suppressHover;
    private boolean seedHoverState = true;
    private @Nullable Module lastHoveredModule;
    private @Nullable SidebarTab lastHoveredTab;
    private @Nullable Module lastHoveredBind;
    private int lastHoveredThemeIdx = -1;
    private boolean lastHoveredReset;

    public CsGuiWindow() {
        for (Category category : Category.values()) {
            List<ModuleComponent> list = new ArrayList<>();
            for (Module module : ModuleRegister.getByCategory(category)) {
                ModuleComponent comp = new ModuleComponent(module);
                list.add(comp);
                allModuleComponents.add(comp);
            }
            byCategory.put(category, list);
        }
        int initialAccent = GuiTheme.targetAccentColor().argb();
        for (int i = 0; i < GuiTheme.PRESETS.size(); i++) {
            if (GuiTheme.PRESETS.get(i).accent().argb() == initialAccent) {
                themeSelectProgress[i] = 1.0F;
            }
        }
    }

    public float width() {
        return curWidth;
    }

    public float height() {
        return curHeight;
    }

    public void setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        this.targetX = x;
        this.targetY = y;
    }

    public void setSuppressHover(boolean suppressHover) {
        this.suppressHover = suppressHover;
    }

    public void onOpen() {
        this.tabAnimTime = 0.0F;
        this.listeningBindModule = null;
        this.inputTarget = InputTarget.NONE;
        this.dragging = false;
        this.resizingCorner = false;
        this.hoveringResizeCorner = false;
        this.resizeCornerHover = 0.0F;
        this.resetReveal = 0.0F;
        this.resetHover = 0.0F;
        this.curWidth = this.targetWidth;
        this.curHeight = this.targetHeight;
        resetHoverTracking();
    }

    private void resetHoverTracking() {
        this.seedHoverState = true;
        this.lastHoveredModule = null;
        this.lastHoveredTab = null;
        this.lastHoveredBind = null;
        this.lastHoveredThemeIdx = -1;
        this.lastHoveredReset = false;
    }

    public boolean isSearchFocused() {
        return inputTarget != InputTarget.NONE;
    }

    public boolean handleCharTyped(String ch) {
        if (inputTarget == InputTarget.NONE || ch == null || ch.isEmpty()) {
            return false;
        }
        List<AnimatedChar> targetList = inputTarget == InputTarget.CONFIG_NAME ? configNameChars : searchChars;
        int maxLen = inputTarget == InputTarget.CONFIG_NAME ? 20 : 28;
        if (activeText(targetList).length() >= maxLen) {
            return true;
        }
        if (inputTarget == InputTarget.CONFIG_NAME) {
            String clean = ConfigManager.sanitizeName(ch);
            if (clean.isEmpty()) {
                return true;
            }
            ch = clean;
        }
        float adv = Fonts.MEDIUM.width(ch, SEARCH_FONT_SIZE);
        targetList.add(new AnimatedChar(ch, adv));
        if (inputTarget == InputTarget.SEARCH) {
            targetScroll = 0.0F;
        }
        return true;
    }

    public boolean handleKeyPressed(int keyCode) {
        if (listeningBindModule != null) {
            if (keyCode == InputConstants.KEY_ESCAPE
                    || keyCode == InputConstants.KEY_BACKSPACE
                    || keyCode == InputConstants.KEY_DELETE) {
                listeningBindModule.setKeyCode(InputConstants.UNKNOWN.getValue());
                GuiSounds.delete();
            } else {
                listeningBindModule.setKeyCode(keyCode);
                GuiSounds.action();
            }
            listeningBindModule = null;
            return true;
        }

        if (inputTarget != InputTarget.NONE) {
            List<AnimatedChar> targetList = inputTarget == InputTarget.CONFIG_NAME ? configNameChars : searchChars;
            if (keyCode == InputConstants.KEY_BACKSPACE) {
                for (int i = targetList.size() - 1; i >= 0; i--) {
                    AnimatedChar c = targetList.get(i);
                    if (!c.removing) {
                        c.removing = true;
                        break;
                    }
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                if (!activeText(targetList).isEmpty()) {
                    clearAnimatedChars(targetList);
                    GuiSounds.delete();
                }
                inputTarget = InputTarget.NONE;
                return true;
            }
            if (keyCode == InputConstants.KEY_RETURN) {
                if (inputTarget == InputTarget.CONFIG_NAME) {
                    String name = activeText(configNameChars);
                    if (!name.isEmpty()) {
                        if (ConfigManager.saveAs(name)) {
                            GuiSounds.action();
                        }
                        clearAnimatedChars(configNameChars);
                    }
                }
                inputTarget = InputTarget.NONE;
                return true;
            }
            return true;
        }

        return false;
    }

    private static void clearAnimatedChars(List<AnimatedChar> list) {
        for (int i = 0; i < list.size(); i++) {
            list.get(i).removing = true;
        }
    }

    private static String activeText(List<AnimatedChar> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            AnimatedChar c = list.get(i);
            if (!c.removing) {
                sb.append(c.text);
            }
        }
        return sb.toString();
    }

    private float sidebarWidth(float windowWidth) {
        return Math.clamp(Math.round(windowWidth * 0.24F), 104.0F, 128.0F);
    }

    private void switchTab(SidebarTab tab) {
        if (this.activeTab == tab) {
            return;
        }
        releaseAll();
        this.listeningBindModule = null;
        this.prevTitle = this.activeTab.title;
        this.prevSubtitle = this.activeTab.subtitle;
        this.titleAnimProgress = 0.0F;
        this.activeTab = tab;
        this.tabAnimTime = 0.0F;
        this.targetScroll = 0.0F;
        this.smoothScroll = 0.0F;
        resetHoverTracking();
        GuiSounds.category();
    }

    private void releaseAll() {
        for (int i = 0; i < allModuleComponents.size(); i++) {
            allModuleComponents.get(i).mouseReleased();
        }
        themeColorModeComponent.mouseReleased();
        customThemeComponent.mouseReleased();
        customSecondaryComponent.mouseReleased();
    }

    public void render(GuiGraphicsExtractor graphics, float mouseX, float mouseY, float dt) {
        GuiTheme.update(dt);
        tabAnimTime += dt;
        cursorTimer += dt;
        if (titleAnimProgress < 1.0F) {
            titleAnimProgress = Math.min(1.0F, titleAnimProgress + dt / TITLE_ANIM_DURATION);
        }

        float resizeLerp = Math.min(1.0F, dt * 18.0F);
        x += (targetX - x) * resizeLerp;
        y += (targetY - y) * resizeLerp;
        curWidth += (targetWidth - curWidth) * resizeLerp;
        curHeight += (targetHeight - curHeight) * resizeLerp;
        if (Math.abs(targetX - x) < 0.05F) {
            x = targetX;
        }
        if (Math.abs(targetY - y) < 0.05F) {
            y = targetY;
        }
        if (Math.abs(targetWidth - curWidth) < 0.05F) {
            curWidth = targetWidth;
        }
        if (Math.abs(targetHeight - curHeight) < 0.05F) {
            curHeight = targetHeight;
        }

        float w = width();
        float h = height();

        boolean overReset = resetReveal > 0.2F && isOverResetButton(mouseX, mouseY, w, h);
        hoveringResizeCorner = !dragging && !resizingCorner && !overReset && isOverResizeCorner(mouseX, mouseY, w, h);
        float targetCornerHover = (resizingCorner || hoveringResizeCorner) ? 1.0F : 0.0F;
        resizeCornerHover += (targetCornerHover - resizeCornerHover) * Math.min(1.0F, dt * 14.0F);

        boolean showReset = !dragging && !resizingCorner && (isNearResetCorner(mouseX, mouseY, w, h) || overReset);
        boolean hoverResetNow = showReset && isOverResetButton(mouseX, mouseY, w, h);
        if (hoverResetNow != lastHoveredReset) {
            if (hoverResetNow && canPlayHover()) {
                GuiSounds.hoverItem();
            }
            lastHoveredReset = hoverResetNow;
        }
        float resetSpeed = showReset ? 9.0F : 7.0F;
        resetReveal += ((showReset ? 1.0F : 0.0F) - resetReveal) * Math.min(1.0F, dt * resetSpeed);
        resetHover += ((hoverResetNow ? 1.0F : 0.0F) - resetHover)
                * Math.min(1.0F, dt * 14.0F);

        float sbW = sidebarWidth(w);
        float rightX = x + sbW;
        float rightW = w - sbW;

        float panelOpacity = GuiTheme.WINDOW_OPACITY;
        Color blurTint = GuiTheme.WINDOW_COLOR;
        Color sidebarTint = GuiTheme.SIDEBAR_COLOR;
        float sidebarOpacity = GuiTheme.SIDEBAR_OPACITY;
        Color shadowClr = GuiTheme.SHADOW_COLOR;
        float shadowAlpha = GuiTheme.SHADOW_OPACITY;
        Color accent = GuiTheme.accentColor().withAlpha(255);

        if (panelOpacity > 0.01F || shadowAlpha > 0.01F) {
            Render2DUtils.drawShadow(graphics, x, y, w, h, WINDOW_RADIUS, 14.0F, 0.0F, 0.0F, 4.0F,
                    shadowClr.multiplyAlpha(panelOpacity * shadowAlpha));
        }
        if (panelOpacity > 0.01F) {
            if (AppleStyle.isNormal()) {
                Render2DUtils.blur(x, y, w, h)
                        .radius(WINDOW_RADIUS)
                        .type(BlurType.KAWASE)
                        .strength(4)
                        .tint(blurTint)
                        .alpha(panelOpacity)
                        .render(graphics);
            } else {
                Color glassTl = Color.rgba(22, 24, 30, 128);
                Color glassBr = Color.rgba(14, 15, 19, 148);
                LiquidGlass.of(x, y, w, h)
                        .radius(WINDOW_RADIUS)
                        .style(LiquidGlass.Style.CARD)
                        .strongFrost(true)
                        .blurStrength(3)
                        .gradient(glassTl, glassBr)
                        .alpha(panelOpacity)
                        .render(graphics);
            }

            Render2DUtils.rect(x, y, sbW, h)
                    .radius(WINDOW_RADIUS, 0.0F, 0.0F, WINDOW_RADIUS)
                    .color(sidebarTint.multiplyAlpha(panelOpacity * sidebarOpacity))
                    .render(graphics);
        }

        renderSidebar(graphics, sbW, h, mouseX, mouseY, panelOpacity, accent, dt);
        DisplayUtil.nextStratum(graphics);

        float clipTop = y + HEADER_CLIP_TOP_OFFSET;
        float bodyTop = y + TOP_BAR_HEIGHT;
        float bodyH = Math.max(40.0F, h - TOP_BAR_HEIGHT - OUTER_PAD);
        float bodyX = rightX + OUTER_PAD;
        float bodyW = rightW - OUTER_PAD * 2.0F;

        String query = activeText(searchChars).trim().toLowerCase(Locale.ROOT);
        if (!query.isEmpty() && activeTab.category != null) {
            renderModulesBody(graphics, filteredModules(query), bodyX, bodyTop, clipTop, bodyW, bodyH, mouseX, mouseY, dt);
        } else if (activeTab.category != null) {
            renderModulesBody(graphics, byCategory.getOrDefault(activeTab.category, List.of()),
                    bodyX, bodyTop, clipTop, bodyW, bodyH, mouseX, mouseY, dt);
        } else if (activeTab == SidebarTab.BINDS) {
            renderBindsBody(graphics, filteredBindModules(query), bodyX, bodyTop, clipTop, bodyW, bodyH,
                    mouseX, mouseY, panelOpacity, accent, dt);
        } else if (activeTab == SidebarTab.THEMES) {
            renderThemesBody(graphics, query, bodyX, bodyTop, clipTop, bodyW, bodyH,
                    mouseX, mouseY, panelOpacity, accent, dt);
        } else {
            renderConfigBody(graphics, bodyX, bodyTop, bodyW, bodyH, mouseX, mouseY, panelOpacity, accent, dt);
        }

        DisplayUtil.nextStratum(graphics);
        renderRightHeader(graphics, rightX, rightW, panelOpacity, accent, dt);

        if (resizeCornerHover > 0.01F || resetReveal > 0.01F) {
            DisplayUtil.nextStratum(graphics);
            if (resizeCornerHover > 0.01F) {
                renderResizeCornerBorder(graphics, w, h, panelOpacity);
            }
            if (resetReveal > 0.01F) {
                renderResetButton(graphics, w, h, panelOpacity, accent);
            }
        }
        seedHoverState = false;
    }

    private boolean canPlayHover() {
        return !suppressHover && !seedHoverState && !dragging && !resizingCorner;
    }

    private List<ModuleComponent> filteredModules(String query) {
        List<ModuleComponent> result = new ArrayList<>();
        for (int i = 0; i < allModuleComponents.size(); i++) {
            ModuleComponent comp = allModuleComponents.get(i);
            Module m = comp.module();
            if (m.name().toLowerCase(Locale.ROOT).contains(query)
                    || m.description().toLowerCase(Locale.ROOT).contains(query)) {
                result.add(comp);
            }
        }
        return result;
    }

    private List<Module> filteredBindModules(String query) {
        List<Module> all = ModuleRegister.getModules();
        if (query.isEmpty()) {
            return all;
        }
        List<Module> result = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Module m = all.get(i);
            if (m.name().toLowerCase(Locale.ROOT).contains(query)) {
                result.add(m);
            }
        }
        return result;
    }

    private float sidebarContentHeight() {
        float cursor = SIDEBAR_TOP_PAD;
        SidebarSection currentSection = null;
        SidebarTab[] tabs = SidebarTab.values();
        for (int i = 0; i < tabs.length; i++) {
            SidebarTab tab = tabs[i];
            if (tab.section != currentSection) {
                if (currentSection != null) {
                    cursor += SECTION_GAP;
                }
                cursor += SECTION_LABEL_HEIGHT;
                currentSection = tab.section;
            }
            cursor += TAB_HEIGHT + TAB_GAP;
        }
        return cursor + OUTER_PAD;
    }

    private float tabY(SidebarTab target) {
        float cursor = y + SIDEBAR_TOP_PAD - smoothSidebarScroll;
        SidebarSection currentSection = null;
        SidebarTab[] tabs = SidebarTab.values();
        for (int i = 0; i < tabs.length; i++) {
            SidebarTab tab = tabs[i];
            if (tab.section != currentSection) {
                if (currentSection != null) {
                    cursor += SECTION_GAP;
                }
                cursor += SECTION_LABEL_HEIGHT;
                currentSection = tab.section;
            }
            if (tab == target) {
                return cursor;
            }
            cursor += TAB_HEIGHT + TAB_GAP;
        }
        return cursor;
    }

    private void renderSidebar(GuiGraphicsExtractor graphics, float sbW, float windowH,
                               float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        float cardH = USER_CARD_HEIGHT;
        float cardX = x + TAB_PAD_X;
        float cardW = sbW - TAB_PAD_X * 2.0F;
        float cardY = y + windowH - OUTER_PAD - cardH;
        float availableTabAreaH = Math.max(40.0F, windowH - cardH - OUTER_PAD - USER_CARD_GAP);

        float sbContentH = sidebarContentHeight();
        float maxSbScroll = Math.max(0.0F, sbContentH - availableTabAreaH);
        targetSidebarScroll = Math.clamp(targetSidebarScroll, 0.0F, maxSbScroll);
        smoothSidebarScroll += (targetSidebarScroll - smoothSidebarScroll) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(targetSidebarScroll - smoothSidebarScroll) < 0.05F) {
            smoothSidebarScroll = targetSidebarScroll;
        }

        float itemX = x + TAB_PAD_X;
        float itemW = sbW - TAB_PAD_X * 2.0F;

        float headerCenterX = x + sbW * 0.5F;
        float headerCenterY = y + SIDEBAR_HEADER_HEIGHT * 0.5F;
        float iconSize = 14.5F;
        GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, GuiIcons.REDUX,
                headerCenterX, headerCenterY, iconSize, accent);

        float targetIndY = tabY(activeTab);
        if (!indicatorInitialized) {
            indicatorY = targetIndY;
            indicatorInitialized = true;
        } else {
            indicatorY += (targetIndY - indicatorY) * Math.min(1.0F, dt * 16.0F);
        }

        int sx0 = (int) Math.floor(x);
        int sy0 = (int) Math.ceil(y + SIDEBAR_HEADER_HEIGHT);
        int sx1 = (int) Math.ceil(x + sbW);
        int sy1 = (int) Math.ceil(cardY - USER_CARD_GAP);
        Color searchBg = GuiTheme.SEARCH_BG_COLOR;
        float searchAlpha = GuiTheme.SEARCH_OPACITY;
        float cardAlpha = Math.max(0.45F, panelOpacity);

        if (sx1 > sx0 && sy1 > sy0) {
            Color sectionClr = GuiTheme.SIDEBAR_SECTION_COLOR;
            Color iconOffClr = GuiTheme.TAB_ICON_OFF_COLOR;
            Color textOffClr = GuiTheme.TAB_TEXT_OFF_COLOR;
            Color textOnClr = GuiTheme.TAB_TEXT_ON_COLOR;

            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                Render2DUtils.drawRoundedRect(graphics, itemX, indicatorY, itemW, TAB_HEIGHT, 5.5F,
                        searchBg.multiplyAlpha(cardAlpha * searchAlpha));

                float cursor = y + SIDEBAR_TOP_PAD - smoothSidebarScroll;
                SidebarSection currentSection = null;
                SidebarTab[] tabs = SidebarTab.values();
                SidebarTab hoveredTab = null;
                float speed = Math.min(1.0F, dt * 14.0F);

                for (int i = 0; i < tabs.length; i++) {
                    SidebarTab tab = tabs[i];
                    if (tab.section != currentSection) {
                        if (currentSection != null) {
                            cursor += SECTION_GAP;
                        }
                        Render2DUtils.text(Fonts.MEDIUM, tab.section.title, itemX + 8.0F, cursor + SECTION_LABEL_HEIGHT * 0.45F, 7.2F)
                                .align(TextAlign.LEFT)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(sectionClr)
                                .render(graphics);
                        cursor += SECTION_LABEL_HEIGHT;
                        currentSection = tab.section;
                    }

                    boolean hovered = mouseX >= itemX && mouseX <= itemX + itemW
                            && mouseY >= cursor && mouseY <= cursor + TAB_HEIGHT
                            && mouseY <= cardY - USER_CARD_GAP;
                    if (hovered) {
                        hoveredTab = tab;
                    }
                    boolean active = tab == activeTab;

                    tabHover[i] += ((hovered && !active ? 1.0F : 0.0F) - tabHover[i]) * speed;
                    if (tabHover[i] > 0.01F) {
                        Render2DUtils.drawRoundedRect(graphics, itemX, cursor, itemW, TAB_HEIGHT, 5.5F,
                                TAB_HOVER_PILL.multiplyAlpha(tabHover[i] * searchAlpha));
                    }

                    float centerY = cursor + TAB_HEIGHT * 0.5F;
                    Color iconColor = active
                            ? accent
                            : iconOffClr.lerp(textOnClr, tabHover[i] * 0.45F);
                    Color labelColor = active
                            ? textOnClr
                            : textOffClr.lerp(textOnClr, tabHover[i] * 0.55F);

                    float iconCenterX = itemX + 11.0F;
                    GuiIcons.drawIcon(graphics, tab.icon, iconCenterX, centerY, TAB_ICON_SIZE, iconColor);

                    Render2DUtils.text(Fonts.MEDIUM, tab.title, itemX + 22.0F, centerY, 7.6F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(labelColor)
                            .render(graphics);

                    cursor += TAB_HEIGHT + TAB_GAP;
                }
                if (hoveredTab != lastHoveredTab) {
                    if (hoveredTab != null && hoveredTab != activeTab && canPlayHover()) {
                        GuiSounds.hoverTab();
                    }
                    lastHoveredTab = hoveredTab;
                }
            } finally {
                graphics.disableScissor();
            }
        }

        renderSidebarUserCard(graphics, cardX, cardY, cardW, cardH, cardAlpha, searchBg, searchAlpha);
    }

    private static void renderSidebarUserCard(GuiGraphicsExtractor graphics, float cardX, float cardY,
                                              float cardW, float cardH, float cardAlpha,
                                              Color searchBg, float searchAlpha) {
        Render2DUtils.drawRoundedRect(graphics, cardX, cardY, cardW, cardH, 5.5F,
                searchBg.multiplyAlpha(cardAlpha * searchAlpha));

        Minecraft mc = Minecraft.getInstance();
        float avatarSize = 18.0F;
        float avatarX = cardX + 5.0F;
        float avatarY = cardY + (cardH - avatarSize) * 0.5F;

        PlayerHead head = Render2DUtils.head(avatarX, avatarY, avatarSize)
                .radius(4.0F)
                .hat(true)
                .alpha(cardAlpha);
        if (mc.player != null) {
            head.player(mc.player);
        } else {
            head.self();
        }
        head.render(graphics);

        String username = resolveUsername(mc);
        String server = resolveServerName(mc);

        float textX = avatarX + avatarSize + 6.0F;
        float textRight = cardX + cardW - 5.0F;
        int tx0 = (int) Math.floor(textX);
        int ty0 = (int) Math.floor(cardY + 2.0F);
        int tx1 = (int) Math.ceil(textRight);
        int ty1 = (int) Math.ceil(cardY + cardH - 2.0F);
        if (tx1 > tx0 && ty1 > ty0) {
            graphics.enableScissor(tx0, ty0, tx1, ty1);
            try {
                Render2DUtils.text(Fonts.MEDIUM, username, textX, cardY + cardH * 0.34F, 7.0F)
                        .align(TextAlign.LEFT)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(GuiTheme.TAB_TEXT_ON_COLOR.multiplyAlpha(cardAlpha))
                        .render(graphics);
                Render2DUtils.text(Fonts.MEDIUM, server, textX, cardY + cardH * 0.68F, 5.9F)
                        .align(TextAlign.LEFT)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(GuiTheme.DESCRIPTION_COLOR.multiplyAlpha(cardAlpha))
                        .render(graphics);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private static String resolveUsername(Minecraft mc) {
        if (mc.player != null) {
            return mc.player.getName().getString();
        }
        return mc.getUser().getName();
    }

    private static String resolveServerName(Minecraft mc) {
        ServerData serverData = mc.getCurrentServer();
        if (serverData != null) {
            if (serverData.ip != null && !serverData.ip.isBlank()) {
                return serverData.ip;
            }
            if (serverData.name != null && !serverData.name.isBlank()) {
                return serverData.name;
            }
        }
        if (mc.isLocalServer() || mc.hasSingleplayerServer()) {
            return "Singleplayer";
        }
        return mc.level != null ? "Multiplayer" : "Menu";
    }

    private void renderRightHeader(GuiGraphicsExtractor graphics, float rightX, float rightW,
                                   float panelOpacity, Color accent, float dt) {
        float cy = y + TOP_BAR_HEIGHT * 0.5F;
        float searchW = Math.min(SEARCH_WIDTH, Math.max(88.0F, rightW * 0.36F));
        float searchX = rightX + rightW - OUTER_PAD - searchW;
        float searchY = cy - SEARCH_HEIGHT * 0.5F;

        Color subtitleColor = GuiTheme.DESCRIPTION_COLOR.multiplyAlpha(GuiTheme.DESCRIPTION_OPACITY);

        float titleX = rightX + OUTER_PAD;
        float titleY = y + 13.0F;
        float subY = y + 25.0F;
        int tx0 = (int) Math.floor(titleX - 2.0F);
        int ty0 = (int) Math.floor(y + 4.0F);
        int tx1 = (int) Math.ceil(searchX - 6.0F);
        int ty1 = (int) Math.ceil(y + TOP_BAR_HEIGHT - 3.0F);
        if (tx1 > tx0 && ty1 > ty0) {
            graphics.enableScissor(tx0, ty0, tx1, ty1);
            try {
                if (titleAnimProgress < 1.0F && prevTitle != null) {
                    float outEase = easeOutCubic(titleAnimProgress);
                    float outAlpha = 1.0F - titleAnimProgress;
                    Render2DUtils.text(Fonts.MEDIUM, prevTitle, titleX, titleY - outEase * 14.0F, 9.8F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(TITLE_COLOR.multiplyAlpha(outAlpha))
                            .render(graphics);
                    if (prevSubtitle != null) {
                        Render2DUtils.text(Fonts.MEDIUM, prevSubtitle, titleX, subY - outEase * 14.0F, 6.9F)
                                .align(TextAlign.LEFT)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(subtitleColor.multiplyAlpha(outAlpha))
                                .render(graphics);
                    }

                    float inBounce = easeOutBack(titleAnimProgress);
                    float inAlpha = Math.clamp(titleAnimProgress * 1.45F, 0.0F, 1.0F);
                    Render2DUtils.text(Fonts.MEDIUM, activeTab.title, titleX, titleY + (1.0F - inBounce) * 14.0F, 9.8F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(TITLE_COLOR.multiplyAlpha(inAlpha))
                            .render(graphics);
                    Render2DUtils.text(Fonts.MEDIUM, activeTab.subtitle, titleX, subY + (1.0F - inBounce) * 14.0F, 6.9F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(subtitleColor.multiplyAlpha(inAlpha))
                            .render(graphics);
                } else {
                    Render2DUtils.text(Fonts.MEDIUM, activeTab.title, titleX, titleY, 9.8F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(TITLE_COLOR)
                            .render(graphics);
                    Render2DUtils.text(Fonts.MEDIUM, activeTab.subtitle, titleX, subY, 6.9F)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(subtitleColor)
                            .render(graphics);
                }
            } finally {
                graphics.disableScissor();
            }
        }

        renderSearchBar(graphics, searchX, searchY, searchW, panelOpacity, accent, dt);
    }

    private void renderSearchBar(GuiGraphicsExtractor graphics, float boxX, float boxY, float boxW,
                                 float panelOpacity, Color accent, float dt) {
        boolean focused = inputTarget == InputTarget.SEARCH;
        searchFocusProgress += ((focused ? 1.0F : 0.0F) - searchFocusProgress) * Math.min(1.0F, dt * 14.0F);
        placeholderAlpha += ((searchChars.isEmpty() ? 1.0F : 0.0F) - placeholderAlpha) * Math.min(1.0F, dt * 16.0F);

        renderAnimatedTextBox(graphics, searchChars, "Search...", GuiIcons.SEARCH,
                boxX, boxY, boxW, SEARCH_HEIGHT, panelOpacity, focused,
                searchFocusProgress, placeholderAlpha, dt);
    }

    private void renderAnimatedTextBox(GuiGraphicsExtractor graphics, List<AnimatedChar> chars,
                                       String placeholder, @Nullable String rightIcon,
                                       float boxX, float boxY, float boxW, float boxH,
                                       float panelOpacity, boolean focused,
                                       float focusProgress, float phAlpha, float dt) {
        Iterator<AnimatedChar> it = chars.iterator();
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

        Color searchBg = GuiTheme.SEARCH_BG_COLOR;
        float searchAlpha = GuiTheme.SEARCH_OPACITY;
        Color searchTextClr = GuiTheme.SEARCH_TEXT_COLOR;

        Color boxColor = searchBg.lerp(SEARCH_BG_FOCUS, focusProgress * 0.55F)
                .multiplyAlpha(Math.max(0.45F, panelOpacity) * searchAlpha);
        Render2DUtils.drawRoundedRect(graphics, boxX, boxY, boxW, boxH, 5.5F, boxColor);

        float centerY = boxY + boxH * 0.5F;
        if (rightIcon != null) {
            Color iconColor = MUTED_COLOR.lerp(searchTextClr, focusProgress * 0.6F).multiplyAlpha(searchAlpha);
            GuiIcons.drawIcon(graphics, rightIcon, boxX + boxW - 10.5F, centerY, 7.8F, iconColor);
        }

        float textLeft = boxX + 8.0F;
        float textRight = boxX + boxW - (rightIcon != null ? 18.0F : 8.0F);
        int sx0 = (int) Math.floor(textLeft);
        int sy0 = (int) Math.floor(boxY);
        int sx1 = (int) Math.ceil(textRight);
        int sy1 = (int) Math.ceil(boxY + boxH);
        if (sx1 <= sx0 || sy1 <= sy0) {
            return;
        }

        graphics.enableScissor(sx0, sy0, sx1, sy1);
        try {
            if (phAlpha > 0.02F) {
                Render2DUtils.text(Fonts.MEDIUM, placeholder, textLeft, centerY, SEARCH_FONT_SIZE)
                        .align(TextAlign.LEFT)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(MUTED_COLOR.multiplyAlpha(phAlpha * searchAlpha))
                        .render(graphics);
            }

            float totalW = 0.0F;
            for (int i = 0; i < chars.size(); i++) {
                AnimatedChar c = chars.get(i);
                float widthFactor = c.removing
                        ? easeOutCubic(c.progress)
                        : Math.min(1.0F, c.progress * 2.0F);
                totalW += c.advance * widthFactor;
            }
            float availableW = textRight - textLeft - 2.0F;
            float scrollOffset = Math.max(0.0F, totalW - availableW);

            float penX = textLeft - scrollOffset;
            for (int i = 0; i < chars.size(); i++) {
                AnimatedChar c = chars.get(i);
                float offsetY;
                float alpha;
                float widthFactor;
                if (c.removing) {
                    float drop = easeInBack(1.0F - c.progress);
                    offsetY = drop * 7.0F;
                    alpha = Math.clamp(c.progress * 1.4F, 0.0F, 1.0F);
                    widthFactor = easeOutCubic(c.progress);
                } else {
                    float bounce = easeOutBack(c.progress);
                    offsetY = (1.0F - bounce) * 7.0F;
                    alpha = Math.clamp(c.progress * 1.65F, 0.0F, 1.0F);
                    widthFactor = Math.min(1.0F, c.progress * 2.0F);
                }

                if (alpha > 0.01F) {
                    Render2DUtils.text(Fonts.MEDIUM, c.text, penX, centerY + offsetY, SEARCH_FONT_SIZE)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(searchTextClr.multiplyAlpha(alpha * searchAlpha))
                            .render(graphics);
                }
                penX += c.advance * widthFactor;
            }

            if (focused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                Render2DUtils.drawRect(graphics, penX + 0.5F, centerY - 4.2F, 0.75F, 8.4F,
                        searchTextClr.multiplyAlpha(0.85F * searchAlpha));
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void renderModulesBody(GuiGraphicsExtractor graphics, List<ModuleComponent> list,
                                   float bodyX, float bodyTop, float clipTop, float bodyW, float bodyH,
                                   float mouseX, float mouseY, float dt) {
        int cols = bodyW >= 245.0F ? 2 : 1;
        float contentH = modulesContentHeight(list, cols);
        float maxScroll = Math.max(0.0F, contentH - bodyH);

        targetScroll = Math.clamp(targetScroll, 0.0F, maxScroll);
        smoothScroll += (targetScroll - smoothScroll) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(targetScroll - smoothScroll) < 0.05F) {
            smoothScroll = targetScroll;
        }

        boolean insideBody = mouseX >= bodyX && mouseX <= bodyX + bodyW
                && mouseY >= bodyTop && mouseY <= bodyTop + bodyH;
        float mx = insideBody ? mouseX : -99999.0F;
        float my = insideBody ? mouseY : -99999.0F;

        float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
        float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;

        int sx0 = (int) Math.floor(bodyX);
        int sy0 = (int) Math.floor(clipTop);
        int sx1 = (int) Math.ceil(bodyX + bodyW);
        int sy1 = (int) Math.ceil(bodyTop + bodyH);
        if (sx1 > sx0 && sy1 > sy0) {
            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                if (list.isEmpty()) {
                    Render2DUtils.text(Fonts.MEDIUM, "Ничего не найдено",
                                    bodyX + bodyW * 0.5F, bodyTop + bodyH * 0.45F, 8.0F)
                            .centered()
                            .color(MUTED_COLOR)
                            .render(graphics);
                    return;
                }

                float[] colY = new float[cols];
                for (int c = 0; c < cols; c++) {
                    colY[c] = bodyTop - smoothScroll;
                }

                Module hoveredMod = null;
                for (int i = 0; i < list.size(); i++) {
                    int c = i % cols;
                    float cx = bodyX + c * (colW + COLUMN_GAP);
                    float cy = colY[c];
                    ModuleComponent comp = list.get(i);
                    float ch = comp.height();

                    if (cy + ch >= clipTop - 6.0F && cy <= bodyTop + bodyH + 6.0F) {
                        float delay = i * STAGGER_DELAY;
                        float localT = Math.clamp((tabAnimTime - delay) / ITEM_ANIM_DURATION, 0.0F, 1.0F);
                        if (localT > 0.001F) {
                            float bounce = easeOutBack(localT);
                            float scale = Math.max(0.01F, 0.86F + 0.14F * bounce);
                            float slideY = (1.0F - bounce) * 10.0F;
                            float itemAlpha = Math.clamp(localT * 1.55F, 0.0F, 1.0F);

                            float anchorX = cx + colW * 0.5F;
                            float anchorY = cy + ch * 0.5F;
                            graphics.pose().pushMatrix();
                            try {
                                graphics.pose().translate(anchorX, anchorY + slideY);
                                graphics.pose().scale(scale);
                                graphics.pose().translate(-anchorX, -anchorY);
                                comp.render(graphics, cx, cy, colW, mx, my, itemAlpha, dt);
                            } finally {
                                graphics.pose().popMatrix();
                            }
                            if (hoveredMod == null && comp.isHovered(mx, my)) {
                                hoveredMod = comp.module();
                            }
                        }
                    }

                    colY[c] += ch + CARD_GAP;
                }
                if (hoveredMod != lastHoveredModule) {
                    if (hoveredMod != null && canPlayHover()) {
                        GuiSounds.hoverModule();
                    }
                    lastHoveredModule = hoveredMod;
                }
            } finally {
                graphics.disableScissor();
            }
        }

        if (maxScroll > 0.5F) {
            renderScrollbar(graphics, bodyX + bodyW - 2.0F, bodyTop + 2.0F, bodyH - 4.0F,
                    contentH, bodyH, smoothScroll, maxScroll);
        }
    }

    private void renderBindsBody(GuiGraphicsExtractor graphics, List<Module> modules,
                                 float bodyX, float bodyTop, float clipTop, float bodyW, float bodyH,
                                 float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        int cols = bodyW >= 245.0F ? 2 : 1;
        float rowH = 22.0F;
        int rows = (modules.size() + cols - 1) / cols;
        float contentH = rows * rowH + Math.max(0, rows - 1) * CARD_GAP + 4.0F;
        float maxScroll = Math.max(0.0F, contentH - bodyH);

        targetScroll = Math.clamp(targetScroll, 0.0F, maxScroll);
        smoothScroll += (targetScroll - smoothScroll) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(targetScroll - smoothScroll) < 0.05F) {
            smoothScroll = targetScroll;
        }

        float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
        float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;

        int sx0 = (int) Math.floor(bodyX);
        int sy0 = (int) Math.floor(clipTop);
        int sx1 = (int) Math.ceil(bodyX + bodyW);
        int sy1 = (int) Math.ceil(bodyTop + bodyH);
        if (sx1 > sx0 && sy1 > sy0) {
            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                boolean insideBody = mouseX >= bodyX && mouseX <= bodyX + bodyW
                        && mouseY >= bodyTop && mouseY <= bodyTop + bodyH;
                Module hoveredBind = null;
                for (int i = 0; i < modules.size(); i++) {
                    Module mod = modules.get(i);
                    int r = i / cols;
                    int c = i % cols;
                    float rx = bodyX + c * (colW + COLUMN_GAP);
                    float ry = bodyTop + r * (rowH + CARD_GAP) - smoothScroll;
                    if (ry + rowH < clipTop - 4.0F || ry > bodyTop + bodyH + 4.0F) {
                        continue;
                    }
                    if (insideBody && mouseX >= rx && mouseX <= rx + colW && mouseY >= ry && mouseY <= ry + rowH) {
                        hoveredBind = mod;
                    }

                    float delay = i * (STAGGER_DELAY * 0.65F);
                    float localT = Math.clamp((tabAnimTime - delay) / ITEM_ANIM_DURATION, 0.0F, 1.0F);
                    if (localT <= 0.001F) {
                        continue;
                    }
                    float bounce = easeOutBack(localT);
                    float scale = Math.max(0.01F, 0.88F + 0.12F * bounce);
                    float slideY = (1.0F - bounce) * 8.0F;
                    float itemAlpha = Math.clamp(localT * 1.55F, 0.0F, 1.0F);

                    boolean listening = mod == listeningBindModule;
                    boolean active = mod.isEnabled() || listening;
                    Color bg = (active
                            ? GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY)
                            : GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY))
                            .multiplyAlpha(GuiTheme.MODULE_OPACITY * itemAlpha);

                    float anchorX = rx + colW * 0.5F;
                    float anchorY = ry + rowH * 0.5F;
                    graphics.pose().pushMatrix();
                    try {
                        graphics.pose().translate(anchorX, anchorY + slideY);
                        graphics.pose().scale(scale);
                        graphics.pose().translate(-anchorX, -anchorY);

                        Render2DUtils.drawRoundedRect(graphics, rx, ry, colW, rowH, 6.0F, bg);

                        float cy = ry + rowH * 0.5F;
                        Color nameColor = (active ? GuiTheme.MODULE_TEXT_ON_COLOR : GuiTheme.MODULE_TEXT_OFF_COLOR)
                                .multiplyAlpha(GuiTheme.MODULE_OPACITY * itemAlpha);
                        GuiIcons.drawIcon(graphics, GuiIcons.forCategory(mod.category()), rx + 12.0F, cy, 7.2F,
                                GuiTheme.DESCRIPTION_COLOR.multiplyAlpha(GuiTheme.DESCRIPTION_OPACITY * itemAlpha));
                        Render2DUtils.text(Fonts.MEDIUM, mod.name(), rx + 21.0F, cy, 7.4F)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(nameColor)
                                .render(graphics);

                        String keyLabel = listening ? "..." : formatKey(mod.keyCode());
                        Color keyColor = (listening || mod.keyCode() != InputConstants.UNKNOWN.getValue()
                                ? accent : MUTED_COLOR).multiplyAlpha(itemAlpha);
                        Render2DUtils.text(Fonts.MEDIUM, keyLabel, rx + colW - 8.0F, cy, 7.0F)
                                .align(TextAlign.RIGHT)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(keyColor)
                                .render(graphics);
                    } finally {
                        graphics.pose().popMatrix();
                    }
                }
                if (hoveredBind != lastHoveredBind) {
                    if (hoveredBind != null && canPlayHover()) {
                        GuiSounds.hoverItem();
                    }
                    lastHoveredBind = hoveredBind;
                }
            } finally {
                graphics.disableScissor();
            }
        }

        if (maxScroll > 0.5F) {
            renderScrollbar(graphics, bodyX + bodyW - 2.0F, bodyTop + 2.0F, bodyH - 4.0F,
                    contentH, bodyH, smoothScroll, maxScroll);
        }
    }

    private void renderConfigBody(GuiGraphicsExtractor graphics,
                                  float bodyX, float bodyTop, float bodyW, float bodyH,
                                  float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        float createBtnW = 60.0F;
        float inputH = 22.0F;
        float inputW = Math.max(80.0F, bodyW - createBtnW - 6.0F);
        boolean cfgFocused = inputTarget == InputTarget.CONFIG_NAME;
        configInputFocusProgress += ((cfgFocused ? 1.0F : 0.0F) - configInputFocusProgress) * Math.min(1.0F, dt * 14.0F);
        configPlaceholderAlpha += ((configNameChars.isEmpty() ? 1.0F : 0.0F) - configPlaceholderAlpha) * Math.min(1.0F, dt * 16.0F);

        renderAnimatedTextBox(graphics, configNameChars, "Имя конфига...", null,
                bodyX, bodyTop, inputW, inputH, panelOpacity, cfgFocused,
                configInputFocusProgress, configPlaceholderAlpha, dt);

        float createX = bodyX + inputW + 6.0F;
        boolean createHover = mouseX >= createX && mouseX <= createX + createBtnW
                && mouseY >= bodyTop && mouseY <= bodyTop + inputH;
        Render2DUtils.drawRoundedRect(graphics, createX, bodyTop, createBtnW, inputH, 5.5F,
                accent.multiplyAlpha(createHover ? 0.36F : 0.24F));
        Render2DUtils.text(Fonts.MEDIUM, "Создать", createX + createBtnW * 0.5F, bodyTop + inputH * 0.5F, 7.2F)
                .centered()
                .color(TITLE_COLOR)
                .render(graphics);

        List<String> configs = ConfigManager.listConfigs();
        float listTop = bodyTop + inputH + 8.0F;
        float listClipTop = listTop - 4.0F;
        float listH = Math.max(20.0F, bodyH - inputH - 8.0F);
        float cardH = 36.0F;
        float contentH = configs.size() * cardH + Math.max(0, configs.size() - 1) * CARD_GAP + 4.0F;
        float maxScroll = Math.max(0.0F, contentH - listH);

        targetScroll = Math.clamp(targetScroll, 0.0F, maxScroll);
        smoothScroll += (targetScroll - smoothScroll) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(targetScroll - smoothScroll) < 0.05F) {
            smoothScroll = targetScroll;
        }

        float cardW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
        int sx0 = (int) Math.floor(bodyX);
        int sy0 = (int) Math.floor(listClipTop);
        int sx1 = (int) Math.ceil(bodyX + bodyW);
        int sy1 = (int) Math.ceil(listTop + listH);
        if (sx1 > sx0 && sy1 > sy0) {
            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                String activeName = ConfigManager.activeConfig();
                for (int i = 0; i < configs.size(); i++) {
                    String cfgName = configs.get(i);
                    float cy = listTop + i * (cardH + CARD_GAP) - smoothScroll;
                    if (cy + cardH < listClipTop - 4.0F || cy > listTop + listH + 4.0F) {
                        continue;
                    }

                    float delay = i * STAGGER_DELAY;
                    float localT = Math.clamp((tabAnimTime - delay) / ITEM_ANIM_DURATION, 0.0F, 1.0F);
                    if (localT <= 0.001F) {
                        continue;
                    }
                    float bounce = easeOutBack(localT);
                    float scale = Math.max(0.01F, 0.88F + 0.12F * bounce);
                    float slideY = (1.0F - bounce) * 8.0F;
                    float itemAlpha = Math.clamp(localT * 1.55F, 0.0F, 1.0F);

                    boolean isActive = cfgName.equals(activeName);
                    Color bg = CARD_BG.multiplyAlpha(Math.max(0.45F, panelOpacity) * itemAlpha);
                    if (isActive) {
                        bg = bg.lerp(accent.multiplyAlpha(0.20F * itemAlpha), 0.35F);
                    }

                    float anchorX = bodyX + cardW * 0.5F;
                    float anchorY = cy + cardH * 0.5F;
                    graphics.pose().pushMatrix();
                    try {
                        graphics.pose().translate(anchorX, anchorY + slideY);
                        graphics.pose().scale(scale);
                        graphics.pose().translate(-anchorX, -anchorY);

                        Render2DUtils.drawRoundedRect(graphics, bodyX, cy, cardW, cardH, 6.0F, bg);
                        GuiIcons.drawIcon(graphics, GuiIcons.FOLDER, bodyX + 14.0F, cy + cardH * 0.5F, 8.5F,
                                (isActive ? accent : MUTED_COLOR).multiplyAlpha(itemAlpha));

                        Render2DUtils.text(Fonts.MEDIUM, cfgName, bodyX + 26.0F, cy + 12.5F, 8.0F)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(TITLE_COLOR.multiplyAlpha(itemAlpha))
                                .render(graphics);
                        String sub = isActive ? "Активен (AutoSave)" : "redux/configs/" + cfgName + ".json";
                        Render2DUtils.text(Fonts.MEDIUM, sub, bodyX + 26.0F, cy + 24.0F, 6.4F)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color((isActive ? accent : MUTED_COLOR).multiplyAlpha(itemAlpha))
                                .render(graphics);

                        boolean canDelete = !"default".equals(cfgName);
                        float btnH = 18.0F;
                        float btnY = cy + (cardH - btnH) * 0.5F;
                        float rightCursor = bodyX + cardW - 8.0F;

                        if (canDelete) {
                            float delW = 18.0F;
                            float delX = rightCursor - delW;
                            boolean delHover = mouseX >= delX && mouseX <= delX + delW
                                    && mouseY >= btnY && mouseY <= btnY + btnH;
                            Render2DUtils.drawRoundedRect(graphics, delX, btnY, delW, btnH, 4.5F,
                                    Color.rgba(255, 85, 85, Math.round((delHover ? 95 : 50) * itemAlpha)));
                            Render2DUtils.text(Fonts.MEDIUM, "X", delX + delW * 0.5F, btnY + btnH * 0.5F, 6.8F)
                                    .centered()
                                    .color(TITLE_COLOR.multiplyAlpha(itemAlpha))
                                    .render(graphics);
                            rightCursor = delX - 4.0F;
                        }

                        float loadW = 52.0F;
                        float loadX = rightCursor - loadW;
                        boolean loadHover = mouseX >= loadX && mouseX <= loadX + loadW
                                && mouseY >= btnY && mouseY <= btnY + btnH;
                        Render2DUtils.drawRoundedRect(graphics, loadX, btnY, loadW, btnH, 4.5F,
                                accent.multiplyAlpha((loadHover ? 0.38F : 0.24F) * itemAlpha));
                        Render2DUtils.text(Fonts.MEDIUM, "Загрузить", loadX + loadW * 0.5F, btnY + btnH * 0.5F, 6.8F)
                                .centered()
                                .color(TITLE_COLOR.multiplyAlpha(itemAlpha))
                                .render(graphics);
                        rightCursor = loadX - 4.0F;

                        float saveW = 54.0F;
                        float saveX = rightCursor - saveW;
                        boolean saveHover = mouseX >= saveX && mouseX <= saveX + saveW
                                && mouseY >= btnY && mouseY <= btnY + btnH;
                        Render2DUtils.drawRoundedRect(graphics, saveX, btnY, saveW, btnH, 4.5F,
                                Color.rgba(255, 255, 255, Math.round((saveHover ? 36 : 20) * itemAlpha)));
                        Render2DUtils.text(Fonts.MEDIUM, "Сохранить", saveX + saveW * 0.5F, btnY + btnH * 0.5F, 6.8F)
                                .centered()
                                .color(TITLE_COLOR.multiplyAlpha(itemAlpha))
                                .render(graphics);
                    } finally {
                        graphics.pose().popMatrix();
                    }
                }
            } finally {
                graphics.disableScissor();
            }
        }

        if (maxScroll > 0.5F) {
            renderScrollbar(graphics, bodyX + bodyW - 2.0F, listTop + 2.0F, listH - 4.0F,
                    contentH, listH, smoothScroll, maxScroll);
        }
    }

    private List<GuiTheme.ThemePreset> filteredThemes(String query) {
        if (query.isEmpty()) {
            return GuiTheme.PRESETS;
        }
        List<GuiTheme.ThemePreset> result = new ArrayList<>();
        for (int i = 0; i < GuiTheme.PRESETS.size(); i++) {
            GuiTheme.ThemePreset preset = GuiTheme.PRESETS.get(i);
            if (preset.name().toLowerCase(Locale.ROOT).contains(query)
                    || preset.subtitle().toLowerCase(Locale.ROOT).contains(query)) {
                result.add(preset);
            }
        }
        return result;
    }

    private float themesSettingsCardHeight() {
        float h = themeColorModeComponent.height() + customThemeComponent.height() + 4.0F;
        if (GuiTheme.isTwoColorMode()) {
            h += customSecondaryComponent.height();
        }
        return h;
    }

    private float themesContentHeight(List<GuiTheme.ThemePreset> presets, int cols) {
        float cardH = 34.0F;
        int rows = (presets.size() + cols - 1) / cols;
        float gridH = rows == 0 ? 0.0F : rows * cardH + Math.max(0, rows - 1) * CARD_GAP;
        float customH = 8.0F + themesSettingsCardHeight() + 4.0F;
        return gridH + customH + 4.0F;
    }

    private void renderThemesBody(GuiGraphicsExtractor graphics, String query,
                                  float bodyX, float bodyTop, float clipTop, float bodyW, float bodyH,
                                  float mouseX, float mouseY, float panelOpacity, Color accent, float dt) {
        String expectedMode = GuiTheme.isTwoColorMode() ? "Два цвета" : "Один цвет";
        if (!themeColorModeSetting.is(expectedMode)) {
            themeColorModeSetting.set(expectedMode);
        }
        Color targetAccent = GuiTheme.targetAccentColor();
        if (customThemeSetting.rawGet().argb() != targetAccent.argb()) {
            customThemeSetting.set(targetAccent);
        }
        Color targetSecondary = GuiTheme.targetSwitchOnColor();
        if (customSecondarySetting.rawGet().argb() != targetSecondary.argb()) {
            customSecondarySetting.set(targetSecondary);
        }

        List<GuiTheme.ThemePreset> presets = filteredThemes(query);
        int cols = bodyW >= 245.0F ? 2 : 1;
        float cardH = 34.0F;
        float contentH = themesContentHeight(presets, cols);
        float maxScroll = Math.max(0.0F, contentH - bodyH);

        targetScroll = Math.clamp(targetScroll, 0.0F, maxScroll);
        smoothScroll += (targetScroll - smoothScroll) * Math.min(1.0F, dt * 16.0F);
        if (Math.abs(targetScroll - smoothScroll) < 0.05F) {
            smoothScroll = targetScroll;
        }

        float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
        float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;
        int sx0 = (int) Math.floor(bodyX);
        int sy0 = (int) Math.floor(clipTop);
        int sx1 = (int) Math.ceil(bodyX + bodyW);
        int sy1 = (int) Math.ceil(bodyTop + bodyH);
        if (sx1 > sx0 && sy1 > sy0) {
            graphics.enableScissor(sx0, sy0, sx1, sy1);
            try {
                int currentRgb = GuiTheme.targetAccentColor().argb();
                boolean insideThemesBody = mouseX >= bodyX && mouseX <= bodyX + bodyW
                        && mouseY >= bodyTop && mouseY <= bodyTop + bodyH;
                int hoveredThemeIdx = -1;
                for (int i = 0; i < presets.size(); i++) {
                    GuiTheme.ThemePreset preset = presets.get(i);
                    int presetIdx = GuiTheme.PRESETS.indexOf(preset);
                    boolean selected = preset.accent().argb() == currentRgb;
                    float selProg = presetIdx >= 0 ? themeSelectProgress[presetIdx] : (selected ? 1.0F : 0.0F);
                    if (presetIdx >= 0) {
                        selProg = selected
                                ? Math.min(1.0F, selProg + dt * 3.6F)
                                : Math.max(0.0F, selProg - dt * 5.0F);
                        themeSelectProgress[presetIdx] = selProg;
                    }

                    int r = i / cols;
                    int c = i % cols;
                    float cx = bodyX + c * (colW + COLUMN_GAP);
                    float cy = bodyTop + r * (cardH + CARD_GAP) - smoothScroll;
                    if (cy + cardH < clipTop - 4.0F || cy > bodyTop + bodyH + 4.0F) {
                        continue;
                    }
                    if (insideThemesBody && mouseX >= cx && mouseX <= cx + colW && mouseY >= cy && mouseY <= cy + cardH) {
                        hoveredThemeIdx = presetIdx;
                    }

                    float delay = i * STAGGER_DELAY;
                    float localT = Math.clamp((tabAnimTime - delay) / ITEM_ANIM_DURATION, 0.0F, 1.0F);
                    if (localT <= 0.001F) {
                        continue;
                    }
                    float bounce = easeOutBack(localT);
                    float selBounce = easeOutBack(selProg);
                    float cardPulse = selected ? (1.0F + 0.025F * (selBounce - 1.0F) * 2.0F) : 1.0F;
                    float scale = Math.max(0.01F, (0.88F + 0.12F * bounce) * cardPulse);
                    float slideY = (1.0F - bounce) * 8.0F;
                    float itemAlpha = Math.clamp(localT * 1.55F, 0.0F, 1.0F);

                    Color offBg = GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY);
                    Color onBg = GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY)
                            .lerp(preset.accent().multiplyAlpha(0.26F), 0.50F);
                    Color bg = offBg.lerp(onBg, Math.clamp(selBounce, 0.0F, 1.0F))
                            .multiplyAlpha(GuiTheme.MODULE_OPACITY * itemAlpha);

                    float anchorX = cx + colW * 0.5F;
                    float anchorY = cy + cardH * 0.5F;
                    graphics.pose().pushMatrix();
                    try {
                        graphics.pose().translate(anchorX, anchorY + slideY);
                        graphics.pose().scale(scale);
                        graphics.pose().translate(-anchorX, -anchorY);

                        Render2DUtils.drawRoundedRect(graphics, cx, cy, colW, cardH, 6.0F, bg);

                        float swatchSize = 14.0F + (selected ? Math.max(0.0F, selBounce - 1.0F) * 4.0F : 0.0F);
                        float swatchX = cx + 10.0F - (swatchSize - 14.0F) * 0.5F;
                        float swatchY = cy + (cardH - swatchSize) * 0.5F;
                        if (GuiTheme.isTwoColorMode()) {
                            Color c1 = preset.accent().multiplyAlpha(itemAlpha);
                            Color c2 = preset.switchOn().multiplyAlpha(itemAlpha);
                            Render2DUtils.drawRoundedRectVertical(graphics, swatchX, swatchY, swatchSize, swatchSize,
                                    4.5F, c2, c1);
                        } else {
                            Render2DUtils.drawRoundedRect(graphics, swatchX, swatchY, swatchSize, swatchSize,
                                    4.5F, preset.accent().multiplyAlpha(itemAlpha));
                        }

                        float textX = cx + 32.0F;
                        Render2DUtils.text(Fonts.MEDIUM, preset.name(), textX, cy + 11.5F, 7.6F)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(GuiTheme.MODULE_TEXT_OFF_COLOR.lerp(GuiTheme.MODULE_TEXT_ON_COLOR,
                                                Math.clamp(selProg, 0.0F, 1.0F))
                                        .multiplyAlpha(itemAlpha))
                                .render(graphics);
                        Render2DUtils.text(Fonts.MEDIUM, preset.subtitle(), textX, cy + 22.5F, 6.1F)
                                .verticalAlign(VerticalAlign.MIDDLE)
                                .color(GuiTheme.DESCRIPTION_COLOR.multiplyAlpha(GuiTheme.DESCRIPTION_OPACITY * itemAlpha))
                                .render(graphics);

                        if (selProg > 0.02F) {
                            String badge = "Выбрана";
                            float badgeW = Fonts.MEDIUM.width(badge, 6.2F) + 10.0F;
                            float badgeH = 13.0F;
                            float badgeX = cx + colW - 8.0F - badgeW;
                            float badgeY = cy + (cardH - badgeH) * 0.5F;
                            float badgeScale = Math.max(0.01F, 0.55F + 0.45F * selBounce);
                            float badgeAlpha = Math.clamp(selProg * 1.4F, 0.0F, 1.0F) * itemAlpha;

                            graphics.pose().pushMatrix();
                            try {
                                graphics.pose().translate(badgeX + badgeW * 0.5F, badgeY + badgeH * 0.5F);
                                graphics.pose().scale(badgeScale);
                                graphics.pose().translate(-(badgeX + badgeW * 0.5F), -(badgeY + badgeH * 0.5F));

                                Render2DUtils.drawRoundedRect(graphics, badgeX, badgeY, badgeW, badgeH, 4.0F,
                                        preset.accent().multiplyAlpha(0.92F * badgeAlpha));
                                Render2DUtils.text(Fonts.MEDIUM, badge, badgeX + badgeW * 0.5F, badgeY + badgeH * 0.5F, 6.2F)
                                        .centered()
                                        .color(Color.WHITE.multiplyAlpha(badgeAlpha))
                                        .render(graphics);
                            } finally {
                                graphics.pose().popMatrix();
                            }
                        }
                    } finally {
                        graphics.pose().popMatrix();
                    }
                }
                if (hoveredThemeIdx != lastHoveredThemeIdx) {
                    if (hoveredThemeIdx >= 0 && canPlayHover()) {
                        GuiSounds.hoverItem();
                    }
                    lastHoveredThemeIdx = hoveredThemeIdx;
                }

                int rows = (presets.size() + cols - 1) / cols;
                float gridH = rows == 0 ? 0.0F : rows * cardH + Math.max(0, rows - 1) * CARD_GAP + 8.0F;
                float customY = bodyTop + gridH - smoothScroll;
                float customH = themesSettingsCardHeight();
                float cardAlpha = Math.clamp(tabAnimTime / ITEM_ANIM_DURATION, 0.0F, 1.0F);
                if (customY + customH >= clipTop - 4.0F && customY <= bodyTop + bodyH + 4.0F) {
                    Color customBg = GuiTheme.MODULE_OFF_COLOR
                            .multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY * GuiTheme.MODULE_OPACITY * cardAlpha);
                    Render2DUtils.drawRoundedRect(graphics, bodyX, customY, usableW, customH, 6.0F, customBg);
                    float settingY = customY + 2.0F;
                    themeColorModeComponent.render(graphics, bodyX, settingY, usableW,
                            mouseX, mouseY, cardAlpha, dt);
                    settingY += themeColorModeComponent.height();
                    customThemeComponent.render(graphics, bodyX, settingY, usableW,
                            mouseX, mouseY, cardAlpha, dt);
                    if (GuiTheme.isTwoColorMode()) {
                        settingY += customThemeComponent.height();
                        customSecondaryComponent.render(graphics, bodyX, settingY, usableW,
                                mouseX, mouseY, cardAlpha, dt);
                    }
                }
            } finally {
                graphics.disableScissor();
            }
        }

        if (maxScroll > 0.5F) {
            renderScrollbar(graphics, bodyX + bodyW - 2.0F, bodyTop + 2.0F, listHOrVisible(bodyH),
                    contentH, bodyH, smoothScroll, maxScroll);
        }
    }

    private static float listHOrVisible(float bodyH) {
        return Math.max(4.0F, bodyH - 4.0F);
    }

    private static void renderScrollbar(GuiGraphicsExtractor graphics, float barX, float trackTop, float trackHeight,
                                        float contentH, float visibleH, float scroll, float maxScroll) {
        if (trackHeight <= 4.0F || maxScroll <= 0.0F) {
            return;
        }
        Color barClr = GuiTheme.SCROLLBAR_COLOR;
        float barAlpha = GuiTheme.SCROLLBAR_OPACITY;
        if (barAlpha <= 0.01F) {
            return;
        }
        float thumbH = Math.max(12.0F, trackHeight * (visibleH / Math.max(visibleH, contentH)));
        float thumbY = trackTop + (trackHeight - thumbH) * (scroll / maxScroll);
        Render2DUtils.drawRoundedRect(graphics, barX, thumbY, 1.6F, thumbH, 0.8F, barClr.multiplyAlpha(barAlpha));
    }

    private static float modulesContentHeight(List<ModuleComponent> list, int cols) {
        if (list.isEmpty()) {
            return 0.0F;
        }
        float[] colH = new float[cols];
        for (int i = 0; i < list.size(); i++) {
            int c = i % cols;
            if (colH[c] > 0.0F) {
                colH[c] += CARD_GAP;
            }
            colH[c] += list.get(i).height();
        }
        float max = 0.0F;
        for (int c = 0; c < cols; c++) {
            max = Math.max(max, colH[c]);
        }
        return max + 4.0F;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float w = width();
        float h = height();

        if (resetReveal > 0.25F && button == InputConstants.MOUSE_BUTTON_LEFT && isOverResetButton(mouseX, mouseY, w, h)) {
            resetWindowSize();
            return true;
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverResizeCorner(mouseX, mouseY, w, h)) {
            resizingCorner = true;
            resizeStartMouseX = (float) mouseX;
            resizeStartMouseY = (float) mouseY;
            resizeStartW = targetWidth;
            resizeStartH = targetHeight;
            listeningBindModule = null;
            inputTarget = InputTarget.NONE;
            return true;
        }

        if (mouseX < x || mouseX > x + w || mouseY < y || mouseY > y + h) {
            listeningBindModule = null;
            inputTarget = InputTarget.NONE;
            return false;
        }

        float sbW = sidebarWidth(w);
        float rightX = x + sbW;
        float rightW = w - sbW;
        float cy = y + TOP_BAR_HEIGHT * 0.5F;
        float searchW = Math.min(SEARCH_WIDTH, Math.max(88.0F, rightW * 0.36F));
        float searchX = rightX + rightW - OUTER_PAD - searchW;
        float searchY = cy - SEARCH_HEIGHT * 0.5F;

        if (mouseX >= searchX && mouseX <= searchX + searchW && mouseY >= searchY && mouseY <= searchY + SEARCH_HEIGHT) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                if (inputTarget != InputTarget.SEARCH) {
                    GuiSounds.focus();
                }
                inputTarget = InputTarget.SEARCH;
                listeningBindModule = null;
                cursorTimer = 0.0F;
            } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                if (!activeText(searchChars).isEmpty()) {
                    clearAnimatedChars(searchChars);
                    GuiSounds.delete();
                }
            }
            return true;
        }
        inputTarget = InputTarget.NONE;

        if (mouseX <= x + sbW) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                if (mouseY <= y + SIDEBAR_HEADER_HEIGHT) {
                    dragging = true;
                    dragOffsetX = (float) mouseX - x;
                    dragOffsetY = (float) mouseY - y;
                    return true;
                }
                float cardTop = y + h - OUTER_PAD - USER_CARD_HEIGHT - USER_CARD_GAP;
                if (mouseY <= cardTop) {
                    float itemX = x + TAB_PAD_X;
                    float itemW = sbW - TAB_PAD_X * 2.0F;
                    float cursor = y + SIDEBAR_TOP_PAD - smoothSidebarScroll;
                    SidebarSection currentSection = null;
                    SidebarTab[] tabs = SidebarTab.values();
                    for (int i = 0; i < tabs.length; i++) {
                        SidebarTab tab = tabs[i];
                        if (tab.section != currentSection) {
                            if (currentSection != null) {
                                cursor += SECTION_GAP;
                            }
                            cursor += SECTION_LABEL_HEIGHT;
                            currentSection = tab.section;
                        }
                        if (mouseX >= itemX && mouseX <= itemX + itemW
                                && mouseY >= cursor && mouseY <= cursor + TAB_HEIGHT) {
                            switchTab(tab);
                            return true;
                        }
                        cursor += TAB_HEIGHT + TAB_GAP;
                    }
                }
                if (mouseY <= y + TOP_BAR_HEIGHT) {
                    dragging = true;
                    dragOffsetX = (float) mouseX - x;
                    dragOffsetY = (float) mouseY - y;
                    return true;
                }
            }
            return true;
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT && mouseY <= y + TOP_BAR_HEIGHT) {
            dragging = true;
            dragOffsetX = (float) mouseX - x;
            dragOffsetY = (float) mouseY - y;
            return true;
        }

        float bodyTop = y + TOP_BAR_HEIGHT;
        float bodyH = Math.max(40.0F, h - TOP_BAR_HEIGHT - OUTER_PAD);
        float bodyX = rightX + OUTER_PAD;
        float bodyW = rightW - OUTER_PAD * 2.0F;
        String query = activeText(searchChars).trim().toLowerCase(Locale.ROOT);

        if (mouseX >= bodyX && mouseX <= bodyX + bodyW && mouseY >= bodyTop && mouseY <= bodyTop + bodyH) {
            if (activeTab.category != null) {
                List<ModuleComponent> list = query.isEmpty()
                        ? byCategory.getOrDefault(activeTab.category, List.of())
                        : filteredModules(query);
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).mouseClicked(mouseX, mouseY, button)) {
                        return true;
                    }
                }
            } else if (activeTab == SidebarTab.BINDS && button == InputConstants.MOUSE_BUTTON_LEFT) {
                List<Module> modules = filteredBindModules(query);
                int cols = bodyW >= 245.0F ? 2 : 1;
                float rowH = 22.0F;
                int rows = (modules.size() + cols - 1) / cols;
                float contentH = rows * rowH + Math.max(0, rows - 1) * CARD_GAP + 4.0F;
                float maxScroll = Math.max(0.0F, contentH - bodyH);
                float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
                float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;

                for (int i = 0; i < modules.size(); i++) {
                    int r = i / cols;
                    int c = i % cols;
                    float rx = bodyX + c * (colW + COLUMN_GAP);
                    float ry = bodyTop + r * (rowH + CARD_GAP) - smoothScroll;
                    if (mouseX >= rx && mouseX <= rx + colW && mouseY >= ry && mouseY <= ry + rowH) {
                        Module target = modules.get(i);
                        listeningBindModule = listeningBindModule == target ? null : target;
                        GuiSounds.modeSelect();
                        return true;
                    }
                }
                listeningBindModule = null;
            } else if (activeTab == SidebarTab.CONFIG) {
                float createBtnW = 60.0F;
                float inputH = 22.0F;
                float inputW = Math.max(80.0F, bodyW - createBtnW - 6.0F);
                if (mouseX >= bodyX && mouseX <= bodyX + inputW && mouseY >= bodyTop && mouseY <= bodyTop + inputH) {
                    if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                        if (inputTarget != InputTarget.CONFIG_NAME) {
                            GuiSounds.focus();
                        }
                        inputTarget = InputTarget.CONFIG_NAME;
                        cursorTimer = 0.0F;
                    } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                        if (!activeText(configNameChars).isEmpty()) {
                            clearAnimatedChars(configNameChars);
                            GuiSounds.delete();
                        }
                    }
                    return true;
                }

                float createX = bodyX + inputW + 6.0F;
                if (button == InputConstants.MOUSE_BUTTON_LEFT
                        && mouseX >= createX && mouseX <= createX + createBtnW
                        && mouseY >= bodyTop && mouseY <= bodyTop + inputH) {
                    String newName = activeText(configNameChars);
                    if (!newName.isEmpty() && ConfigManager.saveAs(newName)) {
                        clearAnimatedChars(configNameChars);
                        GuiSounds.action();
                    }
                    return true;
                }

                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    List<String> configs = ConfigManager.listConfigs();
                    float listTop = bodyTop + inputH + 8.0F;
                    float listH = Math.max(20.0F, bodyH - inputH - 8.0F);
                    float cardH = 36.0F;
                    float contentH = configs.size() * cardH + Math.max(0, configs.size() - 1) * CARD_GAP + 4.0F;
                    float maxScroll = Math.max(0.0F, contentH - listH);
                    float cardW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;

                    if (mouseY >= listTop && mouseY <= listTop + listH) {
                        for (int i = 0; i < configs.size(); i++) {
                            String cfgName = configs.get(i);
                            float cyRow = listTop + i * (cardH + CARD_GAP) - smoothScroll;
                            if (mouseY < cyRow || mouseY > cyRow + cardH) {
                                continue;
                            }
                            boolean canDelete = !"default".equals(cfgName);
                            float btnH = 18.0F;
                            float btnY = cyRow + (cardH - btnH) * 0.5F;
                            float rightCursor = bodyX + cardW - 8.0F;

                            if (canDelete) {
                                float delW = 18.0F;
                                float delX = rightCursor - delW;
                                if (mouseX >= delX && mouseX <= delX + delW && mouseY >= btnY && mouseY <= btnY + btnH) {
                                    ConfigManager.deleteConfig(cfgName);
                                    GuiSounds.delete();
                                    return true;
                                }
                                rightCursor = delX - 4.0F;
                            }

                            float loadW = 52.0F;
                            float loadX = rightCursor - loadW;
                            if (mouseX >= loadX && mouseX <= loadX + loadW && mouseY >= btnY && mouseY <= btnY + btnH) {
                                ConfigManager.loadConfig(cfgName);
                                GuiSounds.action();
                                return true;
                            }
                            rightCursor = loadX - 4.0F;

                            float saveW = 54.0F;
                            float saveX = rightCursor - saveW;
                            if (mouseX >= saveX && mouseX <= saveX + saveW && mouseY >= btnY && mouseY <= btnY + btnH) {
                                ConfigManager.saveAs(cfgName);
                                GuiSounds.action();
                                return true;
                            }
                        }
                    }
                }
            } else if (activeTab == SidebarTab.THEMES) {
                List<GuiTheme.ThemePreset> presets = filteredThemes(query);
                int cols = bodyW >= 245.0F ? 2 : 1;
                float cardH = 34.0F;
                float contentH = themesContentHeight(presets, cols);
                float maxScroll = Math.max(0.0F, contentH - bodyH);
                float usableW = maxScroll > 0.5F ? bodyW - 6.0F : bodyW;
                float colW = cols == 2 ? (usableW - COLUMN_GAP) * 0.5F : usableW;

                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    for (int i = 0; i < presets.size(); i++) {
                        int r = i / cols;
                        int c = i % cols;
                        float cx = bodyX + c * (colW + COLUMN_GAP);
                        float cardY = bodyTop + r * (cardH + CARD_GAP) - smoothScroll;
                        if (mouseX >= cx && mouseX <= cx + colW && mouseY >= cardY && mouseY <= cardY + cardH) {
                            GuiTheme.ThemePreset preset = presets.get(i);
                            GuiTheme.applyPreset(preset);
                            int presetIdx = GuiTheme.PRESETS.indexOf(preset);
                            if (presetIdx >= 0) {
                                themeSelectProgress[presetIdx] = 0.0F;
                            }
                            customThemeSetting.set(GuiTheme.targetAccentColor());
                            customSecondarySetting.set(GuiTheme.targetSwitchOnColor());
                            ConfigManager.markDirty();
                            GuiSounds.themeSelect();
                            return true;
                        }
                    }
                }

                if (themeColorModeComponent.mouseClicked(mouseX, mouseY, button)) {
                    boolean nextTwoColor = themeColorModeSetting.is("Два цвета");
                    if (nextTwoColor != GuiTheme.isTwoColorMode()) {
                        GuiTheme.setTwoColorMode(nextTwoColor);
                        ConfigManager.markDirty();
                    }
                    return true;
                }

                if (customThemeComponent.mouseClicked(mouseX, mouseY, button)) {
                    if (customThemeSetting.rawGet().argb() != GuiTheme.targetAccentColor().argb()) {
                        GuiTheme.setCustomAccent(customThemeSetting.rawGet());
                        customSecondarySetting.set(GuiTheme.targetSwitchOnColor());
                        ConfigManager.markDirty();
                    }
                    return true;
                }

                if (GuiTheme.isTwoColorMode() && customSecondaryComponent.mouseClicked(mouseX, mouseY, button)) {
                    if (customSecondarySetting.rawGet().argb() != GuiTheme.targetSwitchOnColor().argb()) {
                        GuiTheme.setCustomSecondary(customSecondarySetting.rawGet());
                        ConfigManager.markDirty();
                    }
                    return true;
                }
            }
        }

        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        float w = width();
        float h = height();
        if (mouseX < x || mouseX > x + w || mouseY < y || mouseY > y + h) {
            return false;
        }

        float sbW = sidebarWidth(w);
        if (mouseX <= x + sbW) {
            float availableTabAreaH = Math.max(40.0F, h - USER_CARD_HEIGHT - OUTER_PAD - USER_CARD_GAP);
            float maxSbScroll = Math.max(0.0F, sidebarContentHeight() - availableTabAreaH);
            if (maxSbScroll > 0.0F) {
                targetSidebarScroll = Math.clamp(targetSidebarScroll - (float) scrollY * 16.0F, 0.0F, maxSbScroll);
            }
            return true;
        }

        float rightX = x + sbW;
        float rightW = w - sbW;
        float bodyTop = y + TOP_BAR_HEIGHT;
        float bodyH = Math.max(40.0F, h - TOP_BAR_HEIGHT - OUTER_PAD);
        float bodyX = rightX + OUTER_PAD;
        float bodyW = rightW - OUTER_PAD * 2.0F;
        String query = activeText(searchChars).trim().toLowerCase(Locale.ROOT);

        if (activeTab.category != null) {
            List<ModuleComponent> list = query.isEmpty()
                    ? byCategory.getOrDefault(activeTab.category, List.of())
                    : filteredModules(query);
            int cols = bodyW >= 245.0F ? 2 : 1;
            float maxScroll = Math.max(0.0F, modulesContentHeight(list, cols) - bodyH);
            if (maxScroll > 0.0F) {
                targetScroll = Math.clamp(targetScroll - (float) scrollY * 18.0F, 0.0F, maxScroll);
            }
            return true;
        }

        if (activeTab == SidebarTab.BINDS) {
            List<Module> modules = filteredBindModules(query);
            int cols = bodyW >= 245.0F ? 2 : 1;
            float rowH = 22.0F;
            int rows = (modules.size() + cols - 1) / cols;
            float contentH = rows * rowH + Math.max(0, rows - 1) * CARD_GAP + 4.0F;
            float maxScroll = Math.max(0.0F, contentH - bodyH);
            if (maxScroll > 0.0F) {
                targetScroll = Math.clamp(targetScroll - (float) scrollY * 18.0F, 0.0F, maxScroll);
            }
            return true;
        }

        if (activeTab == SidebarTab.CONFIG) {
            List<String> configs = ConfigManager.listConfigs();
            float listH = Math.max(20.0F, bodyH - 22.0F - 8.0F);
            float cardH = 36.0F;
            float contentH = configs.size() * cardH + Math.max(0, configs.size() - 1) * CARD_GAP + 4.0F;
            float maxScroll = Math.max(0.0F, contentH - listH);
            if (maxScroll > 0.0F) {
                targetScroll = Math.clamp(targetScroll - (float) scrollY * 18.0F, 0.0F, maxScroll);
            }
            return true;
        }

        if (activeTab == SidebarTab.THEMES) {
            List<GuiTheme.ThemePreset> presets = filteredThemes(query);
            int cols = bodyW >= 245.0F ? 2 : 1;
            float maxScroll = Math.max(0.0F, themesContentHeight(presets, cols) - bodyH);
            if (maxScroll > 0.0F) {
                targetScroll = Math.clamp(targetScroll - (float) scrollY * 18.0F, 0.0F, maxScroll);
            }
            return true;
        }

        return true;
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (resizingCorner) {
            applyResize((float) mouseX, (float) mouseY);
            return;
        }
        if (dragging) {
            float nx = (float) mouseX - dragOffsetX;
            float ny = (float) mouseY - dragOffsetY;
            x = nx;
            y = ny;
            targetX = nx;
            targetY = ny;
        }
        String query = activeText(searchChars).trim().toLowerCase(Locale.ROOT);
        if (activeTab.category != null) {
            List<ModuleComponent> list = query.isEmpty()
                    ? byCategory.getOrDefault(activeTab.category, List.of())
                    : filteredModules(query);
            for (int i = 0; i < list.size(); i++) {
                list.get(i).mouseDragged(mouseX, mouseY);
            }
        } else if (activeTab == SidebarTab.THEMES) {
            customThemeComponent.mouseDragged(mouseX, mouseY);
            if (customThemeSetting.rawGet().argb() != GuiTheme.targetAccentColor().argb()) {
                GuiTheme.setCustomAccent(customThemeSetting.rawGet());
                customSecondarySetting.set(GuiTheme.targetSwitchOnColor());
                ConfigManager.markDirty();
            }
            if (GuiTheme.isTwoColorMode()) {
                customSecondaryComponent.mouseDragged(mouseX, mouseY);
                if (customSecondarySetting.rawGet().argb() != GuiTheme.targetSwitchOnColor().argb()) {
                    GuiTheme.setCustomSecondary(customSecondarySetting.rawGet());
                    ConfigManager.markDirty();
                }
            }
        }
    }

    public void mouseReleased() {
        dragging = false;
        resizingCorner = false;
        releaseAll();
    }

    private boolean isOverResizeCorner(double mouseX, double mouseY, float w, float h) {
        return mouseX >= x + w - CORNER_GRAB_INNER && mouseX <= x + w + CORNER_GRAB_OUTER
                && mouseY >= y + h - CORNER_GRAB_INNER && mouseY <= y + h + CORNER_GRAB_OUTER;
    }

    private void applyResize(float mouseX, float mouseY) {
        float dx = mouseX - resizeStartMouseX;
        float dy = mouseY - resizeStartMouseY;
        float rawW = resizeStartW + dx;
        float rawH = resizeStartH + dy;

        boolean shiftDown = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);

        float newW;
        float newH;
        if (shiftDown) {
            float aspect = DEFAULT_WIDTH / DEFAULT_HEIGHT;
            float minPropW = Math.max(MIN_WIDTH, MIN_HEIGHT * aspect);
            float maxPropW = Math.min(MAX_WIDTH, MAX_HEIGHT * aspect);
            float deltaW = Math.abs(rawW - resizeStartW);
            float deltaHAsW = Math.abs(rawH - resizeStartH) * aspect;
            newW = deltaW >= deltaHAsW ? rawW : rawH * aspect;
            newW = Math.round(newW / 8.0F) * 8.0F;
            newW = Math.clamp(newW, minPropW, maxPropW);
            newH = newW / aspect;
        } else {
            newW = Math.clamp(rawW, MIN_WIDTH, MAX_WIDTH);
            newH = Math.clamp(rawH, MIN_HEIGHT, MAX_HEIGHT);
        }

        targetWidth = newW;
        targetHeight = newH;
    }

    private void renderResizeCornerBorder(GuiGraphicsExtractor graphics, float w, float h, float panelOpacity) {
        if (panelOpacity <= 0.01F || resizeCornerHover <= 0.01F) {
            return;
        }
        float alpha = resizeCornerHover * 0.92F * Math.max(0.45F, panelOpacity);
        Color borderColor = Color.WHITE.multiplyAlpha(alpha);
        float expand = 2.5F;

        int sx0 = (int) Math.floor(x + w - CORNER_BORDER_SPAN);
        int sy0 = (int) Math.floor(y + h - CORNER_BORDER_SPAN);
        int sx1 = (int) Math.ceil(x + w + expand + 2.0F);
        int sy1 = (int) Math.ceil(y + h + expand + 2.0F);
        if (sx1 <= sx0 || sy1 <= sy0) {
            return;
        }

        graphics.enableScissor(sx0, sy0, sx1, sy1);
        try {
            Render2DUtils.drawRoundedOutline(
                    graphics,
                    x - expand,
                    y - expand,
                    w + expand * 2.0F,
                    h + expand * 2.0F,
                    WINDOW_RADIUS + expand,
                    CORNER_BORDER_THICKNESS,
                    borderColor
            );
        } finally {
            graphics.disableScissor();
        }
    }

    private float resetBtnX(float w) {
        return x + w - RESET_BTN_WIDTH;
    }

    private float resetBtnY(float h) {
        return y + h + RESET_BTN_GAP;
    }

    private boolean isNearResetCorner(double mouseX, double mouseY, float w, float h) {
        float cx = x + w;
        float cy = y + h;
        return mouseX >= cx - 42.0F && mouseX <= cx + 22.0F
                && mouseY >= cy - 42.0F && mouseY <= cy + RESET_BTN_GAP + RESET_BTN_HEIGHT + 12.0F;
    }

    private boolean isOverResetButton(double mouseX, double mouseY, float w, float h) {
        float bx = resetBtnX(w);
        float by = resetBtnY(h);
        return mouseX >= bx && mouseX <= bx + RESET_BTN_WIDTH
                && mouseY >= by && mouseY <= by + RESET_BTN_HEIGHT;
    }

    private void renderResetButton(GuiGraphicsExtractor graphics, float w, float h, float panelOpacity, Color accent) {
        float ease = easeOutCubic(resetReveal);
        float alpha = Math.clamp(resetReveal * 1.35F, 0.0F, 1.0F) * Math.max(0.45F, panelOpacity);
        if (alpha <= 0.01F) {
            return;
        }

        float bx = resetBtnX(w);
        float by = resetBtnY(h) - (1.0F - ease) * 4.0F;

        Color bg = accent.lerp(accent.brighter(0.15F), resetHover)
                .multiplyAlpha((0.88F + 0.12F * resetHover) * alpha);
        Color textClr = Color.WHITE.multiplyAlpha(alpha);

        Render2DUtils.drawShadow(graphics, bx, by, RESET_BTN_WIDTH, RESET_BTN_HEIGHT, 4.5F, 6.0F, 0.0F, 0.0F, 2.0F,
                GuiTheme.SHADOW_COLOR.multiplyAlpha(0.65F * alpha));
        Render2DUtils.drawRoundedRect(graphics, bx, by, RESET_BTN_WIDTH, RESET_BTN_HEIGHT, 4.5F, bg);

        float centerY = by + RESET_BTN_HEIGHT * 0.5F;
        GuiIcons.drawIcon(graphics, Fonts.ICONS2, GuiIcons.ICONS2_ARROW_CIRCLE,
                bx + 8.5F, centerY, 6.5F, textClr);
        Render2DUtils.text(Fonts.MEDIUM, "Сброс", bx + 15.0F, centerY, 6.2F)
                .align(TextAlign.LEFT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(textClr)
                .render(graphics);
    }

    private void resetWindowSize() {
        float centerX = targetX + targetWidth * 0.5F;
        float centerY = targetY + targetHeight * 0.5F;
        targetWidth = DEFAULT_WIDTH;
        targetHeight = DEFAULT_HEIGHT;
        targetX = centerX - DEFAULT_WIDTH * 0.5F;
        targetY = centerY - DEFAULT_HEIGHT * 0.5F;
        GuiSounds.action();
    }

    public @Nullable Module hoveredModule(double mouseX, double mouseY) {
        if (activeTab.category == null) {
            return null;
        }
        float w = width();
        float h = height();
        float sbW = sidebarWidth(w);
        float rightX = x + sbW;
        float rightW = w - sbW;
        float bodyTop = y + TOP_BAR_HEIGHT;
        float bodyH = Math.max(40.0F, h - TOP_BAR_HEIGHT - OUTER_PAD);
        float bodyX = rightX + OUTER_PAD;
        float bodyW = rightW - OUTER_PAD * 2.0F;

        if (mouseX < bodyX || mouseX > bodyX + bodyW || mouseY < bodyTop || mouseY > bodyTop + bodyH) {
            return null;
        }
        String query = activeText(searchChars).trim().toLowerCase(Locale.ROOT);
        List<ModuleComponent> list = query.isEmpty()
                ? byCategory.getOrDefault(activeTab.category, List.of())
                : filteredModules(query);
        for (int i = 0; i < list.size(); i++) {
            ModuleComponent comp = list.get(i);
            if (comp.isHovered(mouseX, mouseY)) {
                return comp.module();
            }
        }
        return null;
    }

    private static float easeOutCubic(float t) {
        float x = 1.0F - t;
        return 1.0F - x * x * x;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.45F;
        float c3 = c1 + 1.0F;
        float x = t - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static float easeInBack(float t) {
        float c1 = 1.15F;
        float c3 = c1 + 1.0F;
        return c3 * t * t * t - c1 * t * t;
    }

    private static String formatKey(int keyCode) {
        if (keyCode == InputConstants.UNKNOWN.getValue() || keyCode <= 0) {
            return "None";
        }
        String name = InputConstants.Type.KEYBOARD.getOrCreate(keyCode).getDisplayName().getString();
        return name.toUpperCase(Locale.ROOT);
    }
}
