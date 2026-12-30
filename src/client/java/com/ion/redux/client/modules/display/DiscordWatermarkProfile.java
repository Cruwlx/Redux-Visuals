package com.ion.redux.client.modules.display;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ion.redux.client.render.Render2DUtils;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class DiscordWatermarkProfile {
    private static final Identifier AVATAR = Identifier.fromNamespaceAndPath("redux", "hud/discord_avatar");
    private static final String CDN = "https://cdn.discordapp.com";
    // Discord application IDs are public identifiers.
    private static final String APPLICATION_ID = "1587498456992194673";
    private static final int MAX_PNG_BYTES = 256 * 1024;
    private static final Duration IO_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration RETRY_DELAY = Duration.ofSeconds(15);
    private static final Duration REFRESH_DELAY = Duration.ofMinutes(2);
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    private static long retryAt;
    private static boolean loading;
    private static String displayName;
    private static URI loadedAvatar;

    private DiscordWatermarkProfile() {}

    static String displayName(Minecraft minecraft, boolean showUser) {
        long now = System.nanoTime();
        if (showUser && WINDOWS && !loading && (retryAt == 0 || now - retryAt >= 0)) {
            loading = true;
            URI currentAvatar = loadedAvatar;
            CompletableFuture.supplyAsync(() -> load(currentAvatar)).whenComplete((profile, error) ->
                    minecraft.execute(() -> apply(minecraft, profile)));
        }

        if (showUser && displayName != null) return displayName;
        return minecraft.player != null ? minecraft.player.getScoreboardName() : "Player";
    }

    static boolean drawAvatar(GuiGraphicsExtractor graphics, float centerX, float centerY, float alpha) {
        if (loadedAvatar == null) return false;
        int tint = (Math.round(255 * alpha) << 24) | 0xFFFFFF;
        Render2DUtils.drawRoundedImage(graphics, AVATAR, centerX - 4, centerY - 4, 8, 8, 4, tint);
        return true;
    }

    private record Profile(String name, URI avatar, NativeImage pixels) {}

    private static Profile load(URI currentAvatar) {
        JsonObject user = readLocalUser();
        if (user == null) return null;
        String globalName = string(user, "global_name");
        String name = globalName.isBlank() ? string(user, "username") : globalName;
        if (name.isBlank()) return null;

        URI avatar = userAvatar(user);
        if (avatar == null || avatar.equals(currentAvatar)) return new Profile(name, avatar, null);
        try {
            return new Profile(name, avatar, downloadAvatar(avatar));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {
            // Keep the name available when only the avatar request fails.
        }
        return new Profile(name, avatar, null);
    }

    private static void apply(Minecraft minecraft, Profile profile) {
        loading = false;
        if (profile == null) {
            displayName = null;
            if (loadedAvatar != null) minecraft.getTextureManager().release(AVATAR);
            loadedAvatar = null;
            retryAt = System.nanoTime() + RETRY_DELAY.toNanos();
            return;
        }

        displayName = profile.name();
        if (profile.pixels() != null) {
            minecraft.getTextureManager().register(AVATAR,
                    new DynamicTexture(() -> "Redux Discord avatar", profile.pixels()));
            loadedAvatar = profile.avatar();
        } else if (loadedAvatar != null && !loadedAvatar.equals(profile.avatar())) {
            minecraft.getTextureManager().release(AVATAR);
            loadedAvatar = null;
        }
        boolean complete = profile.avatar() == null || profile.avatar().equals(loadedAvatar);
        retryAt = System.nanoTime() + (complete ? REFRESH_DELAY : RETRY_DELAY).toNanos();
    }

    private static NativeImage downloadAvatar(URI uri) throws IOException, InterruptedException {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(IO_TIMEOUT).build()) {
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(IO_TIMEOUT).build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body().length > MAX_PNG_BYTES) return null;
            return NativeImage.read(response.body());
        }
    }

    private static URI userAvatar(JsonObject user) {
        String id = string(user, "id");
        String hash = string(user, "avatar");
        if (!id.matches("[0-9]{1,20}")) return null;
        if (hash.matches("(a_)?[a-fA-F0-9]{32}")) {
            return URI.create(CDN + "/avatars/" + id + "/" + hash + ".png?size=64");
        }
        String discriminator = string(user, "discriminator");
        long index = discriminator.matches("[0-9]{4}") && !discriminator.equals("0000")
                ? Integer.parseInt(discriminator) % 5
                : (Long.parseUnsignedLong(id) >>> 22) % 6;
        return URI.create(CDN + "/embed/avatars/" + index + ".png");
    }

    private static JsonObject readLocalUser() {
        JsonObject handshake = new JsonObject();
        handshake.addProperty("v", 1);
        handshake.addProperty("client_id", APPLICATION_ID);
        byte[] payload = handshake.toString().getBytes(StandardCharsets.UTF_8);

        for (int i = 0; i < 10; i++) {
            try (RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw")) {
                pipe.write(frame(0, payload));
                for (int messages = 0; messages < 4; messages++) {
                    byte[] header = new byte[8];
                    pipe.readFully(header);
                    ByteBuffer input = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
                    int opcode = input.getInt();
                    int length = input.getInt();
                    if (length <= 0 || length > 16_384 || (opcode != 1 && opcode != 3)) break;
                    byte[] response = new byte[length];
                    pipe.readFully(response);
                    if (opcode == 3) {
                        pipe.write(frame(4, response));
                        continue;
                    }
                    JsonObject event = JsonParser.parseString(new String(response, StandardCharsets.UTF_8)).getAsJsonObject();
                    if ("READY".equals(string(event, "evt"))) {
                        return event.getAsJsonObject("data").getAsJsonObject("user");
                    }
                    if ("ERROR".equals(string(event, "evt"))) break;
                }
            } catch (IOException | RuntimeException unavailable) {
                // A different Discord installation can be listening on another pipe.
            }
        }
        return null;
    }

    private static byte[] frame(int opcode, byte[] payload) {
        return ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(opcode).putInt(payload.length).put(payload).array();
    }

    private static String string(JsonObject object, String key) {
        var value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
