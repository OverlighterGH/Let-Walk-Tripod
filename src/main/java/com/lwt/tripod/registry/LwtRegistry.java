package com.lwt.tripod.registry;

import com.lwt.tripod.block.entity.LegPartBlockEntity;
import net.minecraft.core.GlobalPos;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Серверний реєстр завантажених наконечників ніг та активних пультів.
 * Замінює повні скани блоків навколо гравця (які примусово вантажили чанки і лагали).
 */
public final class LwtRegistry {

    private static final Set<LegPartBlockEntity> TIPS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, GlobalPos> CONTROLLERS = new ConcurrentHashMap<>();

    private LwtRegistry() {}

    public static void addTip(LegPartBlockEntity tip) { TIPS.add(tip); }

    public static void removeTip(LegPartBlockEntity tip) { TIPS.remove(tip); }

    @Nullable
    public static LegPartBlockEntity findTip(UUID legId) {
        for (LegPartBlockEntity tip : TIPS) {
            if (!tip.isRemoved() && legId.equals(tip.getLegId())) return tip;
        }
        return null;
    }

    public static void setController(UUID player, GlobalPos panel) { CONTROLLERS.put(player, panel); }

    @Nullable
    public static GlobalPos getController(UUID player) { return CONTROLLERS.get(player); }

    public static void clearController(UUID player) { CONTROLLERS.remove(player); }

    /** Прибирає запис лише якщо він і досі вказує на цей пульт. */
    public static void clearController(UUID player, GlobalPos panel) {
        CONTROLLERS.remove(player, panel);
    }

    public static void clear() {
        TIPS.clear();
        CONTROLLERS.clear();
    }
}
