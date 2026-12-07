package com.sorrowmist.useless.compat;

import crazypants.enderio.util.CapturedMob;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.context.TargetContext;

public final class EnderIoSoulVials {
    private static final ResourceLocation VIAL = new ResourceLocation("enderio", "item_soul_vial");

    private EnderIoSoulVials() {}

    public static boolean available() {
        return Loader.isModLoaded(VIAL.getNamespace()) && ForgeRegistries.ITEMS.containsKey(VIAL);
    }

    public static boolean isEmptyVial(ItemStack stack) {
        return !stack.isEmpty() && VIAL.equals(stack.getItem().getRegistryName()) && !CapturedMob.containsSoul(stack);
    }

    public static ItemStack fill(EntityPlayerMP player, EntityLivingBase target,
                                 @Nullable Supplier<NBTTagCompound> entityData) {
        if (!available() || target instanceof EntityPlayer || CapturedMob.isBlacklisted(target)) return ItemStack.EMPTY;
        TargetContext context = new TargetContext(player, target);
        if (!PermissionAPI.hasPermission(player.getGameProfile(), "enderio.soulvial.pickup", context)) {
            return ItemStack.EMPTY;
        }
        if (target instanceof IEntityOwnable) {
            IEntityOwnable owned = (IEntityOwnable) target;
            if (owned.getOwnerId() != null && !player.getUniqueID().equals(owned.getOwnerId())
                    && !PermissionAPI.hasPermission(player.getGameProfile(), "enderio.soulvial.pickup_owned", context)) {
                return ItemStack.EMPTY;
            }
        }
        Item vial = ForgeRegistries.ITEMS.getValue(VIAL);
        CapturedMob type = CapturedMob.create(EntityList.getKey(target));
        if (vial == null || type == null) return ItemStack.EMPTY;

        // toStack can add a random custom name to pigs. The species-only form must be deterministic.
        NBTTagCompound data = type.toNbt(null);
        if (entityData != null) {
            data.setTag("entity", entityData.get());
            if (target.hasCustomName()) data.setString("customName", target.getCustomNameTag());
        }
        ItemStack filled = new ItemStack(vial, 1, 1);
        filled.setTagCompound(data);
        return filled;
    }
}
