package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Full-screen minimalist Resource Packs browser over the live MainMenu shader background.
 */
public final class ReduxResourcePacksScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 560.0F;
    private static final float MAX_CONTENT_W = 680.0F;
    private static final float EDGE_PAD = MenuTheme.SPACE_6;
    private static final float TOP_PAD = MenuTheme.SPACE_4;
    private static final float BACK_SIZE = 22.0F;

    private final @Nullable Screen parent;
    private final ResourcePackPane pane = new ResourcePackPane();

    private float openProgress;
    private float backHover;
    private long lastFrameNanos;

    public ReduxResourcePacksScreen(@Nullable Screen parent) {
        super(Component.literal("Ресурспаки"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        openProgress = 0.0F;
        Minecraft.getInstance().onTextInputFocusChange(this, false);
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
        return pane.capturesInput();
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        pane.onFilesDrop(paths);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;
        openProgress = Math.min(1.0F, openProgress + dt * 4.2F);
        float ease = AppleGlass.easeOutCubic(openProgress);

        GuiTheme.update(dt);

        float scale = uiScale();
        float uiW = logicalWidth();
        float uiH = logicalHeight();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        float slideY = (1.0F - ease) * 6.0F;

        Layout l = computeLayout(uiW, uiH, slideY);

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            boolean overBack = MenuTheme.hit(mx, my, l.contentX, l.headerY, BACK_SIZE, BACK_SIZE);
            backHover = AppleGlass.lerp(backHover, overBack ? 1.0F : 0.0F, 16.0F, dt);
            MenuTheme.drawButton(graphics, l.contentX, l.headerY, BACK_SIZE, BACK_SIZE,
                    MenuTheme.RADIUS_SMALL, "", Fonts.ICONS2, MenuIcons.ARROW_LEFT,
                    backHover, false, false, true, ease);

            float titleX = l.contentX + BACK_SIZE + MenuTheme.SPACE_2;
            MenuTheme.drawLeftText(graphics, "Ресурспаки", titleX, l.headerY + BACK_SIZE * 0.5F,
                    12.5F, MenuTheme.TEXT_PRIMARY.multiplyAlpha(ease));

            pane.render(graphics, l.contentX, l.paneY, l.contentW, l.paneH, mx, my, dt, ease);
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        float scale = uiScale();
        float mx = (float) (event.x() / scale);
        float my = (float) (event.y() / scale);
        Layout l = computeLayout(logicalWidth(), logicalHeight(), 0.0F);

        if (MenuTheme.hit(mx, my, l.contentX, l.headerY, BACK_SIZE, BACK_SIZE)) {
            onClose();
            return true;
        }
        boolean handled = pane.mouseClicked(mx, my, event.button(), l.contentX, l.paneY, l.contentW, l.paneH);
        Minecraft.getInstance().onTextInputFocusChange(this, pane.capturesInput());
        return handled || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float scale = uiScale();
        float mx = (float) (mouseX / scale);
        float my = (float) (mouseY / scale);
        Layout l = computeLayout(logicalWidth(), logicalHeight(), 0.0F);
        return pane.mouseScrolled(mx, my, scrollY, l.contentX, l.paneY, l.contentW, l.paneH)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return pane.charTyped(event) || super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean wasFocused = pane.capturesInput();
        if (pane.keyPressed(event)) {
            if (wasFocused && !pane.capturesInput()) {
                Minecraft.getInstance().onTextInputFocusChange(this, false);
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

    private Layout computeLayout(float uiW, float uiH, float slideY) {
        float contentW = Math.min(MAX_CONTENT_W, uiW - EDGE_PAD * 2.0F);
        float contentX = (uiW - contentW) * 0.5F;
        float headerY = TOP_PAD + slideY;
        float paneY = headerY + BACK_SIZE + MenuTheme.SPACE_4;
        float paneH = Math.max(80.0F, uiH - paneY - TOP_PAD);
        return new Layout(contentX, contentW, headerY, paneY, paneH);
    }

    private record Layout(float contentX, float contentW, float headerY, float paneY, float paneH) {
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
