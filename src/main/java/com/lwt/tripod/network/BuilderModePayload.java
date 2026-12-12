package com.lwt.tripod.network;

import com.lwt.tripod.LwtMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Сервер → клієнт: чи керує гравець великою клешнею (тоді миша працює на неї). */
public record BuilderModePayload(boolean active) implements CustomPacketPayload {
    /** Останнє отримане значення (читає лише клієнт). */
    public static volatile boolean clientActive = false;

    public static final CustomPacketPayload.Type<BuilderModePayload> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "builder_mode"));
    public static final StreamCodec<ByteBuf, BuilderModePayload> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.BOOL, BuilderModePayload::active, BuilderModePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
