package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.registry.LwtExtras;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Вигляд оливи в трубах і баках: текстура води з бурштиновим відтінком. */
@EventBusSubscriber(modid = LwtMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class OilClient {
    private OilClient() {}

    @SubscribeEvent
    public static void register(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_still");
            }
            @Override public ResourceLocation getFlowingTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_flow");
            }
            @Override public int getTintColor() { return 0xFFC8871E; }
        }, LwtExtras.OIL_TYPE.get());
    }
}
