package com.lwt.tripod.entity;

import net.minecraft.world.phys.Vec3;

/**
 * Проста verlet-симуляція гнучкого «шланга» ноги: ланцюг із NODES вузлів,
 * перший вузол закріплений на наконечнику, останній тягнеться до цілі,
 * решта провисає під гравітацією.
 * Не залежить від Create/Sable — працює у світових координатах.
 */
public final class HoseSimulator {

    public static final int NODES = 8;
    private static final int ITERATIONS = 6;
    private static final double DAMPING = 0.92;
    private static final double GRAVITY = 0.018;
    private static final double END_PULL = 0.30;

    private final double[] p = new double[NODES * 3];
    private final double[] prev = new double[NODES * 3];
    private boolean initialised = false;

    public boolean isInitialised() { return initialised; }

    /** Масив x,y,z по кожному вузлу (живий, не копія). */
    public double[] positions() { return p; }

    public void load(double[] data) {
        if (data == null || data.length != p.length) return;
        System.arraycopy(data, 0, p, 0, p.length);
        System.arraycopy(data, 0, prev, 0, p.length);
        initialised = true;
    }

    public Vec3 endNode() {
        int i = (NODES - 1) * 3;
        return new Vec3(p[i], p[i + 1], p[i + 2]);
    }

    /** Повертає сумарне зміщення вузлів за цей крок (для визначення «заспокоєння»). */
    public double step(Vec3 anchor, Vec3 target, double length) {
        double seg = Math.max(0.0, length) / (NODES - 1);

        if (!initialised) {
            for (int i = 0; i < NODES; i++) {
                double t = i / (double) (NODES - 1);
                p[i * 3]     = anchor.x + (target.x - anchor.x) * t;
                p[i * 3 + 1] = anchor.y + (target.y - anchor.y) * t;
                p[i * 3 + 2] = anchor.z + (target.z - anchor.z) * t;
            }
            System.arraycopy(p, 0, prev, 0, p.length);
            initialised = true;
        }

        double[] start = p.clone();

        for (int i = 1; i < NODES; i++) {
            for (int c = 0; c < 3; c++) {
                int idx = i * 3 + c;
                double v = (p[idx] - prev[idx]) * DAMPING;
                prev[idx] = p[idx];
                p[idx] += v;
            }
            p[i * 3 + 1] -= GRAVITY;
        }

        for (int it = 0; it < ITERATIONS; it++) {
            p[0] = anchor.x; p[1] = anchor.y; p[2] = anchor.z;

            for (int i = 0; i < NODES - 1; i++) {
                int a = i * 3;
                int b = (i + 1) * 3;
                double dx = p[b] - p[a];
                double dy = p[b + 1] - p[a + 1];
                double dz = p[b + 2] - p[a + 2];
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist < 1.0e-9) continue;
                double diff = (dist - seg) / dist;
                double wa = (i == 0) ? 0.0 : 0.5;
                double wb = (i == 0) ? 1.0 : 0.5;
                p[a]     += dx * diff * wa;
                p[a + 1] += dy * diff * wa;
                p[a + 2] += dz * diff * wa;
                p[b]     -= dx * diff * wb;
                p[b + 1] -= dy * diff * wb;
                p[b + 2] -= dz * diff * wb;
            }

            int e = (NODES - 1) * 3;
            p[e]     += (target.x - p[e])     * END_PULL;
            p[e + 1] += (target.y - p[e + 1]) * END_PULL;
            p[e + 2] += (target.z - p[e + 2]) * END_PULL;
        }

        p[0] = anchor.x; p[1] = anchor.y; p[2] = anchor.z;

        double moved = 0.0;
        for (int i = 0; i < p.length; i++) moved += Math.abs(p[i] - start[i]);
        return moved;
    }
}
