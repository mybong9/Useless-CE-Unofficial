package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.AccelerationData.Area;
import com.sorrowmist.useless.staff.AccelerationData.Effect;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

public final class StaffAcceleration {
    public static final int DURATION = 600;
    private static final long TARGET_BUDGET_NANOS = 900_000L;
    private static final String AI_SAVED = "UselessAccelerationPreviousAI";

    private StaffAcceleration() {}

    public static boolean useBlock(EntityPlayerMP player, BlockPos pos, ItemStack stack) {
        WorldServer world = player.getServerWorld();
        if (TimeStop.paused(world) || !world.isBlockLoaded(pos)) return false;
        boolean areaMode = StaffConfig.range && StaffSettings.enabled(stack, RANGE);
        AccelerationData data = AccelerationData.get(world);
        int speed = StaffSettings.speed(stack);
        if (areaMode) {
            Area previous = data.areas.get(pos);
            if (previous != null && !canManage(player, previous.effect)) return true;
            if (speed == 0) {
                data.areas.remove(pos);
            } else {
                BlockPos center = pos.add(StaffSettings.get(stack, RANGE_X), StaffSettings.get(stack, RANGE_Y),
                        StaffSettings.get(stack, RANGE_Z));
                Area area = new Area(pos.toImmutable(), center, StaffSettings.get(stack, RANGE_RADIUS),
                        StaffSettings.get(stack, RANGE_SIZE_Y), StaffSettings.get(stack, RANGE_SIZE_Z),
                        StaffSettings.enabled(stack, RANGE_INVERT), StaffSettings.enabled(stack, RANGE_SLEEP_INVERT),
                        effect(player, stack, speed, false, ""));
                if (previous != null) {
                    area.marked.addAll(previous.marked);
                    area.markedKinds.addAll(previous.markedKinds);
                    area.sleepMarked.addAll(previous.sleepMarked);
                    area.sleepKinds.addAll(previous.sleepKinds);
                }
                data.areas.put(pos.toImmutable(), area);
            }
        } else {
            TileEntity target = MachineTargets.resolve(world, pos, true);
            if (target == null) return false;
            BlockPos controller = target.getPos();
            if (!world.isBlockModifiable(player, controller)) return true;
            List<BlockPos> previous = new ArrayList<>();
            for (Map.Entry<BlockPos, Effect> entry : data.blocks.entrySet()) {
                BlockPos mark = entry.getKey();
                if (controller.equals(mark) || MachineTargets.resolve(world, mark, false) == target) {
                    if (!entry.getValue().expired(world.getTotalWorldTime()) && !canManage(player, entry.getValue())) return true;
                    previous.add(mark);
                }
            }
            previous.forEach(data.blocks::remove);
            MachineTicks.cancel(target);
            if (speed > 0) data.blocks.put(controller.toImmutable(),
                    effect(player, stack, speed, false, blockKind(world, controller)));
        }
        data.markDirty();
        feedback(player, pos, speed);
        return true;
    }

    public static boolean mark(EntityPlayerMP player, BlockPos pos, boolean byKind, ItemStack stack) {
        WorldServer world = player.getServerWorld();
        if (!StaffConfig.range || !world.isBlockLoaded(pos) || !world.isBlockModifiable(player, pos)) return false;
        AccelerationData data = AccelerationData.get(world);
        Area nearest = null;
        for (Area area : data.areas.values()) {
            if (!area.contains(pos) || !canManage(player, area.effect)) continue;
            if (nearest == null || pos.distanceSq(area.center) < pos.distanceSq(nearest.center)) nearest = area;
        }
        if (nearest == null) return false;
        boolean marked = nearest.toggle(pos, blockKind(world, pos), byKind, StaffSettings.enabled(stack, RANGE_SLEEP_LIST));
        data.markDirty();
        player.sendStatusMessage(new TextComponentTranslation(marked
                ? "message.useless_mod.range_marked" : "message.useless_mod.range_unmarked"), true);
        return true;
    }

    public static void useEntity(EntityPlayerMP player, Entity target, ItemStack stack) {
        if (target.isDead || target == player || TimeStop.paused(player.world)) return;
        boolean dedicated = StaffSettings.enabled(stack, ACCELERATE);
        boolean baseTimers = StaffSettings.enabled(stack, BASE_ENTITY_ACCELERATION);
        boolean baseFull = StaffSettings.enabled(stack, BASE_ACCELERATION);
        int speed = dedicated || baseTimers || baseFull ? StaffSettings.speed(stack) : 0;
        if (target instanceof EntityPlayerMP) {
            if (StaffConfig.acceleration) StaffToolEvents.boost((EntityPlayerMP) target, speed);
            return;
        }
        if (target instanceof EntityPlayer || !(dedicated || baseTimers || baseFull)) return;
        WorldServer world = player.getServerWorld();
        AccelerationData data = AccelerationData.get(world);
        Effect previous = data.entities.get(target.getUniqueID());
        if (previous != null && !canManage(player, previous)) return;
        boolean timers = dedicated ? StaffSettings.enabled(stack, ENTITY_TIMERS) : baseTimers;
        if (speed == 0) {
            data.entities.remove(target.getUniqueID());
            restoreAi(target);
        } else {
            if (timers) speed = dedicated ? 1 << StaffSettings.get(stack, TIMER_GEAR) : Math.max(8, speed);
            data.entities.put(target.getUniqueID(), effect(player, stack, speed, timers, ""));
            if (timers) restoreAi(target);
        }
        data.markDirty();
        feedback(player, target.getPosition(), speed);
    }

    public static boolean isLookingAtCelestial(EntityPlayer player) {
        if (!player.world.provider.hasSkyLight() || player.getLookVec().y < 0.0) return false;
        double angle = player.world.getCelestialAngle(1.0F) * Math.PI * 2;
        Vec3d sun = new Vec3d(-Math.sin(angle), Math.cos(angle), 0);
        return Math.abs(player.getLookVec().dotProduct(sun)) >= Math.cos(Math.toRadians(15));
    }

    public static void useSky(EntityPlayerMP player, ItemStack stack) {
        WorldServer world = player.getServerWorld();
        if (TimeStop.paused(world) || !isLookingAtCelestial(player)) return;
        AccelerationData data = AccelerationData.get(world);
        int speed = StaffSettings.speed(stack);
        data.sky = speed == 0 ? null
                : new Effect(player.getUniqueID(), speed, world.getTotalWorldTime() + DURATION, false, false, false, "");
        data.markDirty();
        feedback(player, player.getPosition(), speed);
    }

    private static Effect effect(EntityPlayerMP player, ItemStack stack, int speed, boolean timers, String kind) {
        int mode = StaffSettings.get(stack, MODE);
        long expires = mode == StaffSettings.TEMPORARY ? player.world.getTotalWorldTime() + DURATION : -1;
        boolean baseMode = !StaffSettings.enabled(stack, ACCELERATE)
                && (StaffSettings.enabled(stack, BASE_ACCELERATION) || StaffSettings.enabled(stack, BASE_ENTITY_ACCELERATION));
        return new Effect(player.getUniqueID(), speed, expires, mode == StaffSettings.PERMANENT, timers, baseMode, kind);
    }

    private static boolean canManage(EntityPlayerMP player, Effect effect) {
        return effect.owner == null || effect.owner.equals(player.getUniqueID()) || player.canUseCommand(2, "");
    }

    private static void feedback(EntityPlayerMP player, BlockPos pos, int speed) {
        player.sendStatusMessage(new TextComponentTranslation(speed > 0 ? "message.useless_mod.acceleration_on"
                : "message.useless_mod.acceleration_off", speed), true);
        player.world.playSound(null, pos, SoundEvents.BLOCK_NOTE_CHIME, SoundCategory.PLAYERS,
                0.65F, speed > 0 ? 1.25F : 0.65F);
    }

    public static void tick(WorldServer world) {
        long now = world.getTotalWorldTime();
        AccelerationData data = AccelerationData.get(world);
        if (TimeStop.paused(world)) {
            data.queuedMachines.forEach(MachineTicks::cancel);
            data.queuedMachines.clear();
            return;
        }
        if (data.sky != null && data.sky.expired(now)) {
            data.sky = null;
            data.markDirty();
        }
        if (data.sky != null && StaffConfig.acceleration) advanceSky(world, data.sky.speed - 1);
        List<RunnableTarget> work = new ArrayList<>();
        Map<BlockPos, Work> machines = new LinkedHashMap<>();
        Iterator<Map.Entry<BlockPos, Effect>> iterator = data.blocks.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Effect> entry = iterator.next();
            BlockPos pos = entry.getKey();
            Effect effect = entry.getValue();
            boolean loaded = world.isBlockLoaded(pos);
            if (effect.expired(now) || loaded && !blockKind(world, pos).equals(effect.fingerprint)) {
                iterator.remove();
                data.markDirty();
            } else if (StaffConfig.acceleration && loaded) {
                TileEntity target = MachineTargets.resolve(world, pos, false);
                if (target != null) addMachine(machines, target, effect, null, pos);
            }
        }
        Iterator<Map.Entry<UUID, Effect>> entities = data.entities.entrySet().iterator();
        while (entities.hasNext()) {
            Map.Entry<UUID, Effect> entry = entities.next();
            Effect effect = entry.getValue();
            Entity target = world.getEntityFromUuid(entry.getKey());
            if (effect.expired(now) || target != null && target.isDead) {
                if (target != null) restoreAi(target);
                entities.remove();
                data.markDirty();
            } else if (target != null) {
                if (StaffConfig.acceleration) work.add(deadline -> {
                    advanceEntity(world, target, effect, deadline);
                    return 0L;
                });
                else restoreAi(target);
            }
        }
        if (data.areas.values().removeIf(area -> area.effect.expired(now))) data.markDirty();
        if (StaffConfig.range && !data.areas.isEmpty()) collectAreaWork(world, data, machines);
        machines.values().forEach(machine -> work.add(deadline -> machine.advance(world, data, deadline)));
        advanceWithBudget(data, work);
        if (now % 10 == 0) {
            for (EntityPlayer player : world.playerEntities) {
                if (player instanceof EntityPlayerMP) {
                    ModNetwork.syncState((EntityPlayerMP) player, snapshot((EntityPlayerMP) player, data));
                }
            }
        }
    }

    private static void collectAreaWork(WorldServer world, AccelerationData data, Map<BlockPos, Work> machines) {
        Map<Long, List<Area>> coveredChunks = new LinkedHashMap<>();
        for (Area area : data.areas.values()) {
            if (area.effect.speed <= 1) continue;
            for (int x = (area.center.getX() - area.radius) >> 4; x <= (area.center.getX() + area.radius) >> 4; x++) {
                for (int z = (area.center.getZ() - area.radiusZ) >> 4; z <= (area.center.getZ() + area.radiusZ) >> 4; z++) {
                    coveredChunks.computeIfAbsent(ChunkPos.asLong(x, z), key -> new ArrayList<>()).add(area);
                }
            }
        }
        coveredChunks.forEach((key, areas) -> {
            Chunk chunk = world.getChunkProvider().getLoadedChunk(key.intValue(), (int) (key >>> 32));
            if (chunk == null) return;
            for (TileEntity tile : chunk.getTileEntityMap().values()) {
                BlockPos pos = tile.getPos();
                String kind = null;
                TileEntity target = null;
                for (Area area : areas) {
                    if (!area.contains(pos)) continue;
                    if (kind == null) kind = blockKind(world, pos);
                    if (!area.accepts(pos, kind)) continue;
                    if (target == null) {
                        target = MachineTargets.resolve(world, tile);
                        if (target == null) break;
                    }
                    BlockPos controller = target.getPos();
                    if (target != tile && !area.whitelist && !area.accepts(controller, blockKind(world, controller))) continue;
                    addMachine(machines, target, area.effect, area, pos);
                }
            }
        });
    }

    private static void addMachine(Map<BlockPos, Work> machines, TileEntity target, Effect effect, Area area, BlockPos anchor) {
        if (effect.speed <= 1) return;
        BlockPos pos = target.getPos();
        Work old = machines.get(pos);
        if (old == null || old.effect.speed < effect.speed
                || old.effect.speed == effect.speed && old.effect.throttle && !effect.throttle) {
            machines.put(pos, new Work(target, effect, area, anchor));
        }
    }

    private static void advanceWithBudget(AccelerationData data, List<RunnableTarget> work) {
        long deadline = System.nanoTime() + StaffConfig.budgetMillis * 1_000_000L;
        int count = work.size();
        if (count > 0) {
            int index = Math.floorMod(data.cursor, count);
            for (int visited = 0; visited < count && System.nanoTime() < deadline; visited++) {
                long limit = Math.min(deadline, System.nanoTime() + TARGET_BUDGET_NANOS);
                deadline -= work.get(index).advance(limit);
                index = (index + 1) % count;
            }
            data.cursor = index;
        }
        for (TileEntity tile : data.queuedMachines) {
            if (!data.scheduledMachines.contains(tile)) MachineTicks.cancel(tile);
        }
        data.queuedMachines.clear();
        data.queuedMachines.addAll(data.scheduledMachines);
        data.scheduledMachines.clear();
    }

    private static String blockKind(World world, BlockPos pos) {
        Block block = world.getBlockState(pos).getBlock();
        if (block == Blocks.LIT_FURNACE) block = Blocks.FURNACE;
        return String.valueOf(block.getRegistryName());
    }

    private static void advanceEntity(WorldServer world, Entity entity, Effect effect, long deadline) {
        if (effect.timers) {
            advanceTimers(entity, effect.speed - 1);
            return;
        }
        if (StaffConfig.disableMobAi && entity instanceof EntityLiving
                && !entity.getEntityData().hasKey(AI_SAVED)) {
            EntityLiving living = (EntityLiving) entity;
            living.getEntityData().setBoolean(AI_SAVED, living.isAIDisabled());
            living.setNoAI(true);
        }
        for (int i = 1; i < effect.speed && System.nanoTime() < deadline && !entity.isDead
                && entity.world == world && world.isBlockLoaded(entity.getPosition()); i++) {
            world.updateEntityWithOptionalForce(entity, true);
        }
    }

    private static void advanceTimers(Entity entity, int extra) {
        if (entity instanceof EntityAgeable) {
            EntityAgeable ageable = (EntityAgeable) entity;
            int age = ageable.getGrowingAge();
            if (age != 0) ageable.setGrowingAge(age < 0 ? Math.min(0, age + extra) : Math.max(0, age - extra));
        }
        if (entity instanceof EntityChicken) {
            EntityChicken chicken = (EntityChicken) entity;
            if (!chicken.isChild()) chicken.timeUntilNextEgg = Math.max(1, chicken.timeUntilNextEgg - extra);
        } else if (entity instanceof EntitySheep) {
            EntitySheep sheep = (EntitySheep) entity;
            if (!sheep.isChild()) sheep.setSheared(false);
        } else if (entity instanceof EntityVillager) {
            VillagerTimer.advance((EntityVillager) entity, extra);
        }
    }

    private static final class VillagerTimer {
        private static final java.lang.reflect.Field RESET = ReflectionHelper.findField(EntityVillager.class,
                "timeUntilReset", "field_70961_j");

        private static void advance(EntityVillager villager, int extra) {
            try {
                int time = RESET.getInt(villager);
                if (time > 1 && !villager.isTrading()) RESET.setInt(villager, Math.max(1, time - extra));
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot update the villager's trade reset timer", exception);
            }
        }
    }

    public static void onEntityLoad(Entity entity) {
        if (entity.world instanceof WorldServer && entity.getEntityData().hasKey(AI_SAVED)) {
            Effect effect = AccelerationData.get((WorldServer) entity.world).entities.get(entity.getUniqueID());
            if (!StaffConfig.acceleration || effect == null || effect.timers
                    || effect.expired(entity.world.getTotalWorldTime())) restoreAi(entity);
        }
    }

    private static void restoreAi(Entity entity) {
        if (entity instanceof EntityLiving && entity.getEntityData().hasKey(AI_SAVED)) {
            ((EntityLiving) entity).setNoAI(entity.getEntityData().getBoolean(AI_SAVED));
            entity.getEntityData().removeTag(AI_SAVED);
        }
    }

    private static void advanceSky(WorldServer world, int extra) {
        if (world.getGameRules().getBoolean("doDaylightCycle")) world.setWorldTime(world.getWorldTime() + extra);
        if (!world.getGameRules().getBoolean("doWeatherCycle") || world.provider.getDimension() != 0) return;
        WorldInfo weather = world.getWorldInfo();
        int clear = weather.getCleanWeatherTime();
        if (clear > 0) {
            weather.setCleanWeatherTime(Math.max(0, clear - extra));
            return;
        }
        Random random = world.rand;
        int rain = weather.getRainTime() - extra;
        if (rain <= 0) {
            boolean raining = !weather.isRaining();
            weather.setRaining(raining);
            rain += raining ? 12000 + random.nextInt(12000) : 12000 + random.nextInt(168000);
        }
        int thunder = weather.getThunderTime() - extra;
        if (thunder <= 0) {
            boolean thundering = !weather.isThundering();
            weather.setThundering(thundering);
            thunder += thundering ? 3600 + random.nextInt(12000) : 12000 + random.nextInt(168000);
        }
        weather.setRainTime(rain);
        weather.setThunderTime(thunder);
    }

    public static NBTTagCompound snapshot(EntityPlayerMP player) {
        return snapshot(player, AccelerationData.get(player.getServerWorld()));
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, AccelerationData data) {
        NBTTagCompound tag = new NBTTagCompound();
        AeStaff.appendSnapshot(player, tag);
        tag.setTag("chain_groups", StaffRules.chain(player));
        tag.setInteger("flags", StaffConfig.featureFlags());
        tag.setInteger("dimension", player.dimension);
        tag.setBoolean("staff_flight", PortConfig.MOD_SERVER.flag("beef_tool.enable_flight_effect"));
        tag.setFloat("staff_flight_speed", (float) PortConfig.MOD_SERVER.number("beef_tool.beef_tool_flight_speed"));
        tag.setInteger("pause", TimeStop.remaining(player.world));
        tag.setInteger("sky", data.sky == null ? 0 : data.sky.speed);
        long now = player.world.getTotalWorldTime();
        tag.setInteger("sky_time", data.sky == null ? 0 : remaining(data.sky, now));
        ItemStack held = StaffSettings.held(player);
        boolean holding = !held.isEmpty();
        if (holding) {
            StaffLogistics.appendHighlights(player, held, tag);
            StaffToolEvents.appendChainPreview(player, held, tag);
        }
        NBTTagList blocks = new NBTTagList();
        NBTTagList areas = new NBTTagList();
        NBTTagList entities = new NBTTagList();
        data.blocks.forEach((pos, effect) -> {
            if (blocks.tagCount() >= 256 || player.getDistanceSqToCenter(pos) > 4096.0) return;
            NBTTagCompound item = marker(pos, effect, now);
            item.setBoolean("idle", effect.unchanged >= 200);
            blocks.appendTag(item);
        });
        data.areas.forEach((pos, area) -> {
            if (!holding || areas.tagCount() >= 128 || !canManage(player, area.effect)) return;
            NBTTagCompound item = marker(pos, area.effect, now);
            item.setLong("center", area.center.toLong());
            item.setInteger("radius", area.radius);
            item.setInteger("radius_y", area.radiusY);
            item.setInteger("radius_z", area.radiusZ);
            item.setBoolean("whitelist", area.whitelist);
            areas.appendTag(item);
        });
        data.entities.forEach((id, effect) -> {
            Entity target = player.getServerWorld().getEntityFromUuid(id);
            if (entities.tagCount() >= 128 || target == null || target.getDistanceSq(player) > 4096.0) return;
            NBTTagCompound item = marker(target.getPosition(), effect, now);
            item.setInteger("entity", target.getEntityId());
            entities.appendTag(item);
        });
        tag.setTag("blocks", blocks);
        tag.setTag("areas", areas);
        tag.setTag("entities", entities);
        return tag;
    }

    private static NBTTagCompound marker(BlockPos pos, Effect effect, long now) {
        NBTTagCompound item = new NBTTagCompound();
        item.setLong("pos", pos.toLong());
        item.setInteger("speed", effect.speed);
        item.setInteger("time", remaining(effect, now));
        item.setBoolean("base_mode", effect.baseMode);
        return item;
    }

    private static int remaining(Effect effect, long now) {
        return effect.expires < 0 ? -1 : Math.max(0, (int) (effect.expires - now));
    }

    public static void removeArea(EntityPlayerMP player, BlockPos origin) {
        AccelerationData data = AccelerationData.get(player.getServerWorld());
        Area area = data.areas.get(origin);
        if (area != null && canManage(player, area.effect)) {
            data.areas.remove(origin);
            data.markDirty();
        }
    }

    private interface RunnableTarget {
        long advance(long deadline);
    }

    private static final class Work {
        private final TileEntity tile;
        private final Effect effect;
        private final Area area;
        private final BlockPos anchor;

        private Work(TileEntity tile, Effect effect, Area area, BlockPos anchor) {
            this.tile = tile;
            this.effect = effect;
            this.area = area;
            this.anchor = anchor;
        }

        private long advance(WorldServer world, AccelerationData data, long deadline) {
            if (!MachineTargets.valid(world, tile)) return 0L;
            try {
                int extra = effect.speed - 1;
                if (StaffConfig.idleThrottle && effect.throttle
                        && (area == null || area.allowsIdleThrottle(anchor, blockKind(world, anchor)))
                        && shouldThrottle()) extra = Math.min(extra, 4);
                long allowance = deadline - System.nanoTime();
                if (allowance <= 0) return 0L;
                if (MachineTicks.defer(tile, extra, allowance)) {
                    data.scheduledMachines.add(tile);
                    return allowance;
                }
                MachineTicks.repeat(tile, extra, deadline);
                if (!tile.isInvalid() && System.nanoTime() < deadline) AeAcceleration.advance(tile, extra, deadline);
            } catch (RuntimeException | LinkageError failure) {
                MachineTicks.cancel(tile);
                if (area == null) data.blocks.remove(anchor);
                else {
                    area.marked.remove(anchor);
                    if (!area.whitelist) area.marked.add(tile.getPos().toImmutable());
                    else data.areas.remove(area.origin);
                }
                data.markDirty();
                UselessMod.LOG.warn("Stopped accelerating {} at {}", tile.getClass().getName(), tile.getPos(), failure);
            }
            return 0L;
        }

        private boolean shouldThrottle() {
            long activity = observe(tile);
            if (activity == Long.MIN_VALUE) return false;
            if (area != null) {
                Long previous = area.activity.put(tile.getPos(), activity);
                return previous != null && previous == activity;
            }
            if (activity != effect.activity) {
                effect.activity = activity;
                effect.unchanged = 0;
            } else if (effect.unchanged < 200) {
                effect.unchanged++;
            }
            return effect.unchanged >= 200;
        }

        private static long observe(TileEntity tile) {
            long hash = 1;
            boolean observable = false;
            IEnergyStorage energy = tile.getCapability(CapabilityEnergy.ENERGY, null);
            if (energy != null) {
                hash = energy.getEnergyStored();
                observable = true;
            }
            IItemHandler handler = tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (handler != null) {
                int slots = handler.getSlots();
                if (slots > 128) return Long.MIN_VALUE;
                observable = true;
                for (int slot = 0; slot < slots; slot++) {
                    ItemStack item = handler.getStackInSlot(slot);
                    hash = 31 * hash + item.getCount() + 17L * ItemStackKey.hash(item);
                }
            }
            if (tile instanceof TileEntityFurnace) {
                hash = 31 * hash + ((IInventory) tile).getField(2);
                observable = true;
            }
            return observable ? hash : Long.MIN_VALUE;
        }
    }

    private static final class ItemStackKey {
        private static int hash(ItemStack stack) {
            return stack.isEmpty() ? 0 : 31 * net.minecraft.item.Item.getIdFromItem(stack.getItem()) + stack.getMetadata();
        }
    }
}
