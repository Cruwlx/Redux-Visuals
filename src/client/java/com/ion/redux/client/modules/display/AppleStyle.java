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
    public static final String MODE_LIQUID_GLASS = "Liquid Glass";
    public static final String MODE_NORMAL = "Обычный";

    private static volatile @Nullable AppleStyle instance;

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            MODE_LIQUID_GLASS,
            List.of(MODE_LIQUID_GLASS, MODE_NORMAL)
    ));

    public AppleStyle() {
        super("Style", "Стиль фона HUD и GUI: Liquid Glass или обычный блюр", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static boolean isNormal() {
        AppleStyle mod = instance;
        return mod != null && mod.isEnabled() && mod.style.is(MODE_NORMAL);
    }

    public static String currentMode() {
        AppleStyle mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return MODE_LIQUID_GLASS;
        }
        return mod.style.get();
    }

    @Override
    public float previewHeight() {
        return 42.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        String label = style.get();
        float pillW = Math.min(130.0F, Math.max(82.0F, AppleGlass.textWidth(label, AppleGlass.TEXT_BODY) + 34.0F));
        float pillH = 22.0F;
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, pillW, pillH, 6.0F, 1.0F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            AppleGlass.drawPill(graphics, 0.0F, 0.0F, pillW, pillH, 11.0F, alpha, false);
            float cy = pillH * 0.5F;
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_LAYERS, 8.0F, cy, sync);
            AppleGlass.drawText(graphics, label, 20.0F, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
        });
    }
}
