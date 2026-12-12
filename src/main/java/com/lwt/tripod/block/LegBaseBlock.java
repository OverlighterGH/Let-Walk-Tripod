package com.lwt.tripod.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * База ноги. FACING = напрям виходу штока.
 * Ставиться на будь-яку сторону (вниз, вгору, 4 боки): FACING = грань, по якій клікнули.
 * Вся логіка з'єднання/кінетики успадкована від {@link LegPartBlock}.
 */
public class LegBaseBlock extends LegPartBlock {

    public static final MapCodec<LegBaseBlock> CODEC = simpleCodec(LegBaseBlock::new);

    private static final VoxelShape SHAPE_DOWN  = Block.box(2, 0, 2, 14, 6, 14);
    private static final VoxelShape SHAPE_UP    = Block.box(2, 10, 2, 14, 16, 14);
    private static final VoxelShape SHAPE_NORTH = Block.box(2, 2, 0, 14, 14, 6);
    private static final VoxelShape SHAPE_SOUTH = Block.box(2, 2, 10, 14, 14, 16);
    private static final VoxelShape SHAPE_WEST  = Block.box(0, 2, 2, 6, 14, 14);
    private static final VoxelShape SHAPE_EAST  = Block.box(10, 2, 2, 16, 14, 14);

    public LegBaseBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case DOWN  -> SHAPE_DOWN;
            case UP    -> SHAPE_UP;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST  -> SHAPE_WEST;
            case EAST  -> SHAPE_EAST;
        };
    }
}
