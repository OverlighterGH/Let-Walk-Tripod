package com.lwt.tripod.block.entity;

import com.lwt.tripod.claw.ClawSize;
import com.lwt.tripod.claw.ClawState;
import com.lwt.tripod.claw.GripSlipSimulator;
import com.lwt.tripod.compat.AeronauticsContraptionBridge;
import com.lwt.tripod.compat.KineticPowerBridge;
import com.lwt.tripod.compat.SableSubLevels;
import com.lwt.tripod.entity.HoseSimulator;
import com.lwt.tripod.registry.LwtRegistry;
import com.lwt.tripod.registry.ModBlockEntities;
import com.lwt.tripod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import com.lwt.tripod.registry.LwtExtras;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * BlockEntity для частин ноги (база, штоки, наконечники).
 *
 * НОВА функціональність (v0.7):
 *  - ClawSize: розмір клешні залежить від довжини ланцюга штоків.
 *    Малий → макс. 200 кг, швидкий, слабкий захват.
 *    Середній → 800 кг, стандартний.
 *    Великий → 3000 кг, повільний, максимальний захват.
 *  - ClawState: відкриття/закриття клешні, обертання (roll), режим (GRAB/DRILL/PUSH).
 *  - Сила захвату (ClawState.grip, клавіші GRIP_UP/GRIP_DOWN):
 *      слабка → вантаж зісковзує; дуже сильна → блоки легші за 10 кг ламаються.
 *  - Липке утримання: об'єкт важчий за можливості клешні — клешня чіпляється,
 *      але не може його зрушити (нога заблокована, поки не натиснути «Відпустити»).
 *  - Нові дії з пульта: CLAW_OPEN, CLAW_CLOSE, CLAW_ROLL_LEFT, CLAW_ROLL_RIGHT, CLAW_MODE.
 *  - Вага перевіряється перед захватом: не підніме надто важкий об'єкт.
 *  - Інтеграція з Create Aeronautics: великі контрапції захоплюються лише LARGE-клешнею.
 */
public class LegPartBlockEntity extends BlockEntity {

    public enum PartType { BASE, SHAFT, TIP }

    private static final float MIN_RPM           = 8.0f;
    private static final float BASE_REACH        = 2.0f;
    private static final float ABSOLUTE_MAX_EXT  = 32.0f;

    // ─── Базовий стан ноги ───────────────────────────────────────────────────
    private PartType partType  = PartType.BASE;
    private boolean connected  = false;
    private boolean chainComplete = false;
    private boolean powered    = false;
    private boolean active     = false;
    private float   currentRpm = 0f;

    @Nullable private UUID     legId        = null;
    @Nullable private BlockPos previousPart = null;
    @Nullable private BlockPos nextPart     = null;

    // ─── Керування ───────────────────────────────────────────────────────────
    private float extension    = 0f;
    private float maxExtension = BASE_REACH;
    private float aimYaw       = 0f;
    private float aimPitch     = 0f;
    private final HoseSimulator hose = new HoseSimulator();

    // ─── Клешня ──────────────────────────────────────────────────────────────
    private ClawSize clawSize         = ClawSize.SMALL;
    private final ClawState clawState = new ClawState();
    private final GripSlipSimulator slipSim = new GripSlipSimulator();
    /** Поточна «вага» захопленого вантажу (кг). */
    private double currentLoadKg      = 0.0;

    // ─── Липке утримання (занадто важкий об'єкт) ─────────────────────────────
    @Nullable private BlockPos clingPos    = null;
    @Nullable private UUID     clingEntity = null;
    @Nullable private Vec3     clingAnchor = null;
    private double clingWeightKg           = 0.0;

    // ─── Захоплене ───────────────────────────────────────────────────────────
    private ItemStack   grabbedItem       = ItemStack.EMPTY;
    @Nullable private UUID   grabbedEntity     = null;
    @Nullable private BlockState grabbedState  = null;
    @Nullable private CompoundTag grabbedBlockData = null;

    private final Random rng = new Random();

    // ─── Олива, якір чанків, вибраний блок ───────────────────────────────────
    public static final int TANK_MB = 4000;
    private final FluidTank oil = new FluidTank(TANK_MB, s -> s.getFluid() == LwtExtras.OIL.get()) {
        @Override protected void onContentsChanged() { setChanged(); }
    };
    private boolean anchor = false;
    private int chunkRadius = 0;
    private int forcedRadius = -1;
    private long forcedCenter = 0L;
    private String selectedItem = "";

    public FluidTank getOil() { return oil; }

    public boolean needsOil() {
        Block b = getBlockState().getBlock();
        return b == ModBlocks.TIP_FLUID_PASSIVE.get() || b == ModBlocks.TIP_FLUID_CONTROLLABLE.get();
    }

    /** Рідинна клешня витрачає оливу; інші працюють без неї. */
    public boolean useOil(int mb) {
        if (!needsOil()) return true;
        if (oil.getFluidAmount() < mb) return false;
        oil.drain(mb, IFluidHandler.FluidAction.EXECUTE);
        return true;
    }

    /** Наконечник ланцюга, до якого належить ця частина (для труб). */
    @Nullable
    public LegPartBlockEntity findChainTip() {
        LegPartBlockEntity cursor = this;
        for (int i = 0; cursor != null && i < 48; i++) {
            if (cursor.partType == PartType.TIP) return cursor;
            if (cursor.nextPart == null || level == null) return null;
            cursor = getLegBe(level, cursor.nextPart);
        }
        return null;
    }

    /** Усі сховища, що торкаються будь-якої частини ноги. */
    public List<IItemHandler> findStorages() {
        List<IItemHandler> out = new ArrayList<>();
        LegPartBlockEntity cursor = findBase();
        for (int i = 0; cursor != null && i < 48; i++) {
            for (Direction d : Direction.values()) {
                BlockPos p = cursor.worldPosition.relative(d);
                if (level.getBlockEntity(p) instanceof LegPartBlockEntity) continue;
                IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, p, d.getOpposite());
                if (h != null && !out.contains(h)) out.add(h);
            }
            cursor = cursor.nextPart == null ? null : getLegBe(level, cursor.nextPart);
        }
        return out;
    }

    public String getSelectedItem()            { return selectedItem; }
    public void setSelectedItem(String id)     { selectedItem = id; setChanged(); }

    public boolean hasAnchor()                 { return anchor; }
    public void installAnchor()                { anchor = true; setChanged(); updateChunks(); }
    public void removeAnchor()                 { anchor = false; updateChunks(); setChanged(); }
    public void setChunkRadius(int r) {
        int value = Math.max(0, Math.min(3, r));
        if (value != chunkRadius) { chunkRadius = value; setChanged(); updateChunks(); }
    }

    /** Тримає прогруженими чанки навколо клешні. */
    public void updateChunks() {
        if (!(level instanceof ServerLevel sl)) return;
        int radius = anchor ? chunkRadius : -1;
        long center = radius < 0 ? 0L : new ChunkPos(BlockPos.containing(getTipWorldPos())).toLong();
        if (radius == forcedRadius && center == forcedCenter) return;
        Set<Long> before = square(forcedCenter, forcedRadius);
        Set<Long> after = square(center, radius);
        for (long c : after) if (!before.contains(c)) force(sl, c, true);
        for (long c : before) if (!after.contains(c)) force(sl, c, false);
        forcedRadius = radius;
        forcedCenter = center;
        setChanged();
    }

    private void force(ServerLevel sl, long chunk, boolean add) {
        ChunkPos c = new ChunkPos(chunk);
        LwtExtras.CHUNKS.forceChunk(sl, worldPosition, c.x, c.z, add, true);
    }

    private static Set<Long> square(long center, int radius) {
        Set<Long> out = new HashSet<>();
        ChunkPos c = new ChunkPos(center);
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) out.add(ChunkPos.asLong(c.x + x, c.z + z));
        return out;
    }

    public LegPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LEG_PART.get(), pos, state);
        this.partType = detectType(state);
    }

    // ─── Тип блоку ───────────────────────────────────────────────────────────

    private static PartType detectType(BlockState state) {
        Block b = state.getBlock();
        if (b == ModBlocks.LEG_BASE.get()) return PartType.BASE;
        if (isTipBlock(b)) return PartType.TIP;
        return PartType.SHAFT;
    }

    private static boolean isTipBlock(Block b) {
        return b == ModBlocks.TIP_FLUID_PASSIVE.get()   || b == ModBlocks.TIP_FLUID_CONTROLLABLE.get()
            || b == ModBlocks.TIP_SHAFT_PASSIVE.get()   || b == ModBlocks.TIP_SHAFT_CONTROLLABLE.get()
            || b == ModBlocks.TIP_MULTI_PASSIVE.get()   || b == ModBlocks.TIP_MULTI_CONTROLLABLE.get();
    }

    private static float shaftReach(Block b) {
        if (b == ModBlocks.SHAFT_SOLID_SMALL.get()  || b == ModBlocks.SHAFT_FLUID_SMALL.get())  return 2.0f;
        if (b == ModBlocks.SHAFT_SOLID_MEDIUM.get() || b == ModBlocks.SHAFT_FLUID_MEDIUM.get()) return 5.0f;
        if (b == ModBlocks.SHAFT_SOLID_LARGE.get()  || b == ModBlocks.SHAFT_FLUID_LARGE.get())  return 10.0f;
        return 0f;
    }

    // ─── Геттери ─────────────────────────────────────────────────────────────

    public PartType getPartType()     { return partType; }
    public boolean  isConnected()     { return connected; }
    public boolean  isChainComplete() { return chainComplete; }
    public boolean  isPowered()       { return powered; }
    public boolean  isActive()        { return active; }
    public float    getCurrentRpm()   { return currentRpm; }
    public float    getExtension()    { return extension; }
    public float    getMaxExtension() { return maxExtension; }
    public ClawSize getClawSize()     { return clawSize; }
    public ClawState getClawState()   { return clawState; }
    public double   getCurrentLoadKg(){ return currentLoadKg; }
    @Nullable public UUID     getLegId()       { return legId; }
    @Nullable public BlockPos getPreviousPart(){ return previousPart; }
    @Nullable public BlockPos getNextPart()    { return nextPart; }

    public boolean isControllableTip() {
        if (partType != PartType.TIP) return false;
        Block b = getBlockState().getBlock();
        return b == ModBlocks.TIP_FLUID_CONTROLLABLE.get()
            || b == ModBlocks.TIP_SHAFT_CONTROLLABLE.get()
            || b == ModBlocks.TIP_MULTI_CONTROLLABLE.get();
    }

    public boolean hasLegId() { return legId != null; }

    // ─── Керування ногою ─────────────────────────────────────────────────────

    public void adjustExtension(float delta) {
        if (isClinging()) return;
        float old = extension;
        extension = Math.max(0f, Math.min(maxExtension, extension + delta));
        if (extension != old) { setChanged(); syncToClient(); }
    }

    /**
     * Нахил ноги (шланга).
     * Швидкість залежить від розміру клешні (велика рухається повільніше).
     */
    public void adjustAim(float yawDelta, float pitchDelta) {
        if (isClinging()) return;
        float mult = clawSize.aimSpeedMult;
        float oy = aimYaw, op = aimPitch;
        aimYaw   = Math.max(-100f, Math.min(100f,  aimYaw   + yawDelta   * mult));
        aimPitch = Math.max(-80f,  Math.min(80f,   aimPitch + pitchDelta * mult));
        if (oy != aimYaw || op != aimPitch) { setChanged(); syncToClient(); }
    }

    // ─── Клешня ──────────────────────────────────────────────────────────────

    /** Відкриває клешню (клавіша CLAW_OPEN). */
    public void clawOpen() {
        float delta = 0.08f * clawSize.aimSpeedMult; // менша клешня відкривається швидше
        if (clawState.open(delta)) { setChanged(); syncToClient(); }
    }

    /** Закриває клешню (клавіша CLAW_CLOSE). */
    public void clawClose() {
        float delta = 0.06f * clawSize.aimSpeedMult;
        if (clawState.close(delta)) { setChanged(); syncToClient(); }
    }

    /** Змінює силу захвату (клавіші GRIP_UP / GRIP_DOWN). */
    public void clawGripAdjust(float delta) {
        if (clawState.adjustGrip(delta)) { setChanged(); syncToClient(); }
    }

    /** Обертає клешню за годинниковою стрілкою. */
    public void clawRollRight() {
        float delta = 4.0f * clawSize.aimSpeedMult;
        if (clawState.addRoll(delta)) { setChanged(); syncToClient(); }
    }

    /** Обертає клешню проти годинникової стрілки. */
    public void clawRollLeft() {
        float delta = 4.0f * clawSize.aimSpeedMult;
        if (clawState.addRoll(-delta)) { setChanged(); syncToClient(); }
    }

    /** Перемикає режим роботи клешні (GRAB → DRILL → PUSH → GRAB). */
    public void cycleClawMode() {
        clawState.cycleMode();
        setChanged(); syncToClient();
    }

    // ─── Геометрія ───────────────────────────────────────────────────────────

    private Direction getFacing() {
        return getBlockState().hasProperty(BlockStateProperties.FACING)
            ? getBlockState().getValue(BlockStateProperties.FACING)
            : Direction.UP;
    }

    public Vec3 getHoseAnchor() {
        Direction f = getFacing();
        return new Vec3(
            worldPosition.getX() + 0.5 + f.getStepX() * 0.5,
            worldPosition.getY() + 0.5 + f.getStepY() * 0.5,
            worldPosition.getZ() + 0.5 + f.getStepZ() * 0.5);
    }

    public Vec3 getAimDirection() {
        Direction f = getFacing();
        Vec3 fwd = new Vec3(f.getStepX(), f.getStepY(), f.getStepZ());
        Vec3 ref  = (f.getAxis() == Direction.Axis.Y) ? new Vec3(0, 0, -1) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(ref).normalize();
        Vec3 up    = right.cross(fwd).normalize();
        double yaw   = Math.toRadians(aimYaw);
        double pitch = Math.toRadians(aimPitch);
        return fwd.scale(Math.cos(yaw) * Math.cos(pitch))
            .add(right.scale(Math.sin(yaw) * Math.cos(pitch)))
            .add(up.scale(Math.sin(pitch)))
            .normalize();
    }

    /** Точка між щелепами в координатах блока (на кораблі — локальні координати). */
    private Vec3 getTipLocalPos() {
        Vec3 end = (hose.isInitialised() && extension > 0.05f) ? hose.endNode() : getHoseAnchor();
        return end.add(getAimDirection().scale(0.6 * clawSize.modelScale));
    }

    /** Та сама точка у світі — для сутностей, предметів і землі. */
    public Vec3 getTipWorldPos() {
        return SableSubLevels.toWorld(level, worldPosition, getTipLocalPos());
    }

    public Vec3 getWorldAimDirection() {
        return SableSubLevels.directionToWorld(level, worldPosition, getAimDirection());
    }

    /**
     * Блок під клешнею: спершу на власному кораблі, потім у світі.
     * Перевіряє саму точку й блок під нею.
     */
    public BlockPos findBlockAtClaw() {
        BlockPos local = BlockPos.containing(getTipLocalPos());
        BlockPos world = BlockPos.containing(getTipWorldPos());
        for (int dy = 0; dy >= -1; dy--) {
            if (!level.getBlockState(local.above(dy)).isAir()) return local.above(dy);
            if (!level.getBlockState(world.above(dy)).isAir()) return world.above(dy);
        }
        return world;
    }

    /** Куди ставити блок: на палубу власного корабля, якщо під клешнею є опора, інакше у світ. */
    public BlockPos findPlacePos() {
        BlockPos local = BlockPos.containing(getTipLocalPos());
        if (!level.getBlockState(local.below()).isAir()) return local;
        return BlockPos.containing(getTipWorldPos());
    }

    @Nullable
    public double[] getHoseNodes() {
        return (partType == PartType.TIP && hose.isInitialised() && extension > 0.05f)
            ? hose.positions() : null;
    }

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(ABSOLUTE_MAX_EXT);
    }

    // ─── Захоплення: перевірка ваги ──────────────────────────────────────────

    /** Чи може клешня підняти вантаж такої ваги (кг)? Інакше — лише чіпляється. */
    public boolean canLiftWeight(double weightKg) {
        return weightKg <= clawSize.maxWeightKg;
    }

    /**
     * Чи дозволяє клешня підняти сутність з таким bounding box?
     * Також враховує тип — контрапції Aeronautics лише для LARGE.
     */
    public boolean canLiftEntity(Entity e) {
        // контрапції — лише велика клешня
        if (AeronauticsContraptionBridge.isGrabbableContraption(e)) {
            return clawSize == ClawSize.LARGE;
        }
        float bbW = e.getBbWidth();
        float bbH = e.getBbHeight();
        if (bbW > clawSize.maxEntityBbWidth) return false;
        double w = ClawSize.entityWeight(bbW, bbH);
        return w <= clawSize.maxWeightKg;
    }

    // ─── Захоплене ───────────────────────────────────────────────────────────

    public boolean hasGrabbedItem()       { return !grabbedItem.isEmpty(); }
    @Nullable public UUID getGrabbedEntity()   { return grabbedEntity; }
    @Nullable public BlockState getGrabbedState() { return grabbedState; }
    @Nullable public CompoundTag getGrabbedBlockData() { return grabbedBlockData; }

    public boolean hasGrabbed() {
        return !grabbedItem.isEmpty() || grabbedEntity != null || grabbedState != null;
    }

    public void setGrabbedItem(ItemStack stack, double weightKg) {
        this.grabbedItem = stack.copy();
        this.currentLoadKg = weightKg;
        slipSim.reset();
        setChanged(); syncToClient();
    }

    public ItemStack takeGrabbedItem() {
        ItemStack s = grabbedItem.copy();
        grabbedItem = ItemStack.EMPTY;
        currentLoadKg = 0;
        slipSim.reset();
        setChanged(); syncToClient();
        return s;
    }

    public void setGrabbedEntity(@Nullable UUID id, double weightKg) {
        this.grabbedEntity = id;
        this.currentLoadKg = weightKg;
        slipSim.reset();
        setChanged(); syncToClient();
    }

    public void setGrabbedBlock(BlockState state, @Nullable CompoundTag data, double weightKg) {
        this.grabbedState = state;
        this.grabbedBlockData = data;
        this.currentLoadKg = weightKg;
        slipSim.reset();
        setChanged(); syncToClient();
    }

    public void clearGrabbedBlock() {
        this.grabbedState = null;
        this.grabbedBlockData = null;
        this.currentLoadKg = 0;
        slipSim.reset();
        setChanged(); syncToClient();
    }

    // ─── Липке утримання ─────────────────────────────────────────────────────

    public boolean isClinging()          { return clingPos != null || clingEntity != null; }
    public double  getClingWeightKg()    { return clingWeightKg; }

    /** Клешня чіпляється за надто важкий блок: блок лишається на місці. */
    public void clingToBlock(BlockPos pos, double weightKg) {
        clingPos = pos.immutable();
        clingEntity = null;
        clingAnchor = null;
        clingWeightKg = weightKg;
        setChanged(); syncToClient();
    }

    /** Клешня чіпляється за надто важку/велику сутність: сутність не рухається. */
    public void clingToEntity(Entity e, double weightKg) {
        clingEntity = e.getUUID();
        clingPos = null;
        clingAnchor = e.position();
        clingWeightKg = weightKg;
        setChanged(); syncToClient();
    }

    public void releaseCling() {
        if (!isClinging()) return;
        clingPos = null;
        clingEntity = null;
        clingAnchor = null;
        clingWeightKg = 0;
        setChanged(); syncToClient();
    }

    private void tickCling(Level level) {
        if (!isClinging()) return;
        if (clingPos != null) {
            // блок зник або корабель відлетів від нього
            Vec3 block = SableSubLevels.toWorld(level, clingPos, Vec3.atCenterOf(clingPos));
            double limit = 3.0 + clawSize.modelScale;
            if (level.getBlockState(clingPos).isAir()
                    || block.distanceToSqr(getTipWorldPos()) > limit * limit) releaseCling();
            return;
        }
        if (!(level instanceof ServerLevel sl) || clingEntity == null) return;
        Entity e = sl.getEntity(clingEntity);
        if (e == null || !e.isAlive()) { releaseCling(); return; }

        if (AeronauticsContraptionBridge.isGrabbableContraption(e)) {
            // контрапцію не чіпаємо — лише відпускаємо, якщо вона поїхала
            if (e.position().distanceToSqr(getTipWorldPos()) > 16.0) releaseCling();
            return;
        }
        if (clingAnchor == null) clingAnchor = e.position();
        if (e.position().distanceToSqr(clingAnchor) > 1.0e-4) {
            e.setPos(clingAnchor.x, clingAnchor.y, clingAnchor.z);
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
    }

    // ─── Захват: ковзання та роздавлювання ───────────────────────────────────

    private void tickGrip(Level level) {
        if (level.isClientSide || !hasGrabbed() || currentLoadKg <= 0) return;
        float grip = clawState.getGrip();

        // Надто сильний захват ламає легкі блоки (< 10 кг)
        if (grabbedState != null && GripSlipSimulator.isCrushed(currentLoadKg, grip)) {
            level.levelEvent(2001, BlockPos.containing(getTipWorldPos()), Block.getId(grabbedState));
            clearGrabbedBlock();
            notifyNearby(level, Component.translatable("message.lwt.claw_crushed"));
            return;
        }
        // Надто слабкий захват — вантаж зісковзує
        if (slipSim.tick(currentLoadKg, clawSize, grip, rng)) {
            slipHeld(level);
            notifyNearby(level, Component.translatable("message.lwt.claw_slipped"));
        }
    }

    private void slipHeld(Level level) {
        Vec3 p = getTipWorldPos();
        BlockPos bp = findPlacePos();
        if (!grabbedItem.isEmpty()) {
            ItemStack stack = takeGrabbedItem();
            level.addFreshEntity(new ItemEntity(level, p.x, p.y, p.z, stack));
        } else if (grabbedEntity != null) {
            releaseEntity();
        } else if (grabbedState != null) {
            BlockState st = grabbedState;
            CompoundTag data = grabbedBlockData;
            clearGrabbedBlock();
            boolean free = level.getBlockState(bp).canBeReplaced() && !level.isOutsideBuildHeight(bp);
            if (free && data == null) {
                FallingBlockEntity.fall(level, bp, st);          // падає вниз
            } else if (free) {
                level.setBlock(bp, st, 3);                       // зі збереженими даними
                BlockEntity be = level.getBlockEntity(bp);
                if (be != null) be.loadWithComponents(data, level.registryAccess());
            } else {
                level.addFreshEntity(new ItemEntity(level, p.x, p.y, p.z, new ItemStack(st.getBlock())));
            }
        }
    }

    private void notifyNearby(Level level, Component msg) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 p = getTipWorldPos();
        for (ServerPlayer pl : sl.players()) {
            if (pl.distanceToSqr(p) < 48.0 * 48.0) pl.displayClientMessage(msg, true);
        }
    }

    public void dropHeld(Level lvl, BlockPos pos) {
        if (lvl.isClientSide) return;
        releaseCling();
        if (anchor) {
            removeAnchor();
            Containers.dropItemStack(lvl, pos.getX(), pos.getY(), pos.getZ(),
                new ItemStack(LwtExtras.CHUNK_ANCHOR.get()));
        }
        if (!grabbedItem.isEmpty()) {
            Containers.dropItemStack(lvl, pos.getX(), pos.getY(), pos.getZ(), grabbedItem);
            grabbedItem = ItemStack.EMPTY;
        }
        if (grabbedState != null) {
            Containers.dropItemStack(lvl, pos.getX(), pos.getY(), pos.getZ(),
                new ItemStack(grabbedState.getBlock()));
            grabbedState = null;
            grabbedBlockData = null;
        }
        releaseGrabbedEntity();
        currentLoadKg = 0;
    }

    private void releaseGrabbedEntity() {
        if (grabbedEntity != null && level instanceof ServerLevel sl) {
            Entity e = sl.getEntity(grabbedEntity);
            if (e != null) e.setNoGravity(false);
        }
        grabbedEntity = null;
        currentLoadKg = 0;
    }

    public void releaseEntity() {
        releaseGrabbedEntity();
        setChanged(); syncToClient();
    }

    // ─── Статус ──────────────────────────────────────────────────────────────

    public Component getStatusMessage() {
        if (active) {
            return Component.translatable("message.lwt.leg_active_claw",
                String.format("%.0f", currentRpm),
                Component.translatable(clawSize.translationKey()).getString(),
                String.format("%.0f", clawSize.maxWeightKg));
        }
        if (!connected && partType != PartType.BASE)
            return Component.translatable("message.lwt.leg_not_connected");
        if (!chainComplete)
            return Component.translatable("message.lwt.leg_incomplete");
        if (!powered)
            return Component.translatable(KineticPowerBridge.isCreateKineticAvailable()
                ? "message.lwt.leg_no_power" : "message.lwt.leg_no_create");
        return Component.translatable("message.lwt.leg_connected");
    }

    // ─── Життєвий цикл ───────────────────────────────────────────────────────

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && partType == PartType.TIP) {
            LwtRegistry.addTip(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LwtRegistry.removeTip(this);
    }

    // ─── З'єднання ───────────────────────────────────────────────────────────

    public void tryConnect() {
        if (level == null || level.isClientSide) return;

        Direction facing = getFacing();
        boolean changed = false;

        switch (partType) {
            case BASE -> {
                BlockPos next = worldPosition.relative(facing);
                if (isShaft(level, next) || isTip(level, next)) {
                    if (!next.equals(nextPart) || !connected) changed = true;
                    this.nextPart = next;
                    this.connected = true;
                    if (this.legId == null) { this.legId = UUID.randomUUID(); changed = true; }
                    propagateLegId(next, this.legId, worldPosition);
                } else if (this.nextPart != null || this.connected) {
                    this.nextPart = null;
                    this.connected = false;
                    changed = true;
                }
            }
            case SHAFT -> {
                BlockPos prev = worldPosition.relative(facing.getOpposite());
                BlockPos next = worldPosition.relative(facing);

                if (isBase(level, prev) || isShaft(level, prev)) {
                    LegPartBlockEntity prevBe = getLegBe(level, prev);
                    if (!prev.equals(previousPart)) changed = true;
                    this.previousPart = prev;
                    if (prevBe != null && prevBe.legId != null && !prevBe.legId.equals(this.legId)) {
                        this.legId = prevBe.legId; changed = true;
                    }
                } else if (this.previousPart != null) {
                    this.previousPart = null;
                    this.legId = null;
                    changed = true;
                }

                if (isShaft(level, next) || isTip(level, next)) {
                    if (!next.equals(nextPart)) changed = true;
                    this.nextPart = next;
                    if (this.legId != null) propagateLegId(next, this.legId, worldPosition);
                } else if (this.nextPart != null) {
                    this.nextPart = null;
                    changed = true;
                }

                boolean nowConnected = this.previousPart != null;
                if (nowConnected != this.connected) { this.connected = nowConnected; changed = true; }
            }
            case TIP -> {
                BlockPos prev = worldPosition.relative(facing.getOpposite());
                if (isShaft(level, prev) || isBase(level, prev)) {
                    LegPartBlockEntity prevBe = getLegBe(level, prev);
                    if (!prev.equals(previousPart) || !connected) changed = true;
                    this.previousPart = prev;
                    this.connected = true;
                    if (prevBe != null && prevBe.legId != null && !prevBe.legId.equals(this.legId)) {
                        this.legId = prevBe.legId; changed = true;
                    }
                } else if (this.previousPart != null || this.connected) {
                    this.previousPart = null;
                    this.connected = false;
                    this.legId = null;
                    changed = true;
                }
            }
        }

        updateChainAndPower();
        if (changed) { setChanged(); syncToClient(); level.invalidateCapabilities(worldPosition); }
    }

    private void propagateLegId(BlockPos pos, UUID id, BlockPos from) {
        BlockPos cur = pos;
        BlockPos fromPos = from;
        for (int safety = 0; safety < 48; safety++) {
            LegPartBlockEntity be = getLegBe(level, cur);
            if (be == null) return;
            boolean changed = !id.equals(be.legId) || !fromPos.equals(be.previousPart) || !be.connected;
            be.legId = id;
            be.previousPart = fromPos;
            be.connected = true;
            if (changed) { be.setChanged(); be.syncToClient(); }
            if (be.nextPart == null || be.partType == PartType.TIP) return;
            fromPos = cur;
            cur = be.nextPart;
        }
    }

    public void updateChainAndPower() {
        if (level == null || level.isClientSide) return;

        LegPartBlockEntity base = findBase();
        if (base == null) {
            boolean was = active || powered || chainComplete;
            this.chainComplete = false;
            this.powered = false;
            this.active  = false;
            this.currentRpm = 0f;
            if (was) { setChanged(); syncToClient(); }
            return;
        }

        boolean complete = false;
        float reach = BASE_REACH;
        ClawSize newClawSize = ClawSize.SMALL;
        float rpm = 0f;
        LegPartBlockEntity cursor = base;
        for (int safety = 0; cursor != null && safety < 48; safety++) {
            rpm = Math.max(rpm, KineticPowerBridge.getRpm(level, cursor.worldPosition));
            if (cursor.partType == PartType.SHAFT) {
                float r = shaftReach(cursor.getBlockState().getBlock());
                reach += r;
                ClawSize s = ClawSize.fromShaftReach(r);
                if (s.ordinal() > newClawSize.ordinal()) newClawSize = s;
            }
            if (cursor.partType == PartType.TIP) { complete = cursor.connected; break; }
            if (cursor.nextPart == null) break;
            cursor = getLegBe(level, cursor.nextPart);
        }

        float newMax = Math.min(ABSOLUTE_MAX_EXT, reach);
        boolean newPowered = rpm >= MIN_RPM;
        boolean newActive  = complete && newPowered;

        boolean differs = this.chainComplete != complete || this.powered != newPowered
            || this.active != newActive || Math.abs(this.currentRpm - rpm) > 0.01f
            || this.maxExtension != newMax || this.clawSize != newClawSize;

        if (differs) propagateState(base, complete, newPowered, newActive, rpm, newMax, newClawSize);
    }

    private void propagateState(LegPartBlockEntity base, boolean complete, boolean pow, boolean act,
                                float rpm, float max, ClawSize size) {
        LegPartBlockEntity cursor = base;
        for (int safety = 0; cursor != null && safety < 48; safety++) {
            cursor.chainComplete = complete;
            cursor.powered   = pow;
            cursor.active    = act;
            cursor.currentRpm = rpm;
            cursor.maxExtension = max;
            cursor.clawSize  = size;
            if (cursor.extension > max) cursor.extension = max;
            cursor.setChanged();
            cursor.syncToClient();
            if (cursor.nextPart == null) break;
            cursor = getLegBe(level, cursor.nextPart);
        }
        if (this != base) {
            this.chainComplete = complete; this.powered = pow; this.active = act;
            this.currentRpm = rpm; this.maxExtension = max; this.clawSize = size;
            setChanged(); syncToClient();
        }
    }

    @Nullable
    private LegPartBlockEntity findBase() {
        LegPartBlockEntity cursor = this;
        for (int safety = 0; cursor != null && safety < 48; safety++) {
            if (cursor.partType == PartType.BASE) return cursor;
            if (cursor.previousPart == null) break;
            cursor = getLegBe(level, cursor.previousPart);
        }
        return null;
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private static boolean isBase(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.LEG_BASE.get());
    }

    private static boolean isShaft(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.is(ModBlocks.SHAFT_SOLID_SMALL.get())  || s.is(ModBlocks.SHAFT_SOLID_MEDIUM.get())
            || s.is(ModBlocks.SHAFT_SOLID_LARGE.get())  || s.is(ModBlocks.SHAFT_FLUID_SMALL.get())
            || s.is(ModBlocks.SHAFT_FLUID_MEDIUM.get()) || s.is(ModBlocks.SHAFT_FLUID_LARGE.get());
    }

    private static boolean isTip(Level level, BlockPos pos) {
        return isTipBlock(level.getBlockState(pos).getBlock());
    }

    @Nullable
    private static LegPartBlockEntity getLegBe(Level level, BlockPos pos) {
        if (level == null) return null;
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof LegPartBlockEntity leg ? leg : null;
    }

    // ─── Tick ────────────────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, LegPartBlockEntity be) {
        if (be.partType == PartType.BASE) {
            if (level.getGameTime() % 10 == 0) be.updateChainAndPower();
            return;
        }
        if (be.partType != PartType.TIP) return;
        if (be.anchor && level.getGameTime() % 20 == 0) be.updateChunks();

        // Оновлення шланга
        if (be.active && be.isControllableTip()) {
            Vec3 anchor = be.getHoseAnchor();
            Vec3 target = anchor.add(be.getAimDirection().scale(be.extension));
            double moved = be.hose.step(anchor, target, be.extension);
            if (moved > 0.0005) { be.setChanged(); be.syncToClient(); }
        }

        // Утримання сутності — позиціонуємо біля кінця ноги
        if (be.grabbedEntity != null && level instanceof ServerLevel sl) {
            Entity e = sl.getEntity(be.grabbedEntity);
            if (e != null && e.isAlive()) {
                Vec3 p = be.getTipWorldPos();
                e.setPos(p.x, p.y - e.getBbHeight() / 2.0, p.z);
                e.setDeltaMovement(Vec3.ZERO);
                e.fallDistance = 0f;
                e.hurtMarked = true;
            } else {
                be.grabbedEntity = null;
                be.setChanged();
                be.syncToClient();
            }
        }

        // Липке утримання важкого об'єкта + ковзання/роздавлювання вантажу
        be.tickCling(level);
        be.tickGrip(level);

        // DRILL-режим: клешня закрита → руйнує блок поруч щосекунди
        if (be.active && be.clawState.getMode() == ClawState.Mode.DRILL
                && be.clawState.isFullyClosed()
                && level.getGameTime() % 20 == 0
                && be.useOil(10)) {

            BlockPos drillPos = be.findBlockAtClaw();
            BlockState drillState = level.getBlockState(drillPos);
            float hardness = drillState.getDestroySpeed(level, drillPos);
            if (!drillState.isAir() && hardness >= 0 && hardness < 50
                    && !(drillState.getBlock() instanceof com.lwt.tripod.block.LegPartBlock)
                    && be.clawSize.maxWeightKg >= ClawSize.blockWeight(drillState, level, drillPos)) {
                // завдаємо прогрес руйнування (1/20 блоку за тік, тобто за секунду — повне)
                level.destroyBlock(drillPos, true);
            }
        }
    }

    // ─── NBT ─────────────────────────────────────────────────────────────────

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("PartType",     partType.name());
        tag.putBoolean("Connected",   connected);
        tag.putBoolean("ChainComplete", chainComplete);
        tag.putBoolean("Powered",     powered);
        tag.putBoolean("Active",      active);
        tag.putFloat("Rpm",           currentRpm);
        tag.putFloat("Extension",     extension);
        tag.putFloat("MaxExtension",  maxExtension);
        tag.putFloat("AimYaw",        aimYaw);
        tag.putFloat("AimPitch",      aimPitch);
        tag.putString("ClawSize",     clawSize.name());
        tag.putDouble("LoadKg",       currentLoadKg);
        tag.put("ClawState",          clawState.save());
        if (clingPos != null)    tag.putLong("ClingPos", clingPos.asLong());
        if (clingEntity != null) tag.putUUID("ClingEntity", clingEntity);
        if (isClinging())        tag.putDouble("ClingKg", clingWeightKg);

        if (legId != null)       tag.putUUID("LegId", legId);
        if (previousPart != null) tag.putLong("Prev", previousPart.asLong());
        if (nextPart != null)    tag.putLong("Next", nextPart.asLong());

        if (!grabbedItem.isEmpty()) tag.put("GrabbedItem", grabbedItem.save(registries));
        if (grabbedEntity != null)  tag.putUUID("GrabbedEntityId", grabbedEntity);
        if (grabbedState != null) {
            tag.put("GrabbedState", NbtUtils.writeBlockState(grabbedState));
            if (grabbedBlockData != null) tag.put("GrabbedBlockData", grabbedBlockData);
        }

        tag.put("Oil", oil.writeToNBT(registries, new CompoundTag()));
        tag.putBoolean("Anchor", anchor);
        tag.putInt("ChunkRadius", chunkRadius);
        tag.putInt("ForcedRadius", forcedRadius);
        tag.putLong("ForcedCenter", forcedCenter);
        tag.putString("SelectedItem", selectedItem);

        if (hose.isInitialised()) {
            ListTag list = new ListTag();
            for (double d : hose.positions()) list.add(DoubleTag.valueOf(d));
            tag.put("Hose", list);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("PartType")) {
            try { partType = PartType.valueOf(tag.getString("PartType")); }
            catch (IllegalArgumentException ignored) {}
        }
        connected    = tag.getBoolean("Connected");
        chainComplete = tag.getBoolean("ChainComplete");
        powered      = tag.getBoolean("Powered");
        active       = tag.getBoolean("Active");
        currentRpm   = tag.getFloat("Rpm");
        extension    = tag.getFloat("Extension");
        maxExtension = tag.contains("MaxExtension") ? tag.getFloat("MaxExtension") : BASE_REACH;
        aimYaw       = tag.getFloat("AimYaw");
        aimPitch     = tag.getFloat("AimPitch");
        currentLoadKg = tag.getDouble("LoadKg");

        try { clawSize = ClawSize.valueOf(tag.getString("ClawSize")); }
        catch (IllegalArgumentException ignored) { clawSize = ClawSize.SMALL; }

        clingPos      = tag.contains("ClingPos") ? BlockPos.of(tag.getLong("ClingPos")) : null;
        clingEntity   = tag.hasUUID("ClingEntity") ? tag.getUUID("ClingEntity") : null;
        clingAnchor   = null;
        clingWeightKg = tag.getDouble("ClingKg");

        if (tag.contains("ClawState", Tag.TAG_COMPOUND)) clawState.load(tag.getCompound("ClawState"));

        legId        = tag.hasUUID("LegId")     ? tag.getUUID("LegId")    : null;
        previousPart = tag.contains("Prev")     ? BlockPos.of(tag.getLong("Prev")) : null;
        nextPart     = tag.contains("Next")     ? BlockPos.of(tag.getLong("Next")) : null;

        grabbedItem  = tag.contains("GrabbedItem")
            ? ItemStack.parseOptional(registries, tag.getCompound("GrabbedItem"))
            : ItemStack.EMPTY;
        grabbedEntity = tag.hasUUID("GrabbedEntityId") ? tag.getUUID("GrabbedEntityId") : null;
        if (tag.contains("GrabbedState", Tag.TAG_COMPOUND)) {
            grabbedState = NbtUtils.readBlockState(
                registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("GrabbedState"));
            grabbedBlockData = tag.contains("GrabbedBlockData", Tag.TAG_COMPOUND)
                ? tag.getCompound("GrabbedBlockData") : null;
        } else {
            grabbedState = null;
            grabbedBlockData = null;
        }

        oil.readFromNBT(registries, tag.getCompound("Oil"));
        anchor = tag.getBoolean("Anchor");
        chunkRadius = tag.getInt("ChunkRadius");
        forcedRadius = tag.contains("ForcedRadius") ? tag.getInt("ForcedRadius") : -1;
        forcedCenter = tag.getLong("ForcedCenter");
        selectedItem = tag.getString("SelectedItem");

        if (tag.contains("Hose", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Hose", Tag.TAG_DOUBLE);
            double[] data = new double[list.size()];
            for (int i = 0; i < data.length; i++) data[i] = list.getDouble(i);
            hose.load(data);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    @Nullable
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
}
