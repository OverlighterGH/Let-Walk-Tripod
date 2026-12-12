package com.lwt.tripod.block.entity;

import com.lwt.tripod.compat.VistaCassetteHelper;
import com.lwt.tripod.multiblock.ControlMultiblock;
import com.lwt.tripod.registry.LwtRegistry;
import com.lwt.tripod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * BlockEntity контролера пульта (мультиблок 2×2×1).
 * Слоти для vista:hollow_cassette: 1 (single) або 8 (multi).
 * Кожна касета прив'язується до ноги правим кліком по керованому наконечнику;
 * пульт керує тією ногою, до якої прив'язана вибрана касета.
 */
public class ControlBlockEntity extends BlockEntity {

    public static final int SINGLE_SLOTS = 1;
    public static final int MULTI_SLOTS = 8;

    private boolean assembled = false;
    private boolean multiCamera = false;
    @Nullable private Direction structureFacing = null;

    @Nullable private BlockPos screenPos = null;
    @Nullable private BlockPos casing1Pos = null;
    @Nullable private BlockPos casing2Pos = null;

    private NonNullList<ItemStack> cassetteSlots = NonNullList.withSize(SINGLE_SLOTS, ItemStack.EMPTY);

    private boolean remoteActive = false;
    @Nullable private UUID controllerId = null;
    private int selectedSlot = 0;
    private int chunkRadius = 0;

    /** 0..3 → 1×1, 3×3, 5×5, 7×7 чанків. */
    public int cycleChunkRadius() {
        chunkRadius = (chunkRadius + 1) % 4;
        setChanged();
        applyChunkRadius();
        return chunkRadius;
    }

    private void applyChunkRadius() {
        for (ItemStack s : cassetteSlots) {
            UUID leg = VistaCassetteHelper.getBoundLeg(s);
            LegPartBlockEntity tip = leg == null ? null : LwtRegistry.findTip(leg);
            if (tip != null) tip.setChunkRadius(chunkRadius);
        }
    }

    public ControlBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL.get(), pos, state);
    }

    public boolean isAssembled() { return assembled; }
    public boolean isMultiCamera() { return multiCamera; }
    public boolean isRemoteActive() { return remoteActive; }
    public NonNullList<ItemStack> getCassetteSlots() { return cassetteSlots; }
    public int getSelectedSlot() { return selectedSlot; }
    @Nullable public UUID getControllerId() { return controllerId; }
    @Nullable public Direction getStructureFacing() { return structureFacing; }

    public int getSlotCount() { return multiCamera ? MULTI_SLOTS : SINGLE_SLOTS; }

    // ─── Складання мультиблока ───────────────────────────────────────────────

    public void tryAssemble() {
        if (level == null || level.isClientSide) return;

        ControlMultiblock.Structure s = ControlMultiblock.tryFormAnyDirection(level, worldPosition);
        if (s == null) {
            if (assembled) disassemble();
            return;
        }

        boolean changed = !assembled
            || multiCamera != s.multiCamera()
            || structureFacing != s.facing()
            || !s.screenPos().equals(screenPos);

        this.assembled = true;
        this.multiCamera = s.multiCamera();
        this.structureFacing = s.facing();
        this.screenPos = s.screenPos();
        this.casing1Pos = s.casingPositions().get(0);
        this.casing2Pos = s.casingPositions().get(1);

        int needed = getSlotCount();
        if (cassetteSlots.size() != needed) {
            NonNullList<ItemStack> newSlots = NonNullList.withSize(needed, ItemStack.EMPTY);
            for (int i = 0; i < cassetteSlots.size(); i++) {
                ItemStack st = cassetteSlots.get(i);
                if (i < needed) {
                    newSlots.set(i, st);
                } else if (!st.isEmpty()) {
                    Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1,
                        worldPosition.getZ(), st);
                }
            }
            cassetteSlots = newSlots;
            if (selectedSlot >= needed) selectedSlot = 0;
            changed = true;
        }

        if (changed) { setChanged(); syncToClient(); }
    }

    public void disassemble() {
        this.assembled = false;
        this.structureFacing = null;
        this.screenPos = null;
        this.casing1Pos = null;
        this.casing2Pos = null;
        stopRemote();
        setChanged();
        syncToClient();
    }

    // ─── Касети ──────────────────────────────────────────────────────────────

    public boolean insertCassette(ItemStack stack) {
        if (!assembled || !VistaCassetteHelper.isHollowCassette(stack)) return false;
        for (int i = 0; i < cassetteSlots.size(); i++) {
            if (cassetteSlots.get(i).isEmpty()) {
                cassetteSlots.set(i, stack.split(1));
                setChanged();
                syncToClient();
                return true;
            }
        }
        return false;
    }

    /** Виймає останню вставлену касету (щоб Shift+ПКМ віддавав найновішу). */
    public ItemStack extractLastCassette() {
        for (int i = cassetteSlots.size() - 1; i >= 0; i--) {
            if (!cassetteSlots.get(i).isEmpty()) return extractCassette(i);
        }
        return ItemStack.EMPTY;
    }

    public ItemStack extractCassette(int slot) {
        if (slot < 0 || slot >= cassetteSlots.size()) return ItemStack.EMPTY;
        ItemStack stack = cassetteSlots.get(slot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        cassetteSlots.set(slot, ItemStack.EMPTY);
        if (getCassetteCount() == 0) stopRemote();
        else if (selectedSlot == slot) selectedSlot = firstFilledSlot();
        setChanged();
        syncToClient();
        return stack;
    }

    public int getCassetteCount() {
        int c = 0;
        for (ItemStack s : cassetteSlots) if (!s.isEmpty()) c++;
        return c;
    }

    /** Скільки вставлених касет прив'язано до ніг. */
    public int getBoundCassetteCount() {
        int c = 0;
        for (ItemStack s : cassetteSlots) if (VistaCassetteHelper.getBoundLeg(s) != null) c++;
        return c;
    }

    private int firstFilledSlot() {
        for (int i = 0; i < cassetteSlots.size(); i++) if (!cassetteSlots.get(i).isEmpty()) return i;
        return 0;
    }

    /** Нога, до якої прив'язана вибрана касета (або null). */
    @Nullable
    public UUID getSelectedLegId() {
        if (selectedSlot < 0 || selectedSlot >= cassetteSlots.size()) return null;
        return VistaCassetteHelper.getBoundLeg(cassetteSlots.get(selectedSlot));
    }

    /** Перемикає на наступну заповнену касету (камеру). Повертає новий індекс. */
    public int cycleCamera() {
        int n = cassetteSlots.size();
        for (int k = 1; k <= n; k++) {
            int idx = (selectedSlot + k) % n;
            if (!cassetteSlots.get(idx).isEmpty()) {
                if (idx != selectedSlot) { selectedSlot = idx; setChanged(); syncToClient(); }
                return idx;
            }
        }
        return selectedSlot;
    }

    // ─── Remote ──────────────────────────────────────────────────────────────

    /**
     * Вмикає/вимикає керування. Якщо пульт вже активний у іншого гравця — перехоплює керування.
     * Повертає false, якщо увімкнути неможливо (не зібрано / немає касет).
     */
    public boolean toggleRemote(UUID player) {
        if (!assembled || getCassetteCount() == 0 || level == null) return false;

        if (remoteActive && player.equals(controllerId)) {
            stopRemote();
        } else {
            if (controllerId != null) LwtRegistry.clearController(controllerId);
            remoteActive = true;
            controllerId = player;
            if (cassetteSlots.get(selectedSlot).isEmpty()) selectedSlot = firstFilledSlot();
            LwtRegistry.setController(player, GlobalPos.of(level.dimension(), worldPosition));
        }
        setChanged();
        syncToClient();
        return true;
    }

    private void stopRemote() {
        if (controllerId != null && level != null && !level.isClientSide) {
            LwtRegistry.clearController(controllerId, GlobalPos.of(level.dimension(), worldPosition));
        }
        remoteActive = false;
        controllerId = null;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (controllerId != null && level != null && !level.isClientSide) {
            LwtRegistry.clearController(controllerId, GlobalPos.of(level.dimension(), worldPosition));
        }
    }

    /** Випускає касети при руйнуванні блока. */
    public void dropContents(Level lvl, BlockPos pos) {
        if (lvl.isClientSide) return;
        for (int i = 0; i < cassetteSlots.size(); i++) {
            ItemStack st = cassetteSlots.get(i);
            if (!st.isEmpty()) {
                Containers.dropItemStack(lvl, pos.getX(), pos.getY(), pos.getZ(), st);
                cassetteSlots.set(i, ItemStack.EMPTY);
            }
        }
    }

    public Component getStatusMessage() {
        if (!assembled) {
            return Component.translatable("message.lwt.control_not_assembled");
        }
        int cassettes = getCassetteCount();
        if (remoteActive) {
            return Component.translatable(
                multiCamera ? "message.lwt.control_remote_on_multi" : "message.lwt.control_remote_on_single",
                cassettes, getBoundCassetteCount());
        }
        if (cassettes == 0) {
            return Component.translatable("message.lwt.control_need_cassette");
        }
        return Component.translatable(
            multiCamera ? "message.lwt.control_assembled_multi" : "message.lwt.control_assembled_single",
            cassettes);
    }

    // ─── NBT ─────────────────────────────────────────────────────────────────

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Assembled", assembled);
        tag.putBoolean("MultiCamera", multiCamera);
        tag.putBoolean("RemoteActive", remoteActive);
        tag.putInt("Selected", selectedSlot);
        tag.putInt("ChunkRadius", chunkRadius);
        if (controllerId != null) tag.putUUID("Controller", controllerId);
        if (structureFacing != null) tag.putString("Facing", structureFacing.getName());
        if (screenPos != null) tag.putLong("ScreenPos", screenPos.asLong());
        if (casing1Pos != null) tag.putLong("Casing1", casing1Pos.asLong());
        if (casing2Pos != null) tag.putLong("Casing2", casing2Pos.asLong());
        ContainerHelper.saveAllItems(tag, cassetteSlots, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        assembled = tag.getBoolean("Assembled");
        multiCamera = tag.getBoolean("MultiCamera");
        remoteActive = tag.getBoolean("RemoteActive");
        selectedSlot = tag.getInt("Selected");
        chunkRadius = tag.getInt("ChunkRadius");
        controllerId = tag.hasUUID("Controller") ? tag.getUUID("Controller") : null;
        structureFacing = tag.contains("Facing") ? Direction.byName(tag.getString("Facing")) : null;
        screenPos = tag.contains("ScreenPos") ? BlockPos.of(tag.getLong("ScreenPos")) : null;
        casing1Pos = tag.contains("Casing1") ? BlockPos.of(tag.getLong("Casing1")) : null;
        casing2Pos = tag.contains("Casing2") ? BlockPos.of(tag.getLong("Casing2")) : null;

        int slots = multiCamera ? MULTI_SLOTS : SINGLE_SLOTS;
        cassetteSlots = NonNullList.withSize(slots, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, cassetteSlots, registries);
        if (selectedSlot < 0 || selectedSlot >= slots) selectedSlot = 0;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // після перезавантаження світу відновлюємо запис «хто керує цим пультом»
        if (level != null && !level.isClientSide && remoteActive && controllerId != null) {
            LwtRegistry.setController(controllerId, GlobalPos.of(level.dimension(), worldPosition));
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
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ControlBlockEntity be) {
        // раз на секунду перевіряємо структуру (в т.ч. коли її щойно добудували діагональним блоком)
        if (level.getGameTime() % 20 == 0) {
            be.tryAssemble();
            be.applyChunkRadius();
        }
    }
}
