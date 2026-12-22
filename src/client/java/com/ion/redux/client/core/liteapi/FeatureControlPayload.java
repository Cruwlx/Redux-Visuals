package com.ion.redux.client.core.liteapi;

import java.nio.charset.StandardCharsets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record FeatureControlPayload(String json) implements CustomPacketPayload {
    public static final int MAX_JSON_BYTES = 64 * 1024;
    public static final Identifier CHANNEL_ID = Identifier.fromNamespaceAndPath("liteapi", "feature-control");
    public static final Type<FeatureControlPayload> TYPE = new Type<>(CHANNEL_ID);

    public static final StreamCodec<FriendlyByteBuf, FeatureControlPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                byte[] bytes = payload.json().getBytes(StandardCharsets.UTF_8);
                if (bytes.length > MAX_JSON_BYTES) {
                    throw new IllegalArgumentException("LiteAPI payload exceeds max size: " + bytes.length);
                }
                buf.writeBytes(bytes);
            },
            buf -> {
                int readable = buf.readableBytes();
                if (readable > MAX_JSON_BYTES) {
                    buf.skipBytes(readable);
                    return new FeatureControlPayload("");
                }
                byte[] bytes = new byte[readable];
                buf.readBytes(bytes);
                return new FeatureControlPayload(new String(bytes, StandardCharsets.UTF_8));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
