package com.lwt.tripod.entity;

/**
 * Параметри 3-опорної кінематики ходи для Let Walk Tripod! (LWT!).
 * Значення синхронізуються зі студією LWT!.
 */
public final class TripodLegKinematics {
    public static final double STRIDE_LENGTH = 4.20;
    public static final double STEP_HEIGHT = 2.00;
    public static final double BASE_KINETIC_RPM = 12.0;
    public static final double SABLE_DAMPING = 1.80;
    public static final double CHASSIS_HEIGHT = 5.00;
    public static final double SWING_DUTY = 0.34;
    public static final double[] PHASE_OFFSETS = {0.0, 1.0 / 3.0, 2.0 / 3.0};

    private TripodLegKinematics() {}

    public static double sampleFootLiftY(double normalizedCycle) {
        double wrapped = normalizedCycle - Math.floor(normalizedCycle);
        if (wrapped >= SWING_DUTY) {
            return 0.0;
        }
        double u = wrapped / SWING_DUTY;
        return Math.sin(Math.PI * u) * STEP_HEIGHT;
    }

    public static double sampleFootForwardX(double normalizedCycle) {
        double wrapped = normalizedCycle - Math.floor(normalizedCycle);
        if (wrapped < SWING_DUTY) {
            double u = wrapped / SWING_DUTY;
            double sweep = 0.5 - 0.5 * Math.cos(Math.PI * u);
            return (sweep - 0.5) * STRIDE_LENGTH;
        }
        double u = (wrapped - SWING_DUTY) / (1.0 - SWING_DUTY);
        return (0.5 - u) * STRIDE_LENGTH;
    }
}
