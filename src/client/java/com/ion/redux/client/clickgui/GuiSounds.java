package com.ion.redux.client.clickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class GuiSounds {
    private static final float MASTER_VOLUME = 0.85F;

    private static final long HOVER_COOLDOWN_NANOS = 45_000_000L;
    private static final long SLIDER_COOLDOWN_NANOS = 38_000_000L;

    private static final SoundEvent OPEN = sound("gui.open");
    private static final SoundEvent CLOSE = sound("gui.close");
    private static final SoundEvent HOVER = sound("gui.hover");
    private static final SoundEvent CATEGORY = sound("gui.category");
    private static final SoundEvent MODULE_ON = sound("gui.module_on");
    private static final SoundEvent MODULE_OFF = sound("gui.module_off");
    private static final SoundEvent EXPAND = sound("gui.expand");
    private static final SoundEvent COLLAPSE = sound("gui.collapse");
    private static final SoundEvent TOGGLE_ON = sound("gui.toggle_on");
    private static final SoundEvent TOGGLE_OFF = sound("gui.toggle_off");
    private static final SoundEvent SELECT = sound("gui.select");
    private static final SoundEvent SLIDER = sound("gui.slider");
    private static final SoundEvent ACTION = sound("gui.action");
    private static final SoundEvent DELETE = sound("gui.delete");

    private static long lastHoverNanos;
    private static long lastSliderNanos;

    private GuiSounds() {
    }

    private static SoundEvent sound(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("redux", path));
    }

    private static void play(SoundEvent event, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        SoundManager manager = mc.getSoundManager();
        if (manager == null) {
            return;
        }
        float v = volume * MASTER_VOLUME;
        if (v <= 0.001F) {
            return;
        }
        manager.play(SimpleSoundInstance.forUI(event, pitch, v));
    }

    public static void open() {
        play(OPEN, 0.55F, 1.0F);
    }

    public static void close() {
        play(CLOSE, 0.50F, 1.0F);
    }

    public static void hoverModule() {
        playHover(0.36F, 1.0F);
    }

    public static void hoverTab() {
        playHover(0.28F, 1.12F);
    }

    public static void hoverItem() {
        playHover(0.24F, 1.18F);
    }

    private static void playHover(float volume, float pitch) {
        long now = System.nanoTime();
        if (now - lastHoverNanos < HOVER_COOLDOWN_NANOS) {
            return;
        }
        lastHoverNanos = now;
        play(HOVER, volume, pitch);
    }

    public static void category() {
        play(CATEGORY, 0.50F, 1.0F);
    }

    public static void moduleToggle(boolean enabled) {
        if (enabled) {
            play(MODULE_ON, 0.55F, 1.0F);
        } else {
            play(MODULE_OFF, 0.50F, 1.0F);
        }
    }

    public static void settingsToggle(boolean open) {
        if (open) {
            play(EXPAND, 0.48F, 1.0F);
        } else {
            play(COLLAPSE, 0.45F, 1.0F);
        }
    }

    public static void pickerToggle(boolean open) {
        if (open) {
            play(EXPAND, 0.40F, 1.14F);
        } else {
            play(COLLAPSE, 0.38F, 1.12F);
        }
    }

    public static void checkbox(boolean enabled) {
        if (enabled) {
            play(TOGGLE_ON, 0.48F, 1.0F);
        } else {
            play(TOGGLE_OFF, 0.44F, 1.0F);
        }
    }

    public static void multiModeToggle(boolean enabled) {
        if (enabled) {
            play(TOGGLE_ON, 0.46F, 1.06F);
        } else {
            play(TOGGLE_OFF, 0.42F, 1.04F);
        }
    }

    public static void modeSelect() {
        play(SELECT, 0.46F, 1.0F);
    }

    public static void themeSelect() {
        play(SELECT, 0.50F, 1.08F);
    }

    public static void sliderTick(float normalized) {
        long now = System.nanoTime();
        if (now - lastSliderNanos < SLIDER_COOLDOWN_NANOS) {
            return;
        }
        lastSliderNanos = now;
        float pitch = 0.88F + Math.clamp(normalized, 0.0F, 1.0F) * 0.34F;
        play(SLIDER, 0.30F, pitch);
    }

    public static void action() {
        play(ACTION, 0.48F, 1.0F);
    }

    public static void focus() {
        play(SELECT, 0.30F, 1.18F);
    }

    public static void delete() {
        play(DELETE, 0.46F, 1.0F);
    }
}
