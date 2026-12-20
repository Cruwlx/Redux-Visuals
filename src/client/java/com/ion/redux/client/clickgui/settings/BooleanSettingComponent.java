package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class BooleanSettingComponent extends SettingComponent<BooleanSetting> {
    private static final float HEIGHT = 18.0F;
    private static final float PAD_X = 8.0F;
    private static final float BOX_SIZE = 10.0F;
    private static final float BOX_RADIUS = 3.0F;
    private static final float CHECK_ICON_SIZE = 6.2F;

    private static final Color LABEL_ACTIVE = Color.rgb(240, 244, 252);

    private float toggleProgress;
    private float hoverProgress;

    public BooleanSettingComponent(BooleanSetting setting) {
        super(setting);
        this.toggleProgress = setting.isEnabled() ? 1.0F : 0.0F;
    }

    @Override
    public float height() {
        return HEIGHT;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;

        boolean enabled = setting.isEnabled();
        float speed = Math.min(1.0F, dt * 14.0F);
        toggleProgress += ((enabled ? 1.0F : 0.0F) - toggleProgress) * speed;

        boolean hovered = isHovered(mouseX, mouseY);
        hoverProgress += ((hovered || enabled ? 1.0F : 0.0F) - hoverProgress) * speed;

        if (alpha <= 0.02F) {
            return;
        }

        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float labelY = y + HEIGHT * 0.5F;
        Color iconColor = GuiTheme.accentColor().multiplyAlpha(effectiveAlpha);
        Color labelColor = GuiTheme.SETTING_TEXT_COLOR.lerp(LABEL_ACTIVE, hoverProgress * 0.75F)
                .multiplyAlpha(effectiveAlpha);
        SettingUiHelper.renderHeaderLabel(
                graphics, Fonts.ICONS2, GuiIcons.ICONS2_CHECK,
                x + PAD_X, labelY, SettingUiHelper.SETTING_ICON_SIZE, iconColor,
                setting.name(), 7.2F, labelColor
        );

        float boxX = x + width - PAD_X - BOX_SIZE;
        float boxY = y + (HEIGHT - BOX_SIZE) * 0.5F;
        Color offBg = Color.rgba(255, 255, 255, hovered ? 30 : 18);
        Color onBg = GuiTheme.accentColor().multiplyAlpha(0.95F);
        Color boxBg = offBg.lerp(onBg, toggleProgress).multiplyAlpha(effectiveAlpha);

        Render2DUtils.drawRoundedRect(graphics, boxX, boxY, BOX_SIZE, BOX_SIZE, BOX_RADIUS, boxBg);

        if (toggleProgress < 0.99F) {
            Color borderColor = Color.rgba(255, 255, 255, hovered ? 55 : 34)
                    .multiplyAlpha((1.0F - toggleProgress) * effectiveAlpha);
            Render2DUtils.drawRoundedOutline(graphics, boxX, boxY, BOX_SIZE, BOX_SIZE, BOX_RADIUS, 1.0F, borderColor);
        }

        if (toggleProgress > 0.02F) {
            float centerX = boxX + BOX_SIZE * 0.5F;
            float centerY = boxY + BOX_SIZE * 0.5F;
            float checkScale = 0.55F + 0.45F * toggleProgress;
            float checkAlpha = Math.clamp(toggleProgress * 1.25F, 0.0F, 1.0F) * effectiveAlpha;

            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(centerX, centerY);
                graphics.pose().scale(checkScale);
                graphics.pose().translate(-centerX, -centerY);
                GuiIcons.drawIcon(
                        graphics,
                        Fonts.ICONS2,
                        GuiIcons.ICONS2_CHECK,
                        centerX,
                        centerY,
                        CHECK_ICON_SIZE,
                        Color.WHITE.multiplyAlpha(checkAlpha)
                );
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        setting.toggle();
        GuiSounds.checkbox(setting.isEnabled());
        return true;
    }
}
