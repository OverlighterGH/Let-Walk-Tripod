package com.lwt.tripod.network;

import com.lwt.tripod.LwtMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Клієнт → сервер: команди керування ногою та клешнею.
 *
 * action:
 *  0  = EXTEND        — висунути ногу
 *  1  = RETRACT       — втягнути ногу
 *  2  = GRAB          — захопити (кидає клешня коли відкрита)
 *  3  = RELEASE       — відпустити захоплене
 *  4  = AIM_LEFT      — нахил вліво
 *  5  = AIM_RIGHT     — нахил вправо
 *  6  = AIM_UP        — нахил вгору
 *  7  = AIM_DOWN      — нахил вниз
 *  8  = NEXT_CAMERA   — наступна камера
 *  9  = CLAW_OPEN     — відкрити клешню
 *  10 = CLAW_CLOSE    — закрити клешню (накопичує тиск)
 *  11 = CLAW_ROLL_LEFT  — обертання клешні вліво (проти год. стрілки)
 *  12 = CLAW_ROLL_RIGHT — обертання клешні вправо (за год. стрілкою)
 *  13 = CLAW_MODE     — переключити режим (GRAB / DRILL / PUSH)
 *  14 = CLAW_STATUS   — показати статус клешні та вантажу
 *  15 = GRIP_UP       — збільшити силу захвату
 *  16 = GRIP_DOWN     — зменшити силу захвату
 */
public record LegControlPayload(int action) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<LegControlPayload> TYPE =
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "leg_control"));

    public static final StreamCodec<ByteBuf, LegControlPayload> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LegControlPayload::action,
            LegControlPayload::new
        );

    // Дії руху ноги
    public static final int EXTEND        = 0;
    public static final int RETRACT       = 1;
    // Захоплення
    public static final int GRAB          = 2;
    public static final int RELEASE       = 3;
    // Нахил (шланг)
    public static final int AIM_LEFT      = 4;
    public static final int AIM_RIGHT     = 5;
    public static final int AIM_UP        = 6;
    public static final int AIM_DOWN      = 7;
    // Камера
    public static final int NEXT_CAMERA   = 8;
    // Нові дії клешні
    public static final int CLAW_OPEN        = 9;
    public static final int CLAW_CLOSE       = 10;
    public static final int CLAW_ROLL_LEFT   = 11;
    public static final int CLAW_ROLL_RIGHT  = 12;
    public static final int CLAW_MODE        = 13;
    public static final int CLAW_STATUS      = 14;
    public static final int GRIP_UP          = 15;
    public static final int GRIP_DOWN        = 16;
    // Велика клешня (миша)
    public static final int BREAK           = 17;
    public static final int PLACE           = 18;
    public static final int ITEM_NEXT       = 19;
    public static final int ITEM_PREV       = 20;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
