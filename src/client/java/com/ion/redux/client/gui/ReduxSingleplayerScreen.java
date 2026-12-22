package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.image.Image;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/**
 * Full-screen minimalist Singleplayer world browser matching ReduxSettingsScreen,
 * AccountSwitcherScreen, and ReduxMultiplayerScreen over the live core/menu_bg shader.
 */
public final class ReduxSingleplayerScreen extends Screen {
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
    private static final float MAX_CONTENT_W = 500.0F;

    private static final float BAR_H = 24.0F;
    private static final float PLAY_W = 68.0F;
    private static final float ROW_H = 38.0F;
    private static final float ROW_GAP = MenuTheme.SPACE_1;
    private static final float ICON_SIZE = 22.0F;
    private static final float ACT_BTN_SIZE = 22.0F;
    private static final float ACT_ICON_SIZE = 7.5F;
    private static final float ACT_GAP = MenuTheme.SPACE_1;
    private static final float ROW_PAD_X = MenuTheme.SPACE_2;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;
    private static final float CHAR_ANIM_IN_DURATION = 0.22F;
    private static final float CHAR_ANIM_OUT_DURATION = 0.16F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color ROW_IDLE_BG = Color.rgba(255, 255, 255, 6);
    private static final Color ACTION_IDLE_BG = Color.rgba(255, 255, 255, 9);
    private static final Color DANGER_ICON_HOVER = Color.rgb(245, 168, 172);
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd.MM.yyyy");

    private final @Nullable Screen parent;
    private final List<LevelSummary> allWorlds = new ArrayList<>();
    private final List<LevelSummary> filteredWorlds = new ArrayList<>();
    private final List<AnimatedChar> searchChars = new ArrayList<>();
    private final Map<String, FaviconTexture> iconCache = new HashMap<>();
    private final Map<String, Float> rowHover = new HashMap<>();
    private final Map<String, Float> actHover = new HashMap<>();

    private @Nullable String selectedLevelId;
    private @Nullable LevelSummary confirmDeleteWorld;
    private boolean loading;
    private boolean searchFocused;
    private float searchFocusAnim;
    private float placeholderAlpha = 1.0F;
    private float cursorTimer;

    private float backHover;
    private float createHover;
    private float refreshHover;
    private float playHover;
    private float confirmYesHover;
    private float confirmNoHover;

    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private float contentProgress;
    private long lastFrameNanos;
    private long lastClickTime;
    private @Nullable String lastClickId;

    public ReduxSingleplayerScreen(@Nullable Screen parent) {
        super(Component.literal("Миры"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        contentProgress = 0.0F;
        searchFocused = false;
        confirmDeleteWorld = null;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        reloadWorlds();
    }

    @Override
    public void removed() {
        clearIcons();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        super.removed();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean capturesInput() {
        return searchFocused;
    }

    private void clearIcons() {
        for (FaviconTexture tex : iconCache.values()) {
            tex.close();
        }
        iconCache.clear();
    }

    private void reloadWorlds() {
        loading = true;
        Minecraft mc = Minecraft.getInstance();
        LevelStorageSource source = mc.getLevelSource();
        try {
            LevelStorageSource.LevelCandidates candidates = source.findLevelCandidates();
            source.loadLevelSummaries(candidates).whenComplete((list, err) -> mc.execute(() -> {
                loading = false;
                allWorlds.clear();
                if (err == null && list != null) {
                    allWorlds.addAll(list);
                    allWorlds.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
                }
                applyFilter();
                contentProgress = 0.0F;
                if (selectedLevelId != null && findById(selectedLevelId) == null) {
                    selectedLevelId = null;
                }
                if (selectedLevelId == null && !filteredWorlds.isEmpty()) {
                    selectedLevelId = filteredWorlds.get(0).getLevelId();
                }
            }));
        } catch (LevelStorageException e) {
            loading = false;
            allWorlds.clear();
            filteredWorlds.clear();
        }
    }

    private @Nullable LevelSummary findById(String levelId) {
        for (LevelSummary s : allWorlds) {
            if (s.getLevelId().equals(levelId)) {
                return s;
            }
        }
        return null;
    }

    private void applyFilter() {
        filteredWorlds.clear();
        String q = activeSearchText().trim().toLowerCase(Locale.ROOT);
        for (LevelSummary s : allWorlds) {
            if (q.isEmpty()
                    || s.getLevelName().toLowerCase(Locale.ROOT).contains(q)
                    || s.getLevelId().toLowerCase(Locale.ROOT).contains(q)) {
                filteredWorlds.add(s);
            }
        }
    }

    private @Nullable FaviconTexture resolveIcon(LevelSummary summary) {
        String id = summary.getLevelId();
        if (iconCache.containsKey(id)) {
            return iconCache.get(id);
        }
        Path iconPath = summary.getIcon();
        if (iconPath == null || !Files.isRegularFile(iconPath)) {
            iconCache.put(id, null);
            return null;
        }
        try (InputStream stream = Files.newInputStream(iconPath)) {
            NativeImage image = NativeImage.read(stream);
            FaviconTexture tex = FaviconTexture.forWorld(Minecraft.getInstance().getTextureManager(), id);
            tex.upload(image);
            iconCache.put(id, tex);
            return tex;
        } catch (IOException | RuntimeException ignored) {
            iconCache.put(id, null);
            return null;
        }
    }

    private void openWorld(LevelSummary summary) {
        if (summary == null || summary.isLocked() || summary.isDisabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.createWorldOpenFlows().openWorld(summary.getLevelId(), () -> mc.gui.setScreen(this));
    }

    private void editWorld(LevelSummary summary) {
        if (summary == null || summary.isLocked()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            LevelStorageSource.LevelStorageAccess access = mc.getLevelSource().validateAndCreateAccess(summary.getLevelId());
            mc.gui.setScreen(EditWorldScreen.create(mc, access, changed -> {
                access.safeClose();
                if (changed) {
                    reloadWorlds();
                }
                mc.gui.setScreen(this);
            }));
        } catch (Exception ignored) {
        }
    }

    private void deleteWorldConfirmed(LevelSummary summary) {
        confirmDeleteWorld = null;
        if (summary == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try (LevelStorageSource.LevelStorageAccess access = mc.getLevelSource().validateAndCreateAccess(summary.getLevelId())) {
            access.deleteLevel();
        } catch (Exception ignored) {
        }
        FaviconTexture old = iconCache.remove(summary.getLevelId());
        if (old != null) {
            old.close();
        }
        if (summary.getLevelId().equals(selectedLevelId)) {
            selectedLevelId = null;
        }
        reloadWorlds();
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
        applyFilter();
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
        applyFilter();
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

    private static String worldMeta(LevelSummary s) {
        String mode = s.isHardcore() ? "Хардкор" : switch (s.getGameMode()) {
            case SURVIVAL -> "Выживание";
            case CREATIVE -> "Творческий";
            case ADVENTURE -> "Приключение";
            case SPECTATOR -> "Наблюдатель";
        };
        StringBuilder sb = new StringBuilder(mode);
        if (s.hasCommands() && !s.isHardcore()) {
            sb.append(" | Читы");
        }
        if (s.getLastPlayed() > 0L) {
            sb.append(" | ").append(DATE_FORMAT.format(new Date(s.getLastPlayed())));
        }
        if (!s.isCompatible()) {
            sb.append(" | ").append(s.getWorldVersionName().getString());
        }
        return MenuTheme.sanitizeForMsdf(sb.toString());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        cursorTimer += dt;
        openProgress = Math.min(1.0F, openProgress + dt * 4.2F);
        contentProgress = Math.min(1.0F, contentProgress + dt * 4.2F);
        float ease = AppleGlass.easeOutCubic(openProgress);
        float contentEase = AppleGlass.easeOutCubic(contentProgress);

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
            float areaX = SIDEBAR_W + CONTENT_PAD_X;
            float availW = Math.max(140.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
            float contentW = Math.min(availW, MAX_CONTENT_W);
            float contentY = MenuTheme.SPACE_6 + (1.0F - contentEase) * 6.0F;
            float contentH = Math.max(80.0F, uiH - MenuTheme.SPACE_6 * 2.0F);

            if (confirmDeleteWorld != null) {
                renderDeleteConfirm(graphics, areaX, contentY, Math.min(contentW, 340.0F),
                        mx, my, dt, ease * contentEase);
            } else {
                renderWorldList(graphics, areaX, contentY, contentW, contentH,
                        mx, my, dt, ease * contentEase, sync);
            }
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

        boolean overBack = MenuTheme.hit(mx, my, x, y, 56.0F, 18.0F);
        backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
        Color backColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, backHover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                x + 4.0F, y + 9.0F, 7.5F, backColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, "Назад", x + 13.0F, y + 9.0F, 6.0F, backColor.multiplyAlpha(ease));
        y += 18.0F + MenuTheme.SPACE_2;

        String title = confirmDeleteWorld != null ? "Удаление" : "Миры";
        MenuTheme.drawLeftText(g, title, x, y + 9.0F, 13.0F, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
        y += 18.0F + MenuTheme.SPACE_4;

        MenuTheme.drawLeftText(g, "Действия", x + 2.0F, y + 4.0F, META_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        y += 8.0F + MenuTheme.SPACE_1;

        boolean overCreate = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
        createHover = AppleGlass.lerp(createHover, overCreate ? 1.0F : 0.0F, 16.0F, dt);
        drawNavItem(g, x, y, rowW, "Создать мир", MenuIcons.PLUS_CIRCLE, createHover, sync, ease);
        y += NAV_ROW_H + NAV_ROW_GAP;

        boolean overRef = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
        refreshHover = AppleGlass.lerp(refreshHover, overRef ? 1.0F : 0.0F, 16.0F, dt);
        drawNavItem(g, x, y, rowW, "Обновить", MenuIcons.REFRESH, refreshHover, sync, ease);
    }

    private static void drawNavItem(GuiGraphicsExtractor g, float x, float y, float w,
                                    String label, String icon, float hover, Color sync, float ease) {
        if (hover > 0.01F) {
            Render2DUtils.drawRoundedRect(g, x, y, w, NAV_ROW_H,
                    MenuTheme.RADIUS_SMALL, MenuTheme.SURFACE_CONTROL.multiplyAlpha(hover * ease));
        }
        float cy = y + NAV_ROW_H * 0.5F;
        Color iconColor = MenuTheme.TEXT_MUTED.lerp(sync, hover);
        Color textColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, hover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, icon, x + 10.0F, cy, 8.0F, iconColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, label, x + 21.0F, cy, FONT_SIZE, textColor.multiplyAlpha(ease));
    }

    private void renderWorldList(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                 float mx, float my, float dt, float ease, Color sync) {
        float searchW = Math.max(80.0F, w - PLAY_W - MenuTheme.SPACE_2);
        renderAnimatedSearch(g, x, y, searchW, dt, ease);

        LevelSummary selected = selectedLevelId != null ? findById(selectedLevelId) : null;
        boolean canPlay = selected != null && !selected.isLocked() && !selected.isDisabled();
        float playX = x + w - PLAY_W;
        boolean overPlay = canPlay && MenuTheme.hit(mx, my, playX, y, PLAY_W, BAR_H);
        playHover = AppleGlass.lerp(playHover, overPlay ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawPrimaryButton(g, playX, y, PLAY_W, BAR_H, MenuTheme.RADIUS_SMALL,
                "Играть", canPlay ? 1.0F : 0.0F, playHover, ease);

        float listY = y + BAR_H + MenuTheme.SPACE_3;
        float listH = Math.max(40.0F, h - BAR_H - MenuTheme.SPACE_3);
        float contentH = filteredWorlds.isEmpty() ? 0.0F : filteredWorlds.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentH - listH);
        scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
        scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);

        float rowW = w - (maxScroll > 1.0F ? 8.0F : 0.0F);
        boolean overList = MenuTheme.hit(mx, my, x, listY, w, listH);

        DisplayBatcher.flush();
        g.enableScissor(Math.round(x - 4.0F), Math.round(listY - 4.0F),
                Math.round(x + w + 4.0F), Math.round(listY + listH + 8.0F));
        try {
            if (loading && allWorlds.isEmpty()) {
                MenuTheme.drawLeftText(g, "Загрузка миров...", x + 2.0F, listY + 12.0F,
                        FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else if (filteredWorlds.isEmpty()) {
                String msg = allWorlds.isEmpty() ? "Нет сохранённых миров" : "Ничего не найдено";
                MenuTheme.drawLeftText(g, msg, x + 2.0F, listY + 12.0F,
                        FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                for (int i = 0; i < filteredWorlds.size(); i++) {
                    LevelSummary world = filteredWorlds.get(i);
                    float ry = listY + i * (ROW_H + ROW_GAP) - scrollCurrent;
                    if (ry + ROW_H < listY - 4.0F || ry > listY + listH + 4.0F) {
                        continue;
                    }
                    int staggerIdx = Math.min(i, 6);
                    float rowP = Math.clamp((contentProgress - staggerIdx * 0.055F) / 0.67F, 0.0F, 1.0F);
                    float rowEase = AppleGlass.easeOutCubic(rowP);
                    float rowAlpha = ease * rowEase;
                    if (rowAlpha <= 0.01F) {
                        continue;
                    }
                    float drawY = ry + (1.0F - rowEase) * 5.0F;

                    String id = world.getLevelId();
                    boolean isSel = id.equals(selectedLevelId);
                    boolean overRow = overList && MenuTheme.hit(mx, my, x, ry, rowW, ROW_H);
                    float hover = AppleGlass.lerp(rowHover.getOrDefault(id, 0.0F), overRow ? 1.0F : 0.0F, 16.0F, dt);
                    rowHover.put(id, hover);

                    Color bg = isSel
                            ? sync.withAlpha(22).lerp(sync.withAlpha(34), hover)
                            : ROW_IDLE_BG.lerp(MenuTheme.SURFACE_CONTROL, hover);
                    Render2DUtils.drawRoundedRect(g, x, drawY, rowW, ROW_H,
                            MenuTheme.RADIUS_BUTTON, bg.multiplyAlpha(rowAlpha));

                    float iconX = x + ROW_PAD_X;
                    float iconY = drawY + (ROW_H - ICON_SIZE) * 0.5F;
                    FaviconTexture tex = resolveIcon(world);
                    if (tex != null) {
                        Image.of(tex.textureLocation(), iconX, iconY, ICON_SIZE, ICON_SIZE)
                                .radius(4.0F)
                                .smooth(false)
                                .alpha(rowAlpha * (isSel ? 1.0F : 0.85F + 0.15F * hover))
                                .render(g);
                    } else {
                        Render2DUtils.drawRoundedRect(g, iconX, iconY, ICON_SIZE, ICON_SIZE, 4.0F,
                                MenuTheme.SURFACE_CONTROL.multiplyAlpha(rowAlpha));
                        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.CUBE,
                                iconX + ICON_SIZE * 0.5F, iconY + ICON_SIZE * 0.5F, 8.5F,
                                MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));
                    }

                    float btnY = drawY + (ROW_H - ACT_BTN_SIZE) * 0.5F;
                    float hitBtnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;
                    float delX = x + rowW - ROW_PAD_X - ACT_BTN_SIZE;
                    float editX = delX - ACT_GAP - ACT_BTN_SIZE;

                    drawRowAct(g, id + ":e", editX, btnY, MenuIcons.EDIT, false, !world.isLocked(),
                            overRow && MenuTheme.hit(mx, my, editX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);
                    drawRowAct(g, id + ":x", delX, btnY, MenuIcons.TRASH, true, !world.isLocked(),
                            overRow && MenuTheme.hit(mx, my, delX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);

                    float textX = iconX + ICON_SIZE + MenuTheme.SPACE_2;
                    float maxTextW = Math.max(40.0F, editX - MenuTheme.SPACE_2 - textX);
                    String rawName = MenuTheme.sanitizeForMsdf(world.getLevelName());
                    String rawMeta = worldMeta(world);

                    Color nameColor = (isSel ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_SECONDARY)
                            .lerp(MenuTheme.TEXT_PRIMARY, hover);
                    MenuTheme.drawLeftText(g, MenuTheme.trimWithDots(rawName, FONT_SIZE, maxTextW),
                            textX, drawY + ROW_H * 0.5F - 4.5F, FONT_SIZE, nameColor.multiplyAlpha(rowAlpha));
                    MenuTheme.drawLeftText(g, MenuTheme.trimWithDots(rawMeta, META_SIZE, maxTextW),
                            textX, drawY + ROW_H * 0.5F + 5.0F, META_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));
                }
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        if (maxScroll > 1.0F) {
            float trackH = listH - 4.0F;
            float thumbH = Math.max(14.0F, trackH * (listH / contentH));
            float thumbY = listY + 2.0F + (scrollCurrent / maxScroll) * (trackH - thumbH);
            Render2DUtils.drawRoundedRect(g, x + w - 2.0F, thumbY, 2.0F, thumbH, 1.0F,
                    GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
        }
    }

    private void renderAnimatedSearch(GuiGraphicsExtractor g, float x, float y, float w, float dt, float ease) {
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
        Render2DUtils.drawRoundedRect(g, x, y, w, BAR_H, MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        float cy = y + BAR_H * 0.5F;
        Color iconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, searchFocusAnim);
        GuiIcons.drawIcon(g, Fonts.ICONS, GuiIcons.SEARCH, x + w - 10.5F, cy, 7.6F,
                iconColor.multiplyAlpha(ease));

        float textLeft = x + 8.0F;
        float textRight = x + w - 20.0F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(y), Math.round(textRight), Math.round(y + BAR_H));
        try {
            if (placeholderAlpha > 0.02F) {
                MenuTheme.drawLeftText(g, "Поиск миров", textLeft, cy, FONT_SIZE,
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

    private void renderDeleteConfirm(GuiGraphicsExtractor g, float x, float y, float w,
                                     float mx, float my, float dt, float ease) {
        String name = confirmDeleteWorld != null ? MenuTheme.sanitizeForMsdf(confirmDeleteWorld.getLevelName()) : "";
        MenuTheme.drawLeftText(g, "Удалить мир навсегда?", x, y + 8.0F, 9.0F,
                MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, MenuTheme.trimWithDots(name, FONT_SIZE, w), x, y + 22.0F,
                FONT_SIZE, MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease));

        float btnY = y + 40.0F;
        float btnW = 84.0F;
        boolean overNo = MenuTheme.hit(mx, my, x, btnY, btnW, BAR_H);
        confirmNoHover = AppleGlass.lerp(confirmNoHover, overNo ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawButton(g, x, btnY, btnW, BAR_H, MenuTheme.RADIUS_SMALL,
                "Отмена", null, null, confirmNoHover, false, false, true, true, ease);

        float yesX = x + btnW + MenuTheme.SPACE_2;
        boolean overYes = MenuTheme.hit(mx, my, yesX, btnY, btnW, BAR_H);
        confirmYesHover = AppleGlass.lerp(confirmYesHover, overYes ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawButton(g, yesX, btnY, btnW, BAR_H, MenuTheme.RADIUS_SMALL,
                "Удалить", Fonts.ICONS2, MenuIcons.TRASH, confirmYesHover, false, true, true, true, ease);
    }

    private void drawRowAct(GuiGraphicsExtractor g, String key, float x, float y, String icon,
                            boolean danger, boolean enabled, boolean over, float dt, float alpha) {
        float h = AppleGlass.lerp(actHover.getOrDefault(key, 0.0F), (over && enabled) ? 1.0F : 0.0F, 16.0F, dt);
        actHover.put(key, h);
        Color bg;
        if (!enabled) {
            bg = ACTION_IDLE_BG.multiplyAlpha(0.5F);
        } else if (danger) {
            bg = ACTION_IDLE_BG.lerp(MenuTheme.DANGER.withAlpha(42), h);
        } else {
            bg = ACTION_IDLE_BG.lerp(MenuTheme.SURFACE_CONTROL_HOVER, h);
        }
        Render2DUtils.drawRoundedRect(g, x, y, ACT_BTN_SIZE, ACT_BTN_SIZE,
                MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(alpha));
        Color color = !enabled ? MenuTheme.TEXT_DISABLED
                : (danger ? MenuTheme.TEXT_MUTED.lerp(DANGER_ICON_HOVER, h)
                : MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, h));
        GuiIcons.drawIcon(g, Fonts.ICONS2, icon,
                x + ACT_BTN_SIZE * 0.5F, y + ACT_BTN_SIZE * 0.5F, ACT_ICON_SIZE,
                color.multiplyAlpha(enabled ? alpha : alpha * 0.45F));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        Minecraft mc = Minecraft.getInstance();
        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);

        if (mx <= SIDEBAR_W) {
            float x = SIDEBAR_PAD_X;
            float rowW = SIDEBAR_W - SIDEBAR_PAD_X * 2.0F;
            float y = MenuTheme.SPACE_3;
            if (MenuTheme.hit(mx, my, x, y, 56.0F, 18.0F)) {
                if (confirmDeleteWorld != null) {
                    confirmDeleteWorld = null;
                    contentProgress = 0.0F;
                } else {
                    onClose();
                }
                return true;
            }
            y += 18.0F + MenuTheme.SPACE_2 + 18.0F + MenuTheme.SPACE_4 + 8.0F + MenuTheme.SPACE_1;
            if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                confirmDeleteWorld = null;
                CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(this));
                return true;
            }
            y += NAV_ROW_H + NAV_ROW_GAP;
            if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                confirmDeleteWorld = null;
                reloadWorlds();
                return true;
            }
            return true;
        }

        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(140.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, MAX_CONTENT_W);
        float contentY = MenuTheme.SPACE_6;
        float contentH = Math.max(80.0F, uiH - MenuTheme.SPACE_6 * 2.0F);

        if (confirmDeleteWorld != null) {
            float btnY = contentY + 40.0F;
            float btnW = 84.0F;
            if (MenuTheme.hit(mx, my, areaX, btnY, btnW, BAR_H)) {
                confirmDeleteWorld = null;
                contentProgress = 0.0F;
                return true;
            }
            if (MenuTheme.hit(mx, my, areaX + btnW + MenuTheme.SPACE_2, btnY, btnW, BAR_H)) {
                deleteWorldConfirmed(confirmDeleteWorld);
                return true;
            }
            return true;
        }

        float searchW = Math.max(80.0F, contentW - PLAY_W - MenuTheme.SPACE_2);
        boolean nextFocus = MenuTheme.hit(mx, my, areaX, contentY, searchW, BAR_H);
        if (nextFocus != searchFocused) {
            searchFocused = nextFocus;
            mc.onTextInputFocusChange(this, searchFocused);
        }
        if (nextFocus) {
            cursorTimer = 0.0F;
            return true;
        }

        if (MenuTheme.hit(mx, my, areaX + contentW - PLAY_W, contentY, PLAY_W, BAR_H)) {
            LevelSummary sel = selectedLevelId != null ? findById(selectedLevelId) : null;
            openWorld(sel);
            return true;
        }

        float listY = contentY + BAR_H + MenuTheme.SPACE_3;
        float listH = Math.max(40.0F, contentH - BAR_H - MenuTheme.SPACE_3);
        if (!MenuTheme.hit(mx, my, areaX, listY, contentW, listH)) {
            return super.mouseClicked(event, doubleClick);
        }
        float contentHList = filteredWorlds.isEmpty() ? 0.0F : filteredWorlds.size() * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentHList - listH);
        float rowW = contentW - (maxScroll > 1.0F ? 8.0F : 0.0F);

        for (int i = 0; i < filteredWorlds.size(); i++) {
            LevelSummary world = filteredWorlds.get(i);
            float ry = listY + i * (ROW_H + ROW_GAP) - scrollCurrent;
            if (!MenuTheme.hit(mx, my, areaX, ry, rowW, ROW_H)) {
                continue;
            }
            float btnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;
            float delX = areaX + rowW - ROW_PAD_X - ACT_BTN_SIZE;
            float editX = delX - ACT_GAP - ACT_BTN_SIZE;

            if (!world.isLocked() && MenuTheme.hit(mx, my, editX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                editWorld(world);
                return true;
            }
            if (!world.isLocked() && MenuTheme.hit(mx, my, delX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                confirmDeleteWorld = world;
                contentProgress = 0.0F;
                return true;
            }

            long now = System.currentTimeMillis();
            boolean isDouble = doubleClick || (world.getLevelId().equals(lastClickId) && now - lastClickTime < 350L);
            lastClickTime = now;
            lastClickId = world.getLevelId();
            selectedLevelId = world.getLevelId();
            if (isDouble) {
                openWorld(world);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (confirmDeleteWorld == null && mouseX / uiScale() > SIDEBAR_W) {
            scrollTarget -= (float) scrollY * 30.0F;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (searchFocused && confirmDeleteWorld == null) {
            String s = event.codepointAsString();
            if (!s.isEmpty() && s.charAt(0) >= 32) {
                appendSearchChar(s.charAt(0));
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
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (confirmDeleteWorld != null) {
                confirmDeleteWorld = null;
                contentProgress = 0.0F;
                return true;
            }
            onClose();
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN && confirmDeleteWorld == null && selectedLevelId != null) {
            openWorld(findById(selectedLevelId));
            return true;
        }
        return super.keyPressed(event);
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
