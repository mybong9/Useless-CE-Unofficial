package com.sorrowmist.useless.world.dimension;

import com.sorrowmist.useless.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public final class TeleportPad extends Block {
    private static final int SEARCH_DISTANCE = 32;
    private static final Map<UUID, Visit> VISITS = new HashMap<>();
    private final PlatformType type;

    public TeleportPad(PlatformType type) {
        super(Material.ROCK);
        this.type = type;
        setHardness(type.hasRoads() ? 2.0F : 3.5F);
        setResistance(type.hasRoads() ? 65536.0F : 6.0F);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            DimensionData data = DimensionData.get(world);
            if (data.positions(world.provider.getDimension(), type).add(pos.toImmutable())) data.markDirty();
        }
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!world.isRemote) {
            DimensionData data = DimensionData.get(world);
            if (data.positions(world.provider.getDimension(), type).remove(pos)) data.markDirty();
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing face, float x, float y, float z) {
        if (world.isRemote || !(player instanceof EntityPlayerMP)) return true;
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        DimensionData data = DimensionData.get(world);
        boolean entering = serverPlayer.dimension != type.getId();
        if (player.isSneaking() || entering && !data.isConfigured(type)) {
            if (!world.isBlockModifiable(player, pos)) return true;
            boolean teleport = entering && !player.isSneaking();
            VISITS.put(player.getUniqueID(), new Visit(this, pos.toImmutable(), player.dimension, teleport));
            ModNetwork.openDimension(serverPlayer, type, data.settings(type).write(), teleport);
        } else {
            teleport(serverPlayer, pos);
        }
        return true;
    }

    public static void apply(EntityPlayerMP player, NBTTagCompound settings) {
        Visit visit = VISITS.remove(player.getUniqueID());
        if (visit == null || visit.dimension != player.dimension || player.isSpectator()
                || player.getDistanceSqToCenter(visit.pos) > 64.0
                || !player.world.isBlockLoaded(visit.pos)
                || !player.world.isBlockModifiable(player, visit.pos)
                || player.world.getBlockState(visit.pos).getBlock() != visit.pad) return;
        DimensionGenerationConfig config = DimensionGenerationConfig.read(settings);
        if (visit.pad.type.hasRoads() && !config.allowedFloorMaterials()) {
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.invalid_floor"), false);
            VISITS.put(player.getUniqueID(), visit);
            ModNetwork.openDimension(player, visit.pad.type, settings, visit.teleport);
            return;
        }
        DimensionData.get(player.world).setSettings(visit.pad.type, config);
        if (visit.teleport && settings.getBoolean("teleport")) visit.pad.teleport(player, visit.pos);
    }

    public static void close(EntityPlayer player) {
        VISITS.remove(player.getUniqueID());
    }

    private void teleport(EntityPlayerMP player, BlockPos entry) {
        int targetId = player.dimension == type.getId() ? 0 : type.getId();
        WorldServer target = player.getServer().getWorld(targetId);
        if (target == null) return;
        BlockPos there = findExit(target, entry, player);
        if (there == null) {
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.pad_no_exit"), true);
            return;
        }
        player.getServer().getPlayerList().transferPlayerToDimension(player, targetId, (world, entity, yaw) -> {
            entity.setLocationAndAngles(there.getX() + 0.5, there.getY() + 1.01, there.getZ() + 0.5,
                    yaw, entity.rotationPitch);
            entity.motionX = 0;
            entity.motionY = 0;
            entity.motionZ = 0;
            entity.fallDistance = 0;
        });
    }

    private BlockPos findExit(WorldServer world, BlockPos origin, EntityPlayerMP player) {
        BlockPos nearest = null;
        double best = Double.POSITIVE_INFINITY;
        DimensionData data = DimensionData.get(world);
        for (BlockPos candidate : data.positions(world.provider.getDimension(), type)) {
            if (Math.abs(candidate.getX() - origin.getX()) > SEARCH_DISTANCE
                    || Math.abs(candidate.getZ() - origin.getZ()) > SEARCH_DISTANCE
                    || !world.getWorldBorder().contains(candidate)) continue;
            world.getChunk(candidate);
            double distance = candidate.distanceSq(origin);
            if (distance < best && world.getBlockState(candidate).getBlock() == this
                    && room(world, candidate.up())) {
                nearest = candidate;
                best = distance;
            }
        }
        if (nearest != null) return nearest;
        for (int radius = 0; radius <= SEARCH_DISTANCE; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    BlockPos column = new BlockPos(origin.getX() + dx, 0, origin.getZ() + dz);
                    if (!world.getWorldBorder().contains(column)) continue;
                    world.getChunk(column);
                    BlockPos surface = world.getHeight(column);
                    if (surface.getY() > 0 && room(world, surface)
                            && world.isAirBlock(surface) && world.isBlockModifiable(player, surface)
                            && world.getBlockState(surface.down()).getBlock() != Blocks.BEDROCK
                            && world.isSideSolid(surface.down(), EnumFacing.UP)
                            && world.setBlockState(surface, getDefaultState(), 3)) return surface;
                }
            }
        }
        return null;
    }

    private static boolean room(World world, BlockPos feet) {
        return feet.getY() < 255 && world.isAirBlock(feet) && world.isAirBlock(feet.up());
    }

    private static final class Visit {
        private final TeleportPad pad;
        private final BlockPos pos;
        private final int dimension;
        private final boolean teleport;

        private Visit(TeleportPad pad, BlockPos pos, int dimension, boolean teleport) {
            this.pad = pad;
            this.pos = pos;
            this.dimension = dimension;
            this.teleport = teleport;
        }
    }
}
