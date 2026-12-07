package com.sorrowmist.useless.staff;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class StaffHooks {
    public static boolean isRepeatingMachine(Object tile) { return MachineTicks.isRepeating(tile); }

    public static void afterMekanismMachineTick(Object tile) { MachineTicks.completeNativeTask(tile, false); }

    public static void afterModularMachineTick(Object tile, boolean recordTiming) {
        MachineTicks.completeNativeTask(tile, recordTiming);
    }

    public static boolean aeIgnoresChannels(Object node) { return AeStaff.ignoresChannels(node); }
    public static boolean aeUnlimitedChannels() { return AeStaff.unlimitedChannels(); }
    public static java.util.EnumSet<?> aeChannelFlags(java.util.EnumSet<?> flags, Object node) { return AeStaff.channelFlags(flags, node); }
    public static boolean aeIgnoreFlag(Object node, Object flag) {
        return flag instanceof Enum && "REQUIRE_CHANNEL".equals(((Enum<?>) flag).name()) && AeStaff.ignoresChannels(node);
    }

    public static boolean skipChaosCrystalSearch(Object target) {
        Entity guardian = (Entity) target;
        // The real island is settled on the server. A staff summon has no island to unlock.
        return guardian.world.isRemote || StaffSummoning.isSummoned(guardian);
    }

    public static float forceMiningSpeed(float original, Object player) {
        if (original > 0 || !(player instanceof net.minecraft.entity.player.EntityPlayer)) return original;
        net.minecraft.entity.player.EntityPlayer miner = (net.minecraft.entity.player.EntityPlayer) player;
        net.minecraft.item.ItemStack staff = miner.getHeldItemMainhand();
        if (!StaffSettings.isStaff(staff) || !StaffSettings.enabled(staff, StaffSettings.Option.FORCE_MINING)
                || StaffFlight.interactionsBlocked(miner)) return original;
        com.sorrowmist.useless.config.PortConfig.Spec cfg = com.sorrowmist.useless.config.PortConfig.MOD_SERVER;
        return (float) (cfg.number("beef_tool.beef_tool_mining_speed") / (30.0D * cfg.number("beef_tool.beef_tool_pseudo_hardness")));
    }
    private StaffHooks() {}

    public static boolean pauseWorld(Object world) {
        return TimeStop.paused((World) world);
    }

    public static boolean pauseEntityLoop(Object world) {
        return TimeStop.replaceEntityLoop((World) world);
    }

    public static boolean pausePlayer(Object player) {
        return TimeStop.blocked((EntityPlayer) player);
    }

    public static boolean pauseMovement(Object handler) {
        return TimeStop.blocked(((NetHandlerPlayServer) handler).player);
    }

    public static boolean pauseWorldTickEvent(Object event) {
        return TimeStop.paused(((TickEvent.WorldTickEvent) event).world);
    }

    public static void beforeMove(Object entity) {
        if (entity instanceof EntityPlayer) StaffFlight.beforeMove((EntityPlayer) entity);
    }

    public static void afterTravel(Object entity, float strafe, float forward) {
        EntityPlayer player = (EntityPlayer) entity;
        float inertia = StaffFlight.inertia(player);
        if (strafe == 0.0F && forward == 0.0F && inertia != 1.0F) {
            player.motionX *= inertia;
            player.motionZ *= inertia;
        }
    }

    public static void rememberLoot(Object container) {
        StaffLoot.remember(container);
    }
}
