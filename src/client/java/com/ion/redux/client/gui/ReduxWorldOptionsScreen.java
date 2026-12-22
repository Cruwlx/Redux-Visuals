package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundChangeDifficultyPacket;
import net.minecraft.network.protocol.game.ServerboundLockDifficultyPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.WorldData;
import org.jspecify.annotations.Nullable;

/**
 * Full-screen minimalist World Options screen matching ReduxSettingsScreen,
 * rendered over the live core/menu_bg shader without blur or sidebar borders.
 */
public final class ReduxWorldOptionsScreen extends Screen {
    private enum Category {
        GENERAL("Основное", "Мир", MenuIcons.CUBE),
        RULES("Правила", "Мир", MenuIcons.SLIDERS),
        NETWORK("Сеть", "Мир", MenuIcons.SERVER);

        final String title;
        final String group;
        final String icon;

        Category(String title, String group, String icon) {
            this.title = title;
            this.group = group;
            this.icon = icon;
        }
    }

    private interface OptionItem {
        String id();

        String label();

        default boolean enabled() {
            return true;
        }
    }

    private record ToggleItem(
            String id,
            String label,
            Supplier<Boolean> getter,
            Consumer<Boolean> setter,
            Supplier<Boolean> enabledCheck
    ) implements OptionItem {
        @Override
        public boolean enabled() {
            return enabledCheck.get();
        }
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
    ) implements OptionItem {
    }

    private record CycleItem<T>(
            String id,
            String label,
            T[] values,
            Supplier<T> getter,
            Consumer<T> setter,
            Function<T, String> formatter,
            Supplier<Boolean> enabledCheck
    ) implements OptionItem {
        @Override
        public boolean enabled() {
            return enabledCheck.get();
        }

        void cycle(int delta) {
            if (!enabled()) {
                return;
            }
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
            boolean primary,
            boolean danger,
            Supplier<Boolean> enabledCheck,
            Runnable action
    ) implements OptionItem {
        @Override
        public boolean enabled() {
            return enabledCheck.get();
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

    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 148.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float NAV_ROW_H = 20.0F;
    private static final float NAV_ROW_GAP = 2.0F;
    private static final float CONTENT_PAD_X = MenuTheme.SPACE_6;
    private static final float CONTENT_TOP = MenuTheme.SPACE_6;
    private static final float MAX_ROWS_W = 460.0F;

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
    private static final float SEARCH_H = 22.0F;
    private static final float INPUT_H = 22.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;
    private static final float CHAR_ANIM_IN_DURATION = 0.22F;
    private static final float CHAR_ANIM_OUT_DURATION = 0.16F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color TRACK_BG = Color.rgba(255, 255, 255, 32);
    private static final Color ROW_HOVER_BG = Color.rgba(255, 255, 255, 8);
    private static final Color THUMB_COLOR = Color.rgb(245, 245, 247);

    private static final GameType[] PLAYABLE_MODES = {
            GameType.SURVIVAL,
            GameType.CREATIVE,
            GameType.ADVENTURE,
            GameType.SPECTATOR
    };

    private final @Nullable Screen parent;
    private final Map<Category, Float> navHover = new EnumMap<>(Category.class);
    private final Map<Category, Float> navSelect = new EnumMap<>(Category.class);
    private final Map<String, Float> rowHover = new HashMap<>();
    private final Map<String, Float> toggleAnim = new HashMap<>();
    private final Map<String, Float> sliderAnim = new HashMap<>();
    private final Map<String, Float> sliderHover = new HashMap<>();

    private final List<OptionItem> currentItems = new ArrayList<>();
    private final List<OptionItem> filteredRules = new ArrayList<>();
    private final List<AnimatedChar> searchChars = new ArrayList<>();

    private Category activeCategory = Category.GENERAL;
    private @Nullable SliderItem draggingSlider;
    private double draggingValue;

    private boolean searchFocused;
    private float searchFocusAnim;
    private float placeholderAlpha = 1.0F;

    private String portText = "";
    private boolean portFocused;
    private float portFocusAnim;
    private @Nullable String statusMessage;
    private float statusAlpha;
    private Color statusColor = MenuTheme.TEXT_MUTED;

    private float backHover;
    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private float contentProgress;
    private float titleProgress;
    private float cursorTimer;
    private long lastFrameNanos;

    public ReduxWorldOptionsScreen(@Nullable Screen parent) {
        super(Component.literal("Настройки мира"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        contentProgress = 0.0F;
        titleProgress = 0.0F;
        draggingSlider = null;
        searchFocused = false;
        portFocused = false;
        statusMessage = null;
        statusAlpha = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        mc.onTextInputFocusChange(this, false);

        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null && server.isPublished()) {
            portText = String.valueOf(server.getPort());
        } else if (portText.isEmpty()) {
            portText = String.valueOf(HttpUtil.getAvailablePort());
        }
        rebuildItems();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean capturesInput() {
        return searchFocused || portFocused;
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
        searchFocused = false;
        portFocused = false;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        rebuildItems();
    }

    private void setStatus(String message, Color color) {
        this.statusMessage = message;
        this.statusColor = color;
        this.statusAlpha = 1.0F;
    }

    private void rebuildItems() {
        currentItems.clear();
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null) {
            filteredRules.clear();
            return;
        }
        WorldData worldData = server.getWorldData();
        boolean hardcore = worldData.isHardcore();

        switch (activeCategory) {
            case GENERAL -> {
                currentItems.add(new CycleItem<>("world.diff", "Сложность", Difficulty.values(),
                        () -> mc.level.getDifficulty(),
                        diff -> {
                            ClientPacketListener conn = mc.getConnection();
                            if (conn != null) {
                                conn.send(new ServerboundChangeDifficultyPacket(diff));
                            }
                            setStatus("Сложность изменена: " + difficultyLabel(diff), MenuTheme.SUCCESS);
                        },
                        ReduxWorldOptionsScreen::difficultyLabel,
                        () -> !hardcore && !worldData.isDifficultyLocked()));

                currentItems.add(new ToggleItem("world.diff_lock", "Блокировка сложности",
                        worldData::isDifficultyLocked,
                        locked -> {
                            if (locked && !worldData.isDifficultyLocked()) {
                                ClientPacketListener conn = mc.getConnection();
                                if (conn != null) {
                                    conn.send(new ServerboundLockDifficultyPacket(true));
                                }
                                setStatus("Сложность заблокирована", MenuTheme.TEXT_SECONDARY);
                            }
                        },
                        () -> !hardcore && !worldData.isDifficultyLocked()));

                currentItems.add(new CycleItem<>("world.default_gm", "Режим по умолчанию", PLAYABLE_MODES,
                        worldData::getGameType,
                        mode -> {
                            server.executeIfPossible(() -> server.setWorldGameType(mode));
                            setStatus("Режим по умолчанию: " + gameModeLabel(mode), MenuTheme.SUCCESS);
                        },
                        ReduxWorldOptionsScreen::gameModeLabel,
                        () -> !hardcore));

                currentItems.add(new CycleItem<>("world.personal_gm", "Личный режим игры", PLAYABLE_MODES,
                        () -> {
                            if (mc.gameMode != null) {
                                return mc.gameMode.getPlayerMode();
                            }
                            return server.getPersonalGameMode();
                        },
                        mode -> {
                            server.executeIfPossible(() -> server.setPersonalGameType(mode));
                            setStatus("Личный режим: " + gameModeLabel(mode), MenuTheme.SUCCESS);
                        },
                        ReduxWorldOptionsScreen::gameModeLabel,
                        () -> !hardcore));

                currentItems.add(new ToggleItem("world.force_gm", "Принудительный режим",
                        server::forceGameMode,
                        val -> server.executeIfPossible(() -> server.setForceGameMode(val)),
                        () -> !hardcore));

                currentItems.add(new ToggleItem("world.commands", "Команды (читы)",
                        worldData::isAllowCommands,
                        val -> {
                            server.executeIfPossible(() -> server.setWorldAllowCommands(val));
                            setStatus(val ? "Команды включены" : "Команды выключены", MenuTheme.SUCCESS);
                        },
                        () -> !hardcore));
            }
            case RULES -> {
                GameRules rules = server.getGameRules();
                currentItems.add(ruleBool(server, rules, GameRules.ADVANCE_TIME, "Смена времени"));
                currentItems.add(ruleBool(server, rules, GameRules.ADVANCE_WEATHER, "Смена погоды"));
                currentItems.add(ruleBool(server, rules, GameRules.KEEP_INVENTORY, "Сохранение инвентаря"));
                currentItems.add(ruleBool(server, rules, GameRules.MOB_GRIEFING, "Разрушение мобами"));
                currentItems.add(ruleBool(server, rules, GameRules.PVP, "PvP"));
                currentItems.add(ruleBool(server, rules, GameRules.NATURAL_HEALTH_REGENERATION, "Естественная регенерация"));
                currentItems.add(ruleBool(server, rules, GameRules.IMMEDIATE_RESPAWN, "Мгновенное возрождение"));
                currentItems.add(ruleBool(server, rules, GameRules.SHOW_DEATH_MESSAGES, "Сообщения о смерти"));
                currentItems.add(ruleBool(server, rules, GameRules.SPAWN_MOBS, "Появление мобов"));
                currentItems.add(ruleBool(server, rules, GameRules.SPAWN_MONSTERS, "Появление монстров"));
                currentItems.add(ruleBool(server, rules, GameRules.SPAWN_PHANTOMS, "Появление фантомов"));
                currentItems.add(ruleBool(server, rules, GameRules.RAIDS, "Рейды"));
                currentItems.add(ruleBool(server, rules, GameRules.TNT_EXPLODES, "Взрывы ТНТ"));
                currentItems.add(ruleBool(server, rules, GameRules.FALL_DAMAGE, "Урон от падения"));
                currentItems.add(ruleBool(server, rules, GameRules.DROWNING_DAMAGE, "Урон от утопления"));
                currentItems.add(ruleBool(server, rules, GameRules.FIRE_DAMAGE, "Урон от огня"));
                currentItems.add(ruleBool(server, rules, GameRules.FREEZE_DAMAGE, "Урон от замерзания"));
                currentItems.add(ruleBool(server, rules, GameRules.MOB_DROPS, "Дроп с мобов"));
                currentItems.add(ruleBool(server, rules, GameRules.BLOCK_DROPS, "Дроп с блоков"));
                currentItems.add(ruleBool(server, rules, GameRules.REDUCED_DEBUG_INFO, "Уменьшенный F3"));
                currentItems.add(ruleInt(server, rules, GameRules.RANDOM_TICK_SPEED, "Скорость тиков", 0, 50, 1,
                        v -> String.valueOf(v)));
                currentItems.add(ruleInt(server, rules, GameRules.PLAYERS_SLEEPING_PERCENTAGE, "Процент спящих", 0, 100, 5,
                        v -> v + "%"));
                currentItems.add(ruleInt(server, rules, GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, "Радиус огня", 0, 128, 4,
                        v -> v == 0 ? "Выкл" : String.valueOf(v)));
                filterRules();
            }
            case NETWORK -> {
                currentItems.add(new ToggleItem("net.guest_cmd", "Команды для гостей",
                        server::getGuestCommandAccess,
                        val -> server.executeIfPossible(() -> server.setGuestCommandAccess(val)),
                        () -> worldData.isAllowCommands() && !hardcore));

                currentItems.add(new ActionItem("net.toggle", "Локальная сеть (LAN)",
                        server.isPublished() ? "Закрыть" : "Открыть",
                        !server.isPublished(),
                        server.isPublished(),
                        () -> server.isPublished() || isPortValid(),
                        () -> toggleLan(server)));
            }
        }
    }

    private static ToggleItem ruleBool(IntegratedServer server, GameRules rules, GameRule<Boolean> rule, String label) {
        return new ToggleItem("rule." + rule.id(), label,
                () -> rules.get(rule),
                val -> server.executeIfPossible(() -> rules.set(rule, val, server)),
                () -> true);
    }

    private static SliderItem ruleInt(IntegratedServer server, GameRules rules, GameRule<Integer> rule,
                                      String label, int min, int max, int step, Function<Integer, String> fmt) {
        return new SliderItem("rule." + rule.id(), label, min, max, step,
                () -> (double) rules.get(rule),
                val -> {
                    int clamped = Math.clamp((int) Math.round(val), min, max);
                    server.executeIfPossible(() -> rules.set(rule, clamped, server));
                },
                v -> fmt.apply((int) Math.round(v)),
                true);
    }

    private void toggleLan(IntegratedServer server) {
        if (server.isPublished()) {
            boolean stopped = server.unpublishServer();
            setStatus(stopped ? "Сеть LAN закрыта" : "Не удалось закрыть сеть",
                    stopped ? MenuTheme.TEXT_SECONDARY : MenuTheme.DANGER);
            rebuildItems();
            return;
        }
        int port = parsedPort();
        if (port < 1024 || port > 65535) {
            setStatus("Неверный порт (1024–65535)", MenuTheme.DANGER);
            return;
        }
        boolean ok = server.publishServer(MinecraftServer.MultiplayerScope.LAN, port);
        if (ok) {
            setStatus("Открыто на порту " + server.getPort(), MenuTheme.SUCCESS);
            portText = String.valueOf(server.getPort());
        } else {
            setStatus("Порт недоступен", MenuTheme.DANGER);
        }
        rebuildItems();
    }

    private int parsedPort() {
        try {
            return Integer.parseInt(portText.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private boolean isPortValid() {
        int p = parsedPort();
        return p >= 1024 && p <= 65535;
    }

    private void filterRules() {
        filteredRules.clear();
        String q = activeSearchText().trim().toLowerCase(Locale.ROOT);
        for (OptionItem item : currentItems) {
            if (q.isEmpty() || item.label().toLowerCase(Locale.ROOT).contains(q)) {
                filteredRules.add(item);
            }
        }
    }

    private List<OptionItem> displayedItems() {
        return activeCategory == Category.RULES ? filteredRules : currentItems;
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
        filterRules();
        scrollTarget = 0.0F;
    }

    private void removeLastSearchChar(boolean all) {
        if (all) {
            for (AnimatedChar c : searchChars) {
                c.removing = true;
            }
        } else {
            for (int i = searchChars.size() - 1; i >= 0; i--) {
                AnimatedChar c = searchChars.get(i);
                if (!c.removing) {
                    c.removing = true;
                    break;
                }
            }
        }
        filterRules();
        scrollTarget = 0.0F;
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

    private static String difficultyLabel(Difficulty d) {
        return switch (d) {
            case PEACEFUL -> "Мирная";
            case EASY -> "Лёгкая";
            case NORMAL -> "Нормальная";
            case HARD -> "Сложная";
        };
    }

    private static String gameModeLabel(GameType gt) {
        return switch (gt) {
            case SURVIVAL -> "Выживание";
            case CREATIVE -> "Творческий";
            case ADVENTURE -> "Приключение";
            case SPECTATOR -> "Наблюдатель";
        };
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
        if (statusAlpha > 0.0F) {
            statusAlpha = Math.max(0.0F, statusAlpha - dt * 0.25F);
        }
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

        float x = SIDEBAR_PAD_X;
        float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
        float y = MenuTheme.SPACE_3;

        boolean overBack = MenuTheme.hit(mx, my, x, y, 80.0F, 18.0F);
        backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
        Color backColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, backHover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                x + 4.0F, y + 9.0F, 7.5F, backColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, "Настройки мира", x + 13.0F, y + 9.0F, 6.0F,
                backColor.multiplyAlpha(ease));
        y += 18.0F + MenuTheme.SPACE_2;

        float titleEase = AppleGlass.easeOutCubic(titleProgress);
        float titleRise = (1.0F - titleEase) * 4.0F;
        MenuTheme.drawLeftText(g, activeCategory.title, x, y + 9.0F + titleRise, 13.0F,
                MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease * titleEase));
        y += 18.0F + MenuTheme.SPACE_4;

        MenuTheme.drawLeftText(g, "Мир", x + 2.0F, y + 4.0F, META_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        y += 8.0F + MenuTheme.SPACE_1;

        for (Category cat : Category.values()) {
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

    private void renderContent(GuiGraphicsExtractor g, float uiW, float uiH, float mx, float my,
                               float dt, float ease, Color sync) {
        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, MAX_ROWS_W);
        float slideY = (1.0F - ease) * 6.0F;
        float rowsTop = CONTENT_TOP + slideY;

        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            MenuTheme.drawLeftText(g, "Доступно только в одиночной игре", areaX, rowsTop + 12.0F,
                    FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            return;
        }

        if (activeCategory == Category.RULES) {
            renderRulesSearch(g, areaX, rowsTop, contentW, dt, ease);
            rowsTop += SEARCH_H + MenuTheme.SPACE_3;
        } else if (activeCategory == Category.NETWORK) {
            renderPortRow(g, areaX, rowsTop, contentW, server, dt, ease);
            rowsTop += ROW_H + MenuTheme.SPACE_2;
        }

        List<OptionItem> items = displayedItems();
        float footerReserve = statusMessage != null && statusAlpha > 0.01F ? MenuTheme.SPACE_6 : 0.0F;
        float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6 - footerReserve);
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
            if (activeCategory == Category.RULES && items.isEmpty()) {
                MenuTheme.drawLeftText(g, "Ничего не найдено", areaX, rowsTop + 12.0F,
                        FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            }
            for (int i = 0; i < items.size(); i++) {
                OptionItem item = items.get(i);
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
                renderOptionRow(g, item, areaX, ry + rowRise, rowW, overList, mx, my, dt, rowAlpha, sync);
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

        if (statusMessage != null && statusAlpha > 0.01F) {
            float a = ease * Math.min(1.0F, statusAlpha * 2.0F);
            MenuTheme.drawLeftText(g, statusMessage, areaX, uiH - MenuTheme.SPACE_4, 6.0F,
                    statusColor.multiplyAlpha(a));
        }
    }

    private void renderRulesSearch(GuiGraphicsExtractor g, float x, float y, float w, float dt, float ease) {
        searchFocusAnim = AppleGlass.lerp(searchFocusAnim, searchFocused ? 1.0F : 0.0F, 14.0F, dt);
        placeholderAlpha = AppleGlass.lerp(placeholderAlpha,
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

        Color bg = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, searchFocusAnim);
        Render2DUtils.drawRoundedRect(g, x, y, w, SEARCH_H, MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        float cy = y + SEARCH_H * 0.5F;
        Color iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, searchFocusAnim);
        GuiIcons.drawIcon(g, Fonts.ICONS, GuiIcons.SEARCH, x + w - 10.5F, cy, 7.6F,
                iconColor.multiplyAlpha(ease));

        float textLeft = x + 8.0F;
        float textRight = x + w - 20.0F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(y), Math.round(textRight), Math.round(y + SEARCH_H));
        try {
            if (placeholderAlpha > 0.02F) {
                MenuTheme.drawLeftText(g, "Поиск правил", textLeft, cy, FONT_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(placeholderAlpha * ease));
            }
            float totalW = 0.0F;
            for (AnimatedChar c : searchChars) {
                float p = Math.clamp(c.progress, 0.0F, 1.0F);
                float widthFactor = c.removing ? AppleGlass.easeOutCubic(p) : Math.min(1.0F, p * 2.0F);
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
                    offsetY = easeInBack(1.0F - p) * 7.0F;
                    cAlpha = Math.clamp(p * 1.4F, 0.0F, 1.0F);
                    widthFactor = AppleGlass.easeOutCubic(p);
                } else {
                    offsetY = (1.0F - easeOutBack(p)) * 7.0F;
                    cAlpha = Math.clamp(p * 1.65F, 0.0F, 1.0F);
                    widthFactor = Math.min(1.0F, p * 2.0F);
                }
                if (cAlpha > 0.01F) {
                    MenuTheme.drawLeftText(g, c.text, penX, cy + offsetY, FONT_SIZE,
                            MenuTheme.TEXT_PRIMARY.multiplyAlpha(cAlpha * ease));
                }
                penX += c.advance * widthFactor;
            }

            if (searchFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                Render2DUtils.drawRoundedRect(g, penX + 0.6F, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }
    }

    private void renderPortRow(GuiGraphicsExtractor g, float x, float y, float w,
                               IntegratedServer server, float dt, float ease) {
        portFocusAnim = AppleGlass.lerp(portFocusAnim, portFocused ? 1.0F : 0.0F, 14.0F, dt);
        float cy = y + ROW_H * 0.5F;
        boolean published = server.isPublished();
        MenuTheme.drawLeftText(g, "Порт LAN", x, cy, FONT_SIZE,
                (published ? MenuTheme.TEXT_MUTED : MenuTheme.TEXT_SECONDARY).multiplyAlpha(ease));

        float fieldW = 76.0F;
        float fx = x + w - fieldW;
        float fy = cy - INPUT_H * 0.5F;
        boolean valid = isPortValid();
        Color bg = published
                ? MenuTheme.SURFACE_CONTROL_DISABLED
                : MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, portFocusAnim);
        Render2DUtils.drawRoundedRect(g, fx, fy, fieldW, INPUT_H, MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        String shown = published ? String.valueOf(server.getPort()) : portText;
        Color textColor = published
                ? MenuTheme.TEXT_MUTED
                : (valid || shown.isEmpty() ? MenuTheme.TEXT_PRIMARY : MenuTheme.DANGER);
        MenuTheme.drawLeftText(g, shown.isEmpty() ? "25565" : shown, fx + 8.0F, cy, FONT_SIZE,
                (shown.isEmpty() ? MenuTheme.TEXT_MUTED : textColor).multiplyAlpha(ease));

        if (!published && portFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
            float tw = MenuTheme.textWidth(shown, FONT_SIZE);
            Render2DUtils.drawRoundedRect(g, fx + 8.0F + tw + 0.8F, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                    MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
        }
    }

    private void renderOptionRow(GuiGraphicsExtractor g, OptionItem item, float x, float y, float w,
                                 boolean overList, float mx, float my, float dt, float ease, Color sync) {
        String id = item.id();
        boolean enabled = item.enabled();
        boolean overRow = overList && MenuTheme.hit(mx, my, x - 6.0F, y, w + 12.0F, ROW_H);
        boolean isDragging = item == draggingSlider;
        float h = AppleGlass.lerp(rowHover.getOrDefault(id, 0.0F),
                (enabled && (overRow || isDragging)) ? 1.0F : 0.0F, 16.0F, dt);
        rowHover.put(id, h);

        if (h > 0.01F) {
            Render2DUtils.drawRoundedRect(g, x - 6.0F, y, w + 12.0F, ROW_H,
                    MenuTheme.RADIUS_SMALL, ROW_HOVER_BG.multiplyAlpha(h * ease));
        }

        float cy = y + ROW_H * 0.5F;
        Color labelColor = !enabled
                ? MenuTheme.TEXT_DISABLED
                : MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, h);
        MenuTheme.drawLeftText(g, item.label(), x, cy, FONT_SIZE, labelColor.multiplyAlpha(ease));

        if (item instanceof SliderItem s) {
            double val = isDragging ? draggingValue : s.getter.get();
            double norm = Math.clamp((val - s.min) / Math.max(1.0E-6, s.max - s.min), 0.0, 1.0);
            float animNorm = AppleGlass.lerp(sliderAnim.getOrDefault(id, (float) norm), (float) norm, 20.0F, dt);
            sliderAnim.put(id, animNorm);

            float trackX = x + w - SLIDER_W;
            float trackY = cy - SLIDER_TRACK_H * 0.5F;
            boolean overSlider = isDragging
                    || (overList && MenuTheme.hit(mx, my, trackX - 6.0F, y, SLIDER_W + 12.0F, ROW_H));
            float sh = AppleGlass.lerp(sliderHover.getOrDefault(id, 0.0F), overSlider ? 1.0F : 0.0F, 16.0F, dt);
            sliderHover.put(id, sh);

            MenuTheme.drawRightText(g, s.formatter.apply(val), trackX - MenuTheme.SPACE_3, cy, 6.5F,
                    MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, Math.max(h, sh)).multiplyAlpha(ease));

            Render2DUtils.drawRoundedRect(g, trackX, trackY, SLIDER_W, SLIDER_TRACK_H, 1.0F,
                    TRACK_BG.multiplyAlpha(ease));
            float fillW = SLIDER_W * animNorm;
            if (fillW > 0.5F) {
                Render2DUtils.drawRoundedRect(g, trackX, trackY, fillW, SLIDER_TRACK_H, 1.0F,
                        sync.multiplyAlpha(ease));
            }
            float thumbSize = SLIDER_THUMB + 1.5F * sh;
            Render2DUtils.drawRoundedRect(g, trackX + fillW - thumbSize * 0.5F, cy - thumbSize * 0.5F,
                    thumbSize, thumbSize, thumbSize * 0.5F, THUMB_COLOR.multiplyAlpha(ease));
        } else if (item instanceof ToggleItem t) {
            boolean state = t.getter.get();
            float anim = AppleGlass.lerp(toggleAnim.getOrDefault(id, state ? 1.0F : 0.0F),
                    state ? 1.0F : 0.0F, 16.0F, dt);
            toggleAnim.put(id, anim);

            float tx = x + w - TOGGLE_W;
            float ty = cy - TOGGLE_H * 0.5F;
            Color bg = (enabled ? MenuTheme.SURFACE_CONTROL : MenuTheme.SURFACE_CONTROL_DISABLED)
                    .lerp(enabled ? sync : MenuTheme.TEXT_DISABLED, anim);
            Render2DUtils.drawRoundedRect(g, tx, ty, TOGGLE_W, TOGGLE_H, TOGGLE_H * 0.5F,
                    bg.multiplyAlpha(ease));

            float knobX = tx + 2.0F + anim * (TOGGLE_W - TOGGLE_KNOB_W - 4.0F);
            Render2DUtils.drawRoundedRect(g, knobX, cy - TOGGLE_KNOB_H * 0.5F, TOGGLE_KNOB_W, TOGGLE_KNOB_H,
                    TOGGLE_KNOB_H * 0.5F, THUMB_COLOR.multiplyAlpha(enabled ? ease : ease * 0.55F));
        } else if (item instanceof CycleItem<?> c) {
            String valueText = c.displayValue();
            float bw = Math.max(64.0F, MenuTheme.textWidth(valueText, 6.5F) + 16.0F);
            float bx = x + w - bw;
            float by = cy - CYCLE_H * 0.5F;
            Color fill = enabled
                    ? MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h)
                    : MenuTheme.SURFACE_CONTROL_DISABLED;
            Render2DUtils.drawRoundedRect(g, bx, by, bw, CYCLE_H, MenuTheme.RADIUS_SMALL,
                    fill.multiplyAlpha(ease));
            MenuTheme.drawCenteredText(g, valueText, bx + bw * 0.5F, cy, 6.5F,
                    (enabled ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_DISABLED).multiplyAlpha(ease));
        } else if (item instanceof ActionItem a) {
            float bw = Math.max(64.0F, MenuTheme.textWidth(a.buttonLabel, 6.5F) + 20.0F);
            float bx = x + w - bw;
            float by = cy - CYCLE_H * 0.5F;
            if (a.primary) {
                MenuTheme.drawPrimaryButton(g, bx, by, bw, CYCLE_H, MenuTheme.RADIUS_SMALL,
                        a.buttonLabel, enabled ? 1.0F : 0.0F, enabled ? h : 0.0F, ease);
            } else {
                MenuTheme.drawButton(g, bx, by, bw, CYCLE_H, MenuTheme.RADIUS_SMALL,
                        a.buttonLabel, null, null, enabled ? h : 0.0F, false, a.danger, enabled, true, ease);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int button = event.button();
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
            return super.mouseClicked(event, doubleClick);
        }
        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        if (button == InputConstants.MOUSE_BUTTON_LEFT && mx <= SIDEBAR_W) {
            float x = SIDEBAR_PAD_X;
            float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
            float y = MenuTheme.SPACE_3;
            if (MenuTheme.hit(mx, my, x, y, 80.0F, 18.0F)) {
                onClose();
                return true;
            }
            y += 18.0F + MenuTheme.SPACE_2 + 18.0F + MenuTheme.SPACE_4 + 8.0F + MenuTheme.SPACE_1;
            for (Category cat : Category.values()) {
                if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                    switchCategory(cat);
                    return true;
                }
                y += NAV_ROW_H + NAV_ROW_GAP;
            }
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return super.mouseClicked(event, doubleClick);
        }

        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(120.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, MAX_ROWS_W);
        float rowsTop = CONTENT_TOP;

        searchFocused = false;
        portFocused = false;
        if (activeCategory == Category.RULES) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT
                    && MenuTheme.hit(mx, my, areaX, rowsTop, contentW, SEARCH_H)) {
                searchFocused = true;
                cursorTimer = 0.0F;
                mc.onTextInputFocusChange(this, true);
                return true;
            }
            rowsTop += SEARCH_H + MenuTheme.SPACE_3;
        } else if (activeCategory == Category.NETWORK) {
            if (!server.isPublished() && button == InputConstants.MOUSE_BUTTON_LEFT) {
                float fieldW = 76.0F;
                float fx = areaX + contentW - fieldW;
                if (MenuTheme.hit(mx, my, fx, rowsTop, fieldW, ROW_H)) {
                    portFocused = true;
                    cursorTimer = 0.0F;
                    mc.onTextInputFocusChange(this, true);
                    return true;
                }
            }
            rowsTop += ROW_H + MenuTheme.SPACE_2;
        }
        mc.onTextInputFocusChange(this, false);

        List<OptionItem> items = displayedItems();
        float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6);
        if (!MenuTheme.hit(mx, my, areaX - 6.0F, rowsTop, contentW + 12.0F, viewH)) {
            return super.mouseClicked(event, doubleClick);
        }
        float contentH = items.isEmpty() ? 0.0F : items.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        float rowW = contentW - (contentH - viewH > 1.0F ? 8.0F : 0.0F);

        for (int i = 0; i < items.size(); i++) {
            OptionItem item = items.get(i);
            float ry = rowsTop + i * (ROW_H + ROW_GAP) - scrollCurrent;
            if (!MenuTheme.hit(mx, my, areaX - 6.0F, ry, rowW + 12.0F, ROW_H)) {
                continue;
            }
            if (!item.enabled()) {
                return true;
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
            float rowsTop = CONTENT_TOP + (activeCategory == Category.RULES ? SEARCH_H + MenuTheme.SPACE_3 : 0.0F);
            float viewH = Math.max(40.0F, uiH - rowsTop - MenuTheme.SPACE_6);
            List<OptionItem> items = displayedItems();
            float contentH = items.size() * (ROW_H + ROW_GAP) - ROW_GAP;
            float rowW = contentW - (contentH - viewH > 1.0F ? 8.0F : 0.0F);
            updateDraggingValue(mx, areaX + rowW - SLIDER_W);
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
        if (mouseX / uiScale() > SIDEBAR_W) {
            scrollTarget -= (float) scrollY * 28.0F;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchFocused) {
            String s = event.codepointAsString();
            if (!s.isEmpty() && s.charAt(0) >= 32) {
                appendSearchChar(s.charAt(0));
                cursorTimer = 0.0F;
                return true;
            }
        }
        if (portFocused) {
            String s = event.codepointAsString();
            if (s.length() == 1 && Character.isDigit(s.charAt(0)) && portText.length() < 5) {
                portText += s.charAt(0);
                cursorTimer = 0.0F;
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchFocused) {
            boolean ctrl = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                removeLastSearchChar(ctrl);
                cursorTimer = 0.0F;
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                searchFocused = false;
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            return true;
        }
        if (portFocused) {
            if (event.key() == InputConstants.KEY_BACKSPACE) {
                if (!portText.isEmpty()) {
                    portText = portText.substring(0, portText.length() - 1);
                }
                cursorTimer = 0.0F;
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE || event.key() == InputConstants.KEY_RETURN) {
                portFocused = false;
                Minecraft.getInstance().onTextInputFocusChange(this, false);
                return true;
            }
            return true;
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
