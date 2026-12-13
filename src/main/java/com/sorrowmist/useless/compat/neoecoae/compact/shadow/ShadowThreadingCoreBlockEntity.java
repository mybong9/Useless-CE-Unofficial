package com.sorrowmist.useless.compat.neoecoae.compact.shadow;

import appeng.api.orientation.BlockOrientation;
import cn.dancingsnow.neoecoae.api.ECOTier;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import org.jetbrains.annotations.Nullable;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationThreadingCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * 「影子线程核心」：不落世界的 C9 线程核心，为紧凑 C9 提供真实的 ECO 合成线程。
 *
 * <p>它永远是 C9 等级（每颗 64 线程），内核 {@code spawn()} / {@code deactivate()} 完全走 ECO 原逻辑。</p>
 */
public class ShadowThreadingCoreBlockEntity extends ECOComputationThreadingCoreBlockEntity {
    private static final int MAX_SLOTS = 1_048_576;
    private static final Field CPUS = nativeField("cpus");
    private static final Field DEFERRED = nativeField("deferredInit");
    private Runnable ownerSaveCallback;

    public void setOwnerSaveCallback(Runnable callback) {
        this.ownerSaveCallback = callback;
    }


    public ShadowThreadingCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, ECOTier.L9);
    }

    private static Field nativeField(String name) {
        try {
            Field field = ECOComputationThreadingCoreBlockEntity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private CompoundTag[] deferredSlots() {
        try {
            return (CompoundTag[]) DEFERRED.get(this);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot read deferred compact ECO jobs", exception);
        }
    }

    private void ensureCapacity(int length) {
        var current = getCpus();
        if (current.length >= length) return;
        if (length > MAX_SLOTS) throw new IllegalArgumentException("Compact CPU array exceeds safe load limit");
        try {
            var deferred = Arrays.copyOf(deferredSlots(), length);
            CPUS.set(this, Arrays.copyOf(current, length));
            DEFERRED.set(this, deferred);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot grow compact ECO CPU slots", exception);
        }
    }
    @Override public void saveAdditional(net.minecraft.nbt.CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("UselessCompactCpuSlots", getCpus().length);
    }
    @Override public void loadTag(net.minecraft.nbt.CompoundTag tag) {
        int length = Math.max(64,tag.getInt("UselessCompactCpuSlots"));
        // Older compact releases saved CPU indices without an explicit array length.
        for (String key : tag.getAllKeys()) if (key.matches("CPU[0-9]+")) {
            try { length=Math.max(length,Math.addExact(Integer.parseInt(key.substring(3)),1)); }
            catch (NumberFormatException | ArithmeticException invalid) { throw new IllegalArgumentException("Invalid compact CPU index",invalid); }
        }
        ensureCapacity(length);
        super.loadTag(tag);
    }

    @Override
    public @Nullable ECOCraftingCPU spawn(ICraftingPlan plan) {
        var slots = getCpus();
        // Native spawn always uses its first null CPU slot. A failed restore can
        // leave a pending job there, and saving a new CPU would overwrite its NBT.
        // Decline this core so the cluster tries another without moving the job.
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) return deferredSlots()[i] == null ? super.spawn(plan) : null;
        }
        if (slots.length >= MAX_SLOTS) return null;
        ensureCapacity(Math.min(slots.length + 64, MAX_SLOTS));
        return super.spawn(plan);
    }

    @Override
    public void updateState(boolean updateExposed) {
    }

    @Override
    public void markForUpdate() {
    }

    @Override
    public void saveChanges() {
        if (ownerSaveCallback != null) ownerSaveCallback.run();
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.noneOf(Direction.class);
    }
}
