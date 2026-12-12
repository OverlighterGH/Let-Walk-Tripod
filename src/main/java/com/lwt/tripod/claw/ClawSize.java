package com.lwt.tripod.claw;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Розмір клешні — визначається НАЙБІЛЬШИМ штоком у ланцюзі (а не сумарною довжиною).
 *
 *             виліт штока  вантаж   рух    висування  модель
 *  small         2 бл.     200 кг   x1.5     0.30      x0.7
 *  medium        5 бл.     800 кг   x1.0     0.20      x1.3
 *  large        10 бл.    3000 кг   x0.5     0.12      x2.2
 */
public enum ClawSize {

    SMALL(
        "small",
        /* maxWeightKg */  200.0,
        /* aimSpeedMult */ 1.5f,
        /* gripForce */    0.4f,
        /* maxEntBbWidth*/ 0.8f,
        /* extendStep   */ 0.30f,
        /* modelScale   */ 0.7f
    ),
    MEDIUM(
        "medium",
        /* maxWeightKg */  800.0,
        /* aimSpeedMult */ 1.0f,
        /* gripForce */    0.7f,
        /* maxEntBbWidth*/ 1.6f,
        /* extendStep   */ 0.20f,
        /* modelScale   */ 1.3f
    ),
    LARGE(
        "large",
        /* maxWeightKg */  3000.0,
        /* aimSpeedMult */ 0.5f,
        /* gripForce */    1.0f,
        /* maxEntBbWidth*/ 4.0f,
        /* extendStep   */ 0.12f,
        /* modelScale   */ 2.2f
    );

    public final String id;
    public final double maxWeightKg;
    public final float aimSpeedMult;
    public final float gripForce;
    public final float maxEntityBbWidth;

    /** На скільки блоків нога висувається за один пакет (кожні 2 тіки). */
    public final float extendStep;
    /** Масштаб 3D-моделі клешні. */
    public final float modelScale;

    ClawSize(String id, double maxWeightKg, float aimSpeedMult, float gripForce, float maxEntityBbWidth,
             float extendStep, float modelScale) {
        this.id = id;
        this.maxWeightKg = maxWeightKg;
        this.aimSpeedMult = aimSpeedMult;
        this.gripForce = gripForce;
        this.maxEntityBbWidth = maxEntityBbWidth;
        this.extendStep = extendStep;
        this.modelScale = modelScale;
    }

    /** Скільки кг «важить» блок на одиницю твердості. */
    private static final double KG_PER_HARDNESS = 150.0;
    /** Мінімальна вага будь-якого блоку (кг). */
    private static final double MIN_BLOCK_KG = 2.0;

    /** Вага за твердістю: трава/квіти/смолоскипи ≈ 2 кг, земля ≈ 75, камінь ≈ 225 кг. */
    public static double blockWeight(float hardness) {
        return Math.max(MIN_BLOCK_KG, hardness * KG_PER_HARDNESS);
    }

    /** Вага конкретного блоку. Неповні блоки (килими, панелі, смолоскипи…) вчетверо легші. */
    public static double blockWeight(BlockState state, BlockGetter level, BlockPos pos) {
        double w = blockWeight(state.getDestroySpeed(level, pos));
        if (!state.isCollisionShapeFullBlock(level, pos)) w = Math.max(MIN_BLOCK_KG, w * 0.25);
        return w;
    }

    public static double entityWeight(float bbWidth, float bbHeight) {
        return bbWidth * bbHeight * 200.0;
    }

    /** Розмір клешні за вильотом одного штока (див. LegPartBlockEntity.shaftReach). */
    public static ClawSize fromShaftReach(float reach) {
        if (reach >= 10f) return LARGE;
        if (reach >= 5f)  return MEDIUM;
        return SMALL;
    }

    public String translationKey() {
        return "lwt.claw_size." + id;
    }
}
