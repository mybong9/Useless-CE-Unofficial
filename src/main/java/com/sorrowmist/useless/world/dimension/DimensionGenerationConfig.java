package com.sorrowmist.useless.world.dimension;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.sorrowmist.useless.config.PortConfig;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.nio.charset.StandardCharsets;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public final class DimensionGenerationConfig {
    public enum Mode { ROAD, MULTI }

    public static final String[] MATERIAL_KEYS = {
            "border_block", "fill_block", "center_block", "boundary_block_a", "boundary_block_b",
            "road_block_a", "road_block_b", "road_block_c", "center_marker_block"
    };
    private static final String[] DEFAULT_MATERIALS = {
            "aqua_glow_plastic", "white_glow_plastic", "light_gray_glow_plastic",
            "black_glow_plastic", "yellow_glow_plastic", "black_plastic_ctm",
            "yellow_plastic_ctm", "yellow_plastic_ctm", "light_gray_glow_plastic"
    };

    private final NBTTagCompound values;
    private final IBlockState[] materials;
    private final int start;
    private final int layers;
    private final int intervalX;
    private final int intervalZ;
    private final int roadWidth;
    private final Mode mode;

    private DimensionGenerationConfig(NBTTagCompound input) {
        values = defaultsTag();
        materials = new IBlockState[MATERIAL_KEYS.length];
        start = MathHelper.clamp(number(input, "platform_start_y", 0), 0, 251);
        layers = MathHelper.clamp(number(input, "platform_layers", 5), 1, 253 - start);
        mode = "MULTI".equalsIgnoreCase(input.getString("mode")) ? Mode.MULTI : Mode.ROAD;
        int minInterval = mode == Mode.MULTI ? 1 : 0;
        intervalX = MathHelper.clamp(number(input, "boundary_interval_x", 1), minInterval, 256);
        intervalZ = MathHelper.clamp(number(input, "boundary_interval_z", 1), minInterval, 256);
        roadWidth = MathHelper.clamp(number(input, "road_width", 1), 0, 16);
        values.setInteger("platform_start_y", start);
        values.setInteger("platform_layers", layers);
        values.setInteger("boundary_interval_x", intervalX);
        values.setInteger("boundary_interval_z", intervalZ);
        values.setInteger("road_width", roadWidth);
        values.setString("mode", mode.name());
        for (String key : new String[] {"generate_bedrock", "bedrock_at_bottom", "center_marker_enabled"}) {
            if (input.hasKey(key, Constants.NBT.TAG_BYTE)) {
                values.setBoolean(key, input.getBoolean(key));
            }
        }
        for (int i = 0; i < MATERIAL_KEYS.length; i++) {
            String key = MATERIAL_KEYS[i];
            IBlockState state = parseMaterial(input.getString(key));
            if (state == null) {
                state = parseMaterial(values.getString(key));
            } else {
                values.setString(key, input.getString(key));
            }
            materials[i] = state == null ? Blocks.STONE.getDefaultState() : state;
        }
    }

    public static DimensionGenerationConfig read(NBTTagCompound values) {
        return new DimensionGenerationConfig(values);
    }

    public NBTTagCompound write() {
        return values.copy();
    }

    boolean allowedFloorMaterials() {
        List<String> blacklist = PortConfig.MOD_SERVER.list("useless_dimension.floor_block_blacklist");
        List<String> whitelist = PortConfig.MOD_SERVER.list("useless_dimension.floor_block_whitelist");
        boolean roads = mode == Mode.ROAD && roadWidth > 0 && (intervalX > 0 || intervalZ > 0);
        for (int i = 0; i < materials.length; i++) {
            if (i >= 3 && i <= 7 && !roads || i == 8 && (mode != Mode.ROAD || !centerMarkerEnabled())) continue;
            ResourceLocation id = materials[i].getBlock().getRegistryName();
            if (id == null || matches(blacklist, id) || !whitelist.isEmpty() && !matches(whitelist, id)) return false;
        }
        return true;
    }

    private static boolean matches(List<String> rules, ResourceLocation id) {
        for (String rule : rules) {
            String key = rule.indexOf(':') < 0 && rule.indexOf('*') < 0 ? "minecraft:" + rule : rule;
            String expression = Arrays.stream(key.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*"));
            if (id.toString().matches(expression)) return true;
        }
        return false;
    }

    public String toPresetJson() {
        JsonObject json = new JsonObject();
        json.addProperty("version", 1);
        for (String key : values.getKeySet()) {
            String name = presetName(key);
            if (values.hasKey(key, Constants.NBT.TAG_STRING)) json.addProperty(name, values.getString(key));
            else if (values.hasKey(key, Constants.NBT.TAG_BYTE)) json.addProperty(name, values.getBoolean(key));
            else json.addProperty(name, values.getInteger(key));
        }
        return json.toString();
    }

    public static DimensionGenerationConfig fromPresetJson(String text) {
        if (text == null || text.trim().isEmpty() || text.getBytes(StandardCharsets.UTF_8).length > 8192) {
            throw new IllegalArgumentException("Invalid dimension preset size");
        }
        try {
            JsonObject json = new JsonParser().parse(text).getAsJsonObject();
            if (json.get("version").getAsInt() != 1) throw new IllegalArgumentException("Unsupported preset version");
            NBTTagCompound tag = defaultsTag();
            for (String key : tag.getKeySet()) {
                JsonPrimitive value = json.getAsJsonPrimitive(presetName(key));
                if (value == null) throw new IllegalArgumentException("Missing preset key " + key);
                if (tag.hasKey(key, Constants.NBT.TAG_STRING) && value.isString()) tag.setString(key, value.getAsString());
                else if (tag.hasKey(key, Constants.NBT.TAG_BYTE) && value.isBoolean()) tag.setBoolean(key, value.getAsBoolean());
                else if (tag.hasKey(key, Constants.NBT.TAG_INT) && value.isNumber()) tag.setInteger(key, value.getAsInt());
                else throw new IllegalArgumentException("Invalid preset key " + key);
            }
            for (String key : MATERIAL_KEYS) {
                if (parseMaterial(tag.getString(key)) == null) throw new IllegalArgumentException("Unavailable material " + key);
            }
            return read(tag);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Invalid platform preset", invalid);
        }
    }

    private static String presetName(String key) {
        StringBuilder name = new StringBuilder();
        for (String piece : key.split("_")) {
            if (name.length() == 0) name.append(piece);
            else name.append(Character.toUpperCase(piece.charAt(0))).append(piece.substring(1));
        }
        return name.toString();
    }

    public static NBTTagCompound defaultsTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("platform_start_y", 0);
        tag.setInteger("platform_layers", 5);
        tag.setBoolean("generate_bedrock", true);
        tag.setBoolean("bedrock_at_bottom", false);
        tag.setString("mode", Mode.ROAD.name());
        tag.setInteger("boundary_interval_x", 1);
        tag.setInteger("boundary_interval_z", 1);
        tag.setInteger("road_width", 1);
        tag.setBoolean("center_marker_enabled", false);
        for (int i = 0; i < MATERIAL_KEYS.length; i++) {
            tag.setString(MATERIAL_KEYS[i], "useless_mod:" + DEFAULT_MATERIALS[i]);
        }
        return tag;
    }

    public static IBlockState parseMaterial(String name) {
        if (name.isEmpty() || name.length() > 128) return null;
        try {
            String[] pieces = name.split("@", -1);
            if (pieces.length > 2) return null;
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(pieces[0]));
            if (block == null || block == Blocks.AIR) return null;
            int metadata = pieces.length == 1 ? 0 : Integer.parseInt(pieces[1]);
            if (metadata < 0 || metadata > 15) return null;
            IBlockState state = block.getStateFromMeta(metadata);
            if (!state.isFullCube() || !state.getMaterial().isSolid()
                    || block.hasTileEntity(state) || block instanceof net.minecraft.block.BlockFalling) return null;
            return state;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return null;
        }
    }

    private static int number(NBTTagCompound tag, String key, int fallback) {
        return tag.hasKey(key, Constants.NBT.TAG_ANY_NUMERIC) ? tag.getInteger(key) : fallback;
    }

    public int platformStartY() { return start; }
    public int platformLayers() { return layers; }
    public boolean generateBedrock() { return values.getBoolean("generate_bedrock"); }
    public boolean bedrockAtBottom() { return values.getBoolean("bedrock_at_bottom"); }
    public Mode mode() { return mode; }
    public int boundaryIntervalX() { return intervalX; }
    public int boundaryIntervalZ() { return intervalZ; }
    public int roadWidth() { return roadWidth; }
    public boolean centerMarkerEnabled() { return values.getBoolean("center_marker_enabled"); }
    public IBlockState borderState() { return materials[0]; }
    public IBlockState fillState() { return materials[1]; }
    public IBlockState centerState() { return materials[2]; }
    public IBlockState boundaryStateA() { return materials[3]; }
    public IBlockState boundaryStateB() { return materials[4]; }
    public IBlockState roadStateA() { return materials[5]; }
    public IBlockState roadStateB() { return materials[6]; }
    public IBlockState roadStateC() { return materials[7]; }
    public IBlockState centerMarkerState() { return materials[8]; }
}
