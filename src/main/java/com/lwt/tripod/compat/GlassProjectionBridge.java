package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;

/**
 * Міст інтеграції з G.L.A.S.S Remastered (modId = "glass") та Vista + Moonlight Lib.
 * Забезпечує сумісність просторових проєкцій на склі кабіни трипода з суб-рівнями Sable і рендером Sodium.
 */
public final class GlassProjectionBridge {
    private GlassProjectionBridge() {}

    public static void init() {
        LwtMod.LOGGER.info(
            "[LWT!] G.L.A.S.S Remastered active (Vista={}, Moonlight={}, Sable={}).",
            ModCompatBridge.isVistaLoaded(),
            ModCompatBridge.isMoonlightLoaded(),
            ModCompatBridge.isSableLoaded()
        );
    }
}
