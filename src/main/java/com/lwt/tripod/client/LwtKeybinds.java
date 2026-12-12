package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.network.LegControlPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Клавіші керування ногою та клешнею (всі змінюються в Налаштування → Керування).
 *
 *  Утримувані (безперервні):
 *    R — висунути ногу     Y — втягнути ногу
 *    ←↑↓→ — нахил ноги (шланг)
 *    Z — відкрити клешню   X — закрити клешню
 *    [ — обернути вліво    ] — обернути вправо
 *
 *  Натискання (одноразові):
 *    G — захопити    H — відпустити
 *    V — наступна камера
 *    C — переключити режим клешні (GRAB/DRILL/PUSH)
 *    B — показати статус клешні та вантажу
 */
@EventBusSubscriber(modid = LwtMod.MOD_ID, value = Dist.CLIENT)
public final class LwtKeybinds {

    public static final String CATEGORY = "key.categories.lwt";

    private static KeyMapping key(String name, int code) {
        return new KeyMapping(name, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    // ── Рух ноги ──
    public static final KeyMapping EXTEND  = key("key.lwt.leg_extend",  GLFW.GLFW_KEY_R);
    public static final KeyMapping RETRACT = key("key.lwt.leg_retract", GLFW.GLFW_KEY_Y);

    // ── Нахил (шланг) ──
    public static final KeyMapping AIM_LEFT  = key("key.lwt.leg_aim_left",  GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping AIM_RIGHT = key("key.lwt.leg_aim_right", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping AIM_UP    = key("key.lwt.leg_aim_up",    GLFW.GLFW_KEY_UP);
    public static final KeyMapping AIM_DOWN  = key("key.lwt.leg_aim_down",  GLFW.GLFW_KEY_DOWN);

    // ── Захоплення ──
    public static final KeyMapping GRAB    = key("key.lwt.leg_grab",    GLFW.GLFW_KEY_G);
    public static final KeyMapping RELEASE = key("key.lwt.leg_release", GLFW.GLFW_KEY_H);

    // ── Камера ──
    public static final KeyMapping NEXT_CAMERA = key("key.lwt.next_camera", GLFW.GLFW_KEY_V);

    // ── Нові клавіші клешні ──
    public static final KeyMapping CLAW_OPEN       = key("key.lwt.claw_open",       GLFW.GLFW_KEY_Z);
    public static final KeyMapping CLAW_CLOSE      = key("key.lwt.claw_close",      GLFW.GLFW_KEY_X);
    public static final KeyMapping CLAW_ROLL_LEFT  = key("key.lwt.claw_roll_left",  GLFW.GLFW_KEY_LEFT_BRACKET);
    public static final KeyMapping CLAW_ROLL_RIGHT = key("key.lwt.claw_roll_right", GLFW.GLFW_KEY_RIGHT_BRACKET);
    public static final KeyMapping CLAW_MODE       = key("key.lwt.claw_mode",       GLFW.GLFW_KEY_C);
    public static final KeyMapping CLAW_STATUS     = key("key.lwt.claw_status",     GLFW.GLFW_KEY_B);
    public static final KeyMapping GRIP_UP         = key("key.lwt.grip_up",         GLFW.GLFW_KEY_EQUAL);
    public static final KeyMapping GRIP_DOWN       = key("key.lwt.grip_down",       GLFW.GLFW_KEY_MINUS);

    private LwtKeybinds() {}

    @EventBusSubscriber(modid = LwtMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Register {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(EXTEND);
            event.register(RETRACT);
            event.register(AIM_LEFT);
            event.register(AIM_RIGHT);
            event.register(AIM_UP);
            event.register(AIM_DOWN);
            event.register(GRAB);
            event.register(RELEASE);
            event.register(NEXT_CAMERA);
            event.register(CLAW_OPEN);
            event.register(CLAW_CLOSE);
            event.register(CLAW_ROLL_LEFT);
            event.register(CLAW_ROLL_RIGHT);
            event.register(CLAW_MODE);
            event.register(CLAW_STATUS);
            event.register(GRIP_UP);
            event.register(GRIP_DOWN);
        }
    }

    private static void send(int action) {
        PacketDistributor.sendToServer(new LegControlPayload(action));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        // Одноразові дії
        while (GRAB.consumeClick())        send(LegControlPayload.GRAB);
        while (RELEASE.consumeClick())     send(LegControlPayload.RELEASE);
        while (NEXT_CAMERA.consumeClick()) send(LegControlPayload.NEXT_CAMERA);
        while (CLAW_MODE.consumeClick())   send(LegControlPayload.CLAW_MODE);
        while (CLAW_STATUS.consumeClick()) send(LegControlPayload.CLAW_STATUS);

        // Утримувані — раз на 2 тіки
        if (mc.screen == null && mc.player.tickCount % 2 == 0) {
            if (EXTEND.isDown())       send(LegControlPayload.EXTEND);
            if (RETRACT.isDown())      send(LegControlPayload.RETRACT);
            if (AIM_LEFT.isDown())     send(LegControlPayload.AIM_LEFT);
            if (AIM_RIGHT.isDown())    send(LegControlPayload.AIM_RIGHT);
            if (AIM_UP.isDown())       send(LegControlPayload.AIM_UP);
            if (AIM_DOWN.isDown())     send(LegControlPayload.AIM_DOWN);
            if (CLAW_OPEN.isDown())    send(LegControlPayload.CLAW_OPEN);
            if (CLAW_CLOSE.isDown())   send(LegControlPayload.CLAW_CLOSE);
            if (CLAW_ROLL_LEFT.isDown())  send(LegControlPayload.CLAW_ROLL_LEFT);
            if (CLAW_ROLL_RIGHT.isDown()) send(LegControlPayload.CLAW_ROLL_RIGHT);
            if (GRIP_UP.isDown())      send(LegControlPayload.GRIP_UP);
            if (GRIP_DOWN.isDown())    send(LegControlPayload.GRIP_DOWN);
        }

        // Скидаємо накопичені кліки утримуваних
        while (EXTEND.consumeClick()) {}
        while (RETRACT.consumeClick()) {}
        while (AIM_LEFT.consumeClick()) {}
        while (AIM_RIGHT.consumeClick()) {}
        while (AIM_UP.consumeClick()) {}
        while (AIM_DOWN.consumeClick()) {}
        while (CLAW_OPEN.consumeClick()) {}
        while (CLAW_CLOSE.consumeClick()) {}
        while (CLAW_ROLL_LEFT.consumeClick()) {}
        while (CLAW_ROLL_RIGHT.consumeClick()) {}
        while (GRIP_UP.consumeClick()) {}
        while (GRIP_DOWN.consumeClick()) {}
    }
}
