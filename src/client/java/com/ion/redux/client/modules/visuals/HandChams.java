package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public class HandChams extends Module {
    public static final int MODE_INDEX_CLASSIC = 0;
    public static final int MODE_INDEX_LIQUID_GLASS = 1;
    public static final int MODE_INDEX_ASCII = 2;
    public static final int MODE_INDEX_SHADER = 3;

    private static final String MODE_CLASSIC = "Классика";
    private static final String MODE_LIQUID_GLASS = "Liquid Glass";
    private static final String MODE_ASCII = "Ascii";
    private static final String MODE_SHADER = "Шейдер";
    private static final String SHADER_PLASMA = "Plasma";

    private static final String TARGET_ALL = "Всё";
    private static final String TARGET_HAND = "Только рука";
    private static final String TARGET_ITEM = "Только предмет";
    private static final String OUTLINE_NORMAL = "Обычная";
    private static final String OUTLINE_NEON = "Неон";
    private static final String BLEND_ADDITIVE = "Аддитивный";
    private static final String BLEND_NORMAL = "Обычный";

    private static volatile @Nullable HandChams instance;

    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_CLASSIC,
            List.of(MODE_CLASSIC, MODE_LIQUID_GLASS, MODE_ASCII, MODE_SHADER)
    ));
    private final ModeSetting shaderType = addSetting(new ModeSetting(
            "Вид шейдера",
            SHADER_PLASMA,
            List.of(SHADER_PLASMA)
    ).visible(() -> mode.is(MODE_SHADER)));
    private final ModeSetting targets = addSetting(new ModeSetting(
            "Цели",
            TARGET_ALL,
            List.of(TARGET_ALL, TARGET_HAND, TARGET_ITEM)
    ));
    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ModeSetting blendMode = addSetting(new ModeSetting(
            "Наложение",
            BLEND_ADDITIVE,
            List.of(BLEND_ADDITIVE, BLEND_NORMAL)
    ));
    private final BooleanSetting fill = addSetting(
            new BooleanSetting("Заливка", true)
                    .visible(() -> mode.is(MODE_CLASSIC) || mode.is(MODE_LIQUID_GLASS))
    );
    private final SliderSetting fillStrength = addSetting(
            new SliderSetting("Сила заливки", 0.44F, 0.00F, 1.00F, 0.01F)
                    .visible(() -> fill.isEnabled() && (mode.is(MODE_CLASSIC) || mode.is(MODE_LIQUID_GLASS)))
    );
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final ColorSetting secondColor = addSetting(
            new ColorSetting("Второй цвет", Color.rgb(220, 232, 255))
                    .visible(() -> style.is("Градиент"))
    );
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.65F, 0.00F, 1.00F, 0.01F));
    private final SliderSetting detail = addSetting(new SliderSetting("Детализация", 0.22F, 0.00F, 1.00F, 0.01F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.02F));

    private final BooleanSetting outline = addSetting(new BooleanSetting("Обводка", true));
    private final ModeSetting outlineType = addSetting(
            new ModeSetting("Вид обводки", OUTLINE_NORMAL, List.of(OUTLINE_NORMAL, OUTLINE_NEON))
                    .visible(outline::isEnabled)
    );
    private final SliderSetting outlineWidth = addSetting(
            new SliderSetting("Толщина обводки", 1.80F, 0.50F, 5.00F, 0.05F)
                    .visible(outline::isEnabled)
    );
    private final SliderSetting outlineBrightness = addSetting(
            new SliderSetting("Яркость обводки", 1.00F, 0.00F, 2.00F, 0.02F)
                    .visible(outline::isEnabled)
    );
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.02F));
    private final SliderSetting animSpeed = addSetting(new SliderSetting("Скорость анимации", 1.00F, 0.00F, 3.00F, 0.05F));

    public HandChams() {
        super("HandChams", "Прозрачная рука и предмет с режимами чамсов, блюром, обводкой и bloom", Category.PLAYER);
        instance = this;
        secondColor.setUseThemeColor(true);
    }

    public int chamsModeIndex() {
        String current = mode.get();
        if (MODE_LIQUID_GLASS.equals(current)) {
            return MODE_INDEX_LIQUID_GLASS;
        }
        if (MODE_ASCII.equals(current)) {
            return MODE_INDEX_ASCII;
        }
        if (MODE_SHADER.equals(current)) {
            return MODE_INDEX_SHADER;
        }
        return MODE_INDEX_CLASSIC;
    }

    public static @Nullable HandChams getInstance() {
        return instance;
    }

    public static boolean shouldApplyCurrentHand() {
        HandChams mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return false;
        }
        String mode = mod.targets.get();
        if (TARGET_ALL.equals(mode)) {
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return false;
        }
        boolean emptyHands = player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty();
        return TARGET_HAND.equals(mode) ? emptyHands : !emptyHands;
    }

    public float resolveMasterAlpha() {
        return Math.clamp(opacity.floatValue(), 0.0F, 1.0F);
    }

    public float resolveFillAlpha() {
        int rawArgb = color.get().argb();
        return Math.clamp((rawArgb >>> 24) / 255.0F, 0.0F, 1.0F);
    }

    public int resolvePrimaryArgb() {
        return 0xFF000000 | (color.get().argb() & 0xFFFFFF);
    }

    public int resolveSecondaryArgb(int primaryArgb) {
        if (style.is("Градиент")) {
            if (secondColor.isUseThemeColor()) {
                return GuiTheme.isTwoColorMode()
                        ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                        : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
            }
            return 0xFF000000 | (secondColor.rawGet().argb() & 0xFFFFFF);
        }
        return primaryArgb;
    }

    public int resolveHeadGlowArgb(int secondaryArgb) {
        return 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
    }

    public boolean isFillEnabled() {
        return fill.isEnabled();
    }

    public float fillStrength() {
        return fill.isEnabled() ? fillStrength.floatValue() : 0.0F;
    }

    public boolean isNormalBlend() {
        return blendMode.is(BLEND_NORMAL);
    }

    public float outlineBrightness() {
        return outline.isEnabled() ? outlineBrightness.floatValue() : 0.0F;
    }

    public float animSpeed() {
        return animSpeed.floatValue();
    }

    public float styleModeFloat() {
        if (style.is("Радуга")) {
            return 2.0F;
        }
        return style.is("Градиент") ? 0.0F : 1.0F;
    }

    public float detailMix() {
        return detail.floatValue();
    }

    public float blurStrength() {
        return blurStrength.floatValue();
    }

    public boolean isOutlineEnabled() {
        return outline.isEnabled();
    }

    public boolean isNeonOutline() {
        return outline.isEnabled() && outlineType.is(OUTLINE_NEON);
    }

    public float outlineModeFloat() {
        if (!outline.isEnabled()) {
            return 0.0F;
        }
        return outlineType.is(OUTLINE_NEON) ? 2.0F : 1.0F;
    }

    public float outlineWidth() {
        return outlineWidth.floatValue();
    }

    public float bloomStrength() {
        return bloomStrength.floatValue();
    }
}
