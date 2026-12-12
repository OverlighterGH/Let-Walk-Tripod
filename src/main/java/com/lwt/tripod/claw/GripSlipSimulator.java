package com.lwt.tripod.claw;

/**
 * Фізика захвату: ковзання при слабкій силі та роздавлювання при надто сильній.
 * Викликається у серверному тіку LegPartBlockEntity.
 *
 *  - Утримувана вага = maxWeightKg клешні × сила захвату (0..1).
 *  - Якщо вантаж важчий за те, що тримає захват → кожні SLIP_CHECK_INTERVAL тіків
 *    є шанс, що вантаж вирветься. Чим більший дефіцит сили — тим вищий шанс.
 *  - Якщо сила ≥ CRUSH_GRIP, а блок легший за FRAGILE_KG (10 кг) — він ламається.
 */
public final class GripSlipSimulator {

    /** Блоки легші за це (кг) ламаються при надмірному стисканні. */
    public static final double FRAGILE_KG = 10.0;
    /** Сила захвату, починаючи з якої крихкі блоки ламаються. */
    public static final float CRUSH_GRIP = 0.80f;

    private static final int SLIP_CHECK_INTERVAL = 10; // двічі на секунду

    private int tickCounter = 0;

    /** Скільки кг клешня реально втримає при поточній силі захвату. */
    public static double holdCapacityKg(ClawSize size, float grip) {
        return size.maxWeightKg * grip;
    }

    /** Мінімальна сила захвату [0..1], потрібна щоб вантаж не зісковзував. */
    public static float requiredGrip(ClawSize size, double loadKg) {
        return (float) Math.min(1.0, Math.max(0.0, loadKg / size.maxWeightKg));
    }

    /** Чи роздавить такий захват цей блок. */
    public static boolean isCrushed(double blockKg, float grip) {
        return blockKg > 0 && blockKg < FRAGILE_KG && grip >= CRUSH_GRIP;
    }

    /**
     * Має викликатись щотіка.
     * @return true, якщо вантаж ковзнув і має бути відпущений
     */
    public boolean tick(double loadKg, ClawSize size, float grip, java.util.Random rng) {
        tickCounter++;
        if (tickCounter < SLIP_CHECK_INTERVAL) return false;
        tickCounter = 0;

        if (loadKg <= 0) return false;
        double capacity = holdCapacityKg(size, grip);
        if (loadKg <= capacity) return false;

        double deficit = (loadKg - capacity) / loadKg;      // 0..1
        double slipChance = Math.min(1.0, 0.10 + deficit * 1.2);
        return rng.nextDouble() < slipChance;
    }

    public void reset() { tickCounter = 0; }
}
