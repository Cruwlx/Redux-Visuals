package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.jspecify.annotations.Nullable;

/**
 * Full-screen minimalist settings interface inspired by a sidebar + tabbed layout,
 * rendered over the same live MenuBackgroundRenderer shader as MainMenuScreen.
 */
public final class ReduxSettingsScreen extends Screen {
    public enum Category {
        GRAPHICS("Графика", "Игра", MenuIcons.MONITOR),
        SOUND("Звук", "Игра", MenuIcons.SLIDERS),
        CONTROLS("Управление", "Игра", MenuIcons.KEYBOARD),
        CHAT("Чат", "Игра", MenuIcons.CHAT),
        APPEARANCE("Внешний вид", "Вид", MenuIcons.USER),
        LANGUAGE("Язык", "Вид", MenuIcons.GLOBE),
        PACKS("Ресурспаки", "Вид", MenuIcons.LAYERS_LINE),
        ACCESSIBILITY("Доступность", "Система", MenuIcons.SHIELD_USER),
        OTHER("Прочее", "Система", MenuIcons.GRID);

        final String title;
        final String group;
        final String icon;

        Category(String title, String group, String icon) {
            this.title = title;
            this.group = group;
            this.icon = icon;
        }
    }

    private enum GraphicsTab {
        GENERAL("Основное"),
        QUALITY("Качество"),
        PERFORMANCE("Производительность"),
        INTERFACE("Интерфейс");

        final String title;

        GraphicsTab(String title) {
            this.title = title;
        }
    }

    private interface SettingItem {
        String label();
    }

    private record SliderItem(
            String id,
            String label,
            double min,
            double max,
            double step,
            Supplier<Double> getter,
            Consumer<Double> setter,
            Function<Double, String> formatter,
            boolean commitOnRelease
    ) implements SettingItem {
    }

    private record ToggleItem(
            String id,
            String label,
            Supplier<Boolean> getter,
            Consumer<Boolean> setter
    ) implements SettingItem {
    }

    private record CycleItem<T>(
            String id,
            String label,
            T[] values,
            Supplier<T> getter,
            Consumer<T> setter,
            Function<T, String> formatter
    ) implements SettingItem {
        void cycle(int delta) {
            T current = getter.get();
            int idx = 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(current)) {
                    idx = i;
                    break;
                }
            }
            int next = (idx + delta + values.length) % values.length;
            setter.accept(values[next]);
        }

        String displayValue() {
            return formatter.apply(getter.get());
        }
    }

    private record ActionItem(
            String id,
            String label,
            String buttonLabel,
            Runnable action
    ) implements SettingItem {
    }

    private record LangEntry(String code, String name, String region) {
    }

    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 148.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float NAV_ROW_H = 20.0F;
    private static final float NAV_ROW_GAP = 2.0F;
    private static final float CONTENT_PAD_X = MenuTheme.SPACE_6;
    private static final float GLOBAL_SEARCH_Y = MenuTheme.SPACE_4;
    private static final float CONTENT_TOP = 78.0F;
    private static final float MAX_ROWS_W = 460.0F;
    private static final float MAX_PACKS_W = 620.0F;
    private static final float CHAR_ANIM_IN_DURATION = 0.22F;
    private static final float CHAR_ANIM_OUT_DURATION = 0.16F;

    private static final float TAB_H = 20.0F;
    private static final float TAB_GAP = MenuTheme.SPACE_4;
    private static final float ROW_H = 26.0F;
    private static final float ROW_GAP = MenuTheme.SPACE_1;
    private static final float SLIDER_W = 124.0F;
    private static final float SLIDER_TRACK_H = 2.0F;
    private static final float SLIDER_THUMB = 6.5F;
    private static final float TOGGLE_W = 30.0F;
    private static final float TOGGLE_H = 12.0F;
    private static final float TOGGLE_KNOB_W = 12.0F;
    private static final float TOGGLE_KNOB_H = 8.0F;
    private static final float CYCLE_H = 18.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;
    private static final float SEARCH_H = 22.0F;
    private static final float LANG_ROW_H = 26.0F;
    private static final float KEY_ROW_H = 22.0F;
    private static final float KEY_BTN_W = 72.0F;
    private static final float KEY_RESET_SIZE = 18.0F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color HAIRLINE = Color.rgba(237, 237, 237, 16);
    private static final Color TRACK_BG = Color.rgba(255, 255, 255, 32);
    private static final Color ROW_HOVER_BG = Color.rgba(255, 255, 255, 8);
    private static final Color THUMB_COLOR = Color.rgb(245, 245, 247);

    private static final String[] GROUPS = {"Игра", "Вид", "Система"};

    private final @Nullable Screen parent;
    private final Map<Category, Float> navHover = new EnumMap<>(Category.class);
    private final Map<Category, Float> navSelect = new EnumMap<>(Category.class);
    private final Map<GraphicsTab, Float> tabHover = new EnumMap<>(GraphicsTab.class);
    private final Map<String, Float> rowHover = new HashMap<>();
    private final Map<String, Float> toggleAnim = new HashMap<>();
    private final Map<String, Float> sliderAnim = new HashMap<>();
    private final Map<String, Float> sliderHover = new HashMap<>();
    private final Map<String, Float> langHover = new HashMap<>();
    private final Map<String, Float> keyHover = new HashMap<>();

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

    private final List<SettingItem> currentItems = new ArrayList<>();
    private final List<SettingItem> searchResults = new ArrayList<>();
    private final List<AnimatedChar> searchChars = new ArrayList<>();
    private final List<LangEntry> languages = new ArrayList<>();
    private final List<KeyMapping> filteredKeys = new ArrayList<>();

    private Category activeCategory;
    private GraphicsTab activeTab = GraphicsTab.GENERAL;
    private @Nullable ResourcePackPane packPane;
    private @Nullable SliderItem draggingSlider;
    private double draggingValue;

    private boolean globalSearchFocused;
    private float globalSearchFocusAnim;
    private float globalPlaceholderAlpha = 1.0F;

    private boolean keybindsOpen;
    private @Nullable KeyMapping listeningKey;
    private String keySearch = "";
    private boolean keySearchFocused;
    private float keyFocusProgress;
    private float keyBackHover;
    private float keyResetAllHover;
    private float cursorTimer;

    private float backHover;
    private float tabLineX;
    private float tabLineW;
    private boolean tabLineInit;
    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private float contentProgress;
    private float titleProgress;
    private long lastFrameNanos;

    public ReduxSettingsScreen(@Nullable Screen parent) {
        this(parent, Category.GRAPHICS);
    }

    public ReduxSettingsScreen(@Nullable Screen parent, Category initialCategory) {
        super(Component.literal("Настройки"));
        this.parent = parent;
        this.activeCategory = initialCategory;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        contentProgress = 0.0F;
        titleProgress = 0.0F;
        draggingSlider = null;
        keybindsOpen = false;
        listeningKey = null;
        keySearchFocused = false;
        globalSearchFocused = false;
        clearSearchChars();
        searchResults.clear();
        globalSearchFocused = false;
        tabLineInit = false;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        loadLanguages();
        rebuildCategoryItems();
        if (activeCategory == Category.PACKS && packPane == null) {
            packPane = new ResourcePackPane();
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().options.save();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean capturesInput() {
        if (activeCategory == Category.PACKS && packPane != null) {
            return packPane.capturesInput();
        }
        return globalSearchFocused
                || (activeCategory == Category.CONTROLS && keybindsOpen && (keySearchFocused || listeningKey != null));
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (activeCategory == Category.PACKS && packPane != null) {
            packPane.onFilesDrop(paths);
        }
    }

    private void switchCategory(Category category) {
        if (activeCategory == category) {
            return;
        }
        activeCategory = category;
        contentProgress = 0.0F;
        titleProgress = 0.0F;
        scrollTarget = 0.0F;
        scrollCurrent = 0.0F;
        draggingSlider = null;
        keybindsOpen = false;
        listeningKey = null;
        keySearchFocused = false;
        globalSearchFocused = false;
        clearSearchChars();
        searchResults.clear();
        if (packPane != null) {
            packPane.unfocus();
        }
        if (category == Category.PACKS && packPane == null) {
            packPane = new ResourcePackPane();
        }
        if (category == Category.LANGUAGE) {
            loadLanguages();
        }
        rebuildCategoryItems();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
    }

    private void switchTab(GraphicsTab tab) {
        if (activeTab == tab) {
            return;
        }
        activeTab = tab;
        contentProgress = 0.0F;
        scrollTarget = 0.0F;
        scrollCurrent = 0.0F;
        draggingSlider = null;
        rebuildCategoryItems();
    }

    private void loadLanguages() {
        languages.clear();
        LanguageManager lm = Minecraft.getInstance().getLanguageManager();
        SortedMap<String, LanguageInfo> map = lm.getLanguages();
        String[] allowed = {"ru_ru", "en_us"};
        for (String code : allowed) {
            LanguageInfo info = map.get(code);
            if (info != null) {
                languages.add(new LangEntry(code, info.name(), info.region()));
            }
        }
        if (languages.isEmpty()) {
            languages.add(new LangEntry("ru_ru", "Русский", "Россия"));
            languages.add(new LangEntry("en_us", "English", "US"));
        }
    }

    private void openKeybinds() {
        keybindsOpen = true;
        listeningKey = null;
        keySearch = "";
        keySearchFocused = false;
        contentProgress = 0.0F;
        scrollTarget = 0.0F;
        scrollCurrent = 0.0F;
        filterKeybinds();
    }

    private void closeKeybinds() {
        keybindsOpen = false;
        listeningKey = null;
        keySearchFocused = false;
        contentProgress = 0.0F;
        scrollTarget = 0.0F;
        scrollCurrent = 0.0F;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
    }

    private void filterKeybinds() {
        filteredKeys.clear();
        KeyMapping[] mappings = Minecraft.getInstance().options.keyMappings;
        String q = keySearch.trim().toLowerCase(Locale.ROOT);
        for (KeyMapping km : mappings) {
            if (q.isEmpty()) {
                filteredKeys.add(km);
                continue;
            }
            String name = I18n.get(km.getName()).toLowerCase(Locale.ROOT);
            String key = km.getTranslatedKeyMessage().getString().toLowerCase(Locale.ROOT);
            if (name.contains(q) || key.contains(q)) {
                filteredKeys.add(km);
            }
        }
        filteredKeys.sort((a, b) -> {
            int c = a.getCategory().label().getString().compareToIgnoreCase(b.getCategory().label().getString());
            if (c != 0) {
                return c;
            }
            return I18n.get(a.getName()).compareToIgnoreCase(I18n.get(b.getName()));
        });
    }

    private void rebuildCategoryItems() {
        currentItems.clear();
        Minecraft mc = Minecraft.getInstance();
        Options o = mc.options;
        appendCategoryItems(activeCategory, o, mc, currentItems);
    }

    private void rebuildSearchResults() {
        searchResults.clear();
        String query = activeSearchText().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Options o = mc.options;
        GraphicsTab savedTab = activeTab;
        List<SettingItem> pool = new ArrayList<>();
        for (GraphicsTab tab : GraphicsTab.values()) {
            activeTab = tab;
            buildGraphicsTabInto(o, pool);
        }
        activeTab = savedTab;
        for (Category cat : Category.values()) {
            if (cat != Category.GRAPHICS && cat != Category.LANGUAGE && cat != Category.PACKS) {
                appendCategoryItems(cat, o, mc, pool);
            }
        }
        for (SettingItem item : pool) {
            if (item.label().toLowerCase(Locale.ROOT).contains(query)) {
                searchResults.add(item);
            }
        }
    }

    private void buildGraphicsTabInto(Options o, List<SettingItem> out) {
        List<SettingItem> prev = new ArrayList<>(currentItems);
        currentItems.clear();
        buildGraphicsTab(o);
        out.addAll(currentItems);
        currentItems.clear();
        currentItems.addAll(prev);
    }

    private List<SettingItem> activeItemsList() {
        return isGlobalSearchActive() ? searchResults : currentItems;
    }

    private boolean isGlobalSearchActive() {
        return !activeSearchText().trim().isEmpty();
    }

    private String activeSearchText() {
        StringBuilder sb = new StringBuilder(searchChars.size());
        for (AnimatedChar c : searchChars) {
            if (!c.removing) {
                sb.append(c.text);
            }
        }
        return sb.toString();
    }

    private void appendSearchChar(char ch) {
        if (activeSearchText().length() >= 36) {
            return;
        }
        String s = String.valueOf(ch);
        float adv = MenuTheme.textWidth(s, FONT_SIZE);
        searchChars.add(new AnimatedChar(s, adv > 0.0F ? adv : 3.5F));
        rebuildSearchResults();
        contentProgress = 0.0F;
        scrollTarget = 0.0F;
    }

    private void removeLastSearchChar(boolean all) {
        if (all) {
            clearSearchChars();
        } else {
            for (int i = searchChars.size() - 1; i >= 0; i--) {
                AnimatedChar c = searchChars.get(i);
                if (!c.removing) {
                    c.removing = true;
                    break;
                }
            }
        }
        rebuildSearchResults();
        scrollTarget = 0.0F;
    }

    private void clearSearchChars() {
        for (AnimatedChar c : searchChars) {
            c.removing = true;
        }
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float p = t - 1.0F;
        return 1.0F + c3 * p * p * p + c1 * p * p;
    }

    private static float easeInBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return c3 * t * t * t - c1 * t * t;
    }

    private void renderAnimatedGlobalSearch(GuiGraphicsExtractor g, float x, float y, float w,
                                            float dt, float ease, Color sync) {
        globalSearchFocusAnim = AppleGlass.lerp(globalSearchFocusAnim, globalSearchFocused ? 1.0F : 0.0F, 14.0F, dt);
        globalPlaceholderAlpha = AppleGlass.lerp(globalPlaceholderAlpha,
                activeSearchText().isEmpty() ? 1.0F : 0.0F, 16.0F, dt);

        var it = searchChars.iterator();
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

        Color bg = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, globalSearchFocusAnim);
        Render2DUtils.drawRoundedRect(g, x, y, w, SEARCH_H, MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        float cy = y + SEARCH_H * 0.5F;
        Color iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, globalSearchFocusAnim);
        GuiIcons.drawIcon(g, Fonts.ICONS, GuiIcons.SEARCH, x + w - 10.5F, cy, 7.6F,
                iconColor.multiplyAlpha(ease));

        float textLeft = x + 8.0F;
        float textRight = x + w - 20.0F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(y), Math.round(textRight), Math.round(y + SEARCH_H));
        try {
            if (globalPlaceholderAlpha > 0.02F) {
                MenuTheme.drawLeftText(g, "Поиск настроек", textLeft, cy, FONT_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(globalPlaceholderAlpha * ease));
            }
            float totalW = 0.0F;
            for (AnimatedChar c : searchChars) {
                float p = Math.clamp(c.progress, 0.0F, 1.0F);
                float widthFactor = c.removing
                        ? AppleGlass.easeOutCubic(p)
                        : Math.min(1.0F, p * 2.0F);
                totalW += c.advance * widthFactor;
            }
            float availableW = Math.max(0.0F, textRight - textLeft - 2.0F);
            float scrollOffset = Math.max(0.0F, totalW - availableW);

            float penX = textLeft - scrollOffset;
            for (AnimatedChar c : searchChars) {
                float p = Math.clamp(c.progress, 0.0F, 1.0F);
                float offsetY;
                float cAlpha;
                float widthFactor;
                if (c.removing) {
                    float drop = easeInBack(1.0F - p);
                    offsetY = drop * 7.0F;
                    cAlpha = Math.clamp(p * 1.4F, 0.0F, 1.0F);
                    widthFactor = AppleGlass.easeOutCubic(p);
                } else {
                    float bounce = easeOutBack(p);
                    offsetY = (1.0F - bounce) * 7.0F;
                    cAlpha = Math.clamp(p * 1.65F, 0.0F, 1.0F);
                    widthFactor = Math.min(1.0F, p * 2.0F);
                }
                if (cAlpha > 0.01F) {
                    MenuTheme.drawLeftText(g, c.text, penX, cy + offsetY, FONT_SIZE,
                            MenuTheme.TEXT_PRIMARY.multiplyAlpha(cAlpha * ease));
                }
                penX += c.advance * widthFactor;
            }

            if (globalSearchFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                Render2DUtils.drawRoundedRect(g, penX + 0.6F, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }
    }

    private void appendCategoryItems(Category category, Options o, Minecraft mc, List<SettingItem> target) {
        List<SettingItem> saved = new ArrayList<>(currentItems);
        boolean restore = target != currentItems;
        if (restore) {
            currentItems.clear();
        }
        switch (category) {
            case GRAPHICS -> buildGraphicsTab(o);
            case SOUND -> {
                addSoundSlider(o, SoundSource.MASTER, "Общая громкость");
                addSoundSlider(o, SoundSource.MUSIC, "Музыка");
                addSoundSlider(o, SoundSource.RECORDS, "Пластинки и блоки");
                addSoundSlider(o, SoundSource.WEATHER, "Погода");
                addSoundSlider(o, SoundSource.BLOCKS, "Блоки");
                addSoundSlider(o, SoundSource.HOSTILE, "Враждебные мобы");
                addSoundSlider(o, SoundSource.NEUTRAL, "Мирные мобы");
                addSoundSlider(o, SoundSource.PLAYERS, "Игроки");
                addSoundSlider(o, SoundSource.AMBIENT, "Окружение");
                addSoundSlider(o, SoundSource.VOICE, "Голос и речь");
                addSoundSlider(o, SoundSource.UI, "Интерфейс");
                currentItems.add(boolOpt("snd.sub", "Субтитры", o.showSubtitles()));
                currentItems.add(boolOpt("snd.dir", "Направленный звук", o.directionalAudio()));
            }
            case CONTROLS -> {
                currentItems.add(doubleSlider("ctl.sens", "Чувствительность", 0.0, 1.0, 0.01,
                        o.sensitivity(), v -> Math.round(v * 200.0) + "%"));
                currentItems.add(boolOpt("ctl.invy", "Инверсия мыши Y", o.invertMouseY()));
                currentItems.add(boolOpt("ctl.invx", "Инверсия мыши X", o.invertMouseX()));
                currentItems.add(doubleSlider("ctl.wheel", "Скорость прокрутки", 0.01, 10.0, 0.01,
                        o.mouseWheelSensitivity(), v -> String.format(Locale.ROOT, "%.2f", v)));
                currentItems.add(boolOpt("ctl.disc", "Дискретная прокрутка", o.discreteMouseScroll()));
                currentItems.add(boolOpt("ctl.jump", "Автопрыжок", o.autoJump()));
                currentItems.add(boolOpt("ctl.crouch", "Присед переключением", o.toggleCrouch()));
                currentItems.add(boolOpt("ctl.sprint", "Бег переключением", o.toggleSprint()));
                currentItems.add(new ActionItem("ctl.keys", "Клавиши управления", "Открыть",
                        this::openKeybinds));
            }
            case CHAT -> {
                currentItems.add(new CycleItem<>("chat.vis", "Видимость чата", ChatVisiblity.values(),
                        () -> o.chatVisibility().get(),
                        v -> {
                            o.chatVisibility().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case FULL -> "Виден";
                            case SYSTEM -> "Только команды";
                            case HIDDEN -> "Скрыт";
                        }));
                currentItems.add(doubleSlider("chat.op", "Непрозрачность чата", 0.0, 1.0, 0.01,
                        o.chatOpacity(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.bg", "Фон текста", 0.0, 1.0, 0.01,
                        o.textBackgroundOpacity(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.scale", "Масштаб чата", 0.0, 1.0, 0.01,
                        o.chatScale(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.w", "Ширина чата", 0.0, 1.0, 0.01,
                        o.chatWidth(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.hf", "Высота в фокусе", 0.0, 1.0, 0.01,
                        o.chatHeightFocused(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.hu", "Высота без фокуса", 0.0, 1.0, 0.01,
                        o.chatHeightUnfocused(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.line", "Интервал строк", 0.0, 1.0, 0.01,
                        o.chatLineSpacing(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("chat.delay", "Задержка сообщений", 0.0, 6.0, 0.1,
                        o.chatDelay(), v -> String.format(Locale.ROOT, "%.1f с", v)));
                currentItems.add(boolOpt("chat.colors", "Цвета чата", o.chatColors()));
                currentItems.add(boolOpt("chat.links", "Ссылки в чате", o.chatLinks()));
                currentItems.add(boolOpt("chat.prompt", "Запрос перед ссылкой", o.chatLinksPrompt()));
                currentItems.add(boolOpt("chat.sugg", "Автодополнение", o.autoSuggestions()));
            }
            case APPEARANCE -> {
                currentItems.add(new CycleItem<>("app.hand", "Основная рука", HumanoidArm.values(),
                        () -> o.mainHand().get(),
                        v -> {
                            o.mainHand().set(v);
                            o.save();
                        },
                        v -> v == HumanoidArm.LEFT ? "Левая" : "Правая"));
                addModelPartToggle(o, PlayerModelPart.CAPE, "Плащ");
                addModelPartToggle(o, PlayerModelPart.JACKET, "Куртка");
                addModelPartToggle(o, PlayerModelPart.LEFT_SLEEVE, "Левый рукав");
                addModelPartToggle(o, PlayerModelPart.RIGHT_SLEEVE, "Правый рукав");
                addModelPartToggle(o, PlayerModelPart.LEFT_PANTS_LEG, "Левая штанина");
                addModelPartToggle(o, PlayerModelPart.RIGHT_PANTS_LEG, "Правая штанина");
                addModelPartToggle(o, PlayerModelPart.HAT, "Головной убор");
            }
            case ACCESSIBILITY -> {
                currentItems.add(new CycleItem<>("acc.narr", "Диктор", NarratorStatus.values(),
                        () -> o.narrator().get(),
                        v -> {
                            o.narrator().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case OFF -> "Выкл";
                            case ALL -> "Всё";
                            case CHAT -> "Чат";
                            case SYSTEM -> "Система";
                        }));
                currentItems.add(boolOpt("acc.hc", "Высокая контрастность", o.highContrast()));
                currentItems.add(boolOpt("acc.hcb", "Контрастная обводка", o.highContrastBlockOutline()));
                currentItems.add(boolOpt("acc.dark", "Тёмный фон загрузки", o.darkMojangStudiosBackground()));
                currentItems.add(boolOpt("acc.flash", "Скрыть вспышки молнии", o.hideLightningFlash()));
                currentItems.add(doubleSlider("acc.eff", "Эффекты экрана", 0.0, 1.0, 0.01,
                        o.screenEffectScale(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("acc.fov", "Эффект поля зрения", 0.0, 1.0, 0.01,
                        o.fovEffectScale(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("acc.darkness", "Эффект тьмы", 0.0, 1.0, 0.01,
                        o.darknessEffectScale(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("acc.tilt", "Тряска от урона", 0.0, 1.0, 0.01,
                        o.damageTiltStrength(), ReduxSettingsScreen::pct));
            }
            case OTHER -> {
                currentItems.add(boolOpt("oth.list", "Показывать в списке игроков", o.allowServerListing()));
                currentItems.add(boolOpt("oth.realms", "Уведомления Realms", o.realmsNotifications()));
                currentItems.add(doubleSlider("oth.pan", "Скорость панорамы", 0.0, 1.0, 0.01,
                        o.panoramaSpeed(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("oth.notif", "Показ уведомлений", 0.5, 10.0, 0.5,
                        o.notificationDisplayTime(), v -> String.format(Locale.ROOT, "%.1f с", v)));
                currentItems.add(boolOpt("oth.splash", "Скрыть сплэши", o.hideSplashTexts()));
                currentItems.add(new ActionItem("oth.vanilla", "Ванильные настройки", "Открыть",
                        () -> mc.gui.setScreen(new OptionsScreen(this, o))));
            }
            case LANGUAGE, PACKS -> {
            }
        }
        if (restore) {
            target.addAll(currentItems);
            currentItems.clear();
            currentItems.addAll(saved);
        }
    }

    private void buildGraphicsTab(Options o) {
        switch (activeTab) {
            case GENERAL -> {
                currentItems.add(intSlider("gfx.fov", "Поле зрения", 30, 110, 1,
                        o.fov(), v -> String.valueOf(v.intValue()), false));
                currentItems.add(doubleSlider("gfx.gamma", "Яркость", 0.0, 1.0, 0.01,
                        o.gamma(), v -> {
                            int p = (int) Math.round(v * 100.0);
                            if (p == 0) {
                                return "Тускло";
                            }
                            if (p == 100) {
                                return "Ярко";
                            }
                            return p + "%";
                        }));
                currentItems.add(intSlider("gfx.blur", "Размытие фона", 0, 10, 1,
                        o.menuBackgroundBlurriness(), v -> v.intValue() == 0 ? "Выкл" : String.valueOf(v.intValue()), false));
                currentItems.add(intSlider("gfx.fps", "Ограничение FPS", 10, 260, 10,
                        o.framerateLimit(), v -> v.intValue() >= 260 ? "Без лимита" : v.intValue() + " fps", false));
                currentItems.add(new CycleItem<>("gfx.afkfps", "FPS в фоне", InactivityFpsLimit.values(),
                        () -> o.inactivityFpsLimit().get(),
                        v -> {
                            o.inactivityFpsLimit().set(v);
                            o.save();
                        },
                        v -> v == InactivityFpsLimit.MINIMIZED ? "Свёрнуто" : "Бездействие"));
                currentItems.add(boolOpt("gfx.vsync", "Вертикальная синхронизация", o.enableVsync()));
                currentItems.add(boolOpt("gfx.fs", "Полноэкранный режим", o.fullscreen()));
            }
            case QUALITY -> {
                currentItems.add(new CycleItem<>("gfx.preset", "Пресет графики", GraphicsPreset.values(),
                        () -> o.graphicsPreset().get(),
                        v -> {
                            o.graphicsPreset().set(v);
                            if (v != GraphicsPreset.CUSTOM) {
                                o.applyGraphicsPreset(v);
                            }
                            o.save();
                        },
                        v -> switch (v) {
                            case FAST -> "Быстро";
                            case FANCY -> "Детально";
                            case FABULOUS -> "Потрясающе";
                            case CUSTOM -> "Свой";
                        }));
                currentItems.add(boolOpt("gfx.ao", "Мягкое освещение", o.ambientOcclusion()));
                currentItems.add(intSlider("gfx.biome", "Сглаживание биомов", 0, 7, 1,
                        o.biomeBlendRadius(), v -> {
                            int n = v.intValue() * 2 + 1;
                            return v.intValue() == 0 ? "Выкл" : n + "x" + n;
                        }, false));
                currentItems.add(new CycleItem<>("gfx.clouds", "Облака", CloudStatus.values(),
                        () -> o.cloudStatus().get(),
                        v -> {
                            o.cloudStatus().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case OFF -> "Выкл";
                            case FAST -> "Быстрые";
                            case FANCY -> "Детальные";
                        }));
                currentItems.add(intSlider("gfx.crange", "Дальность облаков", 2, 128, 2,
                        o.cloudRange(), v -> String.valueOf(v.intValue()), false));
                currentItems.add(intSlider("gfx.mip", "Уровень mipmap", 0, 4, 1,
                        o.mipmapLevels(), v -> v.intValue() == 0 ? "Выкл" : String.valueOf(v.intValue()), true));
                currentItems.add(new CycleItem<>("gfx.texf", "Фильтрация текстур", TextureFilteringMethod.values(),
                        () -> o.textureFiltering().get(),
                        v -> {
                            o.textureFiltering().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case NONE -> "Нет";
                            case RGSS -> "RGSS";
                            case ANISOTROPIC -> "Анизотропная";
                        }));
                currentItems.add(new CycleItem<>("gfx.part", "Частицы", ParticleStatus.values(),
                        () -> o.particles().get(),
                        v -> {
                            o.particles().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case ALL -> "Все";
                            case DECREASED -> "Меньше";
                            case MINIMAL -> "Минимум";
                        }));
                currentItems.add(boolOpt("gfx.leaves", "Вырезка листвы", o.cutoutLeaves()));
                currentItems.add(boolOpt("gfx.trans", "Улучш. прозрачность", o.improvedTransparency()));
            }
            case PERFORMANCE -> {
                currentItems.add(intSlider("gfx.rd", "Дальность прорисовки", 2, 32, 1,
                        o.renderDistance(), v -> v.intValue() + " ч.", true));
                currentItems.add(intSlider("gfx.sd", "Дистанция симуляции", 5, 32, 1,
                        o.simulationDistance(), v -> v.intValue() + " ч.", false));
                currentItems.add(doubleSlider("gfx.ed", "Дальность сущностей", 0.5, 5.0, 0.25,
                        o.entityDistanceScaling(), ReduxSettingsScreen::pct));
                currentItems.add(boolOpt("gfx.eshad", "Тени сущностей", o.entityShadows()));
                currentItems.add(new CycleItem<>("gfx.prio", "Обновление чанков", PrioritizeChunkUpdates.values(),
                        () -> o.prioritizeChunkUpdates().get(),
                        v -> {
                            o.prioritizeChunkUpdates().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case NONE -> "Параллельно";
                            case PLAYER_AFFECTED -> "Игрок";
                            case NEARBY -> "Ближайшие";
                        }));
                currentItems.add(doubleSlider("gfx.fade", "Появление чанков", 0.0, 2.0, 0.1,
                        o.chunkSectionFadeInTime(), v -> v <= 0.01 ? "Выкл" : String.format(Locale.ROOT, "%.1f с", v)));
            }
            case INTERFACE -> {
                currentItems.add(intSlider("gfx.gui", "Масштаб интерфейса", 0, 4, 1,
                        o.guiScale(), v -> v.intValue() == 0 ? "Авто" : v.intValue() + "x", true));
                currentItems.add(boolOpt("gfx.bob", "Покачивание камеры", o.bobView()));
                currentItems.add(boolOpt("gfx.vig", "Виньетка", o.vignette()));
                currentItems.add(new CycleItem<>("gfx.atk", "Индикатор атаки", AttackIndicatorStatus.values(),
                        () -> o.attackIndicator().get(),
                        v -> {
                            o.attackIndicator().set(v);
                            o.save();
                        },
                        v -> switch (v) {
                            case OFF -> "Выкл";
                            case CROSSHAIR -> "Прицел";
                            case HOTBAR -> "Хотбар";
                        }));
                currentItems.add(doubleSlider("gfx.gs", "Скорость блика чар", 0.0, 1.0, 0.01,
                        o.glintSpeed(), ReduxSettingsScreen::pct));
                currentItems.add(doubleSlider("gfx.gst", "Сила блика чар", 0.0, 1.0, 0.01,
                        o.glintStrength(), ReduxSettingsScreen::pct));
                currentItems.add(boolOpt("gfx.auto", "Индикатор автосохранения", o.showAutosaveIndicator()));
            }
        }
    }

    private void addSoundSlider(Options o, SoundSource source, String label) {
        OptionInstance<Double> opt = o.getSoundSourceOptionInstance(source);
        currentItems.add(doubleSlider("snd." + source.getName(), label, 0.0, 1.0, 0.01, opt,
                v -> v <= 0.005 ? "Выкл" : pct(v)));
    }

    private void addModelPartToggle(Options o, PlayerModelPart part, String label) {
        currentItems.add(new ToggleItem("app." + part.name(), label,
                () -> o.isModelPartEnabled(part),
                val -> {
                    o.setModelPart(part, val);
                    o.save();
                }));
    }

    private static ToggleItem boolOpt(String id, String label, OptionInstance<Boolean> opt) {
        return new ToggleItem(id, label, opt::get, v -> {
            opt.set(v);
            Minecraft.getInstance().options.save();
        });
    }

    private static SliderItem doubleSlider(String id, String label, double min, double max, double step,
                                           OptionInstance<Double> opt, Function<Double, String> formatter) {
        return new SliderItem(id, label, min, max, step, opt::get, v -> {
            opt.set(Math.clamp(v, min, max));
            Minecraft.getInstance().options.save();
        }, formatter, false);
    }

    private static SliderItem intSlider(String id, String label, int min, int max, int step,
                                        OptionInstance<Integer> opt, Function<Integer, String> formatter,
                                        boolean commitOnRelease) {
        return new SliderItem(id, label, min, max, step,
                () -> (double) opt.get(),
                v -> {
                    opt.set(Math.clamp((int) Math.round(v), min, max));
                    Minecraft.getInstance().options.save();
                },
                v -> formatter.apply((int) Math.round(v)),
                commitOnRelease);
    }

    private static String pct(double v) {
        return Math.round(v * 100.0) + "%";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        cursorTimer += dt;
        openProgress = Math.min(1.0F, openProgress + dt * 4.2F);
        contentProgress = Math.min(1.0F, contentProgress + dt * 4.2F);
        titleProgress = Math.min(1.0F, titleProgress + dt * 4.8F);
        float ease = AppleGlass.easeOutCubic(openProgress);

        GuiTheme.update(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        Color sync = GuiTheme.accentColor().withAlpha(255);

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            renderSidebar(graphics, uiH, mx, my, dt, ease, sync);
            renderContent(graphics, uiW, uiH, mx, my, dt, ease, sync);
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, float uiH, float mx, float my,
                               float dt, float ease, Color sync) {
        Render2DUtils.drawRect(g, 0.0F, 0.0F, SIDEBAR_W, uiH, SIDEBAR_BG.multiplyAlpha(ease));
        Render2DUtils.drawRect(g, SIDEBAR_W - 0.5F, 0.0F, 0.5F, uiH, HAIRLINE.multiplyAlpha(ease));

        float x = SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
        float y = MenuTheme.SPACE_3;

        boolean overBack = MenuTheme.hit(mx, my, x, y, 56.0F, 18.0F);
        backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
        Color backColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, backHover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                x + 4.0F, y + 9.0F, 7.5F, backColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, "Настройки", x + 13.0F, y + 9.0F, 6.0F,
                backColor.multiplyAlpha(ease));
        y += 18.0F + MenuTheme.SPACE_2;

        float titleEase = AppleGlass.easeOutCubic(titleProgress);
        float titleRise = (1.0F - titleEase) * 4.0F;
        MenuTheme.drawLeftText(g, activeCategory.title, x, y + 9.0F + titleRise, 13.0F,
                MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease * titleEase));
        y += 18.0F + MenuTheme.SPACE_4;

        for (int gi = 0; gi < GROUPS.length; gi++) {
            String group = GROUPS[gi];
            if (gi > 0) {
                y += MenuTheme.SPACE_3;
            }
            MenuTheme.drawLeftText(g, group, x + 2.0F, y + 4.0F, META_SIZE,
                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            y += 8.0F + MenuTheme.SPACE_1;

            for (Category cat : Category.values()) {
                if (!cat.group.equals(group)) {
                    continue;
                }
                boolean isActive = cat == activeCategory;
                boolean over = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
                float h = AppleGlass.lerp(navHover.getOrDefault(cat, 0.0F), over ? 1.0F : 0.0F, 16.0F, dt);
                float s = AppleGlass.lerp(navSelect.getOrDefault(cat, isActive ? 1.0F : 0.0F),
                        isActive ? 1.0F : 0.0F, 14.0F, dt);
                navHover.put(cat, h);
                navSelect.put(cat, s);

                float bgAlpha = Math.max(h * 0.65F, s);
                if (bgAlpha > 0.01F) {
                    Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h * (1.0F - s));
                    Render2DUtils.drawRoundedRect(g, x, y, rowW, NAV_ROW_H,
                            MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(bgAlpha * ease));
                }

                float cy = y + NAV_ROW_H * 0.5F;
                Color iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, h).lerp(sync, s);
                Color textColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, Math.max(h, s));

                GuiIcons.drawIcon(g, Fonts.ICONS2, cat.icon, x + 10.0F, cy, 8.0F,
                        iconColor.multiplyAlpha(ease));
                MenuTheme.drawLeftText(g, cat.title, x + 21.0F, cy, FONT_SIZE,
                        textColor.multiplyAlpha(ease));

                y += NAV_ROW_H + NAV_ROW_GAP;
            }
        }
    }

    private void renderContent(GuiGraphicsExtractor g, float uiW, float uiH, float mx, float my,
                               float dt, float ease, Color sync) {
        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float maxW = activeCategory == Category.PACKS ? MAX_PACKS_W : MAX_ROWS_W;
        float contentW = Math.min(availW, maxW);
        float slideY = (1.0F - ease) * 6.0F;

        float contentEase = AppleGlass.easeOutCubic(contentProgress);
        float contentRise = (1.0F - contentEase) * 6.0F;

        if (activeCategory == Category.PACKS && !isGlobalSearchActive()) {
            if (packPane == null) {
                packPane = new ResourcePackPane();
            }
            float paneY = MenuTheme.SPACE_6 + slideY + contentRise;
            float paneH = Math.max(80.0F, uiH - (MenuTheme.SPACE_6 + slideY) - MenuTheme.SPACE_6);
            packPane.render(g, areaX, paneY, contentW, paneH, mx, my, dt, ease * contentEase);
            return;
        }

        if (activeCategory == Category.CONTROLS && keybindsOpen && !isGlobalSearchActive()) {
            renderKeybindsView(g, areaX, MenuTheme.SPACE_6 + slideY + contentRise,
                    contentW, uiH - MenuTheme.SPACE_6 * 2.0F, mx, my, dt, ease * contentEase, sync);
            return;
        }

        renderAnimatedGlobalSearch(g, areaX, GLOBAL_SEARCH_Y + slideY, contentW, dt, ease, sync);

        boolean searching = isGlobalSearchActive();
        float rowsTop = GLOBAL_SEARCH_Y + SEARCH_H + MenuTheme.SPACE_3 + slideY;
        if (!searching) {
            if (activeCategory == Category.GRAPHICS) {
                float tabY = rowsTop;
                renderGraphicsTabs(g, areaX, tabY, contentW, mx, my, dt, ease, sync);
                rowsTop = tabY + TAB_H + MenuTheme.SPACE_3;
            } else if (activeCategory == Category.LANGUAGE) {
                renderLanguageView(g, areaX, rowsTop + contentRise,
                        contentW, uiH - rowsTop - MenuTheme.SPACE_6, mx, my, dt, ease * contentEase, sync);
                return;
            }
        }

        List<SettingItem> items = activeItemsList();
        float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6);
        float contentH = items.isEmpty() ? 0.0F : items.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentH - viewH);
        scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
        scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);

        boolean overList = MenuTheme.hit(mx, my, areaX, rowsTop, contentW, viewH);
        float scrollReserve = maxScroll > 1.0F ? 8.0F : 0.0F;
        float rowW = contentW - scrollReserve;

        DisplayBatcher.flush();
        g.enableScissor(Math.round(areaX - 4.0F), Math.round(rowsTop - 4.0F),
                Math.round(areaX + contentW + 4.0F), Math.round(rowsTop + viewH + 10.0F));
        try {
            if (searching && items.isEmpty()) {
                MenuTheme.drawLeftText(g, "Ничего не найдено", areaX, rowsTop + 12.0F,
                        FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            }
            for (int i = 0; i < items.size(); i++) {
                SettingItem item = items.get(i);
                float ry = rowsTop + i * (ROW_H + ROW_GAP) - scrollCurrent;
                if (ry + ROW_H < rowsTop - 6.0F || ry > rowsTop + viewH + 6.0F) {
                    continue;
                }
                int staggerIdx = Math.min(i, 6);
                float rowP = Math.clamp((contentProgress - staggerIdx * 0.055F) / 0.67F, 0.0F, 1.0F);
                float rowEase = AppleGlass.easeOutCubic(rowP);
                float rowAlpha = ease * rowEase;
                if (rowAlpha <= 0.01F) {
                    continue;
                }
                float rowRise = (1.0F - rowEase) * 6.0F;
                renderSettingRow(g, item, areaX, ry + rowRise, rowW, overList, mx, my, dt, rowAlpha, sync);
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        if (maxScroll > 1.0F) {
            float trackH = viewH - 4.0F;
            float thumbH = Math.max(16.0F, trackH * (viewH / contentH));
            float thumbY = rowsTop + 2.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
            Render2DUtils.drawRoundedRect(g, areaX + contentW - 2.0F, thumbY, 2.0F, thumbH, 1.0F,
                    GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
        }
    }

    private void renderGraphicsTabs(GuiGraphicsExtractor g, float x, float y, float w,
                                    float mx, float my, float dt, float ease, Color sync) {
        Render2DUtils.drawRect(g, x, y + TAB_H - 0.5F, w, 0.5F, HAIRLINE.multiplyAlpha(ease));

        float penX = x;
        float targetX = x;
        float targetW = 0.0F;
        for (GraphicsTab tab : GraphicsTab.values()) {
            float tw = MenuTheme.textWidth(tab.title, FONT_SIZE) + 4.0F;
            boolean active = tab == activeTab;
            boolean over = MenuTheme.hit(mx, my, penX - 2.0F, y, tw + 4.0F, TAB_H);
            float h = AppleGlass.lerp(tabHover.getOrDefault(tab, 0.0F), over ? 1.0F : 0.0F, 16.0F, dt);
            tabHover.put(tab, h);

            Color color = active
                    ? MenuTheme.TEXT_PRIMARY
                    : MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, h);
            MenuTheme.drawLeftText(g, tab.title, penX + 2.0F, y + TAB_H * 0.5F - 1.0F,
                    FONT_SIZE, color.multiplyAlpha(ease));

            if (active) {
                targetX = penX;
                targetW = tw;
            }
            penX += tw + TAB_GAP;
        }

        if (!tabLineInit) {
            tabLineX = targetX;
            tabLineW = targetW;
            tabLineInit = true;
        } else {
            tabLineX = AppleGlass.lerp(tabLineX, targetX, 18.0F, dt);
            tabLineW = AppleGlass.lerp(tabLineW, targetW, 18.0F, dt);
        }
        Render2DUtils.drawRoundedRect(g, tabLineX, y + TAB_H - 1.5F, tabLineW, 1.5F, 0.75F,
                sync.multiplyAlpha(ease));
    }

    private void renderSettingRow(GuiGraphicsExtractor g, SettingItem item, float x, float y, float w,
                                  boolean overList, float mx, float my, float dt, float ease, Color sync) {
        String id = switch (item) {
            case SliderItem s -> s.id;
            case ToggleItem t -> t.id;
            case CycleItem<?> c -> c.id;
            case ActionItem a -> a.id;
            default -> item.label();
        };

        boolean overRow = overList && MenuTheme.hit(mx, my, x - 6.0F, y, w + 12.0F, ROW_H);
        boolean isDragging = item == draggingSlider;
        float h = AppleGlass.lerp(rowHover.getOrDefault(id, 0.0F), (overRow || isDragging) ? 1.0F : 0.0F, 16.0F, dt);
        rowHover.put(id, h);

        if (h > 0.01F) {
            Render2DUtils.drawRoundedRect(g, x - 6.0F, y, w + 12.0F, ROW_H,
                    MenuTheme.RADIUS_SMALL, ROW_HOVER_BG.multiplyAlpha(h * ease));
        }

        float cy = y + ROW_H * 0.5F;
        Color labelColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, h);
        MenuTheme.drawLeftText(g, item.label(), x, cy, FONT_SIZE, labelColor.multiplyAlpha(ease));

        if (item instanceof SliderItem s) {
            double val = isDragging ? draggingValue : s.getter.get();
            double norm = Math.clamp((val - s.min) / Math.max(1.0E-6, s.max - s.min), 0.0, 1.0);
            float animNorm = AppleGlass.lerp(sliderAnim.getOrDefault(id, (float) norm), (float) norm, 20.0F, dt);
            sliderAnim.put(id, animNorm);

            float trackX = x + w - SLIDER_W;
            float trackY = cy - SLIDER_TRACK_H * 0.5F;
            boolean overSlider = isDragging || (overList && MenuTheme.hit(mx, my, trackX - 6.0F, y, SLIDER_W + 12.0F, ROW_H));
            float sh = AppleGlass.lerp(sliderHover.getOrDefault(id, 0.0F), overSlider ? 1.0F : 0.0F, 16.0F, dt);
            sliderHover.put(id, sh);

            String valueText = s.formatter.apply(val);
            Color valColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, Math.max(h, sh));
            MenuTheme.drawRightText(g, valueText, trackX - MenuTheme.SPACE_3, cy, 6.5F,
                    valColor.multiplyAlpha(ease));

            Render2DUtils.drawRoundedRect(g, trackX, trackY, SLIDER_W, SLIDER_TRACK_H, 1.0F,
                    TRACK_BG.multiplyAlpha(ease));
            float fillW = SLIDER_W * animNorm;
            if (fillW > 0.5F) {
                Render2DUtils.drawRoundedRect(g, trackX, trackY, fillW, SLIDER_TRACK_H, 1.0F,
                        sync.multiplyAlpha(ease));
            }
            float thumbSize = SLIDER_THUMB + 1.5F * sh;
            float thumbX = trackX + fillW - thumbSize * 0.5F;
            Render2DUtils.drawRoundedRect(g, thumbX, cy - thumbSize * 0.5F, thumbSize, thumbSize,
                    thumbSize * 0.5F, THUMB_COLOR.multiplyAlpha(ease));
        } else if (item instanceof ToggleItem t) {
            boolean enabled = t.getter.get();
            float anim = AppleGlass.lerp(toggleAnim.getOrDefault(id, enabled ? 1.0F : 0.0F),
                    enabled ? 1.0F : 0.0F, 16.0F, dt);
            toggleAnim.put(id, anim);

            float tx = x + w - TOGGLE_W;
            float ty = cy - TOGGLE_H * 0.5F;
            Color bg = MenuTheme.SURFACE_CONTROL.lerp(sync, anim);
            Render2DUtils.drawRoundedRect(g, tx, ty, TOGGLE_W, TOGGLE_H, TOGGLE_H * 0.5F,
                    bg.multiplyAlpha(ease));

            float knobX = tx + 2.0F + anim * (TOGGLE_W - TOGGLE_KNOB_W - 4.0F);
            Render2DUtils.drawRoundedRect(g, knobX, cy - TOGGLE_KNOB_H * 0.5F, TOGGLE_KNOB_W, TOGGLE_KNOB_H,
                    TOGGLE_KNOB_H * 0.5F, THUMB_COLOR.multiplyAlpha(ease));
        } else if (item instanceof CycleItem<?> c) {
            String valueText = c.displayValue();
            float bw = Math.max(54.0F, MenuTheme.textWidth(valueText, 6.5F) + 16.0F);
            float bx = x + w - bw;
            float by = cy - CYCLE_H * 0.5F;
            Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h);
            Render2DUtils.drawRoundedRect(g, bx, by, bw, CYCLE_H, MenuTheme.RADIUS_SMALL,
                    fill.multiplyAlpha(ease));
            MenuTheme.drawCenteredText(g, valueText, bx + bw * 0.5F, cy, 6.5F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
        } else if (item instanceof ActionItem a) {
            float bw = Math.max(60.0F, MenuTheme.textWidth(a.buttonLabel, 6.5F) + 22.0F);
            float bx = x + w - bw;
            float by = cy - CYCLE_H * 0.5F;
            Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h);
            Render2DUtils.drawRoundedRect(g, bx, by, bw, CYCLE_H, MenuTheme.RADIUS_SMALL,
                    fill.multiplyAlpha(ease));
            MenuTheme.drawLeftText(g, a.buttonLabel, bx + 8.0F, cy, 6.5F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_RIGHT, bx + bw - 9.0F, cy, 6.5F,
                    MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, h).multiplyAlpha(ease));
        }
    }

    private void renderLanguageView(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                    float mx, float my, float dt, float ease, Color sync) {
        Options options = Minecraft.getInstance().options;

        ToggleItem unicode = boolOpt("lang.uni", "Юникод-шрифт", options.forceUnicodeFont());
        renderSettingRow(g, unicode, x, y, w, true, mx, my, dt, ease, sync);

        float listY = y + ROW_H + MenuTheme.SPACE_3;
        String currentCode = Minecraft.getInstance().getLanguageManager().getSelected();

        for (int i = 0; i < languages.size(); i++) {
            LangEntry entry = languages.get(i);
            float ry = listY + i * (LANG_ROW_H + MenuTheme.SPACE_1);
            boolean selected = entry.code.equals(currentCode);
            boolean over = MenuTheme.hit(mx, my, x, ry, w, LANG_ROW_H);
            float lh = AppleGlass.lerp(langHover.getOrDefault(entry.code, 0.0F), over ? 1.0F : 0.0F, 16.0F, dt);
            langHover.put(entry.code, lh);

            Color bg;
            if (selected) {
                bg = sync.withAlpha(24).lerp(sync.withAlpha(34), lh);
            } else {
                bg = Color.rgba(255, 255, 255, 6).lerp(MenuTheme.SURFACE_CONTROL, lh);
            }
            Render2DUtils.drawRoundedRect(g, x, ry, w, LANG_ROW_H,
                    MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

            float cy = ry + LANG_ROW_H * 0.5F;
            Color nameColor = selected
                    ? MenuTheme.TEXT_PRIMARY
                    : MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, lh);
            String name = MenuTheme.sanitizeForMsdf(entry.name);
            String region = MenuTheme.sanitizeForMsdf(entry.region);
            MenuTheme.drawLeftText(g, name, x + 10.0F, cy, FONT_SIZE, nameColor.multiplyAlpha(ease));
            MenuTheme.drawRightText(g, region, x + w - 10.0F, cy, META_SIZE,
                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        }
    }

    private void renderKeybindsView(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                    float mx, float my, float dt, float ease, Color sync) {
        boolean overBack = MenuTheme.hit(mx, my, x, y, 80.0F, 18.0F);
        keyBackHover = AppleGlass.lerp(keyBackHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
        Color backColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, keyBackHover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                x + 4.0F, y + 9.0F, 7.5F, backColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, "К управлению", x + 13.0F, y + 9.0F, 6.5F,
                backColor.multiplyAlpha(ease));

        float resetW = 68.0F;
        boolean overResetAll = MenuTheme.hit(mx, my, x + w - resetW, y, resetW, 18.0F);
        keyResetAllHover = AppleGlass.lerp(keyResetAllHover, overResetAll ? 1.0F : 0.0F, 16.0F, dt);
        Color resetBg = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, keyResetAllHover);
        Render2DUtils.drawRoundedRect(g, x + w - resetW, y, resetW, 18.0F, MenuTheme.RADIUS_SMALL,
                resetBg.multiplyAlpha(ease));
        MenuTheme.drawCenteredText(g, "Сбросить все", x + w - resetW * 0.5F, y + 9.0F, 6.0F,
                MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, keyResetAllHover).multiplyAlpha(ease));

        float searchY = y + 18.0F + MenuTheme.SPACE_2;
        keyFocusProgress = AppleGlass.lerp(keyFocusProgress, keySearchFocused ? 1.0F : 0.0F, 14.0F, dt);
        Color searchBg = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, keyFocusProgress);
        Render2DUtils.drawRoundedRect(g, x, searchY, w, SEARCH_H, MenuTheme.RADIUS_SMALL, searchBg.multiplyAlpha(ease));
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.SEARCH, x + 10.0F, searchY + SEARCH_H * 0.5F, 8.0F,
                MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, keyFocusProgress).multiplyAlpha(ease));

        float textLeft = x + 20.0F;
        float textRight = x + w - 8.0F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(searchY), Math.round(textRight), Math.round(searchY + SEARCH_H));
        try {
            float cy = searchY + SEARCH_H * 0.5F;
            if (keySearch.isEmpty()) {
                MenuTheme.drawLeftText(g, "Поиск клавиши", textLeft, cy, FONT_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                MenuTheme.drawLeftText(g, keySearch, textLeft, cy, FONT_SIZE,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            }
            if (keySearchFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                float tw = MenuTheme.textWidth(keySearch, FONT_SIZE);
                Render2DUtils.drawRoundedRect(g, textLeft + tw + 0.8F, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        float listY = searchY + SEARCH_H + MenuTheme.SPACE_2;
        float listH = Math.max(40.0F, y + h - listY);
        float contentH = keybindsContentHeight();
        float maxScroll = Math.max(0.0F, contentH - listH);
        scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
        scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);

        boolean overList = MenuTheme.hit(mx, my, x, listY, w, listH);
        float rowW = w - (maxScroll > 1.0F ? 8.0F : 0.0F);
        KeyMapping[] allMappings = Minecraft.getInstance().options.keyMappings;

        DisplayBatcher.flush();
        g.enableScissor(Math.round(x - 4.0F), Math.round(listY - 2.0F),
                Math.round(x + w + 4.0F), Math.round(listY + listH + 4.0F));
        try {
            if (filteredKeys.isEmpty()) {
                MenuTheme.drawCenteredText(g, "Ничего не найдено",
                        x + w * 0.5F, listY + listH * 0.5F, FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                String lastCat = null;
                float cursorY = listY - scrollCurrent;
                for (KeyMapping km : filteredKeys) {
                    String catLabel = MenuTheme.sanitizeForMsdf(km.getCategory().label().getString());
                    if (!catLabel.equals(lastCat)) {
                        if (lastCat != null) {
                            cursorY += MenuTheme.SPACE_2;
                        }
                        if (cursorY + 12.0F >= listY - 4.0F && cursorY <= listY + listH + 4.0F) {
                            MenuTheme.drawLeftText(g, catLabel, x, cursorY + 6.0F, META_SIZE,
                                    MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
                        }
                        cursorY += 14.0F;
                        lastCat = catLabel;
                    }

                    if (cursorY + KEY_ROW_H >= listY - 4.0F && cursorY <= listY + listH + 4.0F) {
                        boolean isListening = km == listeningKey;
                        boolean overRow = overList && MenuTheme.hit(mx, my, x - 4.0F, cursorY, rowW + 8.0F, KEY_ROW_H);
                        float kh = AppleGlass.lerp(keyHover.getOrDefault(km.getName(), 0.0F),
                                (overRow || isListening) ? 1.0F : 0.0F, 16.0F, dt);
                        keyHover.put(km.getName(), kh);

                        if (kh > 0.01F) {
                            Render2DUtils.drawRoundedRect(g, x - 4.0F, cursorY, rowW + 8.0F, KEY_ROW_H,
                                    MenuTheme.RADIUS_SMALL, ROW_HOVER_BG.multiplyAlpha(kh * ease));
                        }

                        float cy = cursorY + KEY_ROW_H * 0.5F;
                        float btnX = x + rowW - KEY_BTN_W;
                        boolean hasReset = !km.isDefault();
                        float maxLabelW = btnX - x - (hasReset ? KEY_RESET_SIZE + MenuTheme.SPACE_2 : MenuTheme.SPACE_2);
                        String actionName = MenuTheme.trimWithDots(
                                MenuTheme.sanitizeForMsdf(I18n.get(km.getName())), FONT_SIZE, Math.max(40.0F, maxLabelW));
                        MenuTheme.drawLeftText(g, actionName, x, cy, FONT_SIZE,
                                MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, kh).multiplyAlpha(ease));

                        if (hasReset) {
                            float rx = btnX - MenuTheme.SPACE_1 - KEY_RESET_SIZE;
                            float ry = cy - KEY_RESET_SIZE * 0.5F;
                            boolean overR = overRow && MenuTheme.hit(mx, my, rx, ry, KEY_RESET_SIZE, KEY_RESET_SIZE);
                            if (overR) {
                                Render2DUtils.drawRoundedRect(g, rx, ry, KEY_RESET_SIZE, KEY_RESET_SIZE, 4.0F,
                                        MenuTheme.SURFACE_CONTROL.multiplyAlpha(ease));
                            }
                            GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.REFRESH, rx + KEY_RESET_SIZE * 0.5F, cy,
                                    6.5F, (overR ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_MUTED).multiplyAlpha(ease));
                        }

                        boolean conflict = !km.isUnbound() && hasKeyConflict(km, allMappings);
                        String keyText = isListening
                                ? "Нажмите..."
                                : MenuTheme.sanitizeForMsdf(km.getTranslatedKeyMessage().getString());
                        keyText = MenuTheme.trimWithDots(keyText, 6.0F, KEY_BTN_W - 8.0F);
                        Color btnBg = isListening
                                ? sync.withAlpha(46)
                                : MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, kh);
                        Color btnText = isListening
                                ? MenuTheme.TEXT_PRIMARY
                                : (conflict ? Color.rgb(245, 168, 172) : MenuTheme.TEXT_PRIMARY);
                        Render2DUtils.drawRoundedRect(g, btnX, cy - CYCLE_H * 0.5F, KEY_BTN_W, CYCLE_H,
                                MenuTheme.RADIUS_SMALL, btnBg.multiplyAlpha(ease));
                        MenuTheme.drawCenteredText(g, keyText, btnX + KEY_BTN_W * 0.5F, cy, 6.0F,
                                btnText.multiplyAlpha(ease));
                    }
                    cursorY += KEY_ROW_H + 2.0F;
                }
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        if (maxScroll > 1.0F) {
            float trackH = listH - 4.0F;
            float thumbH = Math.max(16.0F, trackH * (listH / contentH));
            float thumbY = listY + 2.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
            Render2DUtils.drawRoundedRect(g, x + w - 2.0F, thumbY, 2.0F, thumbH, 1.0F,
                    GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
        }
    }

    private float keybindsContentHeight() {
        if (filteredKeys.isEmpty()) {
            return 0.0F;
        }
        float h = 0.0F;
        String lastCat = null;
        for (KeyMapping km : filteredKeys) {
            String catLabel = MenuTheme.sanitizeForMsdf(km.getCategory().label().getString());
            if (!catLabel.equals(lastCat)) {
                if (lastCat != null) {
                    h += MenuTheme.SPACE_2;
                }
                h += 14.0F;
                lastCat = catLabel;
            }
            h += KEY_ROW_H + 2.0F;
        }
        return h;
    }

    private static boolean hasKeyConflict(KeyMapping target, KeyMapping[] all) {
        for (KeyMapping other : all) {
            if (other != target && target.same(other)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int button = event.button();
        if (activeCategory == Category.CONTROLS && keybindsOpen && listeningKey != null) {
            listeningKey.setKey(InputConstants.Type.MOUSE.getOrCreate(button));
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
            listeningKey = null;
            Minecraft.getInstance().onTextInputFocusChange(this, false);
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
            return super.mouseClicked(event, doubleClick);
        }
        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        if (button == InputConstants.MOUSE_BUTTON_LEFT && handleSidebarClick(mx, my)) {
            return true;
        }

        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, activeCategory == Category.PACKS ? MAX_PACKS_W : MAX_ROWS_W);

        if (activeCategory == Category.PACKS && !isGlobalSearchActive() && packPane != null) {
            float paneY = MenuTheme.SPACE_6;
            float paneH = Math.max(80.0F, uiH - paneY - MenuTheme.SPACE_6);
            boolean handled = packPane.mouseClicked(mx, my, button, areaX, paneY, contentW, paneH);
            Minecraft.getInstance().onTextInputFocusChange(this, packPane.capturesInput());
            return handled || super.mouseClicked(event, doubleClick);
        }

        if (activeCategory == Category.CONTROLS && keybindsOpen && !isGlobalSearchActive()
                && button == InputConstants.MOUSE_BUTTON_LEFT) {
            return handleKeybindsClick(mx, my, areaX, MenuTheme.SPACE_6, contentW, uiH - MenuTheme.SPACE_6 * 2.0F);
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            boolean hitSearch = MenuTheme.hit(mx, my, areaX, GLOBAL_SEARCH_Y, contentW, SEARCH_H);
            if (hitSearch != globalSearchFocused) {
                globalSearchFocused = hitSearch;
                Minecraft.getInstance().onTextInputFocusChange(this, globalSearchFocused);
            }
            if (hitSearch) {
                cursorTimer = 0.0F;
                return true;
            }
        }

        boolean searching = isGlobalSearchActive();
        float rowsTop = GLOBAL_SEARCH_Y + SEARCH_H + MenuTheme.SPACE_3;
        if (!searching) {
            if (activeCategory == Category.LANGUAGE && button == InputConstants.MOUSE_BUTTON_LEFT) {
                return handleLanguageClick(mx, my, areaX, rowsTop, contentW);
            }
            if (activeCategory == Category.GRAPHICS) {
                float tabY = rowsTop;
                if (button == InputConstants.MOUSE_BUTTON_LEFT && handleTabClick(mx, my, areaX, tabY)) {
                    return true;
                }
                rowsTop = tabY + TAB_H + MenuTheme.SPACE_3;
            }
        }

        float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6);
        if (!MenuTheme.hit(mx, my, areaX - 6.0F, rowsTop, contentW + 12.0F, viewH)) {
            return super.mouseClicked(event, doubleClick);
        }

        List<SettingItem> items = activeItemsList();
        float contentH = items.isEmpty() ? 0.0F : items.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentH - viewH);
        float rowW = contentW - (maxScroll > 1.0F ? 8.0F : 0.0F);

        for (int i = 0; i < items.size(); i++) {
            SettingItem item = items.get(i);
            float ry = rowsTop + i * (ROW_H + ROW_GAP) - scrollCurrent;
            if (!MenuTheme.hit(mx, my, areaX - 6.0F, ry, rowW + 12.0F, ROW_H)) {
                continue;
            }
            if (item instanceof SliderItem s && button == InputConstants.MOUSE_BUTTON_LEFT) {
                float trackX = areaX + rowW - SLIDER_W;
                if (MenuTheme.hit(mx, my, trackX - 6.0F, ry, SLIDER_W + 12.0F, ROW_H)) {
                    draggingSlider = s;
                    updateDraggingValue(mx, trackX);
                    return true;
                }
            } else if (item instanceof ToggleItem t && button == InputConstants.MOUSE_BUTTON_LEFT) {
                t.setter.accept(!t.getter.get());
                return true;
            } else if (item instanceof CycleItem<?> c) {
                c.cycle(button == InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 1);
                return true;
            } else if (item instanceof ActionItem a && button == InputConstants.MOUSE_BUTTON_LEFT) {
                a.action.run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean handleSidebarClick(float mx, float my) {
        if (mx > SIDEBAR_W) {
            return false;
        }
        float x = SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
        float y = MenuTheme.SPACE_3;
        if (MenuTheme.hit(mx, my, x, y, 56.0F, 18.0F)) {
            onClose();
            return true;
        }
        y += 18.0F + MenuTheme.SPACE_2 + 18.0F + MenuTheme.SPACE_4;

        for (int gi = 0; gi < GROUPS.length; gi++) {
            String group = GROUPS[gi];
            if (gi > 0) {
                y += MenuTheme.SPACE_3;
            }
            y += 8.0F + MenuTheme.SPACE_1;
            for (Category cat : Category.values()) {
                if (!cat.group.equals(group)) {
                    continue;
                }
                if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                    switchCategory(cat);
                    return true;
                }
                y += NAV_ROW_H + NAV_ROW_GAP;
            }
        }
        return false;
    }

    private boolean handleTabClick(float mx, float my, float x, float y) {
        float penX = x;
        for (GraphicsTab tab : GraphicsTab.values()) {
            float tw = MenuTheme.textWidth(tab.title, FONT_SIZE) + 4.0F;
            if (MenuTheme.hit(mx, my, penX - 2.0F, y, tw + 4.0F, TAB_H)) {
                switchTab(tab);
                return true;
            }
            penX += tw + TAB_GAP;
        }
        return false;
    }

    private boolean handleLanguageClick(float mx, float my, float x, float y, float w) {
        if (MenuTheme.hit(mx, my, x - 6.0F, y, w + 12.0F, ROW_H)) {
            Options o = Minecraft.getInstance().options;
            o.forceUnicodeFont().set(!o.forceUnicodeFont().get());
            o.save();
            return true;
        }

        float listY = y + ROW_H + MenuTheme.SPACE_3;
        for (int i = 0; i < languages.size(); i++) {
            float ry = listY + i * (LANG_ROW_H + MenuTheme.SPACE_1);
            if (MenuTheme.hit(mx, my, x, ry, w, LANG_ROW_H)) {
                LangEntry entry = languages.get(i);
                Minecraft mc = Minecraft.getInstance();
                LanguageManager lm = mc.getLanguageManager();
                if (!entry.code.equals(lm.getSelected())) {
                    lm.setSelected(entry.code);
                    mc.options.languageCode = entry.code;
                    mc.reloadResourcePacks();
                    mc.options.save();
                }
                return true;
            }
        }
        return false;
    }

    private boolean handleKeybindsClick(float mx, float my, float x, float y, float w, float h) {
        if (MenuTheme.hit(mx, my, x, y, 80.0F, 18.0F)) {
            closeKeybinds();
            return true;
        }
        float resetW = 68.0F;
        if (MenuTheme.hit(mx, my, x + w - resetW, y, resetW, 18.0F)) {
            Minecraft mc = Minecraft.getInstance();
            for (KeyMapping km : mc.options.keyMappings) {
                km.setKey(km.getDefaultKey());
            }
            KeyMapping.resetMapping();
            mc.options.save();
            return true;
        }
        float searchY = y + 18.0F + MenuTheme.SPACE_2;
        boolean nextFocus = MenuTheme.hit(mx, my, x, searchY, w, SEARCH_H);
        keySearchFocused = nextFocus;
        Minecraft.getInstance().onTextInputFocusChange(this, keySearchFocused);
        if (nextFocus) {
            cursorTimer = 0.0F;
            return true;
        }

        float listY = searchY + SEARCH_H + MenuTheme.SPACE_2;
        float listH = Math.max(40.0F, y + h - listY);
        if (!MenuTheme.hit(mx, my, x - 4.0F, listY, w + 8.0F, listH)) {
            return false;
        }
        float contentH = keybindsContentHeight();
        float maxScroll = Math.max(0.0F, contentH - listH);
        float rowW = w - (maxScroll > 1.0F ? 8.0F : 0.0F);
        String lastCat = null;
        float cursorY = listY - scrollCurrent;
        for (KeyMapping km : filteredKeys) {
            String catLabel = MenuTheme.sanitizeForMsdf(km.getCategory().label().getString());
            if (!catLabel.equals(lastCat)) {
                if (lastCat != null) {
                    cursorY += MenuTheme.SPACE_2;
                }
                cursorY += 14.0F;
                lastCat = catLabel;
            }
            if (MenuTheme.hit(mx, my, x - 4.0F, cursorY, rowW + 8.0F, KEY_ROW_H)) {
                float btnX = x + rowW - KEY_BTN_W;
                if (!km.isDefault()) {
                    float rx = btnX - MenuTheme.SPACE_1 - KEY_RESET_SIZE;
                    float ry = cursorY + (KEY_ROW_H - KEY_RESET_SIZE) * 0.5F;
                    if (MenuTheme.hit(mx, my, rx, ry, KEY_RESET_SIZE, KEY_RESET_SIZE)) {
                        km.setKey(km.getDefaultKey());
                        KeyMapping.resetMapping();
                        Minecraft.getInstance().options.save();
                        return true;
                    }
                }
                if (MenuTheme.hit(mx, my, btnX, cursorY, KEY_BTN_W, KEY_ROW_H)) {
                    listeningKey = km;
                    keySearchFocused = false;
                    Minecraft.getInstance().onTextInputFocusChange(this, true);
                    return true;
                }
                return true;
            }
            cursorY += KEY_ROW_H + 2.0F;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingSlider != null) {
            float scale = uiScale();
            float uiW = logicalWidth();
            float uiH = logicalHeight();
            float mx = (float) (event.x() / scale);
            float areaX = SIDEBAR_W + CONTENT_PAD_X;
            float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
            float contentW = Math.min(availW, MAX_ROWS_W);
            float rowsTop = GLOBAL_SEARCH_Y + SEARCH_H + MenuTheme.SPACE_3;
            if (!isGlobalSearchActive() && activeCategory == Category.GRAPHICS) {
                rowsTop += TAB_H + MenuTheme.SPACE_3;
            }
            float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6);
            List<SettingItem> items = activeItemsList();
            float contentH = items.isEmpty() ? 0.0F : items.size() * (ROW_H + ROW_GAP) - ROW_GAP;
            float rowW = contentW - (contentH - viewH > 1.0F ? 8.0F : 0.0F);
            float trackX = areaX + rowW - SLIDER_W;
            updateDraggingValue(mx, trackX);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider != null) {
            SliderItem s = draggingSlider;
            double v = draggingValue;
            draggingSlider = null;
            if (s.commitOnRelease) {
                s.setter.accept(v);
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateDraggingValue(float mx, float trackX) {
        if (draggingSlider == null) {
            return;
        }
        double norm = Math.clamp((mx - trackX) / SLIDER_W, 0.0, 1.0);
        double raw = draggingSlider.min + norm * (draggingSlider.max - draggingSlider.min);
        double stepped = Math.round(raw / draggingSlider.step) * draggingSlider.step;
        draggingValue = Math.clamp(stepped, draggingSlider.min, draggingSlider.max);
        if (!draggingSlider.commitOnRelease) {
            draggingSlider.setter.accept(draggingValue);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        if (activeCategory == Category.PACKS && packPane != null) {
            float areaX = SIDEBAR_W + CONTENT_PAD_X;
            float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
            float contentW = Math.min(availW, MAX_PACKS_W);
            float paneY = MenuTheme.SPACE_6;
            float paneH = Math.max(80.0F, uiH - paneY - MenuTheme.SPACE_6);
            return packPane.mouseScrolled(mx, my, scrollY, areaX, paneY, contentW, paneH);
        }
        if (mx > SIDEBAR_W) {
            scrollTarget -= (float) scrollY * 28.0F;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (activeCategory == Category.PACKS && packPane != null) {
            return packPane.charTyped(event) || super.charTyped(event);
        }
        if (globalSearchFocused) {
            String s = event.codepointAsString();
            if (!s.isEmpty()) {
                char c = s.charAt(0);
                if (c >= 32) {
                    appendSearchChar(c);
                    cursorTimer = 0.0F;
                    return true;
                }
            }
        }
        if (activeCategory == Category.CONTROLS && keybindsOpen && keySearchFocused && listeningKey == null) {
            String s = event.codepointAsString();
            if (!s.isEmpty() && keySearch.length() < 40) {
                char c = s.charAt(0);
                if (c >= 32) {
                    keySearch += c;
                    scrollTarget = 0.0F;
                    filterKeybinds();
                    cursorTimer = 0.0F;
                    return true;
                }
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (activeCategory == Category.PACKS && packPane != null) {
            boolean wasFocused = packPane.capturesInput();
            if (packPane.keyPressed(event)) {
                if (wasFocused && !packPane.capturesInput()) {
                    Minecraft.getInstance().onTextInputFocusChange(this, false);
                }
                return true;
            }
        }
        if (globalSearchFocused) {
            boolean ctrl = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                removeLastSearchChar(ctrl);
                cursorTimer = 0.0F;
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                globalSearchFocused = false;
                clearSearchChars();
                searchResults.clear();
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            return true;
        }
        if (activeCategory == Category.CONTROLS && keybindsOpen) {
            if (listeningKey != null) {
                if (event.key() == InputConstants.KEY_ESCAPE) {
                    listeningKey.setKey(InputConstants.UNKNOWN);
                } else {
                    listeningKey.setKey(InputConstants.getKey(event));
                }
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
                listeningKey = null;
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            if (keySearchFocused) {
                if (event.key() == InputConstants.KEY_BACKSPACE) {
                    if (!keySearch.isEmpty()) {
                        keySearch = keySearch.substring(0, keySearch.length() - 1);
                        scrollTarget = 0.0F;
                        filterKeybinds();
                    }
                    cursorTimer = 0.0F;
                    return true;
                }
                if (event.key() == InputConstants.KEY_ESCAPE) {
                    keySearchFocused = false;
                    Minecraft.getInstance().onTextInputFocusChange(this, false);
                    return true;
                }
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                closeKeybinds();
                return true;
            }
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
