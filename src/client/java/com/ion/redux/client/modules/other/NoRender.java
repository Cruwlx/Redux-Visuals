package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public class NoRender extends Module {
    private static final String OPT_HURT_CAM = "Тряска экрана";
    private static final String OPT_FIRE = "Огонь";
    private static final String OPT_PLAYER_FIRE = "Огонь с игроков";
    private static final String OPT_VIGNETTE = "Виньетка";
    private static final String OPT_PARTICLES = "Партиклы";
    private static final String OPT_SCOREBOARD = "Скорборд";
    private static final String OPT_BOSSBAR = "Боссбар";

    private static volatile @Nullable NoRender instance;

    private final MultiModeSetting elements = addSetting(new MultiModeSetting(
            "Отключать",
            List.of(OPT_HURT_CAM, OPT_FIRE, OPT_PLAYER_FIRE, OPT_VIGNETTE, OPT_PARTICLES, OPT_SCOREBOARD, OPT_BOSSBAR),
            Set.of(OPT_HURT_CAM, OPT_FIRE, OPT_PLAYER_FIRE, OPT_VIGNETTE, OPT_PARTICLES, OPT_SCOREBOARD, OPT_BOSSBAR)
    ));

    public NoRender() {
        super("NoRender", "Отключает лишние визуальные эффекты и элементы интерфейса", Category.OTHER);
        instance = this;
    }

    private static boolean isOptionActive(String option) {
        NoRender mod = instance;
        return mod != null && mod.isEnabled() && mod.elements.isEnabled(option);
    }

    public static boolean shouldDisableHurtCam() {
        return isOptionActive(OPT_HURT_CAM);
    }

    public static boolean shouldDisableFire() {
        return isOptionActive(OPT_FIRE);
    }

    public static boolean shouldDisablePlayerFire() {
        return isOptionActive(OPT_PLAYER_FIRE);
    }

    public static boolean shouldDisableVignette() {
        return isOptionActive(OPT_VIGNETTE);
    }

    public static boolean shouldDisableParticles() {
        return isOptionActive(OPT_PARTICLES);
    }

    public static boolean shouldDisableScoreboard() {
        return isOptionActive(OPT_SCOREBOARD);
    }

    public static boolean shouldDisableBossBar() {
        return isOptionActive(OPT_BOSSBAR);
    }
}
