package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.ion.redux.client.render.hand.HandTrailRenderer;
import java.util.List;
import org.jspecify.annotations.Nullable;

public class HandTrail extends Module {
    private static volatile @Nullable HandTrail instance;

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final SliderSetting length = addSetting(new SliderSetting("Длина", 0.75F, 0.25F, 1.50F, 0.05F));
    private final SliderSetting physics = addSetting(new SliderSetting("Физика", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting fire = addSetting(new SliderSetting("Огонь", 1.00F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.85F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting bloom = addSetting(new SliderSetting("Bloom", 1.00F, 0.00F, 2.00F, 0.05F));

    public HandTrail() {
        super("HandTrail", "Огненный след с физикой и эхо-контурами за руками при движении", Category.EFFECTS);
        instance = this;
    }

    @Override
    protected void onEnable() {
        HandTrailRenderer.reset();
    }

    @Override
    protected void onDisable() {
        HandTrailRenderer.reset();
    }

    public static @Nullable HandTrail getInstance() {
        return instance;
    }

    public static boolean isActive() {
        HandTrail mod = instance;
        return mod != null && mod.isEnabled() && mod.resolveMasterAlpha() > 0.002F;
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

    public float styleModeFloat() {
        if (style.is("Радуга")) {
            return 2.0F;
        }
        return style.is("Градиент") ? 0.0F : 1.0F;
    }

    public float trailLength() {
        return length.floatValue();
    }

    public float physicsStrength() {
        return physics.floatValue();
    }

    public float fireStrength() {
        return fire.floatValue();
    }

    public float bloomStrength() {
        return bloom.floatValue();
    }
}
