package com.sorrowmist.useless.staff;

import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.util.AEPartLocation;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.tileentity.TileEntity;

final class AeAcceleration {
    private AeAcceleration() {}

    static boolean available(TileEntity tile) {
        return AeStaff.installed() && Adapter.available(tile);
    }

    static void advance(TileEntity tile, int extraTicks, long deadline) {
        if (AeStaff.installed()) Adapter.advance(tile, extraTicks, deadline);
    }

    private static final class Adapter {
        private static boolean available(TileEntity tile) {
            return !nodes(tile).isEmpty();
        }

        private static void advance(TileEntity tile, int extraTicks, long deadline) {
            for (IGridNode node : nodes(tile)) {
                IGridTickable tickable = (IGridTickable) node.getMachine();
                for (int tick = 0; tick < extraTicks && System.nanoTime() < deadline; tick++) {
                    if (tile.isInvalid() || node.getGrid() == null || !node.isActive()) break;
                    TickRateModulation result = tickable.tickingRequest(node, 1);
                    if (result == TickRateModulation.SLEEP || result == TickRateModulation.IDLE) break;
                }
            }
        }

        private static Set<IGridNode> nodes(TileEntity tile) {
            Set<IGridNode> nodes = Collections.newSetFromMap(new IdentityHashMap<>());
            for (AEPartLocation side : AEPartLocation.values()) {
                if (tile instanceof IGridHost) add(nodes, ((IGridHost) tile).getGridNode(side));
                if (tile instanceof IPartHost) {
                    IPart part = ((IPartHost) tile).getPart(side);
                    if (part != null) add(nodes, part.getGridNode());
                }
            }
            return nodes;
        }

        private static void add(Set<IGridNode> nodes, IGridNode node) {
            if (node != null && node.getMachine() instanceof IGridTickable) nodes.add(node);
        }
    }
}
