package com.lwt.tripod.compat;

import com.lwt.tripod.LwtMod;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/**
 * Кораблі Create Aeronautics — це суб-рівні Sable: їхні блоки лежать у далеких
 * «локальних» координатах, а сутності та земля — у світових. Цей міст переводить
 * одні в інші (через Sable Companion, рефлексією — без жорсткої залежності).
 * Без Sable всі методи повертають вхідну точку без змін.
 */
public final class SableSubLevels {

    private static Object companion;
    private static Method getContaining, logicalPose, toWorld, normalToWorld;

    static {
        try {
            Class<?> api = Class.forName("dev.ryanhcode.sable.companion.SableCompanion");
            Class<?> access = Class.forName("dev.ryanhcode.sable.companion.SubLevelAccess");
            Class<?> pose = Class.forName("dev.ryanhcode.sable.companion.math.Pose3dc");
            getContaining = api.getMethod("getContaining", Level.class, Vec3i.class);
            logicalPose = access.getMethod("logicalPose");
            toWorld = pose.getMethod("transformPosition", Vec3.class);
            normalToWorld = pose.getMethod("transformNormal", Vec3.class);
            companion = api.getField("INSTANCE").get(null);
        } catch (ClassNotFoundException e) {
            companion = null; // Sable не встановлено
        } catch (ReflectiveOperationException e) {
            LwtMod.LOGGER.warn("[LWT!] Sable API changed, ship support disabled", e);
            companion = null;
        }
    }

    private SableSubLevels() {}

    private static Object poseAt(Level level, Vec3i at) throws ReflectiveOperationException {
        if (companion == null || level == null) return null;
        Object sub = getContaining.invoke(companion, level, at);
        return sub == null ? null : logicalPose.invoke(sub);
    }

    /** Локальна точка (поруч із блоком {@code origin}) → світова. */
    public static Vec3 toWorld(Level level, Vec3i origin, Vec3 local) {
        try {
            Object pose = poseAt(level, origin);
            return pose == null ? local : (Vec3) toWorld.invoke(pose, local);
        } catch (ReflectiveOperationException e) {
            return local;
        }
    }

    /** Локальний напрямок → світовий (враховує нахил корабля). */
    public static Vec3 directionToWorld(Level level, Vec3i origin, Vec3 local) {
        try {
            Object pose = poseAt(level, origin);
            return pose == null ? local : (Vec3) normalToWorld.invoke(pose, local);
        } catch (ReflectiveOperationException e) {
            return local;
        }
    }
}
