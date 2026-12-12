package com.lwt.tripod.network;

import com.lwt.tripod.block.LegPartBlock;
import com.lwt.tripod.block.entity.LegPartBlockEntity;
import com.lwt.tripod.claw.ClawSize;
import com.lwt.tripod.multiblock.ControlMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Велика клешня: вибір блока зі сховища, ламання та встановлення. */
final class BuilderActions {
    private static final int OIL_PER_BLOCK = 25;

    private BuilderActions() {}

    /** Блоки у сховищах → їхня кількість. */
    private static Map<Item, Integer> blocks(List<IItemHandler> storages) {
        Map<Item, Integer> out = new LinkedHashMap<>();
        for (IItemHandler h : storages) {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (s.getItem() instanceof BlockItem) out.merge(s.getItem(), s.getCount(), Integer::sum);
            }
        }
        return out;
    }

    private static void say(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    static void scroll(LegPartBlockEntity tip, ServerPlayer player, int step) {
        Map<Item, Integer> found = blocks(tip.findStorages());
        if (found.isEmpty()) { say(player, "message.lwt.no_blocks"); return; }
        List<Item> items = List.copyOf(found.keySet());
        int now = 0;
        for (int i = 0; i < items.size(); i++) {
            if (BuiltInRegistries.ITEM.getKey(items.get(i)).toString().equals(tip.getSelectedItem())) now = i;
        }
        Item next = items.get(Math.floorMod(now + step, items.size()));
        tip.setSelectedItem(BuiltInRegistries.ITEM.getKey(next).toString());
        say(player, "message.lwt.selected", next.getDescription(), found.get(next),
            items.indexOf(next) + 1, items.size());
    }

    static void breakBlock(LegPartBlockEntity tip, ServerPlayer player) {
        if (!(tip.getLevel() instanceof ServerLevel level)) return;
        List<IItemHandler> storages = tip.findStorages();
        if (storages.isEmpty()) { say(player, "message.lwt.no_storage"); return; }
        BlockPos pos = tip.findBlockAtClaw();
        BlockState state = level.getBlockState(pos);
        float hardness = state.getDestroySpeed(level, pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || hardness < 0 || hardness >= 50
                || state.getBlock() instanceof LegPartBlock
                || ControlMultiblock.isPartOfStructure(state.getBlock())
                || ClawSize.blockWeight(state, level, pos) > tip.getClawSize().maxWeightKg
                || !level.mayInteract(player, pos)
                || NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled()) {
            say(player, "message.lwt.cant_break");
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
            state, level, pos, be, player, new ItemStack(Items.NETHERITE_PICKAXE));
        for (ItemStack drop : drops) {
            if (!insert(storages, drop, true).isEmpty()) { say(player, "message.lwt.storage_full"); return; }
        }
        if (!tip.useOil(OIL_PER_BLOCK)) { say(player, "message.lwt.no_oil"); return; }
        level.destroyBlock(pos, false);
        Vec3 at = tip.getTipWorldPos();
        for (ItemStack drop : drops) {
            ItemStack rest = insert(storages, drop.copy(), false);
            if (!rest.isEmpty()) level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, rest));
        }
        say(player, "message.lwt.broken");
    }

    private static ItemStack insert(List<IItemHandler> storages, ItemStack stack, boolean simulate) {
        ItemStack rest = stack;
        for (IItemHandler h : storages) {
            if (rest.isEmpty()) break;
            rest = ItemHandlerHelper.insertItemStacked(h, rest, simulate);
        }
        return rest;
    }

    static void placeBlock(LegPartBlockEntity tip, ServerPlayer player) {
        if (!(tip.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = tip.findPlacePos();
        for (IItemHandler h : tip.findStorages()) {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (!(s.getItem() instanceof BlockItem item)
                        || !BuiltInRegistries.ITEM.getKey(item).toString().equals(tip.getSelectedItem())
                        || h.extractItem(i, 1, true).isEmpty()) continue;
                BlockState state = item.getBlock().defaultBlockState();
                // двері, ліжка й високі рослини складаються з двох блоків — не ставимо
                if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        || state.hasProperty(BlockStateProperties.BED_PART)
                        || level.isOutsideBuildHeight(pos)
                        || !level.getBlockState(pos).canBeReplaced()
                        || !level.mayInteract(player, pos)
                        || !state.canSurvive(level, pos)
                        || !level.isUnobstructed(state, pos, CollisionContext.empty())) {
                    say(player, "message.lwt.cant_place");
                    return;
                }
                if (!tip.useOil(OIL_PER_BLOCK)) { say(player, "message.lwt.no_oil"); return; }
                ItemStack taken = h.extractItem(i, 1, false);
                if (taken.isEmpty()) return;
                level.setBlock(pos, state, 3);
                BlockItem.updateCustomBlockEntityTag(level, player, pos, taken);
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null) { be.applyComponentsFromItemStack(taken); be.setChanged(); }
                say(player, "message.lwt.placed", item.getDescription());
                return;
            }
        }
        say(player, "message.lwt.pick_block");
    }
}
