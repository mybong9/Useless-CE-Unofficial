package com.sorrowmist.useless.compat.neoecoae.compact.shadow;

import appeng.api.orientation.BlockOrientation;
import cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NECluster;
import com.sorrowmist.useless.compat.neoecoae.compact.entity.CompactF9BlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** An ECO interface attached to the compact host without placing another block in the world. */
public class ShadowInterfaceBlockEntity<C extends NECluster<C>> extends ECOMachineInterfaceBlockEntity<C> {
    private final BlockEntity host;

    public ShadowInterfaceBlockEntity(BlockEntity host, NEClusterCalculator.Factory<C> calculator) {
        super(host.getType(), host.getBlockPos(), host.getBlockState(), calculator);
        this.host = host;
        getMainNode().setFlags();
        getMainNode().setInWorldNode(false);
    }

    public C compactCluster() { return cluster; }

    @Override
    public BooleanSupplier captureMenuValidity() {
        var valid = super.captureMenuValidity();
        if (!(host instanceof CompactF9BlockEntity f9)) return valid;
        var bus = f9.compactMenuBus();
        if (bus == null) return valid;
        var grid = bus.getGrid();
        int slots = bus.getPatternSlotCount();
        long layout = bus.getAuxiliaryRevision();
        // The holder checks the bus identity. Edits to its contents must keep the menu open.
        return () -> valid.getAsBoolean() && grid == bus.getGrid()
                && slots == bus.getPatternSlotCount() && layout == bus.getAuxiliaryRevision();
    }

    @Override public void updateState(boolean updateExposed) {}
    @Override public void markForUpdate() {}
    @Override public void saveChanges() { if (host != null) host.setChanged(); }
    public void markAsDirty() { if (host != null) host.setChanged(); }
    public boolean isInvalid() { return host == null || host.isRemoved(); }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.noneOf(Direction.class);
    }
}
