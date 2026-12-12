package com.lwt.tripod.registry;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.block.entity.ControlBlockEntity;
import com.lwt.tripod.block.entity.LegPartBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Реєстрація BlockEntity для пульта та частин ноги.
 * Частина 2.
 */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, LwtMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlBlockEntity>> CONTROL =
        BLOCK_ENTITIES.register("control", () ->
            BlockEntityType.Builder.of(
                ControlBlockEntity::new,
                ModBlocks.CONTROL_BLOCK_SINGLE.get(),
                ModBlocks.CONTROL_BLOCK_MULTI.get()
            ).build(null)
        );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LegPartBlockEntity>> LEG_PART =
        BLOCK_ENTITIES.register("leg_part", () ->
            BlockEntityType.Builder.of(
                LegPartBlockEntity::new,
                ModBlocks.LEG_BASE.get(),
                ModBlocks.SHAFT_SOLID_SMALL.get(),
                ModBlocks.SHAFT_SOLID_MEDIUM.get(),
                ModBlocks.SHAFT_SOLID_LARGE.get(),
                ModBlocks.SHAFT_FLUID_SMALL.get(),
                ModBlocks.SHAFT_FLUID_MEDIUM.get(),
                ModBlocks.SHAFT_FLUID_LARGE.get(),
                ModBlocks.TIP_FLUID_PASSIVE.get(),
                ModBlocks.TIP_FLUID_CONTROLLABLE.get(),
                ModBlocks.TIP_SHAFT_PASSIVE.get(),
                ModBlocks.TIP_SHAFT_CONTROLLABLE.get(),
                ModBlocks.TIP_MULTI_PASSIVE.get(),
                ModBlocks.TIP_MULTI_CONTROLLABLE.get()
            ).build(null)
        );

    private ModBlockEntities() {}
}
