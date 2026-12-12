package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Міст інтеграції між LWT! та Create Aeronautics + Create.
 *
 * v0.7:
 *  - isGrabbableContraption: залишилось без змін (перевірка в LegPartBlockEntity)
 *  - estimateContraptionMassKg: грубо оцінює масу контрапції за її розміром.
 *    Велика клешня (LARGE, 3000 кг) потрібна для захвату контрапцій.
 *  - applyKineticTorque: залишилось як утилітна функція для взаємодії з Create-фізикою.
 */
public final class AeronauticsContraptionBridge {
    private AeronauticsContraptionBridge() {}

    public static void init() {
        LwtMod.LOGGER.info("[LWT!] Binding Create Aeronautics & Create kinetic tripod contraption host.");
    }

    public static double computeKineticStepScale(float createRpm) {
        float clampedRpm = Math.max(0.0f, Math.min(256.0f, Math.abs(createRpm)));
        return (clampedRpm / 60.0) * 1.6;
    }

    public static Vec3 computeContraptionTorqueBias(Vec3 desiredVelocity, double chassisMass) {
        return desiredVelocity.scale(Math.max(0.1, 1.0 / Math.max(1.0, chassisMass * 0.02)));
    }

    /**
     * Чи це велика сутність Create / Aeronautics (контрапція), яку нога може захопити.
     * Захоплення дозволяється лише для LARGE клешні (перевіряє LegPartBlockEntity).
     */
    public static boolean isGrabbableContraption(Entity entity) {
        String name = entity.getClass().getName();
        return name.startsWith("com.simibubi.create.content.contraptions")
            || name.contains(".aeronautics.");
    }

    /**
     * Груба оцінка «ваги» контрапції у кг за її bounding box.
     * Використовується для перевірки ClawSize.maxWeightKg.
     * Результат > 3000 → лише LARGE-клешня.
     */
    public static double estimateContraptionMassKg(Entity entity) {
        float vol = entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight();
        return vol * 150.0; // 150 кг за кубічний метр
    }

    /**
     * Чи підтримується інтеграція Create (клас доступний у classpath)?
     * Якщо false — кінетика недоступна, нога не може стати активною.
     */
    public static boolean isCreateAvailable() {
        try {
            Class.forName("com.simibubi.create.Create");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
