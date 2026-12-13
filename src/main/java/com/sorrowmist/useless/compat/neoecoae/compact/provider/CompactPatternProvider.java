package com.sorrowmist.useless.compat.neoecoae.compact.provider;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import cn.dancingsnow.neoecoae.api.ECOPatternInsertionResult;
import cn.dancingsnow.neoecoae.api.me.provider.ECOBatchDispatchContext;
import java.math.BigInteger;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECraftingCluster;
import com.sorrowmist.useless.compat.neoecoae.compact.entity.CompactF9BlockEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A native ECO 20 pattern-bus service aggregating the compact host's shadow buses. */
public final class CompactPatternProvider extends ECOCraftingPatternBusBlockEntity {
    private final CompactF9BlockEntity host;
    private final List<ECOCraftingPatternBusBlockEntity> buses = new ArrayList<>();

    public CompactPatternProvider(CompactF9BlockEntity host) {
        super(host.getType(), host.getBlockPos(), host.getBlockState());
        this.host = host;
        getMainNode().setFlags();
        getMainNode().setInWorldNode(false);
    }

    public void bind(List<? extends ECOCraftingPatternBusBlockEntity> source) {
        buses.clear();
        buses.addAll(source);
        if (host.getLevel() != null) setLevel(host.getLevel());
    }

    public boolean isEmpty() { return buses.isEmpty(); }
    public List<ECOCraftingPatternBusBlockEntity> buses() { return List.copyOf(buses); }

    // ECO's single-craft dispatcher (including the slow fallback) queries these two accessors.
    // Let it use the host's pooled workers for both regular and accelerated dispatch.
    @Override public NECraftingCluster getCraftingCluster() { return host == null ? null : host.getCluster(); }
    @Override public ECOCraftingSystemBlockEntity getCraftingController() { return host; }

    // Batch preparations carry the owning bus's commit callback and must stay on that bus.
    @Override
    public Preparation eco$prepareFastPath(ECOBatchDispatchContext context) {
        Preparation best = null;
        for (var bus : buses) {
            if (!bus.getAvailablePatterns().contains(context.pattern())) continue;
            var preparation = bus.eco$prepareFastPath(context);
            if (preparation != null && (best == null || preparation.capacity() > best.capacity())) {
                best = preparation;
            }
        }
        return best;
    }

    @Override
    public ExactPreparation eco$prepareExactFastPath(ECOBatchDispatchContext context, BigInteger count) {
        for (var bus : buses) {
            if (!bus.getAvailablePatterns().contains(context.pattern())) continue;
            var preparation = bus.eco$prepareExactFastPath(context, count);
            if (preparation != null) return preparation;
        }
        return null;
    }
    @Override public void onReady() {}
    @Override public IGrid getGrid() { return host.getMainNode().getGrid(); }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        Set<IPatternDetails> union = new LinkedHashSet<>();
        for (ECOCraftingPatternBusBlockEntity bus : buses) union.addAll(bus.getAvailablePatterns());
        return List.copyOf(union);
    }

    public List<IPatternDetails> getLocalAvailablePatterns() { return getAvailablePatterns(); }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
        return pushPattern(pattern, inputs, null);
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, UUID jobId) {
        for (ECOCraftingPatternBusBlockEntity bus : buses) {
            if (bus.pushPattern(pattern, inputs, jobId)) return true;
        }
        return false;
    }

    @Override
    public boolean isBusy() {
        return buses.isEmpty() || buses.stream().allMatch(ECOCraftingPatternBusBlockEntity::isBusy);
    }

    @Override
    public Set<AEKey> getEmitableItems() {
        Set<AEKey> union = new LinkedHashSet<>();
        for (ECOCraftingPatternBusBlockEntity bus : buses) union.addAll(bus.getEmitableItems());
        return union;
    }

    @Override
    public int getAvailableThreadSlots() {
        // Every shadow bus reports the same cluster-wide worker pool.
        return buses.isEmpty() ? 0 : super.getAvailableThreadSlots();
    }

    @Override
    public boolean recoverJobToNetwork(UUID jobId, MEStorage storage) {
        boolean complete = true;
        for (ECOCraftingPatternBusBlockEntity bus : buses) complete &= bus.recoverJobToNetwork(jobId, storage);
        return complete;
    }

    @Override
    public ECOPatternInsertionResult insertPatternWithResult(ItemStack stack) {
        if (stack.isEmpty() || buses.isEmpty()) return ECOPatternInsertionResult.NO_TARGET;
        ECOPatternInsertionResult last = ECOPatternInsertionResult.NO_TARGET;
        for (ECOCraftingPatternBusBlockEntity bus : buses) {
            last = bus.insertPatternWithResult(stack);
            if (last == ECOPatternInsertionResult.INSERTED || last == ECOPatternInsertionResult.ALREADY_PRESENT) return last;
        }
        return last;
    }

    @Override public boolean insertPattern(ItemStack stack) { return insertPatternWithResult(stack) == ECOPatternInsertionResult.INSERTED; }
    @Override public ECOPatternInsertionResult insertPatternKnownUnique(ItemStack stack) {
        return insertAcross(bus -> bus.insertPatternKnownUnique(stack));
    }
    @Override public ECOPatternInsertionResult insertPreparedPattern(cn.dancingsnow.neoecoae.api.ECOPreparedPattern pattern) {
        return insertAcross(bus -> bus.insertPreparedPattern(pattern));
    }
    @Override public ECOPatternInsertionResult insertPreparedPatternKnownUnique(cn.dancingsnow.neoecoae.api.ECOPreparedPattern pattern) {
        return insertAcross(bus -> bus.insertPreparedPatternKnownUnique(pattern));
    }
    private ECOPatternInsertionResult insertAcross(java.util.function.Function<ECOCraftingPatternBusBlockEntity,ECOPatternInsertionResult> action) {
        ECOPatternInsertionResult result=ECOPatternInsertionResult.NO_TARGET;
        for(var bus:buses) {
            result=action.apply(bus);
            if(result==ECOPatternInsertionResult.INSERTED || result==ECOPatternInsertionResult.ALREADY_PRESENT)return result;
        }
        return result;
    }

}
