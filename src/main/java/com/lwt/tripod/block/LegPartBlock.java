package com.lwt.tripod.block;

import com.lwt.tripod.block.entity.LegPartBlockEntity;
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
 * Шток або наконечник (базу ноги успадковує {@link LegBaseBlock}).
 * Шток/наконечник, поставлений торцем до ланцюга, автоматично бере його напрям.
 * ПКМ з vista:hollow_cassette по КЕРОВАНОМУ наконечнику — прив'язує касету до ноги
 * (касету потім вставляють у блок управління). Порожній ПКМ — статус.
 */
public class LegPartBlock extends DirectionalBlock implements EntityBlock {

    public static final MapCodec<LegPartBlock> CODEC = simpleCodec(LegPartBlock::new);

    public LegPartBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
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
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction clicked = context.getClickedFace();

        // 1) пробуємо продовжити ланцюг: спершу з боку, по якому клікнули, потім з решти сторін
        Direction[] order = new Direction[6];
        order[0] = clicked;
        int n = 1;
        for (Direction d : Direction.values()) if (d != clicked) order[n++] = d;

        for (Direction d : order) {
            BlockState behind = level.getBlockState(pos.relative(d.getOpposite()));
            if (behind.getBlock() instanceof LegPartBlock
                && behind.hasProperty(FACING)
                && behind.getValue(FACING) == d
                && !isTip(behind)) {
                return this.defaultBlockState().setValue(FACING, d);
            }
        }
        // 2) інакше — від поверхні, по якій клікнули
        return this.defaultBlockState().setValue(FACING, clicked);
    }

    private static boolean isTip(BlockState s) {
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return path.startsWith("tip_");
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
        // BlockEntity вже існує — на відміну від onPlace
        if (!level.isClientSide) {
            tryConnect(level, pos);
            for (Direction dir : Direction.values()) tryConnect(level, pos.relative(dir));
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) tryConnect(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof LegPartBlockEntity leg) leg.dropHeld(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof LegPartBlockEntity leg)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        leg.tryConnect();

        // Якір чанків: ПКМ по наконечнику — поставити, Shift+ПКМ порожньою рукою — зняти
        if (leg.getPartType() == LegPartBlockEntity.PartType.TIP) {
            if (stack.is(LwtExtras.CHUNK_ANCHOR.get()) && !leg.hasAnchor()) {
                leg.installAnchor();
                if (!player.getAbilities().instabuild) stack.shrink(1);
                player.displayClientMessage(Component.translatable("message.lwt.anchor_on"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (stack.isEmpty() && player.isShiftKeyDown() && leg.hasAnchor()) {
                leg.removeAnchor();
                if (!player.getAbilities().instabuild)
                    player.getInventory().placeItemBackInInventory(new ItemStack(LwtExtras.CHUNK_ANCHOR.get()));
                player.displayClientMessage(Component.translatable("message.lwt.anchor_off"), true);
                return ItemInteractionResult.CONSUME;
            }
        }

        // Прив'язка касети до ноги (як прив'язка до камери Vista)
        if (leg.isControllableTip() && VistaCassetteHelper.isHollowCassette(stack)) {
            if (!leg.hasLegId()) {
                player.displayClientMessage(Component.translatable("message.lwt.leg_not_connected"), true);
            } else {
                VistaCassetteHelper.bindToLeg(stack, leg.getLegId());
                player.displayClientMessage(Component.translatable("message.lwt.cassette_bound"), true);
            }
            return ItemInteractionResult.CONSUME;
        }

        player.displayClientMessage(leg.getStatusMessage(), true);
        return ItemInteractionResult.CONSUME;
    }

    private static void tryConnect(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof LegPartBlockEntity leg) leg.tryConnect();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LegPartBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return type == ModBlockEntities.LEG_PART.get()
            ? (BlockEntityTicker<T>) (BlockEntityTicker<LegPartBlockEntity>) LegPartBlockEntity::serverTick
            : null;
    }
}
