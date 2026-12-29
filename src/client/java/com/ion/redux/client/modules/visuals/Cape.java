package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.ActionSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.TextSetting;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

public final class Cape extends Module {
    private static final List<String> PRESETS = List.of("Аврора", "Уголь", "Молния", "Прилив", "Лес", "Свой PNG");
    private static final Identifier CUSTOM = Identifier.fromNamespaceAndPath("redux", "textures/cape/custom.png");
    private final ModeSetting style = addSetting(new ModeSetting("Плащ", PRESETS.getFirst(), PRESETS));
    private final TextSetting file = addSetting(new TextSetting("Путь к PNG", "").visible(() -> style.is("Свой PNG")));
    private String attemptedPath;
    private boolean customLoaded;
    private LocalPlayer motionPlayer;
    private long motionTime;
    private float pitch, pitchSpeed, sway, swaySpeed;

    public Cape() {
        super("Cape", "Локальный плащ с пятью дизайнами и импортом PNG", Category.PLAYER);
        addSetting(new ActionSetting("Перезагрузить PNG", () -> attemptedPath = null).visible(() -> style.is("Свой PNG")));
    }

    public static void apply(LocalPlayer player, AvatarRenderState state) {
        Cape module = ModuleRegister.get(Cape.class);
        if (module == null || !module.isEnabled() || state.skin == null) return;
        PlayerSkin original = state.skin;
        int preset = PRESETS.indexOf(module.style.get());
        Identifier texture;
        if (preset == PRESETS.size() - 1) {
            module.loadCustom();
            if (!module.customLoaded) return;
            texture = CUSTOM;
        } else {
            texture = Identifier.fromNamespaceAndPath("redux", "textures/cape/preset_" + preset + ".png");
        }
        state.skin = new PlayerSkin(original.body(), new ClientAsset.ResourceTexture(texture, texture),
                original.elytra(), original.model(), original.secure());
        state.showCape = true;
        module.updateMotion(player, state);
    }

    private void updateMotion(LocalPlayer player, AvatarRenderState state) {
        var velocity = player.getDeltaMovement();
        double yaw = Math.toRadians(state.bodyRot);
        double forward = velocity.z * Math.cos(yaw) - velocity.x * Math.sin(yaw);
        double side = velocity.x * Math.cos(yaw) + velocity.z * Math.sin(yaw);
        float pitchTarget = Math.clamp((float) (forward * 125 - velocity.y * 58), -5, 65);
        float swayTarget = Math.clamp((float) (side * -94), -25, 25);
        if (player.isCrouching()) pitchTarget += 16;
        pitchTarget += (float) Math.sin(state.ageInTicks * 0.72F) * Math.min(7, state.walkAnimationSpeed * 9);

        long now = System.nanoTime();
        if (motionPlayer != player || now - motionTime > 200_000_000L) {
            motionPlayer = player;
            pitch = pitchTarget;
            sway = swayTarget;
            pitchSpeed = swaySpeed = 0;
        } else {
            // Integrate in small steps so the springs behave consistently at lower frame rates.
            float remaining = (now - motionTime) / 1.0E9F;
            while (remaining > 0) {
                float dt = Math.min(remaining, 0.008F);
                remaining -= dt;
                pitchSpeed += ((pitchTarget - pitch) * 135 - pitchSpeed * 13) * dt;
                swaySpeed += ((swayTarget - sway) * 108 - swaySpeed * 11) * dt;
                pitch += pitchSpeed * dt;
                sway += swaySpeed * dt;
            }
        }
        motionTime = now;
        state.capeFlap = Math.clamp(pitch, -5, 78);
        state.capeLean = 0;
        state.capeLean2 = Math.clamp(sway, -30, 30) * 2;
    }

    private void loadCustom() {
        String path = file.get();
        if (path.equals(attemptedPath)) return;
        attemptedPath = path;
        Minecraft client = Minecraft.getInstance();
        if (customLoaded) client.getTextureManager().release(CUSTOM);
        customLoaded = false;
        if (path.isBlank()) return;
        try {
            Path source = Path.of(path);
            if (Files.size(source) > 2 * 1024 * 1024) throw new IOException("Слишком большой файл");
            byte[] png = Files.readAllBytes(source);
            if (png.length < 24 || png[0] != (byte) 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') {
                throw new IOException("Ожидается PNG");
            }
            var header = java.nio.ByteBuffer.wrap(png);
            int width = header.getInt(16);
            int height = header.getInt(20);
            if (width < 64 || width > 1024 || width != height * 2 || width % 64 != 0) {
                throw new IOException("Используйте шаблон плаща 64×32 или его масштаб");
            }
            NativeImage image = NativeImage.read(png);
            client.getTextureManager().register(CUSTOM, new DynamicTexture(() -> "Redux custom cape", image));
            customLoaded = true;
        } catch (IOException | IllegalArgumentException e) {
            if (client.player != null) {
                client.player.sendOverlayMessage(Component.literal("Не удалось загрузить плащ: " + e.getMessage()));
            }
        }
    }

    @Override
    protected void onDisable() {
        if (customLoaded) Minecraft.getInstance().getTextureManager().release(CUSTOM);
        attemptedPath = null;
        customLoaded = false;
        motionPlayer = null;
    }
}
