package com.sorrowmist.useless.staff;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.config.SecurityPermissions;
import appeng.api.exceptions.FailedConnectionException;
import appeng.api.implementations.tiles.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkChannelChanged;
import appeng.api.networking.events.MENetworkChannelsChanged;
import appeng.api.networking.pathing.IPathingGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.channels.IFluidStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.util.AEPartLocation;
import appeng.hooks.TickHandler;
import appeng.me.helpers.PlayerSource;
import appeng.tile.networking.TileController;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.FluidTankProperties;

final class AeBackend extends AeStaff.NetworkAdapter<IGridNode, IGrid, IGridConnection> {
    static final String MOD_ID = "appliedenergistics2";

    @Override Class<IGridNode> nodeType() { return IGridNode.class; }
    @Override boolean isWireless(TileEntity tile) { return tile instanceof IWirelessAccessPoint; }
    @Override boolean isWirelessOnline(TileEntity tile) {
        return isWireless(tile) && ((IWirelessAccessPoint) tile).isActive();
    }
    @Override boolean isHost(TileEntity tile) {
        return tile instanceof IGridHost || tile instanceof IActionHost || tile instanceof IPartHost;
    }

    @Override boolean isActive(IGridNode node) { return node.isActive(); }
    @Override Iterable<IGridConnection> connections(IGridNode node) { return node.getConnections(); }
    @Override IGridNode otherSide(IGridConnection link, IGridNode node) { return link.getOtherSide(node); }
    @Override boolean isInWorld(IGridConnection link) { return link.hasDirection(); }
    @Override void destroy(IGridConnection link) { link.destroy(); }

    @Override IGridConnection createConnection(IGridNode access, IGridNode target) {
        try {
            return AEApi.instance().grid().createGridConnection(access, target);
        } catch (FailedConnectionException | IllegalStateException rejected) {
            return null;
        }
    }

    @Override void connectionCreated(IGrid grid, IGridNode node) { grid.postEventTo(node, new MENetworkChannelChanged(node)); }
    @Override void nodeStorageReady(IGrid grid, IGridNode node) { grid.postEventTo(node, new MENetworkChannelsChanged()); }
    @Override void refreshStorage(IGrid grid) { grid.postEvent(new MENetworkCellArrayUpdate()); }

    @Override void repath(IGrid grid) {
        IPathingGrid pathing = grid.getCache(IPathingGrid.class);
        if (pathing != null) pathing.repath();
    }

    @Override boolean hasNetwork(IGrid grid) {
        IEnergyGrid energy = grid.getCache(IEnergyGrid.class);
        return !grid.getMachines(TileController.class).isEmpty() || energy != null && energy.isNetworkPowered();
    }

    @Override boolean canBuild(IGrid grid, EntityPlayer player) { return allowed(grid, player, SecurityPermissions.BUILD); }

    private static boolean allowed(IGrid grid, EntityPlayer player, SecurityPermissions permission) {
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        return security == null || !security.isAvailable() || security.hasPermission(player, permission);
    }

    @Override IGridNode wirelessNode(TileEntity tile) {
        return tile instanceof IWirelessAccessPoint ? ((IWirelessAccessPoint) tile).getActionableNode() : null;
    }

    @Override IGridNode node(TileEntity tile) {
        if (tile instanceof IActionHost) {
            IGridNode node = ((IActionHost) tile).getActionableNode();
            if (node != null) return node;
        }
        if (tile instanceof IGridHost) {
            IGridHost host = (IGridHost) tile;
            IGridNode internal = host.getGridNode(AEPartLocation.INTERNAL);
            if (internal != null) return internal;
            for (AEPartLocation side : AEPartLocation.SIDE_LOCATIONS) {
                IGridNode node = host.getGridNode(side);
                if (node != null) return node;
            }
        }
        if (tile instanceof IPartHost) {
            IPartHost host = (IPartHost) tile;
            for (AEPartLocation side : AEPartLocation.values()) {
                IPart part = host.getPart(side);
                if (part != null && part.getGridNode() != null) return part.getGridNode();
            }
        }
        return null;
    }

    @Override IGrid grid(IGridNode node) {
        try { return node == null ? null : node.getGrid(); }
        catch (IllegalStateException notReady) { return null; }
    }

    @Override void insert(EntityPlayerMP player, TileEntity tile, ItemStack drop) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null || !allowed(grid, player, SecurityPermissions.INJECT)) return;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage == null) return;
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        IMEMonitor<IAEItemStack> inventory = storage.getInventory(channel);
        IAEItemStack input = channel.createStack(drop);
        if (inventory == null || input == null) return;
        IAEItemStack remainder = inventory.injectItems(input, Actionable.MODULATE, new PlayerSource(player, (IActionHost) tile));
        int kept = remainder == null ? 0 : (int) Math.max(0, Math.min(drop.getCount(), remainder.getStackSize()));
        drop.setCount(kept);
    }

    @Override Iterable<? extends IGrid> grids() {
        return TickHandler.INSTANCE.getGridList();
    }

    @Override ItemStack extract(EntityPlayerMP player, TileEntity tile, ItemStack exact, Predicate<ItemStack> matches) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null || !allowed(grid, player, SecurityPermissions.EXTRACT)) return ItemStack.EMPTY;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage == null) return ItemStack.EMPTY;
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        IMEMonitor<IAEItemStack> inventory = storage.getInventory(channel);
        IAEItemStack request = channel.createStack(exact);
        if (inventory == null || request == null) return ItemStack.EMPTY;
        PlayerSource source = new PlayerSource(player, (IActionHost) tile);
        IAEItemStack extracted = inventory.extractItems(request, Actionable.MODULATE, source);
        if (extracted != null) return extracted.createItemStack();
        for (IAEItemStack candidate : inventory.getStorageList().findFuzzy(request, FuzzyMode.IGNORE_ALL)) {
            if (candidate.getStackSize() <= 0) continue;
            IAEItemStack single = candidate.copy().setStackSize(1);
            if (!matches.test(single.createItemStack())) continue;
            extracted = inventory.extractItems(single, Actionable.MODULATE, source);
            if (extracted != null) return extracted.createItemStack();
        }
        return ItemStack.EMPTY;
    }

    @Override IItemHandler items(TileEntity tile, EntityPlayerMP player) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null) return null;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage == null) return null;
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        IMEMonitor<IAEItemStack> monitor = storage.getInventory(channel);
        PlayerSource source = new PlayerSource(player, (IActionHost) tile);
        List<IAEItemStack> types = new ArrayList<>();
        if (allowed(grid, player, SecurityPermissions.EXTRACT)) {
            for (IAEItemStack item : monitor.getStorageList()) if (item.getStackSize() > 0) types.add(item.copy());
        }
        return new IItemHandler() {
            @Override public int getSlots() { return types.size() + 1; }
            @Override public ItemStack getStackInSlot(int slot) {
                if (slot >= types.size()) return ItemStack.EMPTY;
                IAEItemStack value = types.get(slot);
                return value.copy().setStackSize(Math.min(value.getStackSize(), value.getDefinition().getMaxStackSize())).createItemStack();
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (stack.isEmpty() || slot != types.size() || !allowed(grid, player, SecurityPermissions.INJECT)) return stack;
                IAEItemStack input = channel.createStack(stack);
                if (input == null) return stack;
                IAEItemStack left = monitor.injectItems(input, simulate ? Actionable.SIMULATE : Actionable.MODULATE, source);
                return left == null ? ItemStack.EMPTY : left.createItemStack();
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot >= types.size() || amount <= 0 || !allowed(grid, player, SecurityPermissions.EXTRACT)) return ItemStack.EMPTY;
                IAEItemStack input = types.get(slot).copy();
                input.setStackSize(Math.min(amount, input.getDefinition().getMaxStackSize()));
                IAEItemStack extracted = monitor.extractItems(input, simulate ? Actionable.SIMULATE : Actionable.MODULATE, source);
                return extracted == null ? ItemStack.EMPTY : extracted.createItemStack();
            }
            @Override public int getSlotLimit(int slot) { return 64; }
        };
    }

    @Override IFluidHandler fluids(TileEntity tile, EntityPlayerMP player) {
        IGrid grid = grid(accessNode(tile));
        if (grid == null) return null;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage == null) return null;
        IFluidStorageChannel channel = AEApi.instance().storage().getStorageChannel(IFluidStorageChannel.class);
        IMEMonitor<IAEFluidStack> monitor = storage.getInventory(channel);
        PlayerSource source = new PlayerSource(player, (IActionHost) tile);
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                List<IFluidTankProperties> result = new ArrayList<>();
                if (allowed(grid, player, SecurityPermissions.EXTRACT)) {
                    for (IAEFluidStack kind : monitor.getStorageList()) {
                        if (kind.getStackSize() > 0) result.add(new FluidTankProperties(kind.getFluidStack(), Integer.MAX_VALUE));
                    }
                }
                return result.toArray(new IFluidTankProperties[0]);
            }
            @Override public int fill(FluidStack fluid, boolean doFill) {
                if (fluid == null || !allowed(grid, player, SecurityPermissions.INJECT)) return 0;
                IAEFluidStack input = channel.createStack(fluid);
                if (input == null) return 0;
                IAEFluidStack left = monitor.injectItems(input, doFill ? Actionable.MODULATE : Actionable.SIMULATE, source);
                return fluid.amount - (left == null ? 0 : (int) left.getStackSize());
            }
            @Override public FluidStack drain(FluidStack fluid, boolean doDrain) {
                if (fluid == null || !allowed(grid, player, SecurityPermissions.EXTRACT)) return null;
                IAEFluidStack input = channel.createStack(fluid);
                if (input == null) return null;
                IAEFluidStack value = monitor.extractItems(input, doDrain ? Actionable.MODULATE : Actionable.SIMULATE, source);
                return value == null ? null : value.getFluidStack();
            }
            @Override public FluidStack drain(int amount, boolean doDrain) {
                for (IFluidTankProperties tank : getTankProperties()) {
                    FluidStack available = tank.getContents();
                    if (available == null) continue;
                    available.amount = Math.min(amount, available.amount);
                    FluidStack extracted = drain(available, doDrain);
                    if (extracted != null) return extracted;
                }
                return null;
            }
        };
    }
}
