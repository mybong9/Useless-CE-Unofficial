package com.sorrowmist.useless.staff;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

public final class AccelerationData extends WorldSavedData {
    private static final String NAME = "useless_acceleration";
    final Map<BlockPos, Effect> blocks = new LinkedHashMap<>();
    final Map<UUID, Effect> entities = new LinkedHashMap<>();
    final Map<BlockPos, Area> areas = new LinkedHashMap<>();
    final Set<TileEntity> queuedMachines = Collections.newSetFromMap(new IdentityHashMap<>());
    final Set<TileEntity> scheduledMachines = Collections.newSetFromMap(new IdentityHashMap<>());
    Effect sky;
    int cursor;

    public AccelerationData(String name) {
        super(name);
    }

    static AccelerationData get(WorldServer world) {
        MapStorage storage = world.getPerWorldStorage();
        AccelerationData data = (AccelerationData) storage.getOrLoadData(AccelerationData.class, NAME);
        if (data == null) {
            data = new AccelerationData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        blocks.clear();
        entities.clear();
        areas.clear();
        for (NBTBase base : tag.getTagList("blocks", 10)) {
            NBTTagCompound entry = (NBTTagCompound) base;
            blocks.put(BlockPos.fromLong(entry.getLong("pos")), Effect.read(entry));
        }
        for (NBTBase base : tag.getTagList("entities", 10)) {
            NBTTagCompound entry = (NBTTagCompound) base;
            if (entry.hasUniqueId("entity")) entities.put(entry.getUniqueId("entity"), Effect.read(entry));
        }
        for (NBTBase base : tag.getTagList("areas", 10)) {
            NBTTagCompound entry = (NBTTagCompound) base;
            BlockPos pos = BlockPos.fromLong(entry.getLong("pos"));
            areas.put(pos, Area.read(pos, entry));
        }
        sky = tag.hasKey("sky", 10) ? Effect.read(tag.getCompoundTag("sky")) : null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList storedBlocks = new NBTTagList();
        blocks.forEach((pos, effect) -> {
            NBTTagCompound entry = effect.write();
            entry.setLong("pos", pos.toLong());
            storedBlocks.appendTag(entry);
        });
        tag.setTag("blocks", storedBlocks);
        NBTTagList storedEntities = new NBTTagList();
        entities.forEach((id, effect) -> {
            NBTTagCompound entry = effect.write();
            entry.setUniqueId("entity", id);
            storedEntities.appendTag(entry);
        });
        tag.setTag("entities", storedEntities);
        NBTTagList storedAreas = new NBTTagList();
        areas.forEach((pos, area) -> {
            NBTTagCompound entry = area.write();
            entry.setLong("pos", pos.toLong());
            storedAreas.appendTag(entry);
        });
        tag.setTag("areas", storedAreas);
        if (sky != null) tag.setTag("sky", sky.write());
        return tag;
    }

    static final class Effect {
        final UUID owner;
        final int speed;
        final long expires;
        final boolean throttle;
        final boolean timers;
        final boolean baseMode;
        final String fingerprint;
        long activity;
        int unchanged;

        Effect(UUID owner, int speed, long expires, boolean throttle, boolean timers, boolean baseMode, String fingerprint) {
            this.owner = owner;
            this.speed = speed;
            this.expires = expires;
            this.throttle = throttle;
            this.timers = timers;
            this.baseMode = baseMode;
            this.fingerprint = fingerprint;
        }

        boolean expired(long tick) {
            return expires >= 0 && tick >= expires;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            if (owner != null) tag.setUniqueId("owner", owner);
            tag.setInteger("speed", speed);
            tag.setLong("expires", expires);
            tag.setBoolean("throttle", throttle);
            tag.setBoolean("timers", timers);
            tag.setBoolean("base_mode", baseMode);
            tag.setString("fingerprint", fingerprint);
            return tag;
        }

        static Effect read(NBTTagCompound tag) {
            UUID owner = tag.hasUniqueId("owner") ? tag.getUniqueId("owner") : null;
            boolean timers = tag.getBoolean("timers");
            int speed = Math.min(timers ? 32768 : 1024, Math.max(0, tag.getInteger("speed")));
            return new Effect(owner, speed, tag.getLong("expires"), tag.getBoolean("throttle"), timers, tag.getBoolean("base_mode"),
                    tag.getString("fingerprint"));
        }
    }

    static final class Area {
        final BlockPos origin;
        final BlockPos center;
        final int radius;
        final int radiusY;
        final int radiusZ;
        final boolean whitelist;
        final boolean sleepWhitelist;
        final Effect effect;
        final Set<BlockPos> marked = new LinkedHashSet<>();
        final Set<String> markedKinds = new LinkedHashSet<>();
        final Set<BlockPos> sleepMarked = new LinkedHashSet<>();
        final Set<String> sleepKinds = new LinkedHashSet<>();
        final Map<BlockPos, Long> activity = new LinkedHashMap<>();

        Area(BlockPos origin, BlockPos center, int radius, int radiusY, int radiusZ,
             boolean whitelist, boolean sleepWhitelist, Effect effect) {
            this.origin = origin;
            this.center = center;
            this.radius = radius;
            this.radiusY = radiusY;
            this.radiusZ = radiusZ;
            this.whitelist = whitelist;
            this.sleepWhitelist = sleepWhitelist;
            this.effect = effect;
        }

        boolean contains(BlockPos pos) {
            return Math.abs(pos.getX() - center.getX()) <= radius
                    && Math.abs(pos.getY() - center.getY()) <= radiusY
                    && Math.abs(pos.getZ() - center.getZ()) <= radiusZ;
        }

        boolean accepts(BlockPos pos, String kind) {
            return whitelist == (marked.contains(pos) || markedKinds.contains(kind));
        }

        boolean allowsIdleThrottle(BlockPos pos, String kind) {
            return sleepWhitelist == (sleepMarked.contains(pos) || sleepKinds.contains(kind));
        }

        boolean toggle(BlockPos pos, String kind, boolean byKind, boolean sleep) {
            Set<BlockPos> positions = sleep ? sleepMarked : marked;
            Set<String> types = sleep ? sleepKinds : markedKinds;
            if (byKind) {
                if (types.remove(kind)) return false;
                types.add(kind);
            } else {
                if (positions.remove(pos)) return false;
                positions.add(pos.toImmutable());
            }
            return true;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = effect.write();
            tag.setLong("center", center.toLong());
            tag.setInteger("radius", radius);
            tag.setInteger("radius_y", radiusY);
            tag.setInteger("radius_z", radiusZ);
            tag.setBoolean("whitelist", whitelist);
            tag.setBoolean("sleep_whitelist", sleepWhitelist);
            NBTTagList positions = new NBTTagList();
            for (BlockPos pos : marked) positions.appendTag(new NBTTagLong(pos.toLong()));
            tag.setTag("marked", positions);
            NBTTagList kinds = new NBTTagList();
            for (String kind : markedKinds) kinds.appendTag(new NBTTagString(kind));
            tag.setTag("marked_types", kinds);
            NBTTagList sleepPositions = new NBTTagList();
            for (BlockPos pos : sleepMarked) sleepPositions.appendTag(new NBTTagLong(pos.toLong()));
            tag.setTag("sleep_marked", sleepPositions);
            NBTTagList sleepTypes = new NBTTagList();
            for (String kind : sleepKinds) sleepTypes.appendTag(new NBTTagString(kind));
            tag.setTag("sleep_types", sleepTypes);
            return tag;
        }

        static Area read(BlockPos origin, NBTTagCompound tag) {
            BlockPos center = BlockPos.fromLong(tag.getLong("center"));
            int radius = Math.min(16, Math.max(1, tag.getInteger("radius")));
            int radiusY = tag.hasKey("radius_y") ? Math.min(16, Math.max(1, tag.getInteger("radius_y"))) : radius;
            int radiusZ = tag.hasKey("radius_z") ? Math.min(16, Math.max(1, tag.getInteger("radius_z"))) : radius;
            Area area = new Area(origin, center, radius, radiusY, radiusZ, tag.getBoolean("whitelist"),
                    tag.getBoolean("sleep_whitelist"), Effect.read(tag));
            for (NBTBase base : tag.getTagList("marked", 4)) {
                area.marked.add(BlockPos.fromLong(((NBTTagLong) base).getLong()));
            }
            NBTTagList kinds = tag.getTagList("marked_types", 8);
            for (int i = 0; i < kinds.tagCount(); i++) area.markedKinds.add(kinds.getStringTagAt(i));
            for (NBTBase base : tag.getTagList("sleep_marked", 4)) {
                area.sleepMarked.add(BlockPos.fromLong(((NBTTagLong) base).getLong()));
            }
            NBTTagList sleepTypes = tag.getTagList("sleep_types", 8);
            for (int i = 0; i < sleepTypes.tagCount(); i++) area.sleepKinds.add(sleepTypes.getStringTagAt(i));
            return area;
        }
    }
}
