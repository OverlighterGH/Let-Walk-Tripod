package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.compat.ModCompatBridge;
import com.lwt.tripod.registry.ModBlockEntities;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = LwtMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LwtClientSetup {
    public static final ResourceLocation ANIMATED_LOGO_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "textures/gui/lwt_logo_anim.png");

    public static final int LOGO_FRAMES = 32;
    public static final int FRAME_TICKS = 2;

    private LwtClientSetup() {}

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TripodWalkerModel.LAYER, TripodWalkerModel::createBodyLayer);
        event.registerLayerDefinition(ClawModel.LAYER, ClawModel::createLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LwtMod.TRIPOD_WALKER.get(), TripodWalkerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LEG_PART.get(), LegHoseRenderer::new);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> LwtMod.LOGGER.info(
            "[LWT!] Client setup ready. Sodium={}, Vista={}, Moonlight={}, GLASS={}",
            ModCompatBridge.isSodiumLoaded(),
            ModCompatBridge.isVistaLoaded(),
            ModCompatBridge.isMoonlightLoaded(),
            ModCompatBridge.isGlassRemasteredLoaded()
        ));
    }
}
