package com.lwt.tripod.network;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.block.LegPartBlock;
import com.lwt.tripod.block.entity.ControlBlockEntity;
import com.lwt.tripod.block.entity.LegPartBlockEntity;
import com.lwt.tripod.claw.ClawSize;
import com.lwt.tripod.claw.ClawState;
import com.lwt.tripod.claw.GripSlipSimulator;
import com.lwt.tripod.compat.AeronauticsContraptionBridge;
import com.lwt.tripod.multiblock.ControlMultiblock;
import com.lwt.tripod.registry.LwtRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.UUID;

/**
 * Реєстрація та обробка мережевих пакетів LWT!
 *
 * v0.7: додано обробку нових дій клешні:
 *  CLAW_OPEN, CLAW_CLOSE, CLAW_ROLL_LEFT/RIGHT, CLAW_MODE, CLAW_STATUS.
 * Захоплення тепер перевіряє вагу та розмір через ClawSize.
 * Режим PUSH відштовхує сутності, DRILL обробляється в тіку.
 */
public final class ModNetwork {

    private static final float AIM_STEP    = 3.0f;
    private static final float GRIP_STEP   = 0.02f; // 2% за пакет

    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(LwtMod.MOD_ID).versioned("2");
        registrar.playToClient(
            BuilderModePayload.TYPE,
            BuilderModePayload.STREAM_CODEC,
            (payload, context) -> BuilderModePayload.clientActive = payload.active()
        );
        registrar.playToServer(
            LegControlPayload.TYPE,
            LegControlPayload.STREAM_CODEC,
            ModNetwork::handleLegControl
        );
    }

    private static boolean isContinuous(int action) {
        return action == LegControlPayload.EXTEND
            || action == LegControlPayload.RETRACT
            || action == LegControlPayload.CLAW_OPEN
            || action == LegControlPayload.CLAW_CLOSE
            || action == LegControlPayload.CLAW_ROLL_LEFT
            || action == LegControlPayload.CLAW_ROLL_RIGHT
            || action == LegControlPayload.GRIP_UP
            || action == LegControlPayload.GRIP_DOWN
            || (action >= LegControlPayload.AIM_LEFT && action <= LegControlPayload.AIM_DOWN);
    }

    private static void handleLegControl(LegControlPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            int action = payload.action();
            boolean quiet = isContinuous(action);

            ControlBlockEntity panel = findPanel(player);
            if (panel == null) {
                if (!quiet) player.displayClientMessage(
                    Component.translatable("message.lwt.control_no_remote"), true);
                return;
            }

            if (action == LegControlPayload.NEXT_CAMERA) {
                int idx = panel.cycleCamera();
                player.displayClientMessage(
                    Component.translatable("message.lwt.camera_selected", idx + 1), true);
                return;
            }

            UUID legId = panel.getSelectedLegId();
            if (legId == null) {
                if (!quiet) player.displayClientMessage(
                    Component.translatable("message.lwt.cassette_unbound"), true);
                return;
            }
            LegPartBlockEntity tip = LwtRegistry.findTip(legId);
            if (tip == null || !tip.isActive() || !tip.isControllableTip() || tip.getLevel() == null) {
                if (!quiet) player.displayClientMessage(
                    Component.translatable("message.lwt.leg_no_active"), true);
                return;
            }
            Level level = tip.getLevel();

            // Клешня чіпляється за важкий об'єкт — ногу не зрушити, доки не відпустити
            if (tip.isClinging() && (action == LegControlPayload.EXTEND
                    || action == LegControlPayload.RETRACT
                    || (action >= LegControlPayload.AIM_LEFT && action <= LegControlPayload.AIM_DOWN))) {
                player.displayClientMessage(Component.translatable("message.lwt.claw_stuck"), true);
                return;
            }

            // Велика клешня: ламати / ставити / вибирати
            if (action >= LegControlPayload.BREAK) {
                if (tip.getClawSize() != ClawSize.LARGE) return;
                switch (action) {
                    case LegControlPayload.BREAK     -> BuilderActions.breakBlock(tip, player);
                    case LegControlPayload.PLACE     -> BuilderActions.placeBlock(tip, player);
                    case LegControlPayload.ITEM_NEXT -> BuilderActions.scroll(tip, player, 1);
                    case LegControlPayload.ITEM_PREV -> BuilderActions.scroll(tip, player, -1);
                    default -> {}
                }
                return;
            }

            // Рідинна клешня: рух і захват витрачають оливу
            int cost = action == LegControlPayload.GRAB ? 50
                : (quiet && action != LegControlPayload.GRIP_UP && action != LegControlPayload.GRIP_DOWN) ? 2 : 0;
            if (cost > 0 && !tip.useOil(cost)) {
                player.displayClientMessage(Component.translatable("message.lwt.no_oil"), true);
                return;
            }

            switch (action) {
                // ── Рух ноги ──
                case LegControlPayload.EXTEND   -> tip.adjustExtension(tip.getClawSize().extendStep);
                case LegControlPayload.RETRACT  -> tip.adjustExtension(-tip.getClawSize().extendStep);
                // ── Нахил ──
                case LegControlPayload.AIM_LEFT  -> tip.adjustAim(-AIM_STEP, 0f);
                case LegControlPayload.AIM_RIGHT -> tip.adjustAim(AIM_STEP, 0f);
                case LegControlPayload.AIM_UP    -> tip.adjustAim(0f, AIM_STEP);
                case LegControlPayload.AIM_DOWN  -> tip.adjustAim(0f, -AIM_STEP);
                // ── Захоплення ──
                case LegControlPayload.GRAB    -> tryGrab(level, tip, player);
                case LegControlPayload.RELEASE -> tryRelease(level, tip, player);
                // ── Клешня ──
                case LegControlPayload.CLAW_OPEN       -> tip.clawOpen();
                case LegControlPayload.CLAW_CLOSE      -> tip.clawClose();
                case LegControlPayload.CLAW_ROLL_LEFT  -> tip.clawRollLeft();
                case LegControlPayload.CLAW_ROLL_RIGHT -> tip.clawRollRight();
                case LegControlPayload.CLAW_MODE       -> {
                    tip.cycleClawMode();
                    player.displayClientMessage(
                        Component.translatable("message.lwt.claw_mode_" + tip.getClawState().getMode().name().toLowerCase()),
                        true);
                }
                case LegControlPayload.CLAW_STATUS -> sendClawStatus(player, tip);
                // ── Сила захвату ──
                case LegControlPayload.GRIP_UP   -> { tip.clawGripAdjust(GRIP_STEP);  showGrip(player, tip); }
                case LegControlPayload.GRIP_DOWN -> { tip.clawGripAdjust(-GRIP_STEP); showGrip(player, tip); }
                default -> {}
            }
        });
    }

    /** Раз на пів секунди повідомляє клієнту, чи миша зараз керує великою клешнею. */
    public static void syncBuilderMode(ServerPlayer player) {
        if (player.tickCount % 10 != 0) return;
        ControlBlockEntity panel = findPanel(player);
        UUID legId = panel == null ? null : panel.getSelectedLegId();
        LegPartBlockEntity tip = legId == null ? null : LwtRegistry.findTip(legId);
        boolean on = tip != null && tip.isActive() && tip.isControllableTip()
            && tip.getClawSize() == ClawSize.LARGE;
        PacketDistributor.sendToPlayer(player, new BuilderModePayload(on));
    }

    private static void showGrip(ServerPlayer player, LegPartBlockEntity tip) {
        float grip = tip.getClawState().getGrip();
        Component msg;
        if (tip.hasGrabbed() && tip.getCurrentLoadKg() > 0) {
            float need = GripSlipSimulator.requiredGrip(tip.getClawSize(), tip.getCurrentLoadKg());
            msg = Component.translatable("message.lwt.claw_grip_load",
                String.format("%.0f", grip * 100), String.format("%.0f", need * 100));
        } else {
            msg = Component.translatable("message.lwt.claw_grip", String.format("%.0f", grip * 100));
        }
        player.displayClientMessage(msg, true);
    }

    private static void notifyGrabbed(ServerPlayer player, LegPartBlockEntity tip, String okKey) {
        double cap = GripSlipSimulator.holdCapacityKg(tip.getClawSize(), tip.getClawState().getGrip());
        boolean weak = tip.getCurrentLoadKg() > cap;
        player.displayClientMessage(Component.translatable(weak ? "message.lwt.claw_grip_weak" : okKey), true);
    }

    private static void sendClawStatus(ServerPlayer player, LegPartBlockEntity tip) {
        ClawSize size = tip.getClawSize();
        ClawState state = tip.getClawState();
        double loadKg = tip.getCurrentLoadKg();
        double maxKg  = size.maxWeightKg;

        float need = loadKg > 0 ? GripSlipSimulator.requiredGrip(size, loadKg) : 0f;
        String cling = tip.isClinging()
            ? String.format(" | CLINGING (%.0f kg, immovable)", tip.getClingWeightKg()) : "";
        String msg = String.format(
            "[%s] Load: %.0f/%.0f kg | Grip: %.0f%% (need >= %.0f%%) | Roll: %.0f° | Mode: %s%s",
            size.id.toUpperCase(),
            loadKg, maxKg,
            state.getGrip() * 100,
            need * 100,
            state.getRoll(),
            state.getMode().name(),
            cling
        );
        player.displayClientMessage(Component.literal(msg), false);
    }

    // ─── findPanel ───────────────────────────────────────────────────────────

    private static ControlBlockEntity findPanel(ServerPlayer player) {
        GlobalPos gp = LwtRegistry.getController(player.getUUID());
        if (gp == null || player.getServer() == null) return null;
        ServerLevel lvl = player.getServer().getLevel(gp.dimension());
        if (lvl == null || !lvl.isLoaded(gp.pos())) return null;
        BlockEntity be = lvl.getBlockEntity(gp.pos());
        if (be instanceof ControlBlockEntity ctrl
                && ctrl.isRemoteActive()
                && player.getUUID().equals(ctrl.getControllerId())) {
            return ctrl;
        }
        LwtRegistry.clearController(player.getUUID(), gp);
        return null;
    }

    private static boolean isProtectedBlock(BlockState state) {
        return state.getBlock() instanceof LegPartBlock
            || ControlMultiblock.isPartOfStructure(state.getBlock());
    }

    // ─── tryGrab ─────────────────────────────────────────────────────────────

    private static void tryGrab(Level level, LegPartBlockEntity tip, ServerPlayer player) {
        if (tip.isClinging()) {
            player.displayClientMessage(
                Component.translatable("message.lwt.claw_already_clinging"), true);
            return;
        }
        if (tip.hasGrabbed()) {
            player.displayClientMessage(
                Component.translatable("message.lwt.leg_already_holding"), true);
            return;
        }

        // Режим PUSH — відштовхує, не захоплює
        if (tip.getClawState().getMode() == ClawState.Mode.PUSH) {
            tryPush(level, tip, player);
            return;
        }

        // Клешня має бути відкрита для захвату
        if (tip.getClawState().isFullyClosed()) {
            player.displayClientMessage(
                Component.translatable("message.lwt.claw_must_be_open"), true);
            return;
        }

        Vec3 tipPos = tip.getTipWorldPos();
        ClawSize size = tip.getClawSize();
        AABB box = new AABB(tipPos, tipPos).inflate(0.8 + size.maxEntityBbWidth * 0.5);

        // 1) ItemEntity
        for (Entity e : level.getEntities((Entity) null, box)) {
            if (e instanceof ItemEntity itemEnt) {
                double w = 10.0; // предмет дуже легкий
                if (w > size.maxWeightKg) continue;
                tip.setGrabbedItem(itemEnt.getItem(), w);
                itemEnt.discard();
                notifyGrabbed(player, tip, "message.lwt.leg_grabbed_item");
                return;
            }
        }

        // 2) Сутності/контрапції (надто важкі/великі — запам'ятовуємо, клешня лише причепиться)
        Entity heavyEntity = null;
        for (Entity e : level.getEntities((Entity) null, box)) {
            if (e instanceof Player || !e.isAlive()) continue;
            if (!tip.canLiftEntity(e)) {
                if (heavyEntity == null) heavyEntity = e;
                continue;
            }
            double w = ClawSize.entityWeight(e.getBbWidth(), e.getBbHeight());
            tip.setGrabbedEntity(e.getUUID(), w);
            e.setNoGravity(true);
            notifyGrabbed(player, tip, "message.lwt.leg_grabbed_entity");
            return;
        }

        // 3) Блок
        BlockPos grabPos = tip.findBlockAtClaw();
        BlockState state = level.getBlockState(grabPos);
        float hardness = state.getDestroySpeed(level, grabPos);
        if (!state.isAir() && state.getFluidState().isEmpty()
                && !isProtectedBlock(state) && hardness >= 0 && hardness < 50) {

            double bw = ClawSize.blockWeight(state, level, grabPos);

            // Надто важкий блок: клешня чіпляється, але зрушити його не може
            if (!tip.canLiftWeight(bw)) {
                tip.clingToBlock(grabPos, bw);
                player.displayClientMessage(
                    Component.translatable("message.lwt.claw_clinging",
                        String.format("%.0f", bw), String.format("%.0f", size.maxWeightKg)), true);
                return;
            }

            // Надто сильний захват ламає легкі блоки (< 10 кг)
            if (GripSlipSimulator.isCrushed(bw, tip.getClawState().getGrip())) {
                level.destroyBlock(grabPos, false);
                player.displayClientMessage(
                    Component.translatable("message.lwt.claw_crushed"), true);
                return;
            }

            BlockEntity be = level.getBlockEntity(grabPos);
            CompoundTag data = null;
            if (be != null) {
                data = be.saveWithFullMetadata(level.registryAccess());
                level.removeBlockEntity(grabPos);
            }
            level.setBlock(grabPos, Blocks.AIR.defaultBlockState(), 3);
            tip.setGrabbedBlock(state, data, bw);
            notifyGrabbed(player, tip, "message.lwt.leg_grabbed_block");
            return;
        }

        // Важка сутність поруч — причіплюємось до неї
        if (heavyEntity != null) {
            double w = ClawSize.entityWeight(heavyEntity.getBbWidth(), heavyEntity.getBbHeight());
            tip.clingToEntity(heavyEntity, w);
            player.displayClientMessage(
                Component.translatable("message.lwt.claw_clinging",
                    String.format("%.0f", w), String.format("%.0f", size.maxWeightKg)), true);
            return;
        }

        player.displayClientMessage(Component.translatable("message.lwt.leg_grab_fail"), true);
    }

    // ─── tryPush ─────────────────────────────────────────────────────────────

    private static void tryPush(Level level, LegPartBlockEntity tip, ServerPlayer player) {
        Vec3 tipPos   = tip.getTipWorldPos();
        Vec3 pushDir  = tip.getWorldAimDirection();
        ClawSize size = tip.getClawSize();
        double force  = 0.5 + size.gripForce * 0.8; // велика клешня відштовхує сильніше

        AABB box = new AABB(tipPos, tipPos).inflate(1.0 + size.maxEntityBbWidth * 0.3);
        List<Entity> targets = level.getEntities((Entity) null, box);
        boolean hit = false;
        for (Entity e : targets) {
            if (e instanceof Player || !e.isAlive()) continue;
            e.setDeltaMovement(e.getDeltaMovement().add(pushDir.scale(force)));
            e.hurtMarked = true;
            hit = true;
        }
        player.displayClientMessage(
            Component.translatable(hit ? "message.lwt.claw_pushed" : "message.lwt.leg_grab_fail"),
            true);
    }

    // ─── tryRelease ──────────────────────────────────────────────────────────

    private static void tryRelease(Level level, LegPartBlockEntity tip, ServerPlayer player) {
        Vec3 tipPos = tip.getTipWorldPos();

        if (tip.isClinging()) {
            tip.releaseCling();
            player.displayClientMessage(Component.translatable("message.lwt.claw_unstuck"), true);
            return;
        }

        if (tip.hasGrabbedItem()) {
            ItemStack stack = tip.takeGrabbedItem();
            level.addFreshEntity(new ItemEntity(level, tipPos.x, tipPos.y, tipPos.z, stack));
            player.displayClientMessage(Component.translatable("message.lwt.leg_released"), true);
            return;
        }

        if (tip.getGrabbedEntity() != null) {
            tip.releaseEntity();
            player.displayClientMessage(Component.translatable("message.lwt.leg_released"), true);
            return;
        }

        BlockState held = tip.getGrabbedState();
        if (held != null) {
            CompoundTag data = tip.getGrabbedBlockData();
            BlockPos target = tip.findPlacePos();
            if (level.getBlockState(target).canBeReplaced() && !level.isOutsideBuildHeight(target)) {
                level.setBlock(target, held, 3);
                if (data != null) {
                    BlockEntity be = level.getBlockEntity(target);
                    if (be != null) be.loadWithComponents(data, level.registryAccess());
                }
            } else {
                level.addFreshEntity(new ItemEntity(level, tipPos.x, tipPos.y, tipPos.z,
                    new ItemStack(held.getBlock())));
            }
            tip.clearGrabbedBlock();
            player.displayClientMessage(Component.translatable("message.lwt.leg_released"), true);
            return;
        }

        player.displayClientMessage(Component.translatable("message.lwt.leg_nothing_held"), true);
    }
}
