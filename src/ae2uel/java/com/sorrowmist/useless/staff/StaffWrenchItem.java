package com.sorrowmist.useless.staff;

import appeng.api.implementations.items.IAEWrench;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Optional;

@Optional.Interface(iface = "appeng.api.implementations.items.IAEWrench", modid = AeBackend.MOD_ID)
abstract class StaffWrenchItem extends Item implements IAEWrench {
    @Override public abstract boolean canWrench(ItemStack stack, EntityPlayer player, BlockPos pos);
}
