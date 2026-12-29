package com.ion.redux.client.modules.other;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.SliderSetting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class FreeLook extends Module {
    private final SliderSetting sensitivity = addSetting(new SliderSetting("Чувствительность", 1, 0.2F, 3, 0.05F, "x"));
    private CameraType previous;
    private LocalPlayer player;
    private float yaw;
    private float pitch;

    public FreeLook() {
        super("FreeLook", "Вращает камеру F5 независимо от движения", Category.PLAYER);
    }

    public static void tick(Minecraft client) {
        FreeLook module = ModuleRegister.get(FreeLook.class);
        if (module == null || !module.isEnabled()) return;
        if (client.player == null || client.getCameraEntity() != client.player || client.player.isDeadOrDying()) {
            module.release(client);
            return;
        }
        if (module.player != client.player) {
            module.release(client);
            module.player = client.player;
            module.previous = client.options.getCameraType();
            module.yaw = client.player.getYRot();
            module.pitch = client.player.getXRot();
        }
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private void release(Minecraft client) {
        if (previous != null) client.options.setCameraType(previous);
        previous = null;
        player = null;
    }

    @Override
    protected void onDisable() {
        release(Minecraft.getInstance());
    }

    private static FreeLook active() {
        FreeLook module = ModuleRegister.get(FreeLook.class);
        return module != null && module.isEnabled() && module.player != null ? module : null;
    }

    public static boolean turn(LocalPlayer player, double dx, double dy) {
        FreeLook module = active();
        if (module == null || module.player != player) return false;
        double multiplier = 0.15 * module.sensitivity.floatValue();
        module.yaw = (float) ((module.yaw + dx * multiplier) % 360);
        module.pitch = Math.clamp((float) (module.pitch + dy * multiplier), -90, 90);
        return true;
    }

    public static float yaw(float original) {
        FreeLook module = active();
        return module == null ? original : module.yaw;
    }

    public static float pitch(float original) {
        FreeLook module = active();
        return module == null ? original : module.pitch;
    }
}
