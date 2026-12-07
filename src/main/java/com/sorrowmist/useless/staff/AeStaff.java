package com.sorrowmist.useless.staff;

import java.util.Iterator;
import java.util.EnumSet;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.lang.ref.WeakReference;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import static com.sorrowmist.useless.staff.StaffSettings.Option.AE_CONNECT;
import static com.sorrowmist.useless.staff.StaffSettings.Option.AE_STORAGE;

public final class AeStaff {
    private static final String ACCESS = "UselessStaffWirelessAccess";
    private static volatile boolean unlimitedChannels;

    private AeStaff() {}

    public static boolean installed() { return Loader.isModLoaded(AeBackend.MOD_ID); }
    public static boolean unlimitedChannels() { return unlimitedChannels; }

    public static void applyChannelOverride(boolean enabled) {
        if (unlimitedChannels == enabled || !installed()) return;
        unlimitedChannels = enabled;
        backend().repathAll();
    }

    public static void clearChannelOverride() {
        unlimitedChannels = false;
    }

    static boolean isWirelessPoint(TileEntity tile) { return installed() && backend().handles(tile, true); }

    static boolean ignoresChannels(Object node) { return installed() && backend().ignoresChannels(node); }

    static EnumSet<?> channelFlags(EnumSet<?> flags, Object node) {
        if (!ignoresChannels(node)) return flags;
        EnumSet<?> copy = flags.clone();
        copy.removeIf(flag -> "REQUIRE_CHANNEL".equals(flag.name()));
        return copy;
    }

    private static NetworkAdapter<?, ?, ?> backend() { return Integration.INSTANCE; }

    private static final class Integration {
        private static final NetworkAdapter<?, ?, ?> INSTANCE = new AeBackend();
    }

    static IItemHandler itemEndpoint(TileEntity tile, EntityPlayerMP player) {
        return installed() && player != null ? backend().items(tile, player) : null;
    }

    static IFluidHandler fluidEndpoint(TileEntity tile, EntityPlayerMP player) {
        return installed() && player != null ? backend().fluids(tile, player) : null;
    }

    static IFluidHandler boundFluidEndpoint(EntityPlayerMP player, ItemStack tool) {
        if (!installed()) return null;
        TileEntity access = wirelessAccess(tool);
        return backend().isWirelessOnline(access) ? backend().fluids(access, player) : null;
    }

    static EnumActionResult useBlock(EntityPlayer player, World world, BlockPos pos, EnumFacing side, ItemStack tool) {
        boolean linking = StaffSettings.enabled(tool, AE_CONNECT);
        if (!installed() || !linking && !(player.isSneaking() && StaffSettings.enabled(tool, AE_STORAGE))) {
            return EnumActionResult.PASS;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (!backend().handles(tile, player.isSneaking())) return EnumActionResult.PASS;
        if (!world.isRemote && player instanceof EntityPlayerMP) {
            if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, side, tool)) return EnumActionResult.FAIL;
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            if (player.isSneaking()) backend().bind(serverPlayer, tile, tool);
            else backend().toggle(serverPlayer, tile, tool);
        }
        return EnumActionResult.SUCCESS;
    }

    static void storeDrop(EntityPlayerMP player, ItemStack tool, ItemStack drop) {
        if (!drop.isEmpty() && installed() && StaffSettings.enabled(tool, AE_STORAGE)) {
            TileEntity access = wirelessAccess(tool);
            if (access != null) backend().insert(player, access, drop);
        }
    }

    static ItemStack extractSupply(EntityPlayerMP player, ItemStack tool, ItemStack exact, Predicate<ItemStack> matches) {
        if (!installed()) return ItemStack.EMPTY;
        TileEntity access = wirelessAccess(tool);
        return access == null ? ItemStack.EMPTY : backend().extract(player, access, exact, matches);
    }

    static ItemStack buildingSupply(EntityPlayerMP player, ItemStack tool, ItemStack material, boolean simulate) {
        if (!installed() || !StaffSettings.enabled(tool, AE_STORAGE)) return ItemStack.EMPTY;
        IItemHandler items = itemEndpoint(wirelessAccess(tool), player);
        if (items == null) return ItemStack.EMPTY;
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stored = items.getStackInSlot(i);
            if (stored.isItemEqual(material) && ItemStack.areItemStackTagsEqual(stored, material)) {
                ItemStack extracted = items.extractItem(i, 1, simulate);
                if (!extracted.isEmpty()) return extracted;
            }
        }
        return ItemStack.EMPTY;
    }

    private static TileEntity wirelessAccess(ItemStack tool) {
        if (!tool.hasTagCompound()) return null;
        NBTTagCompound bound = tool.getTagCompound().getCompoundTag(ACCESS);
        return bound.hasKey("pos") ? at(bound.getInteger("dimension"), BlockPos.fromLong(bound.getLong("pos"))) : null;
    }

    private static TileEntity at(int dimension, BlockPos pos) {
        WorldServer world = DimensionManager.getWorld(dimension);
        return world != null && world.isBlockLoaded(pos) ? world.getTileEntity(pos) : null;
    }

    public static void tick(MinecraftServer server) {
        if (installed() && server != null && DimensionManager.getWorld(0) != null && server.getTickCounter() % 20 == 0) {
            backend().restore(AeLinkData.get(server));
            backend().refreshConnectedStorage();
        }
    }

    static void appendSnapshot(EntityPlayerMP player, NBTTagCompound snapshot) {
        ItemStack tool = StaffSettings.held(player);
        if (!installed() || !StaffSettings.isStaff(tool) || !StaffSettings.enabled(tool, AE_CONNECT) || !tool.hasTagCompound()) return;
        NBTTagCompound bound = tool.getTagCompound().getCompoundTag(ACCESS);
        if (!bound.hasKey("pos")) return;
        int dim = bound.getInteger("dimension");
        BlockPos access = BlockPos.fromLong(bound.getLong("pos"));
        NBTTagList markers = new NBTTagList();
        if (dim == player.dimension && player.getDistanceSqToCenter(access) <= 128 * 128) {
            NBTTagCompound marker = new NBTTagCompound();
            marker.setLong("pos", access.toLong());
            marker.setBoolean("access", true);
            markers.appendTag(marker);
        }
        for (AeLinkData.Link link : AeLinkData.get(player.getServer()).links) {
            if (link.targetDimension != player.dimension || !link.boundTo(dim, access) || player.getDistanceSqToCenter(link.target) > 128 * 128) continue;
            NBTTagCompound marker = new NBTTagCompound();
            marker.setLong("pos", link.target.toLong());
            markers.appendTag(marker);
            if (markers.tagCount() >= 128) break;
        }
        snapshot.setTag("ae_links", markers);
    }

    abstract static class NetworkAdapter<N, G, C> {
        private final Map<N, WeakReference<C>> EXEMPT = new WeakHashMap<>();
        private final Set<N> PENDING_STORAGE_REFRESH = Collections.newSetFromMap(new WeakHashMap<>());

        abstract Class<N> nodeType();
        abstract boolean isWireless(TileEntity tile);
        abstract boolean isWirelessOnline(TileEntity tile);
        abstract boolean isHost(TileEntity tile);
        abstract N wirelessNode(TileEntity tile);
        abstract N node(TileEntity tile);
        abstract G grid(N node);
        abstract boolean isActive(N node);
        abstract boolean hasNetwork(G grid);
        abstract boolean canBuild(G grid, EntityPlayer player);
        abstract Iterable<C> connections(N node);
        abstract N otherSide(C connection, N node);
        abstract boolean isInWorld(C connection);
        abstract void destroy(C connection);
        abstract C createConnection(N access, N target);
        abstract void repath(G grid);
        abstract Iterable<? extends G> grids();
        abstract void insert(EntityPlayerMP player, TileEntity tile, ItemStack stack);
        abstract ItemStack extract(EntityPlayerMP player, TileEntity tile, ItemStack exact, Predicate<ItemStack> matches);
        abstract IItemHandler items(TileEntity tile, EntityPlayerMP player);
        abstract IFluidHandler fluids(TileEntity tile, EntityPlayerMP player);

        final void repathAll() {
            for (G grid : grids()) repath(grid);
        }
        void connectionCreated(G grid, N node) {}
        void nodeStorageReady(G grid, N node) {}
        void refreshStorage(G grid) {}

        boolean handles(TileEntity tile, boolean sneaking) {
            return sneaking ? isWireless(tile) : isHost(tile);
        }

        boolean ignoresChannels(Object node) {
            WeakReference<C> ref = EXEMPT.get(node);
            C connection = ref == null ? null : ref.get();
            if (connection == null) return false;
            for (C link : connections(nodeType().cast(node))) if (link == connection) return true;
            return false;
        }

        final N accessNode(TileEntity tile) { return isWirelessOnline(tile) ? wirelessNode(tile) : null; }

        void bind(EntityPlayerMP player, TileEntity tile, ItemStack tool) {
            G grid = grid(wirelessNode(tile));
            if (grid != null && !canBuild(grid, player)) {
                say(player, "ae_connect.denied");
                return;
            }
            NBTTagCompound bound = new NBTTagCompound();
            bound.setInteger("dimension", player.dimension);
            bound.setLong("pos", tile.getPos().toLong());
            tool.getOrCreateSubCompound(ACCESS).merge(bound);
            say(player, "wireless_access_point_bound", coordinates(tile.getPos()));
        }

        void toggle(EntityPlayerMP player, TileEntity tile, ItemStack tool) {
            NBTTagCompound bound = tool.getSubCompound(ACCESS);
            if (bound == null || !bound.hasKey("pos")) {
                say(player, "ae_connect.not_bound");
                return;
            }
            int accessDim = bound.getInteger("dimension");
            BlockPos accessPos = BlockPos.fromLong(bound.getLong("pos"));
            BlockPos targetPos = tile.getPos();
            if (player.dimension == accessDim && targetPos.equals(accessPos)) {
                say(player, "ae_connect.access_point");
                return;
            }
            N target = node(tile);
            G targetGrid = grid(target);
            if (targetGrid == null) {
                say(player, "ae_connect.not_ready");
                return;
            }
            AeLinkData data = AeLinkData.get(player.getServer());
            AeLinkData.Link link = data.forTarget(player.dimension, targetPos);
            TileEntity accessTile = at(accessDim, accessPos);
            N access = wirelessNode(accessTile);
            G accessGrid = grid(access);
            if (!canBuild(targetGrid, player)
                    || accessGrid != null && !canBuild(accessGrid, player)) {
                say(player, "ae_connect.denied");
                return;
            }
            if (link != null && link.boundTo(accessDim, accessPos)) {
                C connection = connection(access, target);
                if (connection != null && !isInWorld(connection)) destroy(connection);
                EXEMPT.remove(target);
                PENDING_STORAGE_REFRESH.remove(target);
                G remainingGrid = grid(target);
                if (remainingGrid != null) repath(remainingGrid);
                data.links.remove(link);
                data.markDirty();
                say(player, "ae_connect.unlinked", coordinates(targetPos));
                return;
            }
            if (accessGrid == null || !isWirelessOnline(accessTile)) {
                WorldServer accessWorld = DimensionManager.getWorld(accessDim);
                String cause = accessWorld == null || !accessWorld.isBlockLoaded(accessPos) ? "access_point_unloaded"
                        : isWireless(accessTile) ? "access_point_offline" : "invalid_access_point";
                say(player, "ae_connect." + cause);
                return;
            }
            if (link != null || targetGrid == accessGrid || connection(access, target) != null || hasNetwork(targetGrid)) {
                say(player, "ae_connect.already_networked", coordinates(targetPos));
                return;
            }
            if (connect(access, target)) {
                data.links.add(new AeLinkData.Link(accessDim, accessPos, player.dimension, targetPos));
                data.markDirty();
                say(player, "ae_connect.linked", coordinates(targetPos));
            } else {
                say(player, "ae_connect.not_ready");
            }
        }

        void restore(AeLinkData data) {
            Iterator<AeLinkData.Link> it = data.links.iterator();
            while (it.hasNext()) {
                AeLinkData.Link link = it.next();
                WorldServer source = DimensionManager.getWorld(link.accessDimension);
                WorldServer destination = DimensionManager.getWorld(link.targetDimension);
                if (source == null || destination == null || !source.isBlockLoaded(link.access)
                        || !destination.isBlockLoaded(link.target)) continue;
                TileEntity accessTile = source.getTileEntity(link.access);
                TileEntity targetTile = destination.getTileEntity(link.target);
                if (!isWireless(accessTile) || !isHost(targetTile)) {
                    it.remove();
                    data.markDirty();
                    continue;
                }
                N access = accessNode(accessTile), target = node(targetTile);
                G accessGrid = grid(access), targetGrid = grid(target);
                if (accessGrid != null && targetGrid != null && accessGrid != targetGrid
                        && connection(access, target) == null && !hasNetwork(targetGrid)) connect(access, target);
            }
        }

        private boolean connect(N access, N target) {
            C connection = createConnection(access, target);
            if (connection == null) return false;
            EXEMPT.put(target, new WeakReference<>(connection));
            PENDING_STORAGE_REFRESH.add(target);
            G grid = grid(target);
            if (grid != null) {
                connectionCreated(grid, target);
                repath(grid);
            }
            return true;
        }

        void refreshConnectedStorage() {
            if (PENDING_STORAGE_REFRESH.isEmpty()) return;
            Set<G> changed = Collections.newSetFromMap(new IdentityHashMap<>());
            Iterator<N> pending = PENDING_STORAGE_REFRESH.iterator();
            while (pending.hasNext()) {
                N target = pending.next();
                if (!ignoresChannels(target)) {
                    pending.remove();
                    continue;
                }
                if (!isActive(target)) continue;
                pending.remove();
                G grid = grid(target);
                if (grid != null) {
                    nodeStorageReady(grid, target);
                    changed.add(grid);
                }
            }
            for (G grid : changed) refreshStorage(grid);
        }

        private C connection(N access, N target) {
            if (access == null || target == null) return null;
            for (C link : connections(target)) if (otherSide(link, target) == access) return link;
            return null;
        }

        private static String coordinates(BlockPos pos) { return pos.getX() + ", " + pos.getY() + ", " + pos.getZ(); }
    }

    private static void say(EntityPlayer player, String key, Object... args) {
        player.sendStatusMessage(new TextComponentTranslation("gui.useless_mod." + key, args), true);
    }
}
