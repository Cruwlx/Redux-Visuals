package com.ion.redux.client.clickgui;

import com.ion.redux.client.ReduxClient;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.modules.display.AppleStyle;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class ClickGuiScreen extends Screen {
    private static final float DESIGN_MIN_WIDTH = 660.0F;
    private static final float OPEN_DURATION = 0.28F;
    private static final float CLOSE_DURATION = 0.22F;

    private static final Color DIM_OVERLAY = Color.rgba(6, 8, 14, 70);
    private static final Color DESC_TITLE = Color.rgb(255, 255, 255);
    private static final Color DESC_TEXT = Color.rgb(195, 202, 214);

    private @Nullable CsGuiWindow window;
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
            window = new CsGuiWindow();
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

        float bounceScale = closing ? easeInBackReverse(animProgress) : easeOutBack(animProgress);
        float renderScale = Math.max(0.001F, bounceScale);

        float scale = uiScale();
        float uiWidth = logicalWidth();
        float uiHeight = logicalHeight();
        float uiMouseX = (float) toUiCoord(mouseX, scale);
        float uiMouseY = (float) toUiCoord(mouseY, scale);

        float cx = uiWidth * 0.5F;
        float cy = uiHeight * 0.5F;
        float invBounce = 1.0F / renderScale;
        float scaledMouseX = cx + (uiMouseX - cx) * invBounce;
        float scaledMouseY = cy + (uiMouseY - cy) * invBounce;

        graphics.pose().pushMatrix();
        graphics.pose().scale(scale);
        DisplayBatcher.begin(graphics);
        try {
            Render2DUtils.drawRect(graphics, 0.0F, 0.0F, uiWidth, uiHeight,
                    DIM_OVERLAY.multiplyAlpha(animProgress));

            graphics.pose().translate(cx, cy);
            graphics.pose().scale(renderScale);
            graphics.pose().translate(-cx, -cy);

            Module hovered = null;
            if (window != null) {
                window.setSuppressHover(closing);
                window.render(graphics, scaledMouseX, scaledMouseY, dt);
                if (!closing) {
                    hovered = window.hoveredModule(scaledMouseX, scaledMouseY);
                }
            }

            if (hovered != null) {
                renderDescriptionBar(graphics, hovered, uiWidth, uiHeight);
            }
        } finally {
            DisplayBatcher.end();
            graphics.pose().popMatrix();
        }
    }

    private void renderDescriptionBar(GuiGraphicsExtractor graphics, Module module, float uiWidth, float uiHeight) {
        String title = module.name() + ": ";
        String description = module.description();
        float fontSize = 8.5F;
        float titleWidth = Render2DUtils.getTextWidth(Fonts.MEDIUM, title, fontSize);
        float descWidth = Render2DUtils.getTextWidth(Fonts.MEDIUM, description, fontSize);
        float barWidth = titleWidth + descWidth + 24.0F;
        float barHeight = 20.0F;
        float barX = (uiWidth - barWidth) * 0.5F;
        float barY = uiHeight - barHeight - 16.0F;

        if (GuiTheme.WINDOW_OPACITY > 0.01F) {
            if (AppleStyle.isNormal()) {
                Render2DUtils.blur(barX, barY, barWidth, barHeight)
                        .radius(7.0F)
                        .type(BlurType.KAWASE)
                        .strength(4)
                        .tint(GuiTheme.WINDOW_COLOR)
                        .alpha(GuiTheme.WINDOW_OPACITY)
                        .render(graphics);
            } else {
                AppleGlass.drawPill(graphics, barX, barY, barWidth, barHeight, 7.0F, GuiTheme.WINDOW_OPACITY, true);
            }
        }

        float textX = barX + 12.0F;
        float textY = barY + barHeight * 0.5F;
        Render2DUtils.text(Fonts.MEDIUM, title, textX, textY, fontSize)
                .align(TextAlign.LEFT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(DESC_TITLE)
                .render(graphics);
        Render2DUtils.text(Fonts.MEDIUM, description, textX + titleWidth, textY, fontSize)
                .align(TextAlign.LEFT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(DESC_TEXT)
                .render(graphics);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) {
            return true;
        }
        float scale = uiScale();
        double uiMouseX = toUiCoord(event.x(), scale);
        double uiMouseY = toUiCoord(event.y(), scale);
        if (window != null) {
            boolean prevFocus = window.isSearchFocused();
            boolean handled = window.mouseClicked(uiMouseX, uiMouseY, event.button());
            boolean nextFocus = window.isSearchFocused();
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
        if (closing) {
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
        if (closing) {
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
        return !closing && window != null && window.isSearchFocused();
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!closing && window != null && event.isAllowedChatCharacter()
                && window.handleCharTyped(event.codepointAsString())) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (window != null) {
            boolean prevFocus = window.isSearchFocused();
            if (window.handleKeyPressed(event.key())) {
                boolean nextFocus = window.isSearchFocused();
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
        Minecraft.getInstance().onTextInputFocusChange(this, false);
        ConfigManager.flush();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.65F;
        float c3 = c1 + 1.0F;
        float x = t - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static float easeInBackReverse(float t) {
        float progress = 1.0F - t;
        float c1 = 1.35F;
        float c3 = c1 + 1.0F;
        float eased = c3 * progress * progress * progress - c1 * progress * progress;
        return 1.0F - eased;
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

    private static double toUiCoord(double screenCoord, float scale) {
        return screenCoord / scale;
    }
}
