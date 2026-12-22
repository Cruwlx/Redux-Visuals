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
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.jspecify.annotations.Nullable;

/**
 * Full-screen minimalist Multiplayer server browser matching ReduxSettingsScreen
 * and rendered over the live MainMenuRenderer shader background.
 */
public final class ReduxMultiplayerScreen extends Screen {
    private enum Mode {
        LIST,
        ADD_EDIT,
        DIRECT
    }

    private static final Pattern FORMAT_CODES = Pattern.compile("\u00A7.");
    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float SIDEBAR_W = 148.0F;
    private static final float SIDEBAR_PAD_X = MenuTheme.SPACE_4;
    private static final float NAV_ROW_H = 20.0F;
    private static final float NAV_ROW_GAP = 2.0F;
    private static final float CONTENT_PAD_X = MenuTheme.SPACE_6;
    private static final float MAX_CONTENT_W = 500.0F;

    private static final float ROW_H = 38.0F;
    private static final float ROW_GAP = MenuTheme.SPACE_1;
    private static final float ICON_SIZE = 22.0F;
    private static final float ACT_BTN_SIZE = 22.0F;
    private static final float ACT_ICON_SIZE = 7.5F;
    private static final float ACT_GAP = MenuTheme.SPACE_1;
    private static final float ROW_PAD_X = MenuTheme.SPACE_2;
    private static final float INPUT_H = 24.0F;
    private static final float FONT_SIZE = 7.0F;
    private static final float META_SIZE = 5.5F;

    private static final Color SIDEBAR_BG = Color.rgba(0, 0, 0, 48);
    private static final Color HAIRLINE = Color.rgba(237, 237, 237, 16);
    private static final Color ROW_IDLE_BG = Color.rgba(255, 255, 255, 6);
    private static final Color ACTION_IDLE_BG = Color.rgba(255, 255, 255, 9);
    private static final Color WARN_COLOR = Color.rgb(232, 179, 86);
    private static final Color DANGER_ICON_HOVER = Color.rgb(245, 168, 172);

    private final @Nullable Screen parent;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final Map<String, FaviconTexture> iconTextures = new HashMap<>();
    private final Map<String, byte[]> lastIconBytes = new HashMap<>();
    private final Map<Integer, Float> rowHover = new HashMap<>();
    private final Map<String, Float> actHover = new HashMap<>();

    private @Nullable ServerList serverList;
    private Mode mode = Mode.LIST;
    private int selectedIndex = -1;
    private int editingIndex = -1;

    private String nameInput = "";
    private String addressInput = "";
    private int focusedField; // 0 = none, 1 = name, 2 = address
    private float focusName;
    private float focusAddr;
    private float cursorTimer;

    private float backHover;
    private float addNavHover;
    private float directNavHover;
    private float refreshNavHover;
    private float joinBtnHover;
    private float cancelBtnHover;
    private float submitBtnHover;

    private float scrollTarget;
    private float scrollCurrent;
    private float openProgress;
    private float contentProgress;
    private long lastFrameNanos;
    private long lastClickTime;
    private int lastClickIndex = -1;

    public ReduxMultiplayerScreen(@Nullable Screen parent) {
        super(Component.literal("Серверы"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        contentProgress = 0.0F;
        mode = Mode.LIST;
        focusedField = 0;
        Minecraft mc = Minecraft.getInstance();
        mc.onTextInputFocusChange(this, false);
        if (serverList == null) {
            serverList = new ServerList(mc);
            serverList.load();
            pingAll();
        }
    }

    @Override
    public void tick() {
        super.tick();
        pinger.tick();
    }

    @Override
    public void removed() {
        pinger.removeAll();
        clearIcons();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        super.removed();
    }

    @Override
    public void onClose() {
        pinger.removeAll();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean capturesInput() {
        return mode != Mode.LIST && focusedField != 0;
    }

    private void clearIcons() {
        for (FaviconTexture tex : iconTextures.values()) {
            tex.close();
        }
        iconTextures.clear();
        lastIconBytes.clear();
    }

    private void pingAll() {
        if (serverList == null) {
            return;
        }
        pinger.removeAll();
        boolean nativeTransport = Minecraft.getInstance().options.useNativeTransport();
        for (int i = 0; i < serverList.size(); i++) {
            ServerData data = serverList.get(i);
            data.setState(ServerData.State.PINGING);
            data.motd = Component.literal("Подключение...");
            data.players = null;
            data.ping = -1L;
            try {
                pinger.pingServer(
                        data,
                        () -> {
                        },
                        () -> data.setState(data.state() == ServerData.State.SUCCESSFUL
                                ? ServerData.State.SUCCESSFUL : ServerData.State.UNREACHABLE),
                        EventLoopGroupHolder.remote(nativeTransport)
                );
            } catch (UnknownHostException e) {
                data.setState(ServerData.State.UNREACHABLE);
                data.motd = Component.literal("Не удалось найти хост");
            } catch (RuntimeException e) {
                data.setState(ServerData.State.UNREACHABLE);
                data.motd = Component.literal("Ошибка подключения");
            }
        }
    }

    private void switchMode(Mode next) {
        mode = next;
        contentProgress = 0.0F;
        if (next == Mode.LIST) {
            focusedField = 0;
        }
        Minecraft.getInstance().onTextInputFocusChange(this, capturesInput());
    }

    private void openAddForm() {
        editingIndex = -1;
        nameInput = "Сервер Minecraft";
        addressInput = "";
        focusedField = 2;
        cursorTimer = 0.0F;
        switchMode(Mode.ADD_EDIT);
    }

    private void openEditForm(int index) {
        if (serverList == null || index < 0 || index >= serverList.size()) {
            return;
        }
        ServerData data = serverList.get(index);
        editingIndex = index;
        nameInput = data.name != null ? data.name : "";
        addressInput = data.ip != null ? data.ip : "";
        focusedField = 2;
        cursorTimer = 0.0F;
        switchMode(Mode.ADD_EDIT);
    }

    private void openDirectForm() {
        addressInput = "";
        focusedField = 2;
        cursorTimer = 0.0F;
        switchMode(Mode.DIRECT);
    }

    private void connectTo(ServerData data) {
        if (data == null || data.ip == null || data.ip.isBlank()) {
            return;
        }
        pinger.removeAll();
        Minecraft mc = Minecraft.getInstance();
        ServerAddress addr = ServerAddress.parseString(data.ip.trim());
        ConnectScreen.startConnecting(this, mc, addr, data, false, null);
    }

    private void submitForm() {
        String ip = addressInput.trim();
        if (ip.isEmpty() || !ServerAddress.isValidAddress(ip)) {
            return;
        }
        if (mode == Mode.DIRECT) {
            connectTo(new ServerData("Сервер", ip, ServerData.Type.OTHER));
            return;
        }
        if (serverList == null) {
            return;
        }
        String name = nameInput.trim().isEmpty() ? ip : nameInput.trim();
        if (editingIndex >= 0 && editingIndex < serverList.size()) {
            ServerData existing = serverList.get(editingIndex);
            existing.name = name;
            existing.ip = ip;
        } else {
            ServerData created = new ServerData(name, ip, ServerData.Type.OTHER);
            serverList.add(created, false);
            selectedIndex = serverList.size() - 1;
        }
        serverList.save();
        switchMode(Mode.LIST);
        pingAll();
    }

    private @Nullable FaviconTexture resolveIcon(ServerData data) {
        byte[] bytes = data.getIconBytes();
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String key = data.ip != null ? data.ip : data.name;
        byte[] prev = lastIconBytes.get(key);
        FaviconTexture existing = iconTextures.get(key);
        if (existing != null && Arrays.equals(prev, bytes)) {
            return existing;
        }
        try {
            NativeImage img = NativeImage.read(bytes);
            if (existing == null) {
                existing = FaviconTexture.forServer(Minecraft.getInstance().getTextureManager(), key);
                iconTextures.put(key, existing);
            }
            existing.upload(img);
            lastIconBytes.put(key, bytes.clone());
            return existing;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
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
            float rise = (1.0F - contentEase) * 6.0F;
            float contentY = MenuTheme.SPACE_6 + rise;
            float contentH = Math.max(80.0F, uiH - MenuTheme.SPACE_6 * 2.0F);

            if (mode == Mode.LIST) {
                renderServerList(graphics, areaX, contentY, contentW, contentH,
                        mx, my, dt, ease * contentEase, sync);
            } else {
                renderForm(graphics, areaX, contentY, Math.min(contentW, 340.0F),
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
        Render2DUtils.drawRect(g, SIDEBAR_W - 0.5F, 0.0F, 0.5F, uiH, HAIRLINE.multiplyAlpha(ease));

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

        String title = switch (mode) {
            case LIST -> "Серверы";
            case ADD_EDIT -> editingIndex >= 0 ? "Изменить" : "Новый сервер";
            case DIRECT -> "Подключение";
        };
        MenuTheme.drawLeftText(g, title, x, y + 9.0F, 13.0F, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
        y += 18.0F + MenuTheme.SPACE_4;

        MenuTheme.drawLeftText(g, "Действия", x + 2.0F, y + 4.0F, META_SIZE,
                MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        y += 8.0F + MenuTheme.SPACE_1;

        boolean overAdd = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
        addNavHover = AppleGlass.lerp(addNavHover, overAdd ? 1.0F : 0.0F, 16.0F, dt);
        drawNavItem(g, x, y, rowW, "Добавить", MenuIcons.PLUS_CIRCLE,
                mode == Mode.ADD_EDIT, addNavHover, sync, ease);
        y += NAV_ROW_H + NAV_ROW_GAP;

        boolean overDirect = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
        directNavHover = AppleGlass.lerp(directNavHover, overDirect ? 1.0F : 0.0F, 16.0F, dt);
        drawNavItem(g, x, y, rowW, "Прямое", MenuIcons.ARROW_RIGHT,
                mode == Mode.DIRECT, directNavHover, sync, ease);
        y += NAV_ROW_H + NAV_ROW_GAP;

        boolean overRef = MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H);
        refreshNavHover = AppleGlass.lerp(refreshNavHover, overRef ? 1.0F : 0.0F, 16.0F, dt);
        drawNavItem(g, x, y, rowW, "Обновить", MenuIcons.REFRESH,
                false, refreshNavHover, sync, ease);
    }

    private static void drawNavItem(GuiGraphicsExtractor g, float x, float y, float w,
                                    String label, String icon, boolean active, float hover,
                                    Color sync, float ease) {
        float bgAlpha = Math.max(hover * 0.65F, active ? 1.0F : 0.0F);
        if (bgAlpha > 0.01F) {
            Color fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, active ? 0.0F : hover);
            Render2DUtils.drawRoundedRect(g, x, y, w, NAV_ROW_H,
                    MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(bgAlpha * ease));
        }
        float cy = y + NAV_ROW_H * 0.5F;
        Color iconColor = active ? sync : MenuTheme.TEXT_MUTED.lerp(MenuTheme.TEXT_PRIMARY, hover);
        Color textColor = active ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_SECONDARY.lerp(MenuTheme.TEXT_PRIMARY, hover);
        GuiIcons.drawIcon(g, Fonts.ICONS2, icon, x + 10.0F, cy, 8.0F, iconColor.multiplyAlpha(ease));
        MenuTheme.drawLeftText(g, label, x + 21.0F, cy, FONT_SIZE, textColor.multiplyAlpha(ease));
    }

    private void renderServerList(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                  float mx, float my, float dt, float ease, Color sync) {
        int count = serverList != null ? serverList.size() : 0;
        boolean hasSelection = selectedIndex >= 0 && selectedIndex < count;
        float joinW = 68.0F;
        float barH = 24.0F;
        boolean overJoin = hasSelection && MenuTheme.hit(mx, my, x + w - joinW, y, joinW, barH);
        joinBtnHover = AppleGlass.lerp(joinBtnHover, overJoin ? 1.0F : 0.0F, 16.0F, dt);

        MenuTheme.drawLeftText(g, "Список серверов", x + 2.0F, y + barH * 0.5F, FONT_SIZE,
                MenuTheme.TEXT_SECONDARY.multiplyAlpha(ease));
        MenuTheme.drawPrimaryButton(g, x + w - joinW, y, joinW, barH, MenuTheme.RADIUS_SMALL,
                "Войти", hasSelection ? 1.0F : 0.0F, joinBtnHover, ease);

        float listY = y + barH + MenuTheme.SPACE_3;
        float listH = Math.max(40.0F, h - barH - MenuTheme.SPACE_3);

        float contentH = count == 0 ? 0.0F : count * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentH - listH);
        scrollTarget = Math.clamp(scrollTarget, 0.0F, maxScroll);
        scrollCurrent = AppleGlass.lerp(scrollCurrent, scrollTarget, 16.0F, dt);

        float rowW = w - (maxScroll > 1.0F ? 8.0F : 0.0F);
        boolean overList = MenuTheme.hit(mx, my, x, listY, w, listH);

        DisplayBatcher.flush();
        g.enableScissor(Math.round(x - 4.0F), Math.round(listY - 4.0F),
                Math.round(x + w + 4.0F), Math.round(listY + listH + 8.0F));
        try {
            if (count == 0) {
                MenuTheme.drawLeftText(g, "Список серверов пуст",
                        x + 2.0F, listY + 12.0F, FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                for (int i = 0; i < count; i++) {
                    ServerData data = serverList.get(i);
                    float rx = x;
                    float ry = listY + i * (ROW_H + ROW_GAP) - scrollCurrent;
                    if (ry + ROW_H < listY - 4.0F || ry > listY + listH + 4.0F) {
                        continue;
                    }
                    int staggerIdx = Math.min(i, 6);
                    float rowP = Math.clamp((contentProgress - staggerIdx * 0.055F) / 0.67F, 0.0F, 1.0F);
                    float rowEase = AppleGlass.easeOutCubic(rowP);
                    float rowAlpha = ease * rowEase;
                    float rowRise = (1.0F - rowEase) * 5.0F;
                    float drawY = ry + rowRise;

                    boolean selected = i == selectedIndex;
                    boolean overRow = overList && MenuTheme.hit(mx, my, rx, ry, rowW, ROW_H);
                    float hover = AppleGlass.lerp(rowHover.getOrDefault(i, 0.0F), overRow ? 1.0F : 0.0F, 16.0F, dt);
                    rowHover.put(i, hover);

                    Color bg = selected
                            ? sync.withAlpha(22).lerp(sync.withAlpha(34), hover)
                            : ROW_IDLE_BG.lerp(MenuTheme.SURFACE_CONTROL, hover);
                    Render2DUtils.drawRoundedRect(g, rx, drawY, rowW, ROW_H,
                            MenuTheme.RADIUS_BUTTON, bg.multiplyAlpha(rowAlpha));

                    float iconX = rx + ROW_PAD_X;
                    float iconY = drawY + (ROW_H - ICON_SIZE) * 0.5F;
                    FaviconTexture tex = resolveIcon(data);
                    if (tex != null) {
                        Image.of(tex.textureLocation(), iconX, iconY, ICON_SIZE, ICON_SIZE)
                                .radius(4.0F)
                                .smooth(false)
                                .alpha(rowAlpha)
                                .render(g);
                    } else {
                        Render2DUtils.drawRoundedRect(g, iconX, iconY, ICON_SIZE, ICON_SIZE, 4.0F,
                                MenuTheme.SURFACE_CONTROL.multiplyAlpha(rowAlpha));
                        GuiIcons.drawIcon(g, Fonts.ICONS2, MenuIcons.SERVER,
                                iconX + ICON_SIZE * 0.5F, iconY + ICON_SIZE * 0.5F, 8.5F,
                                MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));
                    }

                    float btnY = drawY + (ROW_H - ACT_BTN_SIZE) * 0.5F;
                    float hitBtnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;
                    float delX = rx + rowW - ROW_PAD_X - ACT_BTN_SIZE;
                    float editX = delX - ACT_GAP - ACT_BTN_SIZE;
                    float downX = editX - ACT_GAP - ACT_BTN_SIZE;
                    float upX = downX - ACT_GAP - ACT_BTN_SIZE;

                    drawRowAct(g, i + ":u", upX, btnY, MenuIcons.CHEVRON_UP, false, i > 0,
                            overRow && MenuTheme.hit(mx, my, upX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);
                    drawRowAct(g, i + ":d", downX, btnY, MenuIcons.CHEVRON_DOWN, false, i < count - 1,
                            overRow && MenuTheme.hit(mx, my, downX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);
                    drawRowAct(g, i + ":e", editX, btnY, MenuIcons.EDIT, false, true,
                            overRow && MenuTheme.hit(mx, my, editX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);
                    drawRowAct(g, i + ":x", delX, btnY, MenuIcons.TRASH, true, true,
                            overRow && MenuTheme.hit(mx, my, delX, hitBtnY, ACT_BTN_SIZE, ACT_BTN_SIZE), dt, rowAlpha);

                    float rightMetaX = upX - MenuTheme.SPACE_2;
                    boolean hasMeta = false;
                    if (data.state() == ServerData.State.SUCCESSFUL && data.players != null) {
                        String onlineStr = data.players.online() + "/" + data.players.max();
                        MenuTheme.drawRightText(g, onlineStr, rightMetaX, drawY + ROW_H * 0.5F - 4.5F,
                                6.0F, MenuTheme.TEXT_SECONDARY.multiplyAlpha(rowAlpha));
                        hasMeta = true;
                    }
                    if (data.state() == ServerData.State.SUCCESSFUL && data.ping >= 0L) {
                        Color pingColor = data.ping < 80 ? MenuTheme.SUCCESS
                                : (data.ping < 180 ? WARN_COLOR : MenuTheme.DANGER);
                        MenuTheme.drawRightText(g, data.ping + " мс", rightMetaX, drawY + ROW_H * 0.5F + 5.0F,
                                META_SIZE, pingColor.multiplyAlpha(rowAlpha));
                        hasMeta = true;
                    } else if (data.state() == ServerData.State.UNREACHABLE) {
                        MenuTheme.drawRightText(g, "Офлайн", rightMetaX, drawY + ROW_H * 0.5F,
                                META_SIZE, MenuTheme.TEXT_DISABLED.multiplyAlpha(rowAlpha));
                        hasMeta = true;
                    } else if (data.state() == ServerData.State.PINGING) {
                        MenuTheme.drawRightText(g, "...", rightMetaX, drawY + ROW_H * 0.5F,
                                META_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(rowAlpha));
                        hasMeta = true;
                    }

                    float textX = iconX + ICON_SIZE + MenuTheme.SPACE_2;
                    float textLimit = hasMeta ? rightMetaX - 44.0F : rightMetaX - 4.0F;
                    float maxTextW = Math.max(40.0F, textLimit - textX);
                    String rawName = MenuTheme.sanitizeForMsdf(data.name != null && !data.name.isBlank() ? data.name : data.ip);
                    String rawMotd = data.motd != null ? FORMAT_CODES.matcher(data.motd.getString()).replaceAll("") : data.ip;
                    rawMotd = MenuTheme.sanitizeForMsdf(rawMotd.replace('\n', ' ').trim());
                    if (rawMotd.isEmpty()) {
                        rawMotd = data.ip != null ? data.ip : "";
                    }

                    Color nameColor = (selected ? MenuTheme.TEXT_PRIMARY : MenuTheme.TEXT_SECONDARY)
                            .lerp(MenuTheme.TEXT_PRIMARY, hover);
                    MenuTheme.drawLeftText(g, MenuTheme.trimWithDots(rawName, FONT_SIZE, maxTextW),
                            textX, drawY + ROW_H * 0.5F - 4.5F, FONT_SIZE, nameColor.multiplyAlpha(rowAlpha));
                    MenuTheme.drawLeftText(g, MenuTheme.trimWithDots(rawMotd, META_SIZE, maxTextW),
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

    private void renderForm(GuiGraphicsExtractor g, float x, float y, float w,
                            float mx, float my, float dt, float ease, Color sync) {
        float cy = y;
        if (mode == Mode.ADD_EDIT) {
            MenuTheme.drawLeftText(g, "Название", x, cy + 5.0F, META_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            cy += 10.0F + MenuTheme.SPACE_1;
            focusName = AppleGlass.lerp(focusName, focusedField == 1 ? 1.0F : 0.0F, 14.0F, dt);
            drawInput(g, x, cy, w, nameInput, "Мой сервер", focusedField == 1, focusName, ease);
            cy += INPUT_H + MenuTheme.SPACE_3;
        }

        MenuTheme.drawLeftText(g, "Адрес сервера", x, cy + 5.0F, META_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
        cy += 10.0F + MenuTheme.SPACE_1;
        focusAddr = AppleGlass.lerp(focusAddr, focusedField == 2 ? 1.0F : 0.0F, 14.0F, dt);
        drawInput(g, x, cy, w, addressInput, "play.example.com", focusedField == 2, focusAddr, ease);
        cy += INPUT_H + MenuTheme.SPACE_4;

        boolean valid = !addressInput.trim().isEmpty() && ServerAddress.isValidAddress(addressInput.trim());
        float btnW = 84.0F;
        boolean overCancel = MenuTheme.hit(mx, my, x, cy, btnW, INPUT_H);
        cancelBtnHover = AppleGlass.lerp(cancelBtnHover, overCancel ? 1.0F : 0.0F, 16.0F, dt);
        MenuTheme.drawButton(g, x, cy, btnW, INPUT_H, MenuTheme.RADIUS_SMALL,
                "Отмена", null, null, cancelBtnHover, false, false, true, true, ease);

        float subX = x + btnW + MenuTheme.SPACE_2;
        boolean overSubmit = MenuTheme.hit(mx, my, subX, cy, btnW + 8.0F, INPUT_H);
        submitBtnHover = AppleGlass.lerp(submitBtnHover, (overSubmit && valid) ? 1.0F : 0.0F, 16.0F, dt);
        String submitLabel = mode == Mode.DIRECT ? "Подключиться" : "Сохранить";
        MenuTheme.drawPrimaryButton(g, subX, cy, btnW + 8.0F, INPUT_H, MenuTheme.RADIUS_SMALL,
                submitLabel, valid ? 1.0F : 0.0F, submitBtnHover, ease);
    }

    private void drawInput(GuiGraphicsExtractor g, float x, float y, float w,
                           String text, String placeholder, boolean focused, float focusAnim, float ease) {
        Color bg = MenuTheme.SURFACE_INPUT.lerp(MenuTheme.SURFACE_INPUT_FOCUS, focusAnim);
        Render2DUtils.drawRoundedRect(g, x, y, w, INPUT_H, MenuTheme.RADIUS_SMALL, bg.multiplyAlpha(ease));

        float textLeft = x + 10.0F;
        float textRight = x + w - 10.0F;
        float cy = y + INPUT_H * 0.5F;
        DisplayBatcher.flush();
        g.enableScissor(Math.round(textLeft), Math.round(y), Math.round(textRight), Math.round(y + INPUT_H));
        try {
            if (text.isEmpty()) {
                MenuTheme.drawLeftText(g, placeholder, textLeft, cy, FONT_SIZE, MenuTheme.TEXT_MUTED.multiplyAlpha(ease));
            } else {
                float tw = MenuTheme.textWidth(text, FONT_SIZE);
                float availW = Math.max(0.0F, textRight - textLeft - 2.0F);
                float scroll = Math.max(0.0F, tw - availW);
                MenuTheme.drawLeftText(g, text, textLeft - scroll, cy, FONT_SIZE, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));
            }
            if (focused && Math.sin(cursorTimer * 6.0F) > -0.1F) {
                float tw = MenuTheme.textWidth(text, FONT_SIZE);
                float availW = Math.max(0.0F, textRight - textLeft - 2.0F);
                float cx = textLeft + Math.min(tw, availW) + 0.8F;
                Render2DUtils.drawRoundedRect(g, cx, cy - 4.0F, 0.8F, 8.0F, 0.4F,
                        MenuTheme.TEXT_PRIMARY.multiplyAlpha(0.88F * ease));
            }
        } finally {
            DisplayBatcher.flush();
            g.disableScissor();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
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
                onClose();
                return true;
            }
            y += 18.0F + MenuTheme.SPACE_2 + 18.0F + MenuTheme.SPACE_4 + 8.0F + MenuTheme.SPACE_1;
            if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                openAddForm();
                return true;
            }
            y += NAV_ROW_H + NAV_ROW_GAP;
            if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                openDirectForm();
                return true;
            }
            y += NAV_ROW_H + NAV_ROW_GAP;
            if (MenuTheme.hit(mx, my, x, y, rowW, NAV_ROW_H)) {
                if (serverList != null) {
                    serverList.load();
                }
                pingAll();
                if (mode != Mode.LIST) {
                    switchMode(Mode.LIST);
                }
                return true;
            }
            return true;
        }

        float areaX = SIDEBAR_W + CONTENT_PAD_X;
        float availW = Math.max(140.0F, uiW - SIDEBAR_W - CONTENT_PAD_X * 2.0F);
        float contentW = Math.min(availW, MAX_CONTENT_W);
        float contentY = MenuTheme.SPACE_6;
        float contentH = Math.max(80.0F, uiH - MenuTheme.SPACE_6 * 2.0F);

        if (mode != Mode.LIST) {
            float fw = Math.min(contentW, 340.0F);
            float cy = contentY;
            focusedField = 0;
            if (mode == Mode.ADD_EDIT) {
                cy += 10.0F + MenuTheme.SPACE_1;
                if (MenuTheme.hit(mx, my, areaX, cy, fw, INPUT_H)) {
                    focusedField = 1;
                    cursorTimer = 0.0F;
                    Minecraft.getInstance().onTextInputFocusChange(this, true);
                    return true;
                }
                cy += INPUT_H + MenuTheme.SPACE_3;
            }
            cy += 10.0F + MenuTheme.SPACE_1;
            if (MenuTheme.hit(mx, my, areaX, cy, fw, INPUT_H)) {
                focusedField = 2;
                cursorTimer = 0.0F;
                Minecraft.getInstance().onTextInputFocusChange(this, true);
                return true;
            }
            cy += INPUT_H + MenuTheme.SPACE_4;
            Minecraft.getInstance().onTextInputFocusChange(this, false);

            float btnW = 84.0F;
            if (MenuTheme.hit(mx, my, areaX, cy, btnW, INPUT_H)) {
                switchMode(Mode.LIST);
                return true;
            }
            if (MenuTheme.hit(mx, my, areaX + btnW + MenuTheme.SPACE_2, cy, btnW + 8.0F, INPUT_H)) {
                submitForm();
                return true;
            }
            return true;
        }

        if (serverList == null) {
            return false;
        }
        int count = serverList.size();
        float joinW = 68.0F;
        if (selectedIndex >= 0 && selectedIndex < count
                && MenuTheme.hit(mx, my, areaX + contentW - joinW, contentY, joinW, 24.0F)) {
            connectTo(serverList.get(selectedIndex));
            return true;
        }

        float listY = contentY + 24.0F + MenuTheme.SPACE_3;
        float listH = Math.max(40.0F, contentH - 24.0F - MenuTheme.SPACE_3);
        if (!MenuTheme.hit(mx, my, areaX, listY, contentW, listH)) {
            return super.mouseClicked(event, doubleClick);
        }
        float contentHList = count == 0 ? 0.0F : count * (ROW_H + ROW_GAP) - ROW_GAP;
        float maxScroll = Math.max(0.0F, contentHList - listH);
        float rowW = contentW - (maxScroll > 1.0F ? 8.0F : 0.0F);

        for (int i = 0; i < count; i++) {
            float rx = areaX;
            float ry = listY + i * (ROW_H + ROW_GAP) - scrollCurrent;
            if (!MenuTheme.hit(mx, my, rx, ry, rowW, ROW_H)) {
                continue;
            }
            float btnY = ry + (ROW_H - ACT_BTN_SIZE) * 0.5F;
            float delX = rx + rowW - ROW_PAD_X - ACT_BTN_SIZE;
            float editX = delX - ACT_GAP - ACT_BTN_SIZE;
            float downX = editX - ACT_GAP - ACT_BTN_SIZE;
            float upX = downX - ACT_GAP - ACT_BTN_SIZE;

            if (MenuTheme.hit(mx, my, delX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                serverList.remove(serverList.get(i));
                serverList.save();
                if (selectedIndex >= serverList.size()) {
                    selectedIndex = serverList.size() - 1;
                }
                return true;
            }
            if (MenuTheme.hit(mx, my, editX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                openEditForm(i);
                return true;
            }
            if (i < count - 1 && MenuTheme.hit(mx, my, downX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                serverList.swap(i, i + 1);
                serverList.save();
                selectedIndex = i + 1;
                return true;
            }
            if (i > 0 && MenuTheme.hit(mx, my, upX, btnY, ACT_BTN_SIZE, ACT_BTN_SIZE)) {
                serverList.swap(i, i - 1);
                serverList.save();
                selectedIndex = i - 1;
                return true;
            }

            long now = System.currentTimeMillis();
            boolean isDouble = doubleClick || (lastClickIndex == i && now - lastClickTime < 350L);
            lastClickTime = now;
            lastClickIndex = i;
            selectedIndex = i;
            if (isDouble) {
                connectTo(serverList.get(i));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mode == Mode.LIST && mouseX / uiScale() > SIDEBAR_W) {
            scrollTarget -= (float) scrollY * 30.0F;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (mode != Mode.LIST && focusedField != 0) {
            String s = event.codepointAsString();
            if (!s.isEmpty() && s.charAt(0) >= 32) {
                if (focusedField == 1 && nameInput.length() < 48) {
                    nameInput += s.charAt(0);
                    cursorTimer = 0.0F;
                    return true;
                }
                if (focusedField == 2 && addressInput.length() < 128) {
                    addressInput += s.charAt(0);
                    cursorTimer = 0.0F;
                    return true;
                }
            }
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (mode != Mode.LIST) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                switchMode(Mode.LIST);
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN) {
                submitForm();
                return true;
            }
            if (event.key() == InputConstants.KEY_TAB && mode == Mode.ADD_EDIT) {
                focusedField = focusedField == 1 ? 2 : 1;
                cursorTimer = 0.0F;
                return true;
            }
            if (focusedField != 0 && event.key() == InputConstants.KEY_BACKSPACE) {
                if (focusedField == 1 && !nameInput.isEmpty()) {
                    nameInput = nameInput.substring(0, nameInput.length() - 1);
                } else if (focusedField == 2 && !addressInput.isEmpty()) {
                    addressInput = addressInput.substring(0, addressInput.length() - 1);
                }
                cursorTimer = 0.0F;
                return true;
            }
            if (focusedField == 2
                    && (InputConstants.isKeyDown(InputConstants.KEY_LCONTROL) || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL))
                    && event.key() == InputConstants.KEY_V) {
                try {
                    String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                    if (clip != null) {
                        addressInput = (addressInput + clip.trim());
                        if (addressInput.length() > 128) {
                            addressInput = addressInput.substring(0, 128);
                        }
                    }
                } catch (Exception ignored) {
                }
                cursorTimer = 0.0F;
                return true;
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (event.key() == InputConstants.KEY_RETURN && serverList != null
                && selectedIndex >= 0 && selectedIndex < serverList.size()) {
            connectTo(serverList.get(selectedIndex));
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
