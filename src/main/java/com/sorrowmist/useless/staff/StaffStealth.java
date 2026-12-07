package com.sorrowmist.useless.staff;

import com.google.common.base.Predicate;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.network.ModNetwork;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public final class StaffStealth {
    private static final Set<EntityPlayerMP> ACTIVE =
            Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private StaffStealth() {}

    public static boolean enabled(EntityPlayer player) {
        return !StaffSettings.carried(player, StaffSettings.Option.ADVANCED_STEALTH).isEmpty();
    }

    public static boolean hidden(Entity entity) {
        if (!(entity instanceof EntityPlayer)) return false;
        if (!entity.world.isRemote) return ACTIVE.contains(entity);
        return UselessMod.proxy != null && UselessMod.proxy.isStaffStealthActive((EntityPlayer) entity);
    }

    public static void update(EntityPlayerMP player) {
        if (enabled(player)) {
            if (!ACTIVE.contains(player)) {
                clearMobTargets(player);
                ACTIVE.add(player);
                ModNetwork.broadcastStealth(player, true);
            }
        } else if (ACTIVE.remove(player)) {
            ModNetwork.broadcastStealth(player, false);
        }
    }

    private static void clearMobTargets(EntityPlayerMP player) {
        for (Entity entity : player.world.loadedEntityList) {
            if (!(entity instanceof EntityLiving)) continue;
            EntityLiving mob = (EntityLiving) entity;
            if (mob.getAttackTarget() == player) mob.setAttackTarget(null);
            if (mob.getRevengeTarget() == player) mob.setRevengeTarget(null);
        }
    }

    static void logout(EntityPlayer player) {
        ACTIVE.remove(player);
    }

    public static EntityLivingBase visibleTarget(EntityLivingBase target) {
        return hidden(target) ? null : target;
    }

    public static Predicate<EntityPlayer> visiblePlayers(Predicate<EntityPlayer> filter) {
        if (ACTIVE.isEmpty()) return filter;
        return player -> !hidden(player) && (filter == null || filter.apply(player));
    }
}
