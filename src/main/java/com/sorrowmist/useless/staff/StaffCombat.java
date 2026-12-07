package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.compat.EnderIoSoulVials;
import com.sorrowmist.useless.config.PortConfig;
import java.util.Arrays;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MultiPartEntityPart;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityWitherSkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

public final class StaffCombat {
    private StaffCombat() {}

    static boolean interact(EntityPlayer player, Entity target, ItemStack staff) {
        if (!(target instanceof EntityLiving) || !target.isEntityAlive()) return false;
        if (StaffSettings.enabled(staff, PROTECT_LIST) && player.isSneaking()) {
            if (player instanceof EntityPlayerMP) toggleProtection((EntityPlayerMP) player, target, false);
            return true;
        }
        if (StaffSettings.enabled(staff, RIPEN) && !player.isSneaking() && target instanceof EntityAgeable
                && ((EntityAgeable) target).getGrowingAge() < 0) {
            if (!player.world.isRemote) ((EntityAgeable) target).setGrowingAge(0);
            return true;
        }
        return false;
    }

    public static void toggleProtection(EntityPlayerMP player, Entity target, boolean type) {
        if (!(target instanceof EntityLiving) || !target.isEntityAlive()) return;
        boolean added = StaffRules.toggleProtection(player, target, type);
        player.sendStatusMessage(new TextComponentTranslation(added ? "message.useless_mod.protected_target"
                : "message.useless_mod.unprotected_target", target.getDisplayName()), true);
    }

    static void capture(EntityPlayerMP player, EntityLivingBase target, ItemStack staff, List<EntityItem> drops) {
        if (!(target instanceof EntityLiving) || target.isBeingRidden() || target.isRiding()
                || !target.isNonBoss() || !canAttack(player, target) || StaffRules.protectedMob(player, target)) return;
        ResourceLocation id = EntityList.getKey(target);
        if (id == null || !EntityList.ENTITY_EGGS.containsKey(id)) return;
        NBTTagCompound tag = new NBTTagCompound();
        if (!target.writeToNBTOptional(tag)) return;
        sanitizeCaptureData(target, tag);
        tag.setString("id", id.toString());
        ItemStack egg = new ItemStack(Items.SPAWN_EGG);
        egg.setTagInfo("EntityTag", tag);
        if (StaffSettings.enabled(staff, MAGNET)) player.inventory.addItemStackToInventory(egg);
        if (!egg.isEmpty()) addCaptureDrop(target, drops, egg);
    }

    static void captureSoulVial(EntityPlayerMP player, EntityLivingBase target, ItemStack staff, List<EntityItem> drops) {
        if (target.isBeingRidden() || target.isRiding() || !canAttack(player, target)
                || StaffRules.protectedMob(player, target)) return;
        ItemStack filled = EnderIoSoulVials.fill(player, target,
                StaffSettings.enabled(staff, SILK) ? () -> preciseSoulData(target) : null);
        if (filled.isEmpty()) return;

        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            ItemStack empty = player.inventory.getStackInSlot(slot);
            if (!EnderIoSoulVials.isEmptyVial(empty)) continue;
            player.inventory.decrStackSize(slot, 1);
            addCaptureDrop(target, drops, filled);
            return;
        }
        ItemStack empty = AeStaff.extractSupply(player, staff, new ItemStack(filled.getItem()), EnderIoSoulVials::isEmptyVial);
        if (!empty.isEmpty()) addCaptureDrop(target, drops, filled);
    }

    private static NBTTagCompound preciseSoulData(EntityLivingBase target) {
        NBTTagCompound tag = target.serializeNBT();
        sanitizeCaptureData(target, tag);
        tag.setString("id", EntityList.getKey(target).toString());
        return tag;
    }

    private static void sanitizeCaptureData(EntityLivingBase target, NBTTagCompound tag) {
        for (String key : Arrays.asList("Pos", "Motion", "Rotation", "Dimension", "UUIDMost", "UUIDLeast",
                "PortalCooldown", "FallDistance", "Fire", "Leash", "Leashed", "Passengers", "HurtTime", "HurtByTimestamp", "DeathTime")) tag.removeTag(key);
        tag.setFloat("Health", target.getMaxHealth());
        for (String key : PortConfig.MOD_SERVER.list("beef_tool.beef_capture_strip_keys")) removePath(tag, key.split("\\."));
    }

    static void addCaptureDrop(EntityLivingBase target, List<EntityItem> drops, ItemStack stack) {
        EntityItem drop = new EntityItem(target.world, target.posX, target.posY, target.posZ, stack);
        drop.setDefaultPickupDelay();
        drops.add(drop);
    }

    private static void removePath(NBTTagCompound tag, String[] path) {
        for (int i = 0; i < path.length - 1; i++) {
            if (!tag.hasKey(path[i], 10)) return;
            tag = tag.getCompoundTag(path[i]);
        }
        if (path.length != 0) tag.removeTag(path[path.length - 1]);
    }

    static boolean forceKill(EntityPlayerMP player, Entity target) {
        Object root = target instanceof MultiPartEntityPart ? ((MultiPartEntityPart) target).parent : target;
        if (!(root instanceof EntityLivingBase) || root instanceof EntityPlayer) return false;
        EntityLivingBase living = (EntityLivingBase) root;
        if (living.world != player.world || !eligibleAttack(player, living) || StaffRules.protectedMob(player, living)) return false;
        DamageSource source = DamageSource.causePlayerDamage(player).setDamageBypassesArmor();
        boolean damaged;
        if (BossRewards.isSupported(living)) damaged = BossRewards.forceKill(player, living, source);
        else {
            damaged = target.attackEntityFrom(source, Math.max(1000.0F, living.getMaxHealth() * 8.0F));
            if (living.isEntityAlive() && StaffSummoning.isSummoned(living)) {
                damaged = BossRewards.forceKill(player, living, source) || damaged;
            }
        }
        if (damaged) player.resetCooldown();
        return damaged;
    }

    static boolean eligibleAttack(EntityPlayer player, Entity target) {
        return target.isEntityAlive() && canAttack(player, target);
    }

    private static boolean canAttack(EntityPlayer player, Entity target) {
        return !player.isOnSameTeam(target) && !player.isRidingSameEntity(target)
                && (!(target instanceof IEntityOwnable) || !player.getUniqueID().equals(((IEntityOwnable) target).getOwnerId()));
    }

    static EntityItem head(EntityPlayerMP player, EntityLivingBase target) {
        int data;
        if (target instanceof EntityWitherSkeleton) data = 1;
        else if (target instanceof EntitySkeleton) data = 0;
        else if (target instanceof EntityZombie) data = 2;
        else if (target instanceof EntityPlayer) data = 3;
        else if (target instanceof EntityCreeper) data = 4;
        else if (BossRewards.isEnderDragon(target)) data = 5;
        else return null;
        ItemStack head = new ItemStack(Items.SKULL, 1, data);
        if (target instanceof EntityPlayer) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("SkullOwner", target.getName());
            head.setTagCompound(tag);
        }
        EntityItem drop = new EntityItem(player.world, target.posX, target.posY, target.posZ, head);
        drop.setDefaultPickupDelay();
        return drop;
    }
}
