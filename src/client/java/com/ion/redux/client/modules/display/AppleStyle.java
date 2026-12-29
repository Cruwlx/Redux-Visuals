package com.ion.redux.client.modules.display;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

public class AppleStyle extends Module implements HudPreviewable {
    public static final String THEME_DARK = "Тёмная";
    public static final String THEME_LIGHT = "Белая";

    private static volatile @Nullable AppleStyle instance;

    private final ModeSetting theme = addSetting(new ModeSetting(
            "Тема",
            THEME_DARK,
            List.of(THEME_DARK, THEME_LIGHT)
    ));

    public static float guiOpacity() { return .97F; }
    public static int guiBlur() { return 4; }
    public static float hudOpacity() { return .65F; }
    public static int hudBlur() { return 6; }

    public AppleStyle() {
        super("Style", "Стиль фона и тема HUD и GUI", Category.INTERFACE);
        instance = this;
        setEnabled(true);
    }

    public static boolean isLight() {
        AppleStyle mod = instance;
        return mod != null && mod.isEnabled() && mod.theme.is(THEME_LIGHT);
    }

    @Override
    public float previewHeight() {
        return 42.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        String label = theme.get();
        float pillW = Math.min(width - 8.0F, Math.max(82.0F, AppleGlass.textWidth(label, AppleGlass.TEXT_BODY) + 28.0F));
        float pillH = 22.0F;
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, pillW, pillH, 6.0F, 1.0F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            AppleGlass.drawPill(graphics, 0.0F, 0.0F, pillW, pillH, 11.0F, alpha, false);
            float cy = pillH * 0.5F;
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_LAYERS, 8.0F, cy, sync);
            AppleGlass.drawText(graphics, label, 20.0F, cy, AppleGlass.TEXT_BODY, AppleGlass.textPrimary().multiplyAlpha(alpha));
        });
    }
}
