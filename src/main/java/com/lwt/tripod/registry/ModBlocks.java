package com.lwt.tripod.registry;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.block.ControlBlock;
import com.lwt.tripod.block.LegBaseBlock;
import com.lwt.tripod.block.LegPartBlock;
import com.lwt.tripod.block.SimpleDirectionalBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Усі блоки модульної ноги та системи управління LWT!
 * Частина 1 + 2.
 */
public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LwtMod.MOD_ID);
    public static final DeferredRegister.Items BLOCK_ITEMS = DeferredRegister.createItems(LwtMod.MOD_ID);

    // ─── База ноги ───────────────────────────────────────────────────────────
    public static final DeferredBlock<Block> LEG_BASE = registerBlock("leg_base",
        () -> new LegBaseBlock(metalProps()));

    // ─── Штоки ───────────────────────────────────────────────────────────────
    public static final DeferredBlock<Block> SHAFT_SOLID_SMALL  = registerLegPart("shaft_solid_small");
    public static final DeferredBlock<Block> SHAFT_SOLID_MEDIUM = registerLegPart("shaft_solid_medium");
    public static final DeferredBlock<Block> SHAFT_SOLID_LARGE  = registerLegPart("shaft_solid_large");

    public static final DeferredBlock<Block> SHAFT_FLUID_SMALL  = registerLegPart("shaft_fluid_small");
    public static final DeferredBlock<Block> SHAFT_FLUID_MEDIUM = registerLegPart("shaft_fluid_medium");
    public static final DeferredBlock<Block> SHAFT_FLUID_LARGE  = registerLegPart("shaft_fluid_large");

    // ─── Наконечники ─────────────────────────────────────────────────────────
    public static final DeferredBlock<Block> TIP_FLUID_PASSIVE       = registerLegPart("tip_fluid_passive");
    public static final DeferredBlock<Block> TIP_FLUID_CONTROLLABLE  = registerLegPart("tip_fluid_controllable");
    public static final DeferredBlock<Block> TIP_SHAFT_PASSIVE       = registerLegPart("tip_shaft_passive");
    public static final DeferredBlock<Block> TIP_SHAFT_CONTROLLABLE  = registerLegPart("tip_shaft_controllable");
    public static final DeferredBlock<Block> TIP_MULTI_PASSIVE       = registerLegPart("tip_multi_passive");
    public static final DeferredBlock<Block> TIP_MULTI_CONTROLLABLE  = registerLegPart("tip_multi_controllable");

    // ─── Система управління ──────────────────────────────────────────────────
    public static final DeferredBlock<Block> CONTROL_BLOCK_SINGLE = registerBlock("control_block_single",
        () -> new ControlBlock(metalProps()));
    public static final DeferredBlock<Block> CONTROL_BLOCK_MULTI  = registerBlock("control_block_multi",
        () -> new ControlBlock(metalProps()));
    public static final DeferredBlock<Block> CONTROL_SCREEN       = registerSimple("control_screen");
    public static final DeferredBlock<Block> CONTROL_CASING       = registerSimple("control_casing");

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private static BlockBehaviour.Properties metalProps() {
        return BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(3.0f, 5.0f)
            .sound(SoundType.METAL)
            .requiresCorrectToolForDrops();
    }

    private static DeferredBlock<Block> registerLegPart(String name) {
        return registerBlock(name, () -> new LegPartBlock(metalProps()));
    }

    private static DeferredBlock<Block> registerSimple(String name) {
        return registerBlock(name, () -> new SimpleDirectionalBlock(metalProps()));
    }

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> block) {
        DeferredBlock<T> deferred = BLOCKS.register(name, block);
        BLOCK_ITEMS.register(name, () -> new BlockItem(deferred.get(), new Item.Properties()));
        return deferred;
    }

    private ModBlocks() {}
}
