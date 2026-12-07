package com.sorrowmist.useless.staff;

import ae2.api.networking.IGridNode;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.security.IActionHost;
import ae2.api.networking.ticking.IGridTickable;
import ae2.api.networking.ticking.TickRateModulation;
import ae2.api.parts.IPart;
import ae2.api.parts.IPartHost;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;

final class AeAcceleration {
    private AeAcceleration() {}

    static boolean available(TileEntity tile) {
        return AeStaff.installed() && !Adapter.nodes(tile).isEmpty();
    }

    static void advance(TileEntity tile, int extraTicks, long deadline) {
        if (AeStaff.installed()) Adapter.advance(tile, extraTicks, deadline);
    }

    private static final class Adapter {
        private static void advance(TileEntity tile, int extraTicks, long deadline) {
            for (IGridNode node : nodes(tile)) {
                IGridTickable tickable = node.getService(IGridTickable.class);
                for (int tick = 0; tick < extraTicks && System.nanoTime() < deadline; tick++) {
                    if (tile.isInvalid() || !node.isActive()) break;
                    TickRateModulation result = tickable.tickingRequest(node, 1);
                    if (result == TickRateModulation.SLEEP || result == TickRateModulation.IDLE) break;
                }
            }
        }

        private static Set<IGridNode> nodes(TileEntity tile) {
            Set<IGridNode> nodes = Collections.newSetFromMap(new IdentityHashMap<>());
            if (tile instanceof IActionHost) add(nodes, ((IActionHost) tile).getActionableNode());
            for (EnumFacing side : EnumFacing.values()) {
                if (tile instanceof IInWorldGridNodeHost) add(nodes, ((IInWorldGridNodeHost) tile).getGridNode(side));
                if (tile instanceof IPartHost) {
                    IPart part = ((IPartHost) tile).getPart(side);
                    if (part != null) add(nodes, part.getGridNode());
                }
            }
            return nodes;
        }

        private static void add(Set<IGridNode> nodes, IGridNode node) {
            if (node != null && node.getService(IGridTickable.class) != null) nodes.add(node);
        }
    }
}
