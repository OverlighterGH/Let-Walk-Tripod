package com.lwt.tripod.claw;

/**
 * Поточний стан клешні — відкрита/закрита, кут обертання, режим роботи.
 * Зберігається у LegPartBlockEntity і синхронізується на клієнт.
 */
public final class ClawState {

    public enum Mode {
        /** Звичайний захват (pick & place). */
        GRAB,
        /** Режим свердління — клешня обертається і повільно руйнує блок. */
        DRILL,
        /** Режим відштовхування — клешня відштовхує сутності (не захоплює). */
        PUSH
    }

    /** Кут відкриття клешні [0=повністю закрита .. 1=повністю відкрита]. */
    private float openFraction = 1.0f;

    /** Обертання клешні навколо осі «ноги» [−180 .. 180] градусів. */
    private float roll = 0f;

    /** Поточний режим роботи. */
    private Mode mode = Mode.GRAB;

    /**
     * Сила захвату, яку виставляє оператор [0..1] (клавіші GRIP_UP / GRIP_DOWN).
     *  - надто мала → вантаж зісковзує (див. GripSlipSimulator);
     *  - дуже велика (≥ CRUSH_GRIP) → легкі блоки (&lt; 10 кг) ламаються.
     */
    private float grip = 0.5f;

    // ─── Геттери ─────────────────────────────────────────────────────────────

    public float getOpenFraction()  { return openFraction; }
    public float getRoll()          { return roll; }
    public Mode  getMode()          { return mode; }
    public float getGrip()          { return grip; }

    public boolean isFullyClosed()  { return openFraction < 0.05f; }
    public boolean isFullyOpen()    { return openFraction > 0.95f; }

    // ─── Мутатори ────────────────────────────────────────────────────────────

    /** Відкриває клешню на delta (0..1). Повертає true якщо стан змінився. */
    public boolean open(float delta) {
        float old = openFraction;
        openFraction = Math.min(1.0f, openFraction + delta);
        return openFraction != old;
    }

    /** Закриває клешню на delta. Повертає true якщо стан змінився. */
    public boolean close(float delta) {
        float old = openFraction;
        openFraction = Math.max(0.0f, openFraction - delta);
        return openFraction != old;
    }

    /** Змінює силу захвату на delta (результат обрізається до [0..1], крок 1%). */
    public boolean adjustGrip(float delta) {
        float old = grip;
        grip = Math.round(Math.max(0f, Math.min(1f, grip + delta)) * 100f) / 100f;
        return grip != old;
    }

    /** Обертає клешню. Повертає true якщо стан змінився. */
    public boolean addRoll(float delta) {
        float old = roll;
        roll = ((roll + delta + 180f) % 360f) - 180f;
        return roll != old;
    }

    /** Перемикає режим роботи. */
    public void cycleMode() {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
    }

    public void setMode(Mode m) { this.mode = m; }

    // ─── NBT ─────────────────────────────────────────────────────────────────

    public net.minecraft.nbt.CompoundTag save() {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putFloat("OpenFraction", openFraction);
        tag.putFloat("Roll", roll);
        tag.putString("Mode", mode.name());
        tag.putFloat("Grip", grip);
        return tag;
    }

    public void load(net.minecraft.nbt.CompoundTag tag) {
        openFraction = tag.getFloat("OpenFraction");
        roll         = tag.getFloat("Roll");
        grip         = tag.contains("Grip") ? tag.getFloat("Grip") : 0.5f;
        try { mode = Mode.valueOf(tag.getString("Mode")); }
        catch (IllegalArgumentException ignored) { mode = Mode.GRAB; }
    }
}
