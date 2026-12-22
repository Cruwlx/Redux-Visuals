package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.image.Image;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.Util;

/**
 * Reusable minimalist two-column resource pack browser styled with MenuTheme.
 * Used both standalone by ReduxResourcePacksScreen and embedded inside ReduxSettingsScreen.
 */
public final class ResourcePackPane {
    private static final float SEARCH_H = 22.0F;
    private static final float BTN_H = 22.0F;
    private static final float BTN_FOLDER_W = 68.0F;
    private static final float BTN_REFRESH_W = 22.0F;
    private static final float BTN_APPLY_W = 64.0F;
    private static final float COL_GAP = MenuTheme.SPACE_3;
    private static final float COL_HEADER_H = 16.0F;
    private static final float LIST_PAD = MenuTheme.SPACE_1;
    private static final float ROW_H = 36.0F;
    private static final float ROW_GAP = MenuTheme.SPACE_1;
    private static final float ICON_SIZE = 24.0F;
    private static final float ACT_BTN_SIZE = 18.0F;
    private static final float ACT_GAP = 2.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;
    private static final float LIST_RADIUS = 10.0F;

    private static final Identifier UNKNOWN_PACK = Identifier.withDefaultNamespace("textures/misc/unknown_pack.png");
    private static final Color ROW_IDLE_BG = Color.rgba(255, 255, 255, 6);
    private static final Color WARN_COLOR = Color.rgb(232, 179, 86);

    private final PackRepository repository;
    private final Path packDir;
    private final PackSelectionModel model;
    private final Map<String, Identifier> iconCache = new HashMap<>();
    private final Map<String, Float> rowHover = new HashMap<>();
    private final Map<String, Float> actHover = new HashMap<>();
    private final List<PackSelectionModel.Entry> available = new ArrayList<>();
    private final List<PackSelectionModel.Entry> selected = new ArrayList<>();

    private String search = "";
    private boolean searchFocused;
    private float focusProgress;
    private float cursorTimer;
    private float availScrollTarget;
    private float availScroll;
    private float selScrollTarget;
    private float selScroll;
    private boolean dirty;
    private float dirtyProgress;

    private float folderHover;
    private float refreshHover;
    private float applyHover;

    public ResourcePackPane() {
        Minecraft mc = Minecraft.getInstance();
        this.repository = mc.getResourcePackRepository();
        this.packDir = mc.getResourcePackDirectory();
        this.model = new PackSelectionModel(
                ignored -> rebuildLists(),
                this::loadPackIcon,
                this.repository,
                repo -> {
                    mc.options.updateResourcePacks(repo);
                    mc.options.save();
                }
        );
        this.model.findNewPacks();
        rebuildLists();
    }

    private void rebuildLists() {
        available.clear();
        selected.clear();
        String query = search.trim().toLowerCase(Locale.ROOT);
        model.getUnselected().forEach(entry -> {
            if (matchesQuery(entry, query)) {
                available.add(entry);
            }
        });
        model.getSelected().forEach(entry -> {
            if (matchesQuery(entry, query)) {
                selected.add(entry);
            }
        });
    }

    private static boolean matchesQuery(PackSelectionModel.Entry entry, String query) {
        if (query.isEmpty()) {
            return true;
        }
        String title = entry.getTitle().getString().toLowerCase(Locale.ROOT);
        String desc = entry.getDescription().getString().toLowerCase(Locale.ROOT);
        return title.contains(query) || desc.contains(query);
    }

    private Identifier loadPackIcon(Pack pack) {
        String id = pack.getId();
        Identifier cached = iconCache.get(id);
        if (cached != null) {
            return cached;
        }
        Identifier resolved = UNKNOWN_PACK;
        try (PackMetadataResources resources = pack.openMetadata()) {
            IoSupplier<InputStream> supplier = resources.getRootResource("pack.png");
            if (supplier != null) {
                try (InputStream stream = supplier.get()) {
                    NativeImage image = NativeImage.read(stream);
                    String safeName = "pack_icon_" + Math.abs(id.hashCode()) + "_" + UUID.randomUUID().toString().substring(0, 6);
                    Identifier texId = Identifier.fromNamespaceAndPath("redux", safeName);
                    TextureManager tm = Minecraft.getInstance().getTextureManager();
                    tm.register(texId, new DynamicTexture(() -> "redux:" + safeName, image));
                    resolved = texId;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            resolved = UNKNOWN_PACK;
        }
        iconCache.put(id, resolved);
        return resolved;
    }

    public boolean isDirty() {
        return dirty;
    }

    public boolean capturesInput() {
        return searchFocused;
    }

    public void unfocus() {
        searchFocused = false;
    }

    public void refresh() {
        model.findNewPacks();
        rebuildLists();
    }

    public void applyChanges() {
        if (!dirty) {
            return;
        }
        dirty = false;
        model.commit();
        rebuildLists();
    }

    public void onFilesDrop(List<Path> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        try {
            Files.createDirectories(packDir);
            boolean copied = false;
            for (Path src : paths) {
                if (src == null || !Files.exists(src)) {
                    continue;
                }
                Path fileName = src.getFileName();
                if (fileName == null) {
                    continue;
                }
                String lower = fileName.toString().toLowerCase(Locale.ROOT);
                if (!Files.isDirectory(src) && !lower.endsWith(".zip")) {
                    continue;
                }
                Path dst = packDir.resolve(fileName.toString());
                if (Files.isDirectory(src)) {
                    copyDirectory(src, dst);
                } else {
                    Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                }
                copied = true;
            }
            if (copied) {
                refresh();
            }
        } catch (IOException ignored) {
        }
    }

    private static void copyDirectory(Path src, Path dst) throws IOException {
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.toList()) {
                Path rel = src.relativize(p);
                Path target = dst.resolve(rel);
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void openPackFolder() {
        try {
            Files.createDirectories(packDir);
            String pathStr = packDir.toAbsolutePath().toString();
            Util.OS os = Util.getPlatform();
            if (os == Util.OS.WINDOWS) {
                new ProcessBuilder("explorer.exe", pathStr).start();
            } else if (os == Util.OS.OSX) {
                new ProcessBuilder("open", pathStr).start();
            } else {
                new ProcessBuilder("xdg-open", pathStr).start();
            }
        } catch (IOException ignored) {
        }
    }

    public void render(GuiGraphicsExtractor g, float x, float y, float w, float h,
                       float mx, float my, float dt, float ease) {
        cursorTimer += dt;
        focusProgress = AppleGlass.lerp(focusProgress, searchFocused ? 1.0F : 0.0F, 14.0F, dt);
        dirtyProgress = AppleGlass.lerp(dirtyProgress, dirty ? 1.0F : 0.0F, 12.0F, dt);

        Layout l = computeLayout(x, y, w, h);
        Color sync = GuiTheme.accentColor().withAlpha(255);

        Color searchBg = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, focusProgress);
        Render2DUtils.drawRoundedRect(g, l.searchX, l.barY, l.searchW, SEARCH_H,
                MenuTheme.RADIUS_SMALL, searchBg.multiplyAlpha(ease));
        Color searchIconColor = MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, focusProgress);
        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.SEARCH,
                l.searchX + 10.0F, l.barY + SEARCH_H * 0.5F, 8.0F, searchIconColor.multiplyAlpha(ease));

        float textLeft = l.searchX + 20.0F;
        float textRight = l.searchX + l.searchW - 8.0F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(l.barY), Math.round(textRight), Math.round(l.barY + SEARCH_H));
        try {
            float cy = l.barY + SEARCH_H * 0.5F;
            if (search.isEmpty()) {
                MenuTheme.drawLeftText(g, "Поиск", textLeft, cy, FONT_SIZE,
                        MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                float tw = MenuTheme.textWidth(search, FONT_SIZE);
                float availW = Math.max(0.0F, textRight - textLeft - 2.0F);
                float scroll = Math.max(0.0F, tw - availW);
                MenuTheme.drawLeftText(g, search, textLeft - scroll, cy, FONT_SIZE,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            }
            if (searchFocused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                float tw = MenuTheme.textWidth(search, FONT_SIZE);
                float availW = Math.max(0.0F, textRight - textLeft - 2.0F);
                float cx = textLeft + Math.min(tw, availW) + 0.8F;
                Render2DUtils.drawRoundedRect(g, cx, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        boolean overFolder = MenuTheme.hit(mx, my, l.folderX, l.barY, BTN_FOLDER_W, BTN_H);
        folderHover = AppleGlass.lerp(folderHover, overFolder ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawButton(g, l.folderX, l.barY, BTN_FOLDER_W, BTN_H, MenuTheme.RADIUS_SMALL,
                "Папка", Fonts.ICONS2, MenuIcons.FOLDER, folderHover, false, false, true, true, ease);

        boolean overRefresh = MenuTheme.hit(mx, my, l.refreshX, l.barY, BTN_REFRESH_W, BTN_H);
        refreshHover = AppleGlass.lerp(refreshHover, overRefresh ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawButton(g, l.refreshX, l.barY, BTN_REFRESH_W, BTN_H, MenuTheme.RADIUS_SMALL,
                "", Fonts.ICONS2, MenuIcons.REFRESH, refreshHover, false, false, true, ease);

        boolean overApply = MenuTheme.hit(mx, my, l.applyX, l.barY, BTN_APPLY_W, BTN_H);
        applyHover = AppleGlass.lerp(applyHover, (overApply && dirty) ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawPrimaryButton(g, l.applyX, l.barY, BTN_APPLY_W, BTN_H,
                MenuTheme.RADIUS_SMALL, "Применить", dirtyProgress, applyHover, ease);

        renderColumnHeader(g, l.availX, l.headerY, l.colW, "Доступные", available.size(), ease);
        renderColumnHeader(g, l.selX, l.headerY, l.colW, "Активные", selected.size(), ease);

        float contentAvail = listContentHeight(available.size());
        float maxAvail = Math.max(0.0F, contentAvail - l.listH);
        availScrollTarget = Math.clamp(availScrollTarget, 0.0F, maxAvail);
        availScroll = AppleGlass.lerp(availScroll, availScrollTarget, 16.0F, dt);

        float contentSel = listContentHeight(selected.size());
        float maxSel = Math.max(0.0F, contentSel - l.listH);
        selScrollTarget = Math.clamp(selScrollTarget, 0.0F, maxSel);
        selScroll = AppleGlass.lerp(selScroll, selScrollTarget, 16.0F, dt);

        renderList(g, l.availX, l.listY, l.colW, l.listH, available, false,
                availScroll, maxAvail, contentAvail, mx, my, dt, ease, sync);
        renderList(g, l.selX, l.listY, l.colW, l.listH, selected, true,
                selScroll, maxSel, contentSel, mx, my, dt, ease, sync);
    }

    private static void renderColumnHeader(GuiGraphicsExtractor g, float x, float y, float w,
                                           String title, int count, float ease) {
        float cy = y + COL_HEADER_H * 0.5F;
        MenuTheme.drawLeftText(g, title, x + 2.0F, cy, FONT_SIZE, MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease));
        MenuTheme.drawRightText(g, String.valueOf(count), x + w - 2.0F, cy, META_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
    }

    private void renderList(GuiGraphicsExtractor g, float x, float y, float w, float h,
                            List<PackSelectionModel.Entry> items, boolean isSelectedList,
                            float scroll, float maxScroll, float contentH,
                            float mx, float my, float dt, float ease, Color sync) {
        Render2DUtils.drawRoundedRect(g, x, y, w, h, LIST_RADIUS, MenuTheme.SURFACE_LIST.multiplyAlpha(ease));

        float scrollReserve = maxScroll > 1.0F ? 6.0F : 0.0F;
        float rowW = w - LIST_PAD * 2.0F - scrollReserve;
        boolean overList = MenuTheme.hit(mx, my, x, y, w, h);

        DisplayBatcher.flush();
        g.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
        try {
            if (items.isEmpty()) {
                MenuTheme.drawCenteredText(g, isSelectedList ? "Нет активных" : "Нет доступных",
                        x + w * 0.5F, y + h * 0.5F, FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                for (int i = 0; i < items.size(); i++) {
                    PackSelectionModel.Entry entry = items.get(i);
                    float rx = x + LIST_PAD;
                    float ry = y + LIST_PAD + i * (ROW_H + ROW_GAP) - scroll;
                    if (ry + ROW_H < y - 4.0F || ry > y + h + 4.0F) {
                        continue;
                    }

                    String key = (isSelectedList ? "s:" : "a:") + entry.getId();
                    boolean overRow = overList && MenuTheme.hit(mx, my, rx, ry, rowW, ROW_H);
                    float hover = AppleGlass.lerp(rowHover.getOrDefault(key, 0.0F), overRow ? 1.0F : 0.0F, 16.0F, dt);
                    rowHover.put(key, hover);

                    Color bg = ROW_IDLE_BG.lerp(MenuTheme.SURFACE_CONTROL, hover);
                    Render2DUtils.drawRoundedRect(g, rx, ry, rowW, ROW_H,
                            MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

                    float iconX = rx + 6.0F;
                    float iconY = ry + (ROW_H - ICON_SIZE) * 0.5F;
                    Identifier tex = entry.getIconTexture();
                    Image.of(tex != null ? tex : UNKNOWN_PACK, iconX, iconY, ICON_SIZE, ICON_SIZE)
                            .radius(4.0F)
                            .smooth(false)
                            .alpha(ease)
                            .render(g);

                    float btnRight = rx + rowW - 6.0F;
                    float btnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;
                    float reservedRight = 6.0F;
                    float idleIconAlpha = 0.45F + 0.55F * hover;

                    if (isSelectedList) {
                        boolean canUnselect = entry.canUnselect();
                        boolean canUp = entry.canMoveUp();
                        boolean canDown = entry.canMoveDown();

                        if (canUnselect) {
                            float bx = btnRight - ACT_BTN_SIZE;
                            drawIconAct(g, key + ":x", bx, btnY, MenuIcons.CROSS, true,
                                    overRow && MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE),
                                    idleIconAlpha, dt, ease);
                            btnRight = bx - ACT_GAP;
                            reservedRight += ACT_BTN_SIZE + ACT_GAP;
                        }
                        if (canDown) {
                            float bx = btnRight - ACT_BTN_SIZE;
                            drawIconAct(g, key + ":d", bx, btnY, MenuIcons.CHEVRON_DOWN, false,
                                    overRow && MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE),
                                    idleIconAlpha, dt, ease);
                            btnRight = bx - ACT_GAP;
                            reservedRight += ACT_BTN_SIZE + ACT_GAP;
                        }
                        if (canUp) {
                            float bx = btnRight - ACT_BTN_SIZE;
                            drawIconAct(g, key + ":u", bx, btnY, MenuIcons.CHEVRON_UP, false,
                                    overRow && MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE),
                                    idleIconAlpha, dt, ease);
                            reservedRight += ACT_BTN_SIZE + ACT_GAP;
                        }
                    } else if (entry.canSelect()) {
                        float bx = btnRight - ACT_BTN_SIZE;
                        drawIconAct(g, key + ":add", bx, btnY, MenuIcons.ARROW_RIGHT, false,
                                overRow && MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE),
                                idleIconAlpha, dt, ease);
                        reservedRight += ACT_BTN_SIZE + ACT_GAP;
                    }

                    float textX = iconX + ICON_SIZE + MenuTheme.SPACE_2;
                    float maxTextW = Math.max(20.0F, rowW - (textX - rx) - reservedRight - 4.0F);
                    boolean compatible = entry.getCompatibility() == PackCompatibility.COMPATIBLE;
                    String rawTitle = MenuTheme.sanitizeForMsdf(entry.getTitle().getString());
                    String rawDesc = MenuTheme.sanitizeForMsdf(entry.getDescription().getString().replace('\n', ' '));
                    if (!compatible) {
                        String compatLabel = entry.getCompatibility() == PackCompatibility.TOO_OLD ? "Старый формат" : "Новый формат";
                        rawDesc = rawDesc.isEmpty() ? compatLabel : compatLabel;
                    }
                    String title = MenuTheme.trimWithDots(rawTitle, FONT_SIZE, maxTextW);
                    String desc = MenuTheme.trimWithDots(rawDesc, META_SIZE, maxTextW);

                    Color titleColor = MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, hover);
                    Color descColor = compatible ? MenuTheme.TEXT_MUTED : WARN_COLOR.lerp(MenuTheme.TEXT_MUTED, 0.2F);
                    MenuTheme.drawLeftText(g, title, textX, ry + ROW_H * 0.5F - 4.5F, FONT_SIZE,
                            titleColor.multiplyAlpha(ease));
                    MenuTheme.drawLeftText(g, desc, textX, ry + ROW_H * 0.5F + 5.0F, META_SIZE,
                            descColor.multiplyAlpha(ease));
                }
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }

        if (maxScroll > 1.0F) {
            float trackH = h - 8.0F;
            float thumbH = Math.max(14.0F, trackH * (h / contentH));
            float thumbY = y + 4.0F + (scroll / maxScroll) * (trackH - thumbH);
            Render2DUtils.drawRoundedRect(g, x + w - 4.0F, thumbY, 2.0F, thumbH, 1.0F,
                    GuiTheme.SCROLLBAR_COLOR.multiplyAlpha(ease));
        }
    }

    private void drawIconAct(GuiGraphicsExtractor g, String key, float x, float y, String icon,
                             boolean danger, boolean over, float idleAlpha, float dt, float ease) {
        float hover = AppleGlass.lerp(actHover.getOrDefault(key, 0.0F), over ? 1.0F : 0.0F, 16.0F, dt);
        actHover.put(key, hover);
        if (hover > 0.01F) {
            Color bg = danger ? MenuTheme.DANGER.withAlpha(38) : MenuTheme.SURFACE_CONTROL_HOVER;
            Render2DUtils.drawRoundedRect(g, x, y, ACT_BTN_SIZE, ACT_BTN_SIZE, 4.0F,
                    bg.multiplyAlpha(hover * ease));
        }
        Color iconColor = danger
                ? MenuTheme.TEXT_MUTED.lerp(Color.rgb(245, 168, 172), hover)
                : MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, hover);
        float a = ease * (idleAlpha + (1.0F - idleAlpha) * hover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, icon,
                x + ACT_BTN_SIZE * 0.5F, y + ACT_BTN_SIZE * 0.5F, 7.2F, iconColor.multiplyAlpha(a));
    }

    public boolean mouseClicked(double mx, double my, int button, float x, float y, float w, float h) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        float fmx = (float) mx;
        float fmy = (float) my;
        Layout l = computeLayout(x, y, w, h);

        boolean nextFocus = MenuTheme.hit(fmx, fmy, l.searchX, l.barY, l.searchW, SEARCH_H);
        searchFocused = nextFocus;
        if (nextFocus) {
            cursorTimer = 0.0F;
            return true;
        }

        if (MenuTheme.hit(fmx, fmy, l.folderX, l.barY, BTN_FOLDER_W, BTN_H)) {
            openPackFolder();
            return true;
        }
        if (MenuTheme.hit(fmx, fmy, l.refreshX, l.barY, BTN_REFRESH_W, BTN_H)) {
            refresh();
            return true;
        }
        if (MenuTheme.hit(fmx, fmy, l.applyX, l.barY, BTN_APPLY_W, BTN_H)) {
            applyChanges();
            return true;
        }

        if (clickList(fmx, fmy, l.availX, l.listY, l.colW, l.listH, available, false, availScroll)) {
            return true;
        }
        return clickList(fmx, fmy, l.selX, l.listY, l.colW, l.listH, selected, true, selScroll);
    }

    private boolean clickList(float mx, float my, float x, float y, float w, float h,
                              List<PackSelectionModel.Entry> items, boolean isSelectedList, float scroll) {
        if (!MenuTheme.hit(mx, my, x, y, w, h)) {
            return false;
        }
        float contentH = listContentHeight(items.size());
        float maxScroll = Math.max(0.0F, contentH - h);
        float scrollReserve = maxScroll > 1.0F ? 6.0F : 0.0F;
        float rowW = w - LIST_PAD * 2.0F - scrollReserve;

        for (int i = 0; i < items.size(); i++) {
            PackSelectionModel.Entry entry = items.get(i);
            float rx = x + LIST_PAD;
            float ry = y + LIST_PAD + i * (ROW_H + ROW_GAP) - scroll;
            if (!MenuTheme.hit(mx, my, rx, ry, rowW, ROW_H)) {
                continue;
            }
            float btnRight = rx + rowW - 6.0F;
            float btnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;

            if (isSelectedList) {
                if (entry.canUnselect()) {
                    float bx = btnRight - ACT_BTN_SIZE;
                    if (MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                        entry.unselect();
                        dirty = true;
                        return true;
                    }
                    btnRight = bx - ACT_GAP;
                }
                if (entry.canMoveDown()) {
                    float bx = btnRight - ACT_BTN_SIZE;
                    if (MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                        entry.moveDown();
                        dirty = true;
                        return true;
                    }
                    btnRight = bx - ACT_GAP;
                }
                if (entry.canMoveUp()) {
                    float bx = btnRight - ACT_BTN_SIZE;
                    if (MenuTheme.hit(mx, my, bx, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                        entry.moveUp();
                        dirty = true;
                        return true;
                    }
                }
            } else if (entry.canSelect()) {
                entry.select();
                dirty = true;
                return true;
            }
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mx, double my, double scrollY, float x, float y, float w, float h) {
        Layout l = computeLayout(x, y, w, h);
        float fmx = (float) mx;
        float fmy = (float) my;
        if (MenuTheme.hit(fmx, fmy, l.availX, l.listY, l.colW, l.listH)) {
            availScrollTarget -= (float) scrollY * 28.0F;
            return true;
        }
        if (MenuTheme.hit(fmx, fmy, l.selX, l.listY, l.colW, l.listH)) {
            selScrollTarget -= (float) scrollY * 28.0F;
            return true;
        }
        return false;
    }

    public boolean charTyped(CharacterEvent event) {
        if (!searchFocused) {
            return false;
        }
        String s = event.codepointAsString();
        if (!s.isEmpty() && search.length() < 40) {
            char c = s.charAt(0);
            if (c >= 32) {
                search += c;
                availScrollTarget = 0.0F;
                selScrollTarget = 0.0F;
                rebuildLists();
                cursorTimer = 0.0F;
                return true;
            }
        }
        return false;
    }

    public boolean keyPressed(KeyEvent event) {
        if (!searchFocused) {
            if (event.key() == InputConstants.KEY_RETURN && dirty) {
                applyChanges();
                return true;
            }
            return false;
        }
        if (event.key() == InputConstants.KEY_BACKSPACE) {
            if (!search.isEmpty()) {
                search = search.substring(0, search.length() - 1);
                availScrollTarget = 0.0F;
                selScrollTarget = 0.0F;
                rebuildLists();
            }
            cursorTimer = 0.0F;
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            searchFocused = false;
            return true;
        }
        return true;
    }

    private static float listContentHeight(int count) {
        return count <= 0 ? 0.0F : count * (ROW_H + ROW_GAP) - ROW_GAP + LIST_PAD * 2.0F;
    }

    private Layout computeLayout(float x, float y, float w, float h) {
        float barY = y;
        float applyX = x + w - BTN_APPLY_W;
        float refreshX = applyX - MenuTheme.SPACE_1 - BTN_REFRESH_W;
        float folderX = refreshX - MenuTheme.SPACE_1 - BTN_FOLDER_W;
        float searchX = x;
        float searchW = Math.max(40.0F, folderX - MenuTheme.SPACE_1 - searchX);

        float headerY = barY + SEARCH_H + MenuTheme.SPACE_3;
        float listY = headerY + COL_HEADER_H + MenuTheme.SPACE_1;
        float listH = Math.max(40.0F, y + h - listY);
        float colW = (w - COL_GAP) * 0.5F;
        return new Layout(barY, searchX, searchW, folderX, refreshX, applyX,
                headerY, listY, listH, x, x + colW + COL_GAP, colW);
    }

    private record Layout(
            float barY, float searchX, float searchW, float folderX, float refreshX, float applyX,
            float headerY, float listY, float listH, float availX, float selX, float colW
    ) {
    }
}
