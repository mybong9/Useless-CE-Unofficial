package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import static com.sorrowmist.useless.staff.StaffSettings.Option.BUILD_CORE;
import static com.sorrowmist.useless.staff.StaffSettings.Option.BUILD_WAND;

final class StaffBuilding {
    private static final Map<UUID, Edit> HISTORY = new HashMap<>();

    private StaffBuilding() {}

    static boolean active(ItemStack staff) { return StaffSettings.enabled(staff, BUILD_WAND); }

    static EnumActionResult use(EntityPlayer player, World world, BlockPos pos, EnumFacing face, EnumHand hand,
                                float hitX, float hitY, float hitZ) {
        ItemStack staff = player.getHeldItem(hand);
        if (!active(staff)) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP) {
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            if (player.isSneaking()) undo(serverPlayer, pos);
            else operate(serverPlayer, pos, face, hand, hitX, hitY, hitZ);
        }
        return EnumActionResult.SUCCESS;
    }

    static boolean useAir(EntityPlayer player, EnumHand hand) {
        ItemStack staff = player.getHeldItem(hand);
        if (!active(staff)) return false;
        if (player instanceof EntityPlayerMP && !player.isSneaking() && StaffSettings.get(staff, BUILD_CORE) == 1) {
            ItemStack material = player.getHeldItemOffhand();
            if (material.getItem() instanceof ItemBlock) {
                BlockPos pos = player.getPosition().down().offset(player.getHorizontalFacing());
                Edit edit = new Edit(player.dimension);
                place((EntityPlayerMP) player, pos, EnumFacing.UP, hand, material.copy(), 0.5F, 1.0F, 0.5F, edit);
                remember(player, edit);
            }
        }
        return true;
    }

    private static void operate(EntityPlayerMP player, BlockPos hit, EnumFacing face, EnumHand hand, float hitX, float hitY, float hitZ) {
        World world = player.world;
        Edit edit = new Edit(player.dimension);
        int core = StaffSettings.get(player.getHeldItem(hand), BUILD_CORE);
        IBlockState source = world.getBlockState(hit);
        if (core == 2) {
            int limit = PortConfig.MOD_SERVER.integer("beef_tool.construction_wand_destruction_limit");
            for (BlockPos pos : plane(player, hit, face, source.getBlock(), limit, false)) {
                IBlockState previous = world.getBlockState(pos);
                if (previous.getBlockHardness(world, pos) < 0 || world.getTileEntity(pos) != null) continue;
                if (ForgeHooks.onBlockBreakEvent(world, player.interactionManager.getGameType(), player, pos) >= 0
                        && world.setBlockToAir(pos)) edit.blocks.add(new Change(pos, previous, Blocks.AIR.getDefaultState(), ItemStack.EMPTY));
            }
        } else {
            ItemStack material = player.getHeldItemOffhand();
            if (!(material.getItem() instanceof ItemBlock)) {
                Item type = Item.getItemFromBlock(source.getBlock());
                if (!(type instanceof ItemBlock)) return;
                material = new ItemStack(type, 1, source.getBlock().damageDropped(source));
            }
            ItemStack prototype = material.copy();
            if (core == 1) {
                place(player, hit.offset(face.getOpposite()), face, hand, prototype, hitX, hitY, hitZ, edit);
            } else {
                int limit = PortConfig.MOD_SERVER.integer("beef_tool.construction_wand_build_limit");
                for (BlockPos pos : plane(player, hit.offset(face), face, source.getBlock(), limit, true)) {
                    if (!place(player, pos, face, hand, prototype, hitX, hitY, hitZ, edit) && !hasMaterial(player, prototype)) break;
                }
            }
        }
        remember(player, edit);
    }

    private static List<BlockPos> plane(EntityPlayerMP player, BlockPos seed, EnumFacing face, Block source, int limit, boolean build) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        pending.add(seed);
        World world = player.world;
        int visitedLimit = Math.max(64, Math.min(200000, limit * 16));
        while (!pending.isEmpty() && result.size() < limit && visited.size() < visitedLimit) {
            BlockPos pos = pending.removeFirst();
            if (!visited.add(pos) || !world.isBlockLoaded(pos) || !world.isBlockModifiable(player, pos)) continue;
            BlockPos matching = build ? pos.offset(face.getOpposite()) : pos;
            if (world.getBlockState(matching).getBlock() != source) continue;
            if (build && !world.getBlockState(pos).getBlock().isReplaceable(world, pos)) continue;
            result.add(pos);
            for (EnumFacing next : EnumFacing.values()) if (next.getAxis() != face.getAxis()) pending.addLast(pos.offset(next));
        }
        return result;
    }

    private static boolean place(EntityPlayerMP player, BlockPos pos, EnumFacing face, EnumHand hand, ItemStack material,
                                 float hitX, float hitY, float hitZ, Edit edit) {
        World world = player.world;
        ItemBlock item = (ItemBlock) material.getItem();
        Block block = item.getBlock();
        if (!world.isBlockLoaded(pos) || !world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, face, material)
                || !world.mayPlace(block, pos, false, face, player)) return false;
        ItemStack staff = player.getHeldItem(hand);
        ItemStack ae = player.isCreative() ? ItemStack.EMPTY : AeStaff.buildingSupply(player, staff, material, false);
        ItemStack supply = player.isCreative() ? material : ae.isEmpty() ? inventorySupply(player, material) : ae;
        if (supply.isEmpty()) return false;
        IBlockState previous = world.getBlockState(pos);
        IBlockState placed = block.getStateForPlacement(world, pos, face, hitX, hitY, hitZ,
                item.getMetadata(material.getMetadata()), player, hand);
        BlockSnapshot snapshot = BlockSnapshot.getBlockSnapshot(world, pos);
        ItemStack used = material.copy();
        used.setCount(1);
        if (!item.placeBlockAt(used, player, world, pos, face, hitX, hitY, hitZ, placed)) {
            returnToGrid(player, staff, ae);
            return false;
        }
        if (ForgeEventFactory.onPlayerBlockPlace(player, snapshot, face, hand).isCanceled()) {
            snapshot.restore(true, false);
            returnToGrid(player, staff, ae);
            return false;
        }
        if (!player.isCreative() && ae.isEmpty()) supply.shrink(1);
        edit.blocks.add(new Change(pos, previous, world.getBlockState(pos), player.isCreative() ? ItemStack.EMPTY : used));
        return true;
    }

    private static ItemStack inventorySupply(EntityPlayerMP player, ItemStack item) {
        ItemStack offhand = player.getHeldItemOffhand();
        if (matches(offhand, item)) return offhand;
        for (ItemStack stack : player.inventory.mainInventory) if (matches(stack, item)) return stack;
        return ItemStack.EMPTY;
    }

    private static boolean hasMaterial(EntityPlayerMP player, ItemStack item) {
        return player.isCreative() || !inventorySupply(player, item).isEmpty()
                || !AeStaff.buildingSupply(player, StaffSettings.held(player), item, true).isEmpty();
    }

    private static void returnToGrid(EntityPlayerMP player, ItemStack staff, ItemStack material) {
        if (material.isEmpty()) return;
        AeStaff.storeDrop(player, staff, material);
        if (!material.isEmpty()) player.inventory.addItemStackToInventory(material);
        if (!material.isEmpty()) player.dropItem(material, false);
    }

    private static boolean matches(ItemStack stack, ItemStack item) { return !stack.isEmpty() && stack.isItemEqual(item); }

    private static void remember(EntityPlayer player, Edit edit) {
        if (!edit.blocks.isEmpty()) HISTORY.put(player.getUniqueID(), edit);
    }

    private static void undo(EntityPlayerMP player, BlockPos click) {
        Edit edit = HISTORY.get(player.getUniqueID());
        if (edit == null || edit.dimension != player.dimension || edit.blocks.stream().noneMatch(change -> change.pos.distanceSq(click) <= 36)) return;
        World world = player.world;
        for (int i = edit.blocks.size() - 1; i >= 0; i--) {
            Change change = edit.blocks.get(i);
            if (!world.isBlockLoaded(change.pos) || !world.isBlockModifiable(player, change.pos)) continue;
            if (!world.getBlockState(change.pos).equals(change.after)) {
                edit.blocks.remove(i);
                continue;
            }
            if (!world.setBlockState(change.pos, change.before, 3)) continue;
            edit.blocks.remove(i);
            if (!change.material.isEmpty()) {
                player.inventory.addItemStackToInventory(change.material);
                if (!change.material.isEmpty()) player.dropItem(change.material, false);
            }
        }
        if (edit.blocks.isEmpty()) clear(player);
    }

    static void clear(EntityPlayer player) { HISTORY.remove(player.getUniqueID()); }

    private static final class Edit {
        final int dimension;
        final List<Change> blocks = new ArrayList<>();
        Edit(int dimension) { this.dimension = dimension; }
    }

    private static final class Change {
        final BlockPos pos;
        final IBlockState before, after;
        final ItemStack material;
        Change(BlockPos pos, IBlockState before, IBlockState after, ItemStack material) {
            this.pos = pos;
            this.before = before;
            this.after = after;
            this.material = material;
        }
    }
}
