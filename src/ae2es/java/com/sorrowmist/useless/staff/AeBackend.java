package com.sorrowmist.useless.staff;

import ae2.api.config.Actionable;
import ae2.api.config.FuzzyMode;
import ae2.api.implementations.blockentities.IWirelessAccessPoint;
import ae2.api.networking.GridHelper;
import ae2.api.networking.IGrid;
import ae2.api.networking.IGridConnection;
import ae2.api.networking.IGridNode;
import ae2.api.networking.IInWorldGridNodeHost;
import ae2.api.networking.security.IActionHost;
import ae2.api.networking.security.IActionSource;
import ae2.api.parts.IPart;
import ae2.api.parts.IPartHost;
import ae2.api.stacks.AEFluidKey;
import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import ae2.api.storage.IStorageProvider;
import ae2.api.storage.MEStorage;
import ae2.hooks.ticking.TickHandler;
import ae2.tile.networking.TileController;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

final class AeBackend extends AeStaff.NetworkAdapter<IGridNode, IGrid, IGridConnection> {
    static final String MOD_ID = "ae2";

    @Override Class<IGridNode> nodeType() { return IGridNode.class; }
    @Override boolean isWireless(TileEntity tile) { return tile instanceof IWirelessAccessPoint; }
    @Override boolean isWirelessOnline(TileEntity tile) {
        return isWireless(tile) && ((IWirelessAccessPoint) tile).isActive();
    }
    @Override boolean isHost(TileEntity tile) {
        return tile instanceof IActionHost || tile instanceof IInWorldGridNodeHost || tile instanceof IPartHost;
    }
    @Override boolean isActive(IGridNode node) { return node.isActive(); }
    @Override Iterable<IGridConnection> connections(IGridNode node) { return node.getConnections(); }
    @Override IGridNode otherSide(IGridConnection link, IGridNode node) { return link.getOtherSide(node); }
    @Override boolean isInWorld(IGridConnection link) { return link.isInWorld(); }
    @Override void destroy(IGridConnection link) { link.destroy(); }

    @Override IGridConnection createConnection(IGridNode access, IGridNode target) {
        try { return GridHelper.createConnection(access, target); }
        catch (IllegalStateException rejected) { return null; }
    }

    @Override void repath(IGrid grid) { grid.getPathingService().repath(); }

    @Override void nodeStorageReady(IGrid grid, IGridNode node) {
        if (node.getService(IStorageProvider.class) != null) grid.getStorageService().refreshNodeStorageProvider(node);
    }

    @Override void refreshStorage(IGrid grid) { grid.getStorageService().invalidateCache(); }

    @Override boolean hasNetwork(IGrid grid) {
        return !grid.getMachines(TileController.class).isEmpty() || grid.getEnergyService().isNetworkPowered();
    }
    @Override boolean canBuild(IGrid grid, EntityPlayer player) {
        // Supergiant has no network security service. The caller checks block permissions.
        return true;
    }

    @Override IGridNode wirelessNode(TileEntity tile) { return isWireless(tile) ? node(tile) : null; }

    @Override IGridNode node(TileEntity tile) {
        if (tile instanceof IActionHost) {
            IGridNode node = ((IActionHost) tile).getActionableNode();
            if (node != null) return node;
        }
        for (EnumFacing side : EnumFacing.values()) {
            if (tile instanceof IInWorldGridNodeHost) {
                IGridNode node = ((IInWorldGridNodeHost) tile).getGridNode(side);
                if (node != null) return node;
            }
            if (tile instanceof IPartHost) {
                IPart part = ((IPartHost) tile).getPart(side);
                if (part != null && part.getGridNode() != null) return part.getGridNode();
            }
        }
        return null;
    }

    @Override IGrid grid(IGridNode node) {
        try { return node == null ? null : node.grid(); }
        catch (IllegalStateException notReady) { return null; }
    }

    @Override void insert(EntityPlayerMP player, TileEntity tile, ItemStack drop) {
        IGrid grid = grid(accessNode(tile));
        AEItemKey key = AEItemKey.of(drop);
        if (grid == null || key == null) return;
        long inserted = grid.getStorageService().getInventory().insert(key, drop.getCount(), Actionable.MODULATE, source(player, tile));
        drop.shrink((int) Math.min(inserted, drop.getCount()));
    }

    @Override Iterable<? extends IGrid> grids() {
        return TickHandler.instance().getGridList();
    }

    @Override ItemStack extract(EntityPlayerMP player, TileEntity tile, ItemStack exact, Predicate<ItemStack> matches) {
        IGrid grid = grid(accessNode(tile));
        AEItemKey key = AEItemKey.of(exact);
        if (grid == null || key == null) return ItemStack.EMPTY;
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource source = source(player, tile);
        if (storage.extract(key, 1, Actionable.MODULATE, source) > 0) return key.toStack(1);
        for (Object2LongMap.Entry<AEKey> entry : storage.getAvailableStacks().findFuzzy(key, FuzzyMode.IGNORE_ALL)) {
            if (entry.getLongValue() <= 0 || !(entry.getKey() instanceof AEItemKey)) continue;
            AEItemKey candidate = (AEItemKey) entry.getKey();
            ItemStack single = candidate.toStack(1);
            if (matches.test(single) && storage.extract(candidate, 1, Actionable.MODULATE, source) > 0) return single;
        }
        return ItemStack.EMPTY;
    }

    @Override IItemHandler items(TileEntity tile, EntityPlayerMP player) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null) return null;
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource source = source(player, tile);
        List<ItemStack> types = new ArrayList<>();
        storage.getAvailableStacks().forEach(entry -> {
            if (entry.getKey() instanceof AEItemKey && entry.getLongValue() > 0) {
                AEItemKey key = (AEItemKey) entry.getKey();
                types.add(key.toStack((int) Math.min(entry.getLongValue(), key.getMaxStackSize())));
            }
        });
        return new IItemHandler() {
            @Override public int getSlots() { return types.size() + 1; }
            @Override public ItemStack getStackInSlot(int slot) {
                return slot >= 0 && slot < types.size() ? types.get(slot).copy() : ItemStack.EMPTY;
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot != types.size() || stack.isEmpty()) return stack;
                long added = storage.insert(AEItemKey.of(stack), stack.getCount(), action(simulate), source);
                if (added <= 0) return stack;
                if (added >= stack.getCount()) return ItemStack.EMPTY;
                ItemStack rest = stack.copy();
                rest.shrink((int) added);
                return rest;
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot < 0 || slot >= types.size() || amount <= 0) return ItemStack.EMPTY;
                AEItemKey key = AEItemKey.of(types.get(slot));
                int taken = (int) storage.extract(key, Math.min(amount, key.getMaxStackSize()), action(simulate), source);
                return taken <= 0 ? ItemStack.EMPTY : key.toStack(taken);
            }
            @Override public int getSlotLimit(int slot) { return 64; }
        };
    }

    @Override IFluidHandler fluids(TileEntity tile, EntityPlayerMP player) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null) return null;
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource source = source(player, tile);
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                List<IFluidTankProperties> tanks = new ArrayList<>();
                storage.getAvailableStacks().forEach(entry -> {
                    if (entry.getKey() instanceof AEFluidKey && entry.getLongValue() > 0) {
                        AEFluidKey key = (AEFluidKey) entry.getKey();
                        tanks.add(new FluidTankProperties(key.toStack((int) Math.min(entry.getLongValue(), Integer.MAX_VALUE)),
                                Integer.MAX_VALUE));
                    }
                });
                return tanks.toArray(new IFluidTankProperties[0]);
            }
            @Override public int fill(FluidStack fluid, boolean doFill) {
                AEFluidKey key = AEFluidKey.of(fluid);
                return key == null ? 0 : (int) storage.insert(key, fluid.amount, action(!doFill), source);
            }
            @Override public FluidStack drain(FluidStack fluid, boolean doDrain) {
                AEFluidKey key = AEFluidKey.of(fluid);
                if (key == null) return null;
                int amount = (int) storage.extract(key, fluid.amount, action(!doDrain), source);
                return amount <= 0 ? null : key.toStack(amount);
            }
            @Override public FluidStack drain(int amount, boolean doDrain) {
                if (amount <= 0) return null;
                for (IFluidTankProperties tank : getTankProperties()) {
                    FluidStack fluid = tank.getContents();
                    if (fluid == null) continue;
                    fluid.amount = Math.min(amount, fluid.amount);
                    FluidStack extracted = drain(fluid, doDrain);
                    if (extracted != null) return extracted;
                }
                return null;
            }
        };
    }

    private static IActionSource source(EntityPlayerMP player, TileEntity tile) {
        return IActionSource.ofPlayer(player, tile instanceof IActionHost ? (IActionHost) tile : null);
    }

    private static Actionable action(boolean simulate) { return simulate ? Actionable.SIMULATE : Actionable.MODULATE; }
}
