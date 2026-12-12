package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.block.ControlBlock;
import com.lwt.tripod.network.BuilderModePayload;
import com.lwt.tripod.network.LegControlPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Миша для великої клешні: ПКМ — ламати, ЛКМ — ставити, колесо — вибір блока. */
@EventBusSubscriber(modid = LwtMod.MOD_ID, value = Dist.CLIENT)
public final class BuilderInput {
    private static int lastClick = -100;

    private BuilderInput() {}

    /** Пульт завжди клікається звичайно, щоб керування можна було вимкнути. */
    private static boolean captured() {
        Minecraft mc = Minecraft.getInstance();
        if (!BuilderModePayload.clientActive || mc.player == null || mc.level == null) return false;
        return !(mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof ControlBlock);
    }

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!(event.isAttack() || event.isUseItem()) || !captured()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        int now = Minecraft.getInstance().player.tickCount;
        if (now >= lastClick && now - lastClick < 5) return;
        lastClick = now;
        PacketDistributor.sendToServer(new LegControlPayload(
            event.isAttack() ? LegControlPayload.PLACE : LegControlPayload.BREAK));
    }

    /** Shift + колесо лишає звичайну зміну слота. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!BuilderModePayload.clientActive || event.getScrollDeltaY() == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isShiftKeyDown()) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new LegControlPayload(
            event.getScrollDeltaY() < 0 ? LegControlPayload.ITEM_NEXT : LegControlPayload.ITEM_PREV));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BuilderModePayload.clientActive = false;
    }
}
