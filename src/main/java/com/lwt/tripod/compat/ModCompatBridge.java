package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.neoforged.fml.ModList;

import java.util.List;

/** Опціональна інтеграція з екосистемою Create Aeronautics. Усі перевірки виконуються напряму через ModList. */
public final class ModCompatBridge {
    private static final List<String> KNOWN_MODS = List.of(
        "aeronautics", "create", "sable", "sablephysicscompat",
        "sodium", "vista", "moonlight", "glass"
    );

    private ModCompatBridge() {}

    public static void verifyRequiredEcosystem() {
        for (String id : KNOWN_MODS) {
            if (isLoaded(id)) {
                LwtMod.LOGGER.info("[LWT!] Detected ecosystem mod: {}", id);
            } else {
                LwtMod.LOGGER.info("[LWT!] Optional mod not present: {}", id);
            }
        }

        if (isAeronauticsLoaded()) {
            AeronauticsContraptionBridge.init();
        }
        if (isCreateLoaded()) {
            KineticPowerBridge.init();
        }
        if (isSableLoaded() && isSablePhysicsCompatLoaded()) {
            SablePhysicsBridge.init();
        }
        if (isGlassRemasteredLoaded()) {
            GlassProjectionBridge.init();
        }
    }

    public static boolean isLoaded(String modId) {
        ModList list = ModList.get();
        return list != null && list.isLoaded(modId);
    }

    public static boolean isAeronauticsLoaded() { return isLoaded("aeronautics"); }
    public static boolean isCreateLoaded() { return isLoaded("create"); }
    public static boolean isSableLoaded() { return isLoaded("sable"); }
    public static boolean isSablePhysicsCompatLoaded() { return isLoaded("sablephysicscompat"); }
    public static boolean isSodiumLoaded() { return isLoaded("sodium"); }
    public static boolean isVistaLoaded() { return isLoaded("vista"); }
    public static boolean isMoonlightLoaded() { return isLoaded("moonlight"); }
    public static boolean isGlassRemasteredLoaded() { return isLoaded("glass"); }
}
