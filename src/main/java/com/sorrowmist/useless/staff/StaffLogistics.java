package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.network.ModNetwork;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import static com.sorrowmist.useless.staff.StaffSettings.Option.LOGISTICS;

public final class StaffLogistics extends WorldSavedData {
    private static final String NAME = "useless_staff_logistics";
    private static final String TOOL_ID = "UselessStaffLogistics";
    private static final int NODE_LIMIT = 24;
    public static final int ROUTES = 9;
    private final Map<UUID, Network> networks = new HashMap<>();

    public StaffLogistics(String name) { super(name); }

    private static StaffLogistics get(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getMapStorage();
        StaffLogistics data = (StaffLogistics) storage.getOrLoadData(StaffLogistics.class, NAME);
        if (data == null) {
            data = new StaffLogistics(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    public static EnumActionResult bind(EntityPlayer player, World world, BlockPos pos, EnumFacing side, ItemStack tool) {
        if (!player.isSneaking() || !StaffSettings.enabled(tool, LOGISTICS)) return EnumActionResult.PASS;
        TileEntity tile = world.getTileEntity(pos);
        if (!bindable(tile, side)) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP && !world.isRemote) {
            if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, side, tool)) return EnumActionResult.FAIL;
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            StaffLogistics data = get(serverPlayer.getServer());
            Network network = data.network(serverPlayer, tool, true);
            if (network == null) return EnumActionResult.FAIL;
            Node existing = network.node(player.dimension, pos);
            if (existing != null) {
                network.nodes.remove(existing);
                bindingMessage(player, pos, "unbound");
            } else if (network.nodes.size() < NODE_LIMIT) {
                String label = world.getBlockState(pos).getBlock().getLocalizedName();
                network.nodes.add(new Node(player.dimension, pos, side, label));
                bindingMessage(player, pos, "bound");
            }
            data.markDirty();
        }
        return EnumActionResult.SUCCESS;
    }

    private static void bindingMessage(EntityPlayer player, BlockPos pos, String action) {
        String dimension = player.dimension == -1 ? "minecraft:the_nether" : player.dimension == 1 ? "minecraft:the_end"
                : player.dimension == 0 ? "minecraft:overworld" : player.world.provider.getDimensionType().getName();
        String coordinates = dimension + " " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
        TextComponentTranslation message = new TextComponentTranslation("gui.useless_mod.wireless_logistics." + action, coordinates);
        message.getStyle().setColor(TextFormatting.GREEN);
        player.sendStatusMessage(message, true);
    }

    private static boolean bindable(TileEntity tile, EnumFacing side) {
        return tile != null && (tile.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side)
                || tile.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side)
                || tile.hasCapability(CapabilityEnergy.ENERGY, side) || AeStaff.isWirelessPoint(tile));
    }

    public static void open(EntityPlayerMP player, ItemStack tool, int hand) {
        if (!StaffSettings.enabled(tool, LOGISTICS)) return;
        StaffLogistics data = get(player.getServer());
        Network network = data.network(player, tool, true);
        if (network == null) return;
        NBTTagCompound state = new NBTTagCompound();
        state.setInteger("hand", hand);
        state.setTag("nodes", network.writeNodes());
        ModNetwork.openLogistics(player, state);
    }

    public static void edit(EntityPlayerMP player, ItemStack tool, NBTTagCompound payload) {
        if (!StaffSettings.enabled(tool, LOGISTICS)) return;
        StaffLogistics data = get(player.getServer());
        Network network = data.network(player, tool, false);
        if (network == null) return;
        Node node = network.node(payload.getInteger("dimension"), BlockPos.fromLong(payload.getLong("pos")));
        int index = payload.getInteger("index");
        if (node == null || index < 0 || index >= ROUTES) return;
        node.routes[index] = new Route(payload.getCompoundTag("route"));
        data.markDirty();
    }

    private Network network(EntityPlayerMP player, ItemStack tool, boolean create) {
        NBTTagCompound tagged = tool.getSubCompound(TOOL_ID);
        if (tagged != null && tagged.hasUniqueId("id")) {
            UUID id = tagged.getUniqueId("id");
            Network existing = networks.get(id);
            if (existing != null) return player.getUniqueID().equals(existing.owner) ? existing : null;
        }
        if (!create) return null;
        UUID id = UUID.randomUUID();
        tool.getOrCreateSubCompound(TOOL_ID).setUniqueId("id", id);
        Network network = new Network(player.getUniqueID());
        networks.put(id, network);
        markDirty();
        return network;
    }

    static void appendHighlights(EntityPlayerMP player, ItemStack tool, NBTTagCompound snapshot) {
        if (!StaffSettings.enabled(tool, LOGISTICS)) return;
        Network network = get(player.getServer()).network(player, tool, false);
        if (network == null) return;
        NBTTagList anchors = new NBTTagList();
        for (Node node : network.nodes) {
            if (node.dim != player.dimension || player.getDistanceSqToCenter(node.pos) > 128 * 128) continue;
            int flow = 0;
            for (Route route : node.routes) {
                if (route.enabled) flow = Math.max(flow, route.output ? 2 : 1);
            }
            NBTTagCompound marker = new NBTTagCompound();
            marker.setLong("pos", node.pos.toLong());
            marker.setInteger("flow", flow);
            anchors.appendTag(marker);
        }
        snapshot.setTag("logistics_links", anchors);
    }

    public static void tick(MinecraftServer server) {
        if (server == null || !server.isServerRunning() || DimensionManager.getWorld(0) == null) return;
        long now = server.getTickCounter();
        for (Network network : get(server).networks.values()) {
            if (network.nodes.size() < 2) continue;
            EntityPlayerMP owner = server.getPlayerList().getPlayerByUUID(network.owner);
            for (int i = 0; i < ROUTES; i++) schedule(network, i, now, owner);
        }
    }

    private static void schedule(Network network, int index, long now, EntityPlayerMP owner) {
        for (Node source : network.nodes) {
            Route route = source.routes[index];
            if (!route.enabled || !route.output || now < route.next) continue;
            TileEntity extractor = source.tile();
            boolean moved = false;
            if (extractor != null && !TimeStop.paused(extractor.getWorld())) {
                List<Node> receivers = new ArrayList<>();
                for (Node destination : network.nodes) {
                    Route input = destination.routes[index];
                    if (destination != source && input.enabled && !input.output && input.medium == route.medium) receivers.add(destination);
                }
                receivers.sort(Comparator.comparingInt((Node destination) -> destination.routes[index].weight).reversed());
                for (Node destination : receivers) {
                    TileEntity receiver = destination.tile();
                    if (receiver != null && !TimeStop.paused(receiver.getWorld())) {
                        moved |= transfer(extractor, receiver, source.side, destination.side, route, destination.routes[index], owner);
                    }
                }
            }
            int cap = PortConfig.MOD_SERVER.flag("stafflink.stafflink_idle_backoff_enabled")
                    ? Integer.highestOneBit(PortConfig.MOD_SERVER.integer("stafflink.stafflink_idle_backoff_cap")) : 1;
            route.delay = moved ? 1 : Math.min(cap, route.delay * 2);
            route.next = now + (long) route.delay * route.interval;
        }
    }

    private static boolean transfer(TileEntity source, TileEntity receiver, EnumFacing sourceSide, EnumFacing receiverSide,
                                    Route output, Route input, EntityPlayerMP owner) {
        int count = Math.min(output.amount, input.amount);
        if (output.medium == 0) {
            IItemHandler from = source.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, sourceSide);
            IItemHandler to = receiver.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, receiverSide);
            if (from == null) from = AeStaff.itemEndpoint(source, owner);
            if (to == null) to = AeStaff.itemEndpoint(receiver, owner);
            return from != null && to != null && moveItems(source, from, to, count, output, input);
        }
        if (output.medium == 1) {
            IFluidHandler from = source.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, sourceSide);
            IFluidHandler to = receiver.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, receiverSide);
            if (from == null) from = AeStaff.fluidEndpoint(source, owner);
            if (to == null) to = AeStaff.fluidEndpoint(receiver, owner);
            if (from == null || to == null) return false;
            FluidStack available = from.drain(count, false);
            if (available == null || !output.allows(available.getFluid().getName()) || !input.allows(available.getFluid().getName())) return false;
            available.amount = Math.min(available.amount, to.fill(available, false));
            if (available.amount <= 0) return false;
            FluidStack extracted = from.drain(available, true);
            if (extracted == null) return false;
            int received = to.fill(extracted, true);
            extracted.amount -= received;
            if (extracted.amount > 0) from.fill(extracted, true);
            return received > 0;
        }
        IEnergyStorage from = source.getCapability(CapabilityEnergy.ENERGY, sourceSide);
        IEnergyStorage to = receiver.getCapability(CapabilityEnergy.ENERGY, receiverSide);
        if (from == null || to == null || !from.canExtract() || !to.canReceive()) return false;
        int allowed = Math.min(from.extractEnergy(count, true), to.receiveEnergy(count, true));
        if (allowed <= 0) return false;
        int extracted = from.extractEnergy(allowed, false);
        int received = to.receiveEnergy(extracted, false);
        if (received < extracted) from.receiveEnergy(extracted - received, false);
        return received > 0;
    }

    private static boolean moveItems(TileEntity tile, IItemHandler from, IItemHandler to, int limit, Route output, Route input) {
        int remaining = limit;
        for (int slot = 0; slot < from.getSlots() && remaining > 0; slot++) {
            ItemStack offered = from.extractItem(slot, remaining, true);
            if (offered.isEmpty() || offered.getItem().getRegistryName() == null) continue;
            String id = offered.getItem().getRegistryName().toString();
            if (!output.allows(id) || !input.allows(id)) continue;
            int accepted = offered.getCount() - ItemHandlerHelper.insertItemStacked(to, offered.copy(), true).getCount();
            if (accepted <= 0) continue;
            ItemStack extracted = from.extractItem(slot, accepted, false);
            if (extracted.isEmpty()) continue;
            ItemStack leftover = ItemHandlerHelper.insertItemStacked(to, extracted.copy(), false);
            remaining -= extracted.getCount() - leftover.getCount();
            if (!leftover.isEmpty()) {
                leftover = ItemHandlerHelper.insertItemStacked(from, leftover, false);
                if (!leftover.isEmpty()) net.minecraft.block.Block.spawnAsEntity(tile.getWorld(), tile.getPos(), leftover);
            }
        }
        return remaining < limit;
    }

    @Override public void readFromNBT(NBTTagCompound data) {
        networks.clear();
        NBTTagList entries = data.getTagList("networks", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound tag = entries.getCompoundTagAt(i);
            if (!tag.hasUniqueId("id") || !tag.hasUniqueId("owner")) continue;
            Network network = new Network(tag.getUniqueId("owner"));
            NBTTagList nodes = tag.getTagList("nodes", 10);
            for (int j = 0; j < Math.min(NODE_LIMIT, nodes.tagCount()); j++) network.nodes.add(new Node(nodes.getCompoundTagAt(j)));
            networks.put(tag.getUniqueId("id"), network);
        }
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagList entries = new NBTTagList();
        networks.forEach((id, network) -> {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setUniqueId("id", id);
            entry.setUniqueId("owner", network.owner);
            entry.setTag("nodes", network.writeNodes());
            entries.appendTag(entry);
        });
        data.setTag("networks", entries);
        return data;
    }

    private static final class Network {
        final UUID owner;
        final List<Node> nodes = new ArrayList<>();
        Network(UUID owner) { this.owner = owner; }
        NBTTagList writeNodes() {
            NBTTagList entries = new NBTTagList();
            nodes.forEach(node -> entries.appendTag(node.write()));
            return entries;
        }
        Node node(int dim, BlockPos pos) {
            for (Node node : nodes) if (node.dim == dim && pos.equals(node.pos)) return node;
            return null;
        }
    }

    private static final class Node {
        final int dim;
        final BlockPos pos;
        final EnumFacing side;
        final String label;
        final Route[] routes = new Route[ROUTES];
        Node(int dim, BlockPos pos, EnumFacing side, String label) {
            this.dim = dim;
            this.pos = pos.toImmutable();
            this.side = side;
            this.label = label;
            for (int i = 0; i < ROUTES; i++) routes[i] = new Route(new NBTTagCompound());
        }
        Node(NBTTagCompound tag) {
            this(tag.getInteger("dimension"), BlockPos.fromLong(tag.getLong("pos")),
                    EnumFacing.byIndex(tag.getInteger("side")), tag.getString("label"));
            NBTTagList entries = tag.getTagList("routes", 10);
            for (int i = 0; i < Math.min(ROUTES, entries.tagCount()); i++) routes[i] = new Route(entries.getCompoundTagAt(i));
        }
        TileEntity tile() {
            WorldServer world = DimensionManager.getWorld(dim);
            return world != null && world.isBlockLoaded(pos) ? world.getTileEntity(pos) : null;
        }
        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("dimension", dim);
            tag.setLong("pos", pos.toLong());
            tag.setInteger("side", side.getIndex());
            tag.setString("label", label);
            NBTTagList entries = new NBTTagList();
            for (Route route : routes) entries.appendTag(route.write());
            tag.setTag("routes", entries);
            return tag;
        }
    }

    private static final class Route {
        final boolean enabled, output;
        final int medium, amount, interval, weight;
        final String filter;
        final java.util.regex.Pattern pattern;
        long next;
        int delay = 1;
        Route(NBTTagCompound tag) {
            enabled = tag.getBoolean("enabled");
            output = tag.getBoolean("output");
            medium = MathHelper.clamp(tag.getInteger("medium"), 0, 2);
            amount = Math.max(1, tag.hasKey("amount") ? tag.getInteger("amount") : 64);
            interval = MathHelper.clamp(tag.hasKey("interval") ? tag.getInteger("interval") : 20, 1, 1200);
            weight = MathHelper.clamp(tag.getInteger("weight"), -99, 99);
            String raw = tag.getString("filter").trim();
            filter = raw.length() <= 80 ? raw : "";
            StringBuilder expression = new StringBuilder();
            String glob = filter.startsWith("!") ? filter.substring(1) : filter;
            for (char c : glob.toCharArray()) expression.append(c == '*' ? ".*" : c == '?' ? "." : java.util.regex.Pattern.quote(String.valueOf(c)));
            pattern = glob.isEmpty() ? null : java.util.regex.Pattern.compile(expression.toString());
        }
        boolean allows(String id) {
            return pattern == null || pattern.matcher(id).matches() != filter.startsWith("!");
        }
        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("enabled", enabled);
            tag.setBoolean("output", output);
            tag.setInteger("medium", medium);
            tag.setInteger("amount", amount);
            tag.setInteger("interval", interval);
            tag.setInteger("weight", weight);
            tag.setString("filter", filter);
            return tag;
        }
    }
}
