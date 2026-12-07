package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.UselessMod;
import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

final class BossRewards {
    private static final String DRACONIC_DRAGON = "com.brandon3055.draconicevolution.entity.EntityDragonOld";
    private static final DataParameter<Float> HEALTH = ReflectionHelper.getPrivateValue(EntityLivingBase.class, null, "HEALTH", "field_184632_c");
    private static final Field LAST_PLAYER = ReflectionHelper.findField(EntityLivingBase.class, "attackingPlayer", "field_70717_bb");
    private static final Field LAST_HIT = ReflectionHelper.findField(EntityLivingBase.class, "recentlyHit", "field_70718_bc");
    private static final Field DEATH_STARTED = ReflectionHelper.findField(EntityLivingBase.class, "dead", "field_70729_aU");

    private BossRewards() {}

    static boolean isEnderDragon(EntityLivingBase target) {
        return target instanceof EntityDragon || DRACONIC_DRAGON.equals(target.getClass().getName());
    }

    static EntityPlayerMP recentAttacker(EntityLivingBase target) {
        try {
            if (LAST_HIT.getInt(target) <= 0) return null;
            Object attacker = LAST_PLAYER.get(target);
            return attacker instanceof EntityPlayerMP ? (EntityPlayerMP) attacker : null;
        } catch (IllegalAccessException error) {
            UselessMod.LOG.warn("Could not identify the last dragon attacker", error);
            return null;
        }
    }

    static boolean isSupported(EntityLivingBase target) {
        if (target instanceof EntityDragon) return true;
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            if (DRACONIC_DRAGON.equals(type.getName()) || hasParticipantLoot(type)) return true;
        }
        return false;
    }

    static boolean forceKill(EntityPlayerMP player, EntityLivingBase target, DamageSource damage) {
        if (!target.isEntityAlive() || target.world != player.world) return false;
        try {
            List<UUID> participants = participants(target);
            if (participants != null && player instanceof FakePlayer) return false;
            return finishNativeFight(player, target, damage, participants);
        } catch (ReflectiveOperationException error) {
            UselessMod.LOG.warn("Could not finish the staff kill for {}", target.getClass().getName(), error);
            return false;
        }
    }

    private static boolean hasParticipantLoot(Class<?> type) {
        switch (type.getName()) {
            case "vazkii.botania.common.entity.EntityDoppleganger":
            case "com.meteor.extrabotany.common.entity.gaia.EntityGaiaIII":
            case "com.meteor.extrabotany.common.entity.gaia.EntityVoidHerrscher":
                return true;
            default:
                return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<UUID> participants(EntityLivingBase target) throws ReflectiveOperationException {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            if (!hasParticipantLoot(type)) continue;
            Field field = type.getDeclaredField("playersWhoAttacked");
            field.setAccessible(true);
            return (List<UUID>) field.get(target);
        }
        return null;
    }

    private static boolean finishNativeFight(EntityPlayerMP player, EntityLivingBase target, DamageSource damage,
                                             List<UUID> recorded) throws ReflectiveOperationException {
        if (DEATH_STARTED.getBoolean(target)) return false;
        UUID killer = player.getUniqueID();
        boolean added = recorded != null && !recorded.contains(killer);
        EntityPlayer oldAttacker = (EntityPlayer) LAST_PLAYER.get(target);
        EntityLivingBase oldTarget = target.getRevengeTarget();
        int oldHit = LAST_HIT.getInt(target);
        float oldHealth = target.getHealth();
        if (added) recorded.add(killer);
        LAST_PLAYER.set(target, player);
        LAST_HIT.setInt(target, 100);
        target.setRevengeTarget(player);
        try {
            // Extra Botany caps each setHealth decrease. Update the health watcher before native death and loot processing.
            target.getDataManager().set(HEALTH, 0.0F);
            target.onDeath(damage);
            return DEATH_STARTED.getBoolean(target) || target.isDead;
        } finally {
            if (!DEATH_STARTED.getBoolean(target) && !target.isDead) {
                target.getDataManager().set(HEALTH, oldHealth);
                target.setRevengeTarget(oldTarget);
                LAST_PLAYER.set(target, oldAttacker);
                LAST_HIT.setInt(target, oldHit);
                if (added) recorded.remove(killer);
            }
        }
    }
}
