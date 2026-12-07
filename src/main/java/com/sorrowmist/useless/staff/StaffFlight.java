package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.config.PortConfig;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

public final class StaffFlight {
    private static final String ORIGINAL = "UselessStaffOriginalFlight";
    private static final Field FLY_SPEED = ReflectionHelper.findField(PlayerCapabilities.class, "flySpeed", "field_75096_f");
    private static final Map<EntityPlayer, State> ACTIVE = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private StaffFlight() {}

    public static boolean phasing(EntityPlayer player) {
        boolean allowed = player.world.isRemote ? UselessMod.proxy.clientPhaseAllowed() : StaffConfig.phase;
        return allowed && player.isEntityAlive() && !player.isSpectator()
                && !StaffSettings.carried(player, PHASE).isEmpty();
    }

    public static boolean interactionsBlocked(EntityPlayer player) {
        ItemStack stack = StaffSettings.carried(player, PHASE);
        return TimeStop.blocked(player) || phasing(player) && !StaffSettings.enabled(stack, PHASE_INTERACT);
    }

    public static void tick(EntityPlayer player) {
        boolean phase = phasing(player);
        boolean enabled = player.world.isRemote ? UselessMod.proxy.clientFlightAllowed() : PortConfig.MOD_SERVER.flag("beef_tool.enable_flight_effect");
        boolean allowFlight = phase || enabled && !StaffSettings.carried(player, CREATIVE_FLIGHT).isEmpty();
        if (!allowFlight || !player.isEntityAlive() || player.isSpectator()) {
            restore(player);
            return;
        }
        State state = ACTIVE.get(player);
        boolean first = state == null;
        if (first) {
            state = previous(player);
            ACTIVE.put(player, state);
        }
        if (state.phase && !phase) recoverPosition(player, state);
        state.phase = phase;
        if (phase && player.world.getCollisionBoxes(player, player.getEntityBoundingBox()).isEmpty()) {
            state.safe = player.getPositionVector();
            state.dimension = player.dimension;
        }
        if (!player.world.isRemote && phase && state.safe != null && player.ticksExisted % 20 == 0) {
            NBTTagCompound original = player.getEntityData().getCompoundTag(ORIGINAL);
            original.setDouble("x", state.safe.x);
            original.setDouble("y", state.safe.y);
            original.setDouble("z", state.safe.z);
            original.setInteger("dim", state.dimension);
            original.setBoolean("safe", true);
        }
        ItemStack staff = phase ? StaffSettings.carried(player, PHASE) : StaffSettings.carried(player, null);
        float baseSpeed = player.world.isRemote ? UselessMod.proxy.clientFlightSpeed()
                : (float) PortConfig.MOD_SERVER.number("beef_tool.beef_tool_flight_speed");
        float speed = baseSpeed * StaffSettings.get(staff, FLIGHT_SPEED) / 100.0F;
        boolean changed = !player.capabilities.allowFlying || player.capabilities.getFlySpeed() != speed
                || phase && !player.capabilities.isFlying;
        player.capabilities.allowFlying = true;
        if (player.capabilities.getFlySpeed() != speed) setFlySpeed(player.capabilities, speed);
        if (phase) {
            player.capabilities.isFlying = true;
            player.noClip = true;
            player.onGround = false;
            player.fallDistance = 0.0F;
        } else {
            player.noClip = state.noClip;
        }
        if (first || changed) sync(player);
    }

    public static void beforeMove(EntityPlayer player) {
        if (phasing(player)) player.noClip = true;
    }

    public static void restore(EntityPlayer player) {
        State state = ACTIVE.remove(player);
        if (state == null && !player.world.isRemote && player.getEntityData().hasKey(ORIGINAL)) state = previous(player);
        if (state == null) return;
        player.getEntityData().removeTag(ORIGINAL);
        player.noClip = state.noClip || player.isSpectator();
        setFlySpeed(player.capabilities, state.flySpeed);
        if (!player.isCreative() && !player.isSpectator()) {
            player.capabilities.allowFlying = state.allowFlying;
            player.capabilities.isFlying = state.flying && state.allowFlying;
        }
        recoverPosition(player, state);
        sync(player);
    }

    private static State previous(EntityPlayer player) {
        NBTTagCompound saved = player.getEntityData().getCompoundTag(ORIGINAL);
        State state;
        if (!player.world.isRemote && saved.hasKey("allow")) {
            state = new State(saved.getBoolean("allow"), saved.getBoolean("fly"), saved.getBoolean("noclip"),
                    saved.getFloat("speed"));
            if (saved.getBoolean("safe")) {
                state.safe = new Vec3d(saved.getDouble("x"), saved.getDouble("y"), saved.getDouble("z"));
                state.dimension = saved.getInteger("dim");
            }
        } else {
            state = new State(player.capabilities.allowFlying, player.capabilities.isFlying, player.noClip,
                    player.capabilities.getFlySpeed());
            if (!player.world.isRemote) {
                saved.setBoolean("allow", state.allowFlying);
                saved.setBoolean("fly", state.flying);
                saved.setBoolean("noclip", state.noClip);
                saved.setFloat("speed", state.flySpeed);
                player.getEntityData().setTag(ORIGINAL, saved);
            }
        }
        return state;
    }

    private static void recoverPosition(EntityPlayer player, State state) {
        if (!(player instanceof EntityPlayerMP) || player.isSpectator() || !player.isEntityAlive()
                || player.world.getCollisionBoxes(player, player.getEntityBoundingBox()).isEmpty()) return;
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        if (state.safe != null && state.dimension == player.dimension && tryPosition(serverPlayer, state.safe)) return;
        for (int up = 1; up <= 16; up++) {
            if (tryPosition(serverPlayer, player.getPositionVector().add(0, up, 0))
                    || tryPosition(serverPlayer, player.getPositionVector().add(0, -up, 0))) return;
        }
        BlockPos spawn = player.world.getSpawnPoint();
        player.world.getChunk(spawn);
        BlockPos surface = player.world.getHeight(spawn);
        tryPosition(serverPlayer, new Vec3d(surface.getX() + 0.5, surface.getY(), surface.getZ() + 0.5));
    }

    private static boolean tryPosition(EntityPlayerMP player, Vec3d pos) {
        if (pos.y < 0 || pos.y + player.height >= player.world.getHeight()
                || !player.world.isBlockLoaded(new BlockPos(pos))) return false;
        AxisAlignedBB bounds = player.getEntityBoundingBox().offset(pos.x - player.posX, pos.y - player.posY,
                pos.z - player.posZ);
        if (!player.world.getCollisionBoxes(player, bounds).isEmpty()) return false;
        player.connection.setPlayerLocation(pos.x, pos.y, pos.z, player.rotationYaw, player.rotationPitch);
        return true;
    }

    public static float inertia(EntityPlayer player) {
        if (!player.capabilities.isFlying) return 1.0F;
        ItemStack staff = StaffSettings.carried(player, null);
        return staff.isEmpty() ? 1.0F : StaffSettings.get(staff, FLIGHT_INERTIA) / 100.0F;
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).connection != null) player.sendPlayerAbilities();
    }

    private static void setFlySpeed(PlayerCapabilities capabilities, float speed) {
        try {
            FLY_SPEED.setFloat(capabilities, speed);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot update the 1.12.2 player flight speed", exception);
        }
    }

    private static final class State {
        private final boolean allowFlying;
        private final boolean flying;
        private final boolean noClip;
        private final float flySpeed;
        private boolean phase;
        private Vec3d safe;
        private int dimension;

        private State(boolean allowFlying, boolean flying, boolean noClip, float flySpeed) {
            this.allowFlying = allowFlying;
            this.flying = flying;
            this.noClip = noClip;
            this.flySpeed = flySpeed;
        }
    }
}
