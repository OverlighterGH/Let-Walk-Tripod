package com.lwt.tripod.registry;

import com.lwt.tripod.LwtMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Гідравлічна олива, якір чанків і квиток на прогрузку. */
public final class LwtExtras {
    private static final DeferredRegister<FluidType> TYPES =
        DeferredRegister.create(NeoForgeRegistries.FLUID_TYPES, LwtMod.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS =
        DeferredRegister.create(Registries.FLUID, LwtMod.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LwtMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LwtMod.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> OIL_TYPE = TYPES.register("hydraulic_oil",
        () -> new FluidType(FluidType.Properties.create()
            .descriptionId("fluid_type.lwt.hydraulic_oil").density(870).viscosity(2000)));
    public static final DeferredHolder<Fluid, FlowingFluid> OIL =
        FLUIDS.register("hydraulic_oil", () -> new BaseFlowingFluid.Source(props()));
    public static final DeferredHolder<Fluid, FlowingFluid> OIL_FLOWING =
        FLUIDS.register("flowing_hydraulic_oil", () -> new BaseFlowingFluid.Flowing(props()));
    public static final DeferredBlock<LiquidBlock> OIL_BLOCK = BLOCKS.register("hydraulic_oil",
        () -> new LiquidBlock(OIL.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)));
    public static final DeferredItem<Item> OIL_BUCKET = ITEMS.register("hydraulic_oil_bucket",
        () -> new BucketItem(OIL.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    public static final DeferredItem<Item> CHUNK_ANCHOR =
        ITEMS.registerSimpleItem("chunk_anchor", new Item.Properties().stacksTo(16));

    public static final TicketController CHUNKS = new TicketController(
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "claw"));

    private LwtExtras() {}

    private static BaseFlowingFluid.Properties props() {
        return new BaseFlowingFluid.Properties(OIL_TYPE, OIL, OIL_FLOWING)
            .bucket(OIL_BUCKET).block(OIL_BLOCK);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((RegisterTicketControllersEvent e) -> e.register(CHUNKS));
    }
}
