package com.sorrowmist.useless.world.dimension;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.config.PortConfig;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.DimensionType;
import net.minecraftforge.common.DimensionManager;

public enum PlatformType {
    ODD("teleport_block", "uselessdim", PlatformStyle.STYLE_1),
    EVEN("teleport_block_2", "uselessdim2", PlatformStyle.STYLE_2),
    THICK("teleport_block_3", "uselessdim3", PlatformStyle.STYLE_3),
    QUAD("quad_chunk_dimension_block", "quad_chunk", 32, false),
    NINE("nine_chunk_dimension_block", "nine_chunk", 48, false),
    QUAD_ODD("quad_chunk_odd_dimension_block", "quad_chunk_odd", 32, true),
    NINE_ODD("nine_chunk_odd_dimension_block", "nine_chunk_odd", 48, true);

    public final String blockId;
    public final String dimensionName;
    private final PlatformStyle style;
    private final int side;
    private final boolean odd;
    private DimensionType dimensionType;

    PlatformType(String blockId, String dimensionName, PlatformStyle style) {
        this.blockId = blockId;
        this.dimensionName = dimensionName;
        this.style = style;
        side = 16;
        odd = false;
    }

    PlatformType(String blockId, String dimensionName, int side, boolean odd) {
        this.blockId = blockId;
        this.dimensionName = dimensionName;
        this.side = side;
        this.odd = odd;
        style = null;
    }

    public static void register() {
        for (PlatformType platform : values()) {
            int id = PortConfig.COMMON.integer("dimensions." + platform.dimensionName);
            if (id <= 0 || DimensionManager.isDimensionRegistered(id)) {
                throw new IllegalStateException("Dimension ID " + id + " is unavailable for " + platform.dimensionName);
            }
            platform.dimensionType = DimensionType.register(UselessMod.ID + ":" + platform.dimensionName,
                    "_" + platform.dimensionName, id, PlatformWorldProvider.class, false);
            DimensionManager.registerDimension(id, platform.dimensionType);
        }
    }

    public DimensionType getDimensionType() {
        return dimensionType;
    }

    public int getId() {
        return dimensionType.getId();
    }

    public static PlatformType forId(int id) {
        for (PlatformType type : values()) {
            if (type.getId() == id) return type;
        }
        return null;
    }

    public boolean hasRoads() {
        return style != null;
    }

    public int periodBlocks(DimensionGenerationConfig config, boolean xAxis) {
        if (style == null) return side;
        int interval = xAxis ? config.boundaryIntervalX() : config.boundaryIntervalZ();
        if (config.mode() == DimensionGenerationConfig.Mode.MULTI) return Math.max(1, interval) * 16;
        if (interval > 0 && (config.roadWidth() > 0 || config.centerMarkerEnabled()
                && config.boundaryIntervalX() > 0 && config.boundaryIntervalZ() > 0)) {
            return (interval + config.roadWidth()) * 16;
        }
        return 16;
    }

    public IBlockState surfaceAt(DimensionGenerationConfig config, int chunkX, int chunkZ, int x, int z) {
        IBlockState decoration = decorationAt(config, chunkX, chunkZ, x, z);
        return decoration == null ? stateAt(config, chunkX, chunkZ, x, z) : decoration;
    }

    public IBlockState stateAt(DimensionGenerationConfig config, int chunkX, int chunkZ, int x, int z) {
        if (style != null) return PlatformLayout.platformState(style, config, chunkX, chunkZ, x, z);
        int lx = Math.floorMod(chunkX * 16 + x, side);
        int lz = Math.floorMod(chunkZ * 16 + z, side);
        int mid = side / 2;
        if (odd) {
            if (lx == mid && lz == mid) return config.centerState();
            if (lx == 0 || lz == 0) return config.borderState();
        } else {
            if (lx >= mid - 2 && lx <= mid + 1 && lz >= mid - 2 && lz <= mid + 1) return config.centerState();
            if (lx == 0 || lz == 0 || lx == side - 1 || lz == side - 1) return config.borderState();
        }
        return config.fillState();
    }

    public IBlockState decorationAt(DimensionGenerationConfig config, int chunkX, int chunkZ, int x, int z) {
        return style == null ? null : PlatformLayout.surfaceDecoration(style, config, chunkX, chunkZ, x, z);
    }
}
