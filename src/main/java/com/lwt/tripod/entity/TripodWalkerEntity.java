package com.lwt.tripod.entity;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.compat.AeronauticsContraptionBridge;
import com.lwt.tripod.compat.SablePhysicsBridge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Крокуючий трипод.
 * ПКМ — почати/зупинити ходьбу. Shift+ПКМ — забрати назад як «Ядро трипода».
 */
public class TripodWalkerEntity extends Entity {
    private static final EntityDataAccessor<Boolean> WALKING =
        SynchedEntityData.defineId(TripodWalkerEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double WALK_SPEED = 0.08;

    private double gaitPhase = 0.0;
    private float currentRpm = (float) TripodLegKinematics.BASE_KINETIC_RPM;

    public TripodWalkerEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WALKING, false);
    }

    public boolean isWalking() {
        return this.entityData.get(WALKING);
    }

    public void setWalking(boolean walking) {
        this.entityData.set(WALKING, walking);
    }

    /** Висота підйому на сходинку (викликається ванільним Entity#move, якщо метод існує в цій версії). */
    public float maxUpStep() {
        return (float) TripodLegKinematics.STEP_HEIGHT * 0.5f;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (!level().isClientSide) {
                if (!player.getAbilities().instabuild) {
                    this.spawnAtLocation(LwtMod.TRIPOD_CORE_ITEM.get());
                }
                this.discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!level().isClientSide) {
            boolean now = !isWalking();
            setWalking(now);
            player.displayClientMessage(Component.translatable(
                now ? "message.lwt.walker_start" : "message.lwt.walker_stop"), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void tick() {
        super.tick();

        // Анімація кроку (на обох сторонах, керується синхронізованим прапорцем).
        if (isWalking()) {
            double cycleRate = AeronauticsContraptionBridge.computeKineticStepScale(currentRpm);
            gaitPhase = (gaitPhase + cycleRate * 0.05) % 1.0;
        }

        // Фізика — лише на сервері; клієнт отримує позицію пакетами.
        if (level().isClientSide) {
            return;
        }

        Vec3 motion = getDeltaMovement();
        double vy = motion.y;
        if (!this.isNoGravity()) {
            vy -= 0.04;
        }
        double vx = motion.x;
        double vz = motion.z;

        if (isWalking()) {
            Vec3 dir = Vec3.directionFromRotation(0.0F, this.getYRot());
            vx = dir.x * WALK_SPEED;
            vz = dir.z * WALK_SPEED;
        }

        Vec3 next = new Vec3(vx, vy, vz);
        Vec3 contactImpulse = SablePhysicsBridge.solveFootContactImpulse(
            level(), blockPosition(), next, TripodLegKinematics.SABLE_DAMPING
        );
        if (contactImpulse.lengthSqr() > 0.0) {
            next = next.add(contactImpulse.scale(0.05));
        }

        this.setDeltaMovement(next);
        this.move(MoverType.SELF, this.getDeltaMovement());

        if (this.horizontalCollision) {
            // Упираємось у стіну — зупиняємось, щоб не «буксувати».
            setWalking(false);
        }

        Vec3 after = this.getDeltaMovement();
        if (this.onGround()) {
            this.setDeltaMovement(isWalking() ? after.multiply(1.0, 0.0, 1.0) : after.multiply(0.82, 0.0, 0.82));
        } else {
            this.setDeltaMovement(after.multiply(0.98, 0.98, 0.98));
        }
    }

    public double getLegPhase(int legIndex) {
        int safeIdx = Math.floorMod(legIndex, 3);
        return (gaitPhase + TripodLegKinematics.PHASE_OFFSETS[safeIdx]) % 1.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.gaitPhase = tag.getDouble("GaitPhase");
        if (tag.contains("KineticRpm")) {
            this.currentRpm = tag.getFloat("KineticRpm");
        }
        setWalking(tag.getBoolean("Walking"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putDouble("GaitPhase", this.gaitPhase);
        tag.putFloat("KineticRpm", this.currentRpm);
        tag.putBoolean("Walking", isWalking());
    }
}
