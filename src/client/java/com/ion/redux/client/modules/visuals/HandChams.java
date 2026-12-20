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
    private static final String TARGET_ALL = "Всё";
    private static final String TARGET_HAND = "Только рука";
    private static final String TARGET_ITEM = "Только предмет";

    private static volatile @Nullable HandChams instance;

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
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.65F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting detail = addSetting(new SliderSetting("Детализация", 0.22F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 1.00F, 0.00F, 2.00F, 0.05F));
    private static final String OUTLINE_NORMAL = "Обычная";
    private static final String OUTLINE_NEON = "Неон";

    private final BooleanSetting outline = addSetting(new BooleanSetting("Обводка", true));
    private final ModeSetting outlineType = addSetting(
            new ModeSetting("Вид обводки", OUTLINE_NORMAL, List.of(OUTLINE_NORMAL, OUTLINE_NEON))
                    .visible(outline::isEnabled)
    );
    private final SliderSetting outlineWidth = addSetting(
            new SliderSetting("Толщина обводки", 1.80F, 0.75F, 4.00F, 0.25F)
                    .visible(outline::isEnabled)
    );
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));

    public HandChams() {
        super("HandChams", "Прозрачная рука и предмет с блюром, обводкой и шейдерным bloom", Category.EFFECTS);
        instance = this;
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
        int rawArgb = color.get().argb();
        return Math.clamp(((rawArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
    }

    public int resolvePrimaryArgb() {
        return 0xFF000000 | (color.get().argb() & 0xFFFFFF);
    }

    public int resolveSecondaryArgb(int primaryArgb) {
        if (style.is("Градиент")) {
            return GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
        }
        return primaryArgb;
    }

    public int resolveHeadGlowArgb(int secondaryArgb) {
        return 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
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
