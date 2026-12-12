package com.lwt.tripod;

import com.lwt.tripod.compat.ModCompatBridge;
import com.lwt.tripod.entity.TripodWalkerEntity;
import com.lwt.tripod.item.TripodCoreItem;
import com.lwt.tripod.registry.ModBlockEntities;
import com.lwt.tripod.network.ModNetwork;
import com.lwt.tripod.registry.ModBlocks;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import com.lwt.tripod.registry.LwtRegistry;
import com.lwt.tripod.registry.LwtExtras;
import com.lwt.tripod.block.entity.LegPartBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(LwtMod.MOD_ID)
public class LwtMod {
    public static final String MOD_ID = "lwt";
    public static final String SHORT_NAME = "LWT!";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    public static final DeferredHolder<Item, Item> TRIPOD_CORE_ITEM =
        ITEMS.register("tripod_core", () -> new TripodCoreItem(new Item.Properties().stacksTo(16)));

    public static final DeferredHolder<Item, Item> TRIPOD_LEG_ACTUATOR =
        ITEMS.registerSimpleItem("tripod_leg_actuator", new Item.Properties().stacksTo(16));

    public static final DeferredHolder<EntityType<?>, EntityType<TripodWalkerEntity>> TRIPOD_WALKER =
        ENTITIES.register("tripod_walker", () -> EntityType.Builder
            .<TripodWalkerEntity>of(TripodWalkerEntity::new, MobCategory.MISC)
            .sized(2.2f, 5.0f)
            .clientTrackingRange(10)
            .updateInterval(1)
            .build("tripod_walker"));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB =
        CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + MOD_ID))
            .icon(() -> TRIPOD_CORE_ITEM.get().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(TRIPOD_CORE_ITEM.get());
                output.accept(TRIPOD_LEG_ACTUATOR.get());

                output.accept(LwtExtras.OIL_BUCKET.get());
                output.accept(LwtExtras.CHUNK_ANCHOR.get());

                output.accept(ModBlocks.LEG_BASE.get());

                output.accept(ModBlocks.SHAFT_SOLID_SMALL.get());
                output.accept(ModBlocks.SHAFT_SOLID_MEDIUM.get());
                output.accept(ModBlocks.SHAFT_SOLID_LARGE.get());
                output.accept(ModBlocks.SHAFT_FLUID_SMALL.get());
                output.accept(ModBlocks.SHAFT_FLUID_MEDIUM.get());
                output.accept(ModBlocks.SHAFT_FLUID_LARGE.get());

                output.accept(ModBlocks.TIP_FLUID_PASSIVE.get());
                output.accept(ModBlocks.TIP_FLUID_CONTROLLABLE.get());
                output.accept(ModBlocks.TIP_SHAFT_PASSIVE.get());
                output.accept(ModBlocks.TIP_SHAFT_CONTROLLABLE.get());
                output.accept(ModBlocks.TIP_MULTI_PASSIVE.get());
                output.accept(ModBlocks.TIP_MULTI_CONTROLLABLE.get());

                output.accept(ModBlocks.CONTROL_BLOCK_SINGLE.get());
                output.accept(ModBlocks.CONTROL_BLOCK_MULTI.get());
                output.accept(ModBlocks.CONTROL_SCREEN.get());
                output.accept(ModBlocks.CONTROL_CASING.get());
            })
            .build());

    public LwtMod(IEventBus modEventBus, ModContainer modContainer) {
        ITEMS.register(modEventBus);
        ENTITIES.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);

        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        LwtExtras.register(modEventBus);

        modEventBus.addListener(this::registerCapabilities);
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) ModNetwork.syncBuilderMode(p);
        });

        modEventBus.addListener(this::onCommonSetup);
        modEventBus.addListener(ModNetwork::register);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LwtRegistry.clear());
    }

    /** Труби можна підводити до будь-якої частини ноги — олива йде в наконечник. */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.LEG_PART.get(),
            (be, side) -> {
                LegPartBlockEntity tip = be.findChainTip();
                return tip != null && tip.needsOil() ? tip.getOil() : null;
            });
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModCompatBridge.verifyRequiredEcosystem();
            LOGGER.info("[{}] Let Walk Tripod! v0.7.4", SHORT_NAME);
        });
    }
}
