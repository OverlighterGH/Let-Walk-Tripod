package com.lwt.tripod.block;

import com.lwt.tripod.block.entity.ControlBlockEntity;
import com.lwt.tripod.compat.VistaCassetteHelper;
import com.lwt.tripod.registry.LwtExtras;
import com.lwt.tripod.registry.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Блок управління (single / multi).
 * ПКМ з касетою — вставити в слот.
 * Shift+ПКМ — вийняти касету / перемкнути remote.
 * Порожній ПКМ — статус.
 */
public class ControlBlock extends DirectionalBlock implements EntityBlock {

    public static final MapCodec<ControlBlock> CODEC = simpleCodec(ControlBlock::new);

    public ControlBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) scheduleAssemble(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ControlBlockEntity control) control.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) scheduleAssemble(level, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof ControlBlockEntity control)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        control.tryAssemble();

        // Вставити касету
        if (VistaCassetteHelper.isHollowCassette(stack)) {
            if (!control.isAssembled()) {
                player.displayClientMessage(Component.translatable("message.lwt.control_not_assembled"), true);
                return ItemInteractionResult.CONSUME;
            }
            boolean bound = VistaCassetteHelper.getBoundLeg(stack) != null;
            if (control.insertCassette(stack)) {
                player.displayClientMessage(Component.translatable(
                    bound ? "message.lwt.cassette_inserted_panel" : "message.lwt.cassette_inserted_unbound"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.lwt.cassette_slots_full"), true);
            }
            return ItemInteractionResult.CONSUME;
        }

        // Якір чанків у руці — налаштування радіуса прогрузки на пульті
        if (stack.is(LwtExtras.CHUNK_ANCHOR.get())) {
            int side = control.cycleChunkRadius() * 2 + 1;
            player.displayClientMessage(Component.translatable("message.lwt.chunk_radius", side, side * side), true);
            return ItemInteractionResult.CONSUME;
        }

        // Shift — вийняти касету або toggle remote
        if (player.isShiftKeyDown()) {
            if (control.getCassetteCount() > 0) {
                ItemStack extracted = control.extractLastCassette();
                if (!extracted.isEmpty()) {
                    // віддаємо завжди (у касети є дані прив'язки)
                    if (!player.getInventory().add(extracted)) {
                        player.drop(extracted, false);
                    }
                    player.displayClientMessage(Component.translatable("message.lwt.cassette_removed"), true);
                    return ItemInteractionResult.CONSUME;
                }
            }
            // Немає касет — toggle remote не спрацює без них
            player.displayClientMessage(control.getStatusMessage(), true);
            return ItemInteractionResult.CONSUME;
        }

        // Звичайний ПКМ без предмета / з іншим предметом:
        // якщо є касети і зібрано — toggle remote, інакше статус
        if (control.isAssembled() && control.getCassetteCount() > 0 && stack.isEmpty()) {
            boolean ok = control.toggleRemote(player.getUUID());
            if (ok) {
                player.displayClientMessage(
                    Component.translatable(
                        control.isRemoteActive()
                            ? "message.lwt.control_remote_started"
                            : "message.lwt.control_remote_stopped"
                    ), true);
            } else {
                player.displayClientMessage(control.getStatusMessage(), true);
            }
            return ItemInteractionResult.CONSUME;
        }

        player.displayClientMessage(control.getStatusMessage(), true);
        return ItemInteractionResult.CONSUME;
    }

    private void scheduleAssemble(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ControlBlockEntity control) {
            control.tryAssemble();
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControlBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.CONTROL.get(), ControlBlockEntity::serverTick);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static <E extends BlockEntity, A extends BlockEntity> BlockEntityTicker<A> createTickerHelper(
        BlockEntityType<A> actual, BlockEntityType<E> expected, BlockEntityTicker<? super E> ticker) {
        return expected == actual ? (BlockEntityTicker<A>) ticker : null;
    }
}
