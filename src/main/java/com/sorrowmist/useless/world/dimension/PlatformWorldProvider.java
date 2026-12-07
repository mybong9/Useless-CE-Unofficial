package com.sorrowmist.useless.world.dimension;

import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.IChunkGenerator;

public final class PlatformWorldProvider extends WorldProvider {
    @Override
    protected void init() {
        biomeProvider = new BiomeProviderSingle(Biomes.PLAINS);
        hasSkyLight = true;
    }

    @Override
    public DimensionType getDimensionType() {
        return PlatformType.forId(getDimension()).getDimensionType();
    }

    @Override
    public IChunkGenerator createChunkGenerator() {
        return new Generator(world, PlatformType.forId(getDimension()));
    }

    @Override
    public float calculateCelestialAngle(long time, float partialTicks) {
        return 0.0F;
    }

    @Override
    public boolean isDaytime() {
        return true;
    }

    @Override
    public boolean canDoRainSnowIce(Chunk chunk) {
        return false;
    }

    @Override
    public boolean canDoLightning(Chunk chunk) {
        return false;
    }

    @Override
    public void calculateInitialWeather() {}

    @Override
    public void updateWeather() {}

    @Override
    public boolean canRespawnHere() {
        return false;
    }

    @Override
    public boolean canCoordinateBeSpawn(int x, int z) {
        return true;
    }

    private static final class Generator implements IChunkGenerator {
        private final World world;
        private final PlatformType type;

        private Generator(World world, PlatformType type) {
            this.world = world;
            this.type = type;
        }

        @Override
        public Chunk generateChunk(int chunkX, int chunkZ) {
            DimensionGenerationConfig config = DimensionData.get(world.getMinecraftServer().getWorld(0)).settings(type);
            ChunkPrimer primer = new ChunkPrimer();
            int top = PlatformLayout.topY(config);
            int bedrock = PlatformLayout.bedrockY(config, 0, 256);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    IBlockState state = type.stateAt(config, chunkX, chunkZ, x, z);
                    if (config.generateBedrock()) primer.setBlockState(x, bedrock, z, Blocks.BEDROCK.getDefaultState());
                    for (int y = config.platformStartY() + 1; y <= top; y++) {
                        primer.setBlockState(x, y, z, state);
                    }
                    IBlockState decoration = type.decorationAt(config, chunkX, chunkZ, x, z);
                    if (decoration != null) primer.setBlockState(x, top, z, decoration);
                }
            }
            Chunk chunk = new Chunk(world, primer, chunkX, chunkZ);
            java.util.Arrays.fill(chunk.getBiomeArray(), (byte) Biome.getIdForBiome(Biomes.PLAINS));
            chunk.generateSkylightMap();
            return chunk;
        }

        @Override public void populate(int x, int z) {}
        @Override public boolean generateStructures(Chunk chunk, int x, int z) { return false; }
        @Override public void recreateStructures(Chunk chunk, int x, int z) {}
        @Override public boolean isInsideStructure(World world, String name, BlockPos pos) { return false; }
        @Override @Nullable
        public BlockPos getNearestStructurePos(World world, String name, BlockPos pos, boolean unexplored) {
            return null;
        }

        @Override
        public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
            return Collections.emptyList();
        }
    }
}
