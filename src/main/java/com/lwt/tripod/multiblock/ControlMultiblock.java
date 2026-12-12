package com.lwt.tripod.multiblock;

import com.lwt.tripod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Патерн мультиблоку пульта: 2 (висота) × 2 (довжина) × 1 (ширина).
 *
 * Схема (якщо FACING = NORTH, дивимось з півдня):
 *
 *   Верхній ряд (y+1):  [ SCREEN ] [ CONTROL ]
 *   Нижній ряд (y  ):   [ CASING ] [ CASING  ]
 *
 * CONTROL — контролер (single або multi).
 * SCREEN  — екран.
 * CASING  — декоративний корпус.
 *
 * Структура може бути повернута в будь-який горизонтальний бік.
 */
public final class ControlMultiblock {

    public record Structure(
        BlockPos controllerPos,
        BlockPos screenPos,
        List<BlockPos> casingPositions,
        Direction facing,
        boolean multiCamera
    ) {}

    private ControlMultiblock() {}

    /**
     * Спроба зібрати мультиблок навколо контролера.
     * Повертає Structure якщо патерн знайдено, інакше null.
     */
    public static Structure tryForm(Level level, BlockPos controllerPos, Direction facing) {
        // Вектор «вперед» (довжина) і «вгору»
        Direction forward = facing;
        Direction up = Direction.UP;

        // Позиції відносно контролера:
        // Контролер стоїть у «задній-верхній» комірці.
        // Екран — попереду контролера (той самий y).
        // Два casing — знизу від екрана і знизу від контролера.

        BlockPos screenPos   = controllerPos.relative(forward);
        BlockPos casingBack  = controllerPos.below();
        BlockPos casingFront = screenPos.below();

        if (!isScreen(level, screenPos)) return null;
        if (!isCasing(level, casingBack)) return null;
        if (!isCasing(level, casingFront)) return null;

        BlockState controllerState = level.getBlockState(controllerPos);
        boolean multi = controllerState.is(ModBlocks.CONTROL_BLOCK_MULTI.get());

        List<BlockPos> casings = new ArrayList<>(2);
        casings.add(casingBack);
        casings.add(casingFront);

        return new Structure(controllerPos, screenPos, casings, facing, multi);
    }

    /**
     * Перевіряє всі 4 горизонтальні напрямки від контролера.
     */
    public static Structure tryFormAnyDirection(Level level, BlockPos controllerPos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            Structure s = tryForm(level, controllerPos, dir);
            if (s != null) return s;
        }
        return null;
    }

    public static boolean isController(BlockState state) {
        return state.is(ModBlocks.CONTROL_BLOCK_SINGLE.get())
            || state.is(ModBlocks.CONTROL_BLOCK_MULTI.get());
    }

    public static boolean isScreen(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.CONTROL_SCREEN.get());
    }

    public static boolean isCasing(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.CONTROL_CASING.get());
    }

    public static boolean isPartOfStructure(Block block) {
        return block == ModBlocks.CONTROL_BLOCK_SINGLE.get()
            || block == ModBlocks.CONTROL_BLOCK_MULTI.get()
            || block == ModBlocks.CONTROL_SCREEN.get()
            || block == ModBlocks.CONTROL_CASING.get();
    }
}
