package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.network.ModNetwork;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public final class TimeStop {
    private static final int DURATION = 240;
    private static volatile State state;

    private TimeStop() {}

    public static void start(EntityPlayerMP player) {
        if (!StaffConfig.timeStop || state != null || StaffSettings.held(player).isEmpty()) return;
        state = new State(player.getServer(), player.dimension, DURATION);
        player.world.playSound(null, player.getPosition(), SoundEvents.BLOCK_END_PORTAL_SPAWN,
                SoundCategory.PLAYERS, 0.8F, 1.0F);
        broadcast(player.getServer(), "message.useless_mod.pause_started");
    }

    public static void tick(MinecraftServer server) {
        State active = state;
        if (active == null || active.server != server) return;
        int left = active.remaining - 1;
        state = left == 0 ? null : new State(server, active.dimension, left);
        if (left == 0) broadcast(server, "message.useless_mod.pause_finished");
        else if (left % 20 == 0) broadcast(server, null);
    }

    public static void clear(MinecraftServer server) {
        State active = state;
        if (active != null && (server == null || active.server == server)) state = null;
    }

    public static int remaining(World world) {
        State active = state;
        return active != null && world instanceof WorldServer && world.getMinecraftServer() == active.server
                && world.provider.getDimension() == active.dimension ? active.remaining : 0;
    }

    public static boolean paused(World world) {
        return remaining(world) > 0;
    }

    public static boolean blocked(EntityPlayer player) {
        return paused(player.world) && StaffSettings.held(player).isEmpty();
    }

    public static boolean replaceEntityLoop(World world) {
        if (!paused(world)) return false;
        for (EntityPlayer player : world.playerEntities) {
            if (!player.isDead && !blocked(player)) world.updateEntityWithOptionalForce(player, true);
        }
        return true;
    }

    private static void broadcast(MinecraftServer server, String message) {
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (message != null) player.sendStatusMessage(new TextComponentTranslation(message), true);
            ModNetwork.syncState(player, StaffAcceleration.snapshot(player));
        }
    }

    private static final class State {
        private final MinecraftServer server;
        private final int dimension;
        private final int remaining;

        private State(MinecraftServer server, int dimension, int remaining) {
            this.server = server;
            this.dimension = dimension;
            this.remaining = remaining;
        }
    }
}
