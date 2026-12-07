package com.sorrowmist.useless.staff;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fluids.capability.IFluidHandler;

final class StaffFluidAbsorption {
    private static final String REMAINDER = "UselessStaffFluidRemainder";

    private StaffFluidAbsorption() {}

    static void tick(EntityPlayerMP player, ItemStack staff) {
        if (!StaffSettings.enabled(staff, StaffSettings.Option.ABSORB_FLUID)
                || !player.isEntityAlive() || player.isSpectator() || StaffFlight.interactionsBlocked(player)) return;

        NBTTagCompound saved = staff.getSubCompound(REMAINDER);
        IFluidHandler destination = null;
        if (saved != null) {
            destination = AeStaff.boundFluidEndpoint(player, staff);
            if (destination == null) return;
            FluidStack pending = FluidStack.loadFluidStackFromNBT(saved);
            if (pending == null || pending.amount <= 0) {
                staff.removeSubCompound(REMAINDER);
            } else {
                if (destination.fill(pending, false) > 0) insertOrKeep(destination, staff, pending);
                return;
            }
        }

        WorldServer world = player.getServerWorld();
        AxisAlignedBB body = player.getEntityBoundingBox().shrink(0.0001D);
        BlockPos min = new BlockPos(body.minX, body.minY, body.minZ);
        BlockPos max = new BlockPos(body.maxX, body.maxY, body.maxZ);
        for (BlockPos pos : BlockPos.getAllInBox(min, max)) {
            if (!world.isBlockLoaded(pos) || !world.getWorldBorder().contains(pos)) continue;
            IBlockState state = world.getBlockState(pos);
            if (!touchesFluid(world, pos, state, body) || !world.isBlockModifiable(player, pos)
                    || !player.canPlayerEdit(pos, EnumFacing.UP, staff)) continue;
            IFluidHandler source = FluidUtil.getFluidHandler(world, pos, EnumFacing.UP);
            if (source == null) continue;
            FluidStack offered = source.drain(Integer.MAX_VALUE, false);
            if (offered == null || offered.amount <= 0) continue;
            if (destination == null) destination = AeStaff.boundFluidEndpoint(player, staff);
            if (destination == null) return;
            if (destination.fill(offered, false) != offered.amount
                    || !StaffToolEvents.allowFluidRemoval(player, pos, state)
                    || !world.getBlockState(pos).equals(state)) continue;
            FluidStack removed = source.drain(offered, true);
            if (removed == null || removed.amount <= 0) continue;
            insertOrKeep(destination, staff, removed);
            return;
        }
    }

    private static boolean touchesFluid(WorldServer world, BlockPos pos, IBlockState state, AxisAlignedBB body) {
        Block block = state.getBlock();
        if (block instanceof BlockLiquid) {
            double height = world.getBlockState(pos.up()).getMaterial() == state.getMaterial()
                    ? 1.0D : 1.0D - BlockLiquid.getLiquidHeightPercent(state.getValue(BlockLiquid.LEVEL));
            return body.minY < pos.getY() + height;
        }
        if (block instanceof IFluidBlock) {
            float height = ((IFluidBlock) block).getFilledPercentage(world, pos);
            return height < 0 ? body.maxY > pos.getY() + 1 + height
                    : height > 0 && body.minY < pos.getY() + height;
        }
        return false;
    }

    private static void insertOrKeep(IFluidHandler destination, ItemStack staff, FluidStack fluid) {
        int inserted = Math.max(0, Math.min(fluid.amount, destination.fill(fluid.copy(), true)));
        if (inserted == fluid.amount) {
            staff.removeSubCompound(REMAINDER);
        } else {
            // Removing the source can notify neighbors before AE commits the simulated insertion.
            FluidStack rest = new FluidStack(fluid, fluid.amount - inserted);
            staff.setTagInfo(REMAINDER, rest.writeToNBT(new NBTTagCompound()));
        }
    }
}
