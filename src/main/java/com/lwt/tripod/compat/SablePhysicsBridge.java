package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Міст інтеграції із Sable та Sable: Physics Compat.
 * Розраховує опорний імпульс стопи трипода при контакті з поверхнею суб-рівня або світу.
 */
public final class SablePhysicsBridge {
    public static final double DEFAULT_DAMPING = 1.80;

    private SablePhysicsBridge() {}

    public static void init() {
        LwtMod.LOGGER.info("[LWT!] Initializing Sable + Sable: Physics Compat footstep contact solver.");
    }

    public static Vec3 solveFootContactImpulse(Level level, BlockPos footPos, Vec3 legVelocity, double damping) {
        boolean solidSupport = !level.getBlockState(footPos.below()).isAir();
        if (!solidSupport) {
            return Vec3.ZERO;
        }
        double effectiveDamping = Math.max(0.1, damping);
        return new Vec3(0.0, Math.max(0.0, -legVelocity.y) * effectiveDamping + 0.08, 0.0);
    }
}
