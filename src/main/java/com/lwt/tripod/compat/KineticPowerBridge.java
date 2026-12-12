package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;

/**
 * М'яка інтеграція з Create: читає швидкість (RPM) з сусідніх KineticBlockEntity
 * через рефлексію, щоб не мати жорсткої залежності від Create.
 *
 * Якщо Create не встановлено — завжди повертає 0.
 */
public final class KineticPowerBridge {

    private static boolean createPresent = false;
    private static boolean resolved = false;
    private static Method getSpeedMethod = null;
    private static Class<?> kineticBeClass = null;

    private KineticPowerBridge() {}

    public static void init() {
        resolve();
        if (createPresent) {
            LwtMod.LOGGER.info("[LWT!] KineticPowerBridge: Create kinetic speed reader ready.");
        } else {
            LwtMod.LOGGER.info("[LWT!] KineticPowerBridge: Create not present — kinetic power disabled.");
        }
    }

    private static void resolve() {
        if (resolved) return;
        resolved = true;
        if (!ModCompatBridge.isCreateLoaded()) {
            createPresent = false;
            return;
        }
        try {
            // Create 6.x / NeoForge 1.21
            kineticBeClass = Class.forName("com.simibubi.create.content.kinetics.base.KineticBlockEntity");
            getSpeedMethod = kineticBeClass.getMethod("getSpeed");
            createPresent = true;
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            // Спробуємо старіший пакет
            try {
                kineticBeClass = Class.forName("com.simibubi.create.content.contraptions.base.KineticTileEntity");
                getSpeedMethod = kineticBeClass.getMethod("getSpeed");
                createPresent = true;
            } catch (ClassNotFoundException | NoSuchMethodException e2) {
                LwtMod.LOGGER.warn("[LWT!] Could not resolve Create KineticBlockEntity — kinetic power unavailable.");
                createPresent = false;
            }
        }
    }

    public static boolean isCreateKineticAvailable() {
        resolve();
        return createPresent;
    }

    /**
     * Читає |RPM| з BlockEntity, якщо це Create kinetic.
     * Повертає 0 якщо Create немає або блок не кінетичний.
     */
    public static float readSpeed(BlockEntity be) {
        resolve();
        if (!createPresent || be == null || getSpeedMethod == null) return 0f;
        if (!kineticBeClass.isInstance(be)) return 0f;
        try {
            Object result = getSpeedMethod.invoke(be);
            if (result instanceof Float f) return Math.abs(f);
            if (result instanceof Number n) return Math.abs(n.floatValue());
        } catch (ReflectiveOperationException ignored) {}
        return 0f;
    }

    /**
     * Шукає кінетичну швидкість у сусідніх блоках навколо pos.
     * Повертає максимальне |RPM| серед сусідів.
     */
    public static float findAdjacentSpeed(Level level, BlockPos pos) {
        if (!isCreateKineticAvailable()) return 0f;
        float max = 0f;
        for (Direction dir : Direction.values()) {
            BlockEntity be = level.getBlockEntity(pos.relative(dir));
            float speed = readSpeed(be);
            if (speed > max) max = speed;
        }
        return max;
    }

    /**
     * Чи є достатня кінетична енергія (поріг ~8 RPM, як тихий мотор Create).
     */
    public static boolean hasPower(Level level, BlockPos pos) {
        return findAdjacentSpeed(level, pos) >= 8.0f;
    }

    public static float getRpm(Level level, BlockPos pos) {
        return findAdjacentSpeed(level, pos);
    }
}
