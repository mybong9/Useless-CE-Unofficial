package com.sorrowmist.useless.staff;

import ae2.api.util.IAEWrench;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Optional;

@Optional.Interface(iface = "ae2.api.util.IAEWrench", modid = AeBackend.MOD_ID)
abstract class StaffWrenchItem extends Item implements IAEWrench {
    abstract boolean canWrench(ItemStack stack, EntityPlayer player, BlockPos pos);

    @Override public boolean isUsable(ItemStack stack, EntityLivingBase player, BlockPos pos) {
        return player instanceof EntityPlayer && canWrench(stack, (EntityPlayer) player, pos);
    }
}
