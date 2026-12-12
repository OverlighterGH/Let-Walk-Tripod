package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * М'яка робота з vista:hollow_cassette без жорсткої залежності від Vista.
 */
public final class VistaCassetteHelper {

    public static final String HOLLOW_CASSETTE_ID = "vista:hollow_cassette";
    /** Ключ у custom_data касети: до якої ноги вона прив'язана. */
    private static final String TAG_LEG = "lwt_leg_id";

    private VistaCassetteHelper() {}

    public static boolean isVistaLoaded() {
        return ModCompatBridge.isVistaLoaded();
    }

    public static boolean isHollowCassette(ItemStack stack) {
        if (stack.isEmpty()) return false;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && HOLLOW_CASSETTE_ID.equals(key.toString());
    }

    /**
     * Створює ItemStack hollow_cassette, якщо Vista є в грі.
     * Інакше — порожній стек.
     */
    public static ItemStack createHollowCassette() {
        if (!isVistaLoaded()) return ItemStack.EMPTY;
        try {
            ResourceLocation id = ResourceLocation.parse(HOLLOW_CASSETTE_ID);
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == null || item == BuiltInRegistries.ITEM.get(ResourceLocation.parse("minecraft:air"))) {
                return ItemStack.EMPTY;
            }
            return new ItemStack(item);
        } catch (Exception e) {
            LwtMod.LOGGER.warn("[LWT!] Failed to create vista:hollow_cassette: {}", e.getMessage());
            return ItemStack.EMPTY;
        }
    }

    public static boolean matchesCassetteId(ItemStack stack) {
        return isHollowCassette(stack);
    }

    /** Прив'язує касету до ноги (дані кладуться в custom_data і не чіпають компоненти Vista). */
    public static void bindToLeg(ItemStack stack, UUID legId) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(TAG_LEG, legId));
    }

    @Nullable
    public static UUID getBoundLeg(ItemStack stack) {
        if (stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        return tag.hasUUID(TAG_LEG) ? tag.getUUID(TAG_LEG) : null;
    }
}
