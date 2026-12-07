package com.sorrowmist.useless.world.dimension;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

public final class DimensionData extends WorldSavedData {
    private static final String NAME = "useless_dimensions";
    private final Map<PlatformType, DimensionGenerationConfig> configs = new EnumMap<>(PlatformType.class);
    private final Map<Integer, Map<PlatformType, Set<BlockPos>>> pads = new HashMap<>();
    private DimensionGenerationConfig fallback;

    public DimensionData(String name) {
        super(name);
    }

    static DimensionData get(World world) {
        MapStorage storage = world.getMapStorage();
        DimensionData data = (DimensionData) storage.getOrLoadData(DimensionData.class, NAME);
        if (data == null) {
            data = new DimensionData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    boolean isConfigured(PlatformType type) {
        return configs.containsKey(type);
    }

    DimensionGenerationConfig settings(PlatformType type) {
        DimensionGenerationConfig configured = configs.get(type);
        if (configured != null) return configured;
        if (fallback == null) fallback = DimensionGenerationConfig.read(DimensionGenerationConfig.defaultsTag());
        return fallback;
    }

    void setSettings(PlatformType type, DimensionGenerationConfig settings) {
        configs.put(type, settings);
        markDirty();
    }

    Set<BlockPos> positions(int dimension, PlatformType type) {
        return pads.computeIfAbsent(dimension, ignored -> new EnumMap<>(PlatformType.class))
                .computeIfAbsent(type, ignored -> new HashSet<>());
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        configs.clear();
        pads.clear();
        NBTTagCompound config = data.getCompoundTag("configs");
        NBTTagList positions = data.getTagList("pads", Constants.NBT.TAG_COMPOUND);
        for (PlatformType type : PlatformType.values()) {
            if (config.hasKey(type.dimensionName)) {
                configs.put(type, DimensionGenerationConfig.read(config.getCompoundTag(type.dimensionName)));
            }
        }
        for (int i = 0; i < positions.tagCount(); i++) {
            NBTTagCompound item = positions.getCompoundTagAt(i);
            for (PlatformType type : PlatformType.values()) {
                if (type.dimensionName.equals(item.getString("type"))) {
                    positions(item.getInteger("dimension"), type).add(BlockPos.fromLong(item.getLong("pos")));
                }
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagCompound config = new NBTTagCompound();
        configs.forEach((type, value) -> config.setTag(type.dimensionName, value.write()));
        data.setTag("configs", config);
        NBTTagList positions = new NBTTagList();
        pads.forEach((dimension, types) -> types.forEach((type, entries) -> {
            for (BlockPos pos : entries) {
                NBTTagCompound item = new NBTTagCompound();
                item.setInteger("dimension", dimension);
                item.setString("type", type.dimensionName);
                item.setLong("pos", pos.toLong());
                positions.appendTag(item);
            }
        }));
        data.setTag("pads", positions);
        return data;
    }
}
