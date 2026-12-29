package com.ion.redux.client.clickgui;

import com.ion.redux.client.ReduxClient;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class ClickGuiScreen extends Screen {
    private static final net.minecraft.resources.Identifier VIGNETTE =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("redux", "textures/design/vignette.png");
    private static final float DESIGN_MIN_WIDTH = 600.0F;
    private static final float OPEN_DURATION = 0.42F;
    private static final float CLOSE_DURATION = 0.36F;
    private static final Color DIM_OVERLAY = Color.rgba(6, 8, 14, 70);


    private @Nullable ColumnWindow window;
    private float animProgress;
    private boolean closing;
    private long lastFrameNanos;

    public ClickGuiScreen() {
        super(Component.literal("Redux ClickGUI"));
    }

    @Override
    protected void init() {
        lastFrameNanos = System.nanoTime();
        animProgress = 0.0F;
        closing = false;

        if (window == null) {
            window = new ColumnWindow();
        }
        window.onOpen();
        centerWindow();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        GuiSounds.open();
    }

    private void centerWindow() {
        if (window == null) {
            return;
        }
        float startX = (logicalWidth() - window.width()) * 0.5F;
        float startY = (logicalHeight() - window.height()) * 0.5F;
        window.setPosition(startX, startY);
    }

    public void requestClose() {
        if (!closing) {
            closing = true;
            GuiSounds.close();
        }
    }

    public void cancelClose() {
        if (closing) {
            closing = false;
            GuiSounds.open();
        }
    }

    public boolean isClosing() {
        return closing;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        if (closing) {
            animProgress = Math.max(0.0F, animProgress - dt / CLOSE_DURATION);
            if (animProgress <= 0.001F) {
                animProgress = 0.0F;
                Minecraft.getInstance().gui.setScreen(null);
                return;
            }
        } else {
            animProgress = Math.min(1.0F, animProgress + dt / OPEN_DURATION);
        }

        float scale = uiScale();
        float uiWidth = logicalWidth();
        float uiHeight = logicalHeight();
        float uiMouseX = (float) toUiCoord(mouseX, scale);
        float uiMouseY = (float) toUiCoord(mouseY, scale);

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            Color dim = (GuiTheme.isLight() ? Color.rgba(235, 238, 244, 52) : DIM_OVERLAY)
                    .multiplyAlpha(GuiTheme.windowOpacity());
            Render2DUtils.drawRoundedRect(graphics, 0, 0, uiWidth, uiHeight, 0,
                    dim.multiplyAlpha(animProgress));

            if (animProgress < 1) {
                float pulse = 4 * animProgress * (1 - animProgress);
                Render2DUtils.drawImage(graphics, VIGNETTE, 0, 0, uiWidth, uiHeight,
                        Color.BLACK.withAlpha(Math.round(180 * pulse)).argb());
            }

            if (window != null) {
                boolean ready = !closing && animProgress >= .94f;
                window.setSuppressHover(!ready);
                window.render(graphics, ready ? uiMouseX : -1000, ready ? uiMouseY : -1000, dt, animProgress, closing);
            }

        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing || animProgress < .8f) {
            return true;
        }
        float scale = uiScale();
        double uiMouseX = toUiCoord(event.x(), scale);
        double uiMouseY = toUiCoord(event.y(), scale);
        if (window != null) {
            boolean prevFocus = window.hasTextFocus();
            boolean handled = window.mouseClicked(uiMouseX, uiMouseY, event.button());
            boolean nextFocus = window.hasTextFocus();
            if (prevFocus != nextFocus) {
                Minecraft.getInstance().onTextInputFocusChange(this, nextFocus);
            }
            if (handled) {
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (closing || animProgress < .8f) {
            return true;
        }
        float scale = uiScale();
        double uiMouseX = toUiCoord(event.x(), scale);
        double uiMouseY = toUiCoord(event.y(), scale);
        if (window != null) {
            window.mouseDragged(uiMouseX, uiMouseY);
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (window != null) {
            window.mouseReleased();
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (closing || animProgress < .8f) {
            return true;
        }
        float scale = uiScale();
        double uiMouseX = toUiCoord(mouseX, scale);
        double uiMouseY = toUiCoord(mouseY, scale);
        if (window != null && window.mouseScrolled(uiMouseX, uiMouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean capturesInput() {
        return !closing && window != null && (window.hasTextFocus() || window.hasBindMenu());
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!closing && window != null && window.handleCharTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        return !closing && window != null && window.preeditUpdated(event) || super.preeditUpdated(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (window != null) {
            boolean prevFocus = window.hasTextFocus();
            if (window.handleKeyPressed(event)) {
                boolean nextFocus = window.hasTextFocus();
                if (prevFocus != nextFocus) {
                    Minecraft.getInstance().onTextInputFocusChange(this, nextFocus);
                }
                return true;
            }
        }
        if (ReduxClient.getClickGuiKey().matches(event) || event.key() == InputConstants.KEY_ESCAPE) {
            if (closing) {
                cancelClose();
            } else {
                requestClose();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        if (window != null) window.clearTextFocus();
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        ConfigManager.flush();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float uiScale() {
        Minecraft mc = Minecraft.getInstance();
        float baseScale = DisplayUtil.SCALE / (float) mc.getWindow().getGuiScale();
        float displayWidth = DisplayUtil.width();
        float fitScale = displayWidth < DESIGN_MIN_WIDTH ? displayWidth / DESIGN_MIN_WIDTH : 1.0F;
        return baseScale * Math.min(fitScale, DisplayUtil.height() / 400f);
    }

    private float logicalWidth() {
        return (float) Minecraft.getInstance().getWindow().getGuiScaledWidth() / uiScale();
    }

    private float logicalHeight() {
        return (float) Minecraft.getInstance().getWindow().getGuiScaledHeight() / uiScale();
    }

    private static double toUiCoord(double screenCoord, float scale) {
        return screenCoord / scale;
    }
}
