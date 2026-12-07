package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecartContainer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityLockableLoot;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;

final class StaffLoot {
    private static final String SOURCE = "UselessOriginalLootTable";
    private static final int FESTIVE_MULTIPLIER = 20;
    private static final int FESTIVE_MAX_STACKS = 16;

    private StaffLoot() {}

    static void festiveDrops(EntityPlayerMP player, EntityLivingBase target, List<EntityItem> drops) {
        if (target.getRNG().nextInt(100) >= PortConfig.MOD_SERVER.integer("beef_tool.festive_drop_chance")) return;
        player.sendStatusMessage(new TextComponentTranslation("gui.useless_mod.festive_triggered"), true);
        List<EntityItem> extra = new ArrayList<>();
        for (EntityItem drop : drops) {
            ItemStack stack = drop.getItem();
            if (!canAmplify(stack)) continue;

            int limit = stack.getMaxStackSize();
            long remaining = Math.min((long) stack.getCount() * FESTIVE_MULTIPLIER, (long) limit * FESTIVE_MAX_STACKS);
            int first = (int) Math.min(remaining, limit);
            stack.setCount(first);
            remaining -= first;
            while (remaining > 0) {
                ItemStack part = stack.copy();
                part.setCount((int) Math.min(remaining, limit));
                EntityItem item = new EntityItem(drop.world, drop.posX, drop.posY, drop.posZ, part);
                item.setDefaultPickupDelay();
                extra.add(item);
                remaining -= part.getCount();
            }
        }
        drops.addAll(extra);
    }

    private static boolean canAmplify(ItemStack stack) {
        if (!stack.isStackable() || stack.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) return false;
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || (!tag.hasKey("Items", Constants.NBT.TAG_LIST)
                && !tag.getCompoundTag("BlockEntityTag").hasKey("Items", Constants.NBT.TAG_LIST));
    }

    static void remember(Object container) {
        if (!StaffConfig.refreshLoot) return;
        NBTTagCompound data;
        NBTTagCompound inventory;
        if (container instanceof TileEntityLockableLoot) {
            TileEntityLockableLoot tile = (TileEntityLockableLoot) container;
            if (tile.getWorld() == null || tile.getWorld().isRemote || tile.getLootTable() == null) return;
            data = tile.getTileData();
            if (data.hasKey(SOURCE)) return;
            inventory = tile.writeToNBT(new NBTTagCompound());
        } else if (container instanceof EntityMinecartContainer) {
            EntityMinecartContainer cart = (EntityMinecartContainer) container;
            if (cart.world.isRemote || cart.getLootTable() == null) return;
            data = cart.getEntityData();
            if (data.hasKey(SOURCE)) return;
            inventory = cart.writeToNBT(new NBTTagCompound());
        } else {
            return;
        }
        String table = inventory.getString("LootTable");
        if (!table.isEmpty()) data.setString(SOURCE, table);
    }

    static boolean refresh(EntityPlayerMP player, Object container, ItemStack stack) {
        if (!StaffConfig.refreshLoot || !StaffSettings.enabled(stack, StaffSettings.Option.REFRESH_LOOT)) return false;
        remember(container);
        ResourceLocation table;
        if (container instanceof TileEntityLockableLoot) {
            TileEntityLockableLoot tile = (TileEntityLockableLoot) container;
            table = table(tile.getTileData());
            if (table == null) return false;
            clear(tile);
            tile.setLootTable(table, 0L);
            tile.fillWithLoot(player);
            tile.markDirty();
        } else if (container instanceof EntityMinecartContainer) {
            EntityMinecartContainer cart = (EntityMinecartContainer) container;
            table = table(cart.getEntityData());
            if (table == null) return false;
            clear(cart);
            cart.setLootTable(table, 0L);
            cart.addLoot(player);
        } else {
            return false;
        }
        player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.loot_refreshed"), true);
        return true;
    }

    private static ResourceLocation table(NBTTagCompound data) {
        String value = data.getString(SOURCE);
        return value.isEmpty() ? null : new ResourceLocation(value);
    }

    private static void clear(IInventory inventory) {
        for (int i = 0; i < inventory.getSizeInventory(); i++) inventory.setInventorySlotContents(i, ItemStack.EMPTY);
    }
}
