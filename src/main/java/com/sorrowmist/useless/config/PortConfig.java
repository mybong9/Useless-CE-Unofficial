package com.sorrowmist.useless.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.world.dimension.PlatformType;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.Loader;

public final class PortConfig {
    public static final String AE_UNLIMITED_CHANNELS = "ae2.unlimited_channels";
    public static final Spec COMMON = new Spec("useless_mod-common.toml");
    public static final Spec CLIENT = new Spec("useless_mod-client.toml");
    public static final Spec MOD_SERVER = new Spec("useless_mod-server.toml");
    public static final Spec STAFF_SERVER = new Spec("useless_stretcher-server.toml");
    private static Path clientConfig;

    static {
        CLIENT.number("beef_tool", "beef_autoclick_clicks_per_tick", 4, 1, 20, "手杖自动点击功能每刻触发次数。");
        MOD_SERVER.flag("beef_tool", "enable_potion_effects", true, "启用手杖对玩家的增益效果。");
        MOD_SERVER.list("beef_tool", "custom_potion_effects", Collections.unmodifiableList(Arrays.asList(
                "minecraft:saturation,1",
                "minecraft:regeneration,6",
                "minecraft:night_vision,1",
                "minecraft:fire_resistance,1",
                "minecraft:water_breathing,1",
                "minecraft:resistance,6"
        )), "随身携带手杖时获得的药水效果。每项格式为 modid:effect_id,等级。");
        MOD_SERVER.flag("beef_tool", "enable_flight_effect", true, "启用手杖的普通飞行能力。");
        MOD_SERVER.number("beef_tool", "beef_tool_flight_speed", 0.05D, 0.01D, 1.0D, "手杖提供的基础飞行速度。");
        MOD_SERVER.number("beef_tool", "chain_mining_range_x", 8, 1, 32, "连锁挖掘 X 轴搜索范围。");
        MOD_SERVER.number("beef_tool", "chain_mining_range_y", 8, 1, 255, "连锁挖掘 Y 轴搜索范围。");
        MOD_SERVER.number("beef_tool", "chain_mining_range_z", 8, 1, 32, "连锁挖掘 Z 轴搜索范围。");
        MOD_SERVER.number("beef_tool", "beef_aoe_damage_range_x", 5, 1, 64, "范围伤害 X 轴范围。");
        MOD_SERVER.number("beef_tool", "beef_aoe_damage_range_y", 3, 1, 64, "范围伤害 Y 轴范围。");
        MOD_SERVER.number("beef_tool", "beef_aoe_damage_range_z", 5, 1, 64, "范围伤害 Z 轴范围。");
        MOD_SERVER.number("beef_tool", "beef_aoe_damage_max_targets", 64, 1, 1024, "单次范围伤害最多处理的实体数量。");
        MOD_SERVER.number("beef_tool", "beef_kill_aura_interval", 20, 1, 1200, "杀戮光环触发间隔。");
        MOD_SERVER.number("beef_tool", "beef_magnet_range_x", 5, 1, 64, "物品吸附 X 轴范围。");
        MOD_SERVER.number("beef_tool", "beef_magnet_range_y", 3, 1, 64, "物品吸附 Y 轴范围。");
        MOD_SERVER.number("beef_tool", "beef_magnet_range_z", 5, 1, 64, "物品吸附 Z 轴范围。");
        MOD_SERVER.number("beef_tool", "chain_mining_max_blocks", 1000, 1, 1000000, "每次连锁挖掘的方块数量上限。");
        MOD_SERVER.number("beef_tool", "fortune_level", 64, 1, 1024, "手杖的时运等级。");
        MOD_SERVER.number("beef_tool", "looting_level", 64, 1, 1024, "手杖的抢夺等级。");
        MOD_SERVER.number("beef_tool", "festive_drop_chance", 5, 1, 100, "战利品大爆发触发概率（百分比，1-100%）。");
        MOD_SERVER.number("beef_tool", "beef_tool_mining_speed", 10.0D, 1.0D, 1000.0D, "手杖的基础挖掘速度。");
        MOD_SERVER.flag("beef_tool", "beef_tool_ignores_tool_tier", true, "手杖是否忽略工具采集等级。");
        MOD_SERVER.number("beef_tool", "beef_tool_block_interaction_range", 8.0D, 0.0D, 1024.0D, "手持手杖时可交互的方块距离。");
        MOD_SERVER.number("beef_tool", "beef_short_teleport_range", 24, 4, 512, "手杖短距传送的最大距离。");
        MOD_SERVER.number("beef_tool", "beef_tool_pseudo_hardness", 15.0D, 1.0D, 1000.0D, "强制挖掘时不可破坏方块的替代硬度。");
        MOD_SERVER.number("beef_tool", "construction_wand_build_limit", 1024, 1, 1000000, "建筑手杖普通核心每次可放置的方块数。");
        MOD_SERVER.number("beef_tool", "construction_wand_angel_limit", 1, 1, 1, "天使核心每次放置的方块数。");
        MOD_SERVER.number("beef_tool", "construction_wand_destruction_limit", 81, 1, 1000000, "破坏核心每次可处理的方块数。");
        MOD_SERVER.list("beef_tool", "beef_capture_strip_keys", "封装刷怪蛋前额外移除的实体 NBT 键路径。");
        MOD_SERVER.list("useless_dimension", "floor_block_blacklist", "禁止作为本体三种维度地板的方块 ID。");
        MOD_SERVER.list("useless_dimension", "floor_block_whitelist", "非空时，本体三种维度只允许列表中的地板方块。");
        MOD_SERVER.flag("stafflink", "stafflink_idle_backoff_enabled", true, "空闲的无线物流线路自动降低运行频率。");
        MOD_SERVER.number("stafflink", "stafflink_idle_backoff_cap", 32, 1, 1024, "无线物流空转退避的上限倍率。");
        MOD_SERVER.flag("ae2", "unlimited_channels", false, "移除服务端所有 AE 网络的频道数量限制。");

        STAFF_SERVER.flag("server_controls", "staff_acceleration", true, "是否允许手杖加速功能。");
        STAFF_SERVER.flag("server_controls", "range_acceleration", true, "是否允许放置或启用范围加速。");
        STAFF_SERVER.flag("server_controls", "time_stop", true, "是否允许启动固定 12 秒的时间暂停。");
        STAFF_SERVER.flag("highlight", "highlight_see_through", false, "高亮边框是否穿过墙壁显示。");
        STAFF_SERVER.flag("acceleration", "idle_throttle", true, "永久模式下对可检测到空闲的机器自动降频。");
        STAFF_SERVER.flag("acceleration", "entity_disable_ai", true, "完整实体加速期间暂停目标 Mob 的 AI。");
        STAFF_SERVER.flag("summoning", "enable", false, "是否允许手杖召唤无 AI 生物。");
        STAFF_SERVER.flag("loot_refresh", "enable", false, "是否允许刷新原版战利品容器和容器矿车。");
        STAFF_SERVER.flag("staff_leaf_drop", "enable", true, "是否启用树叶手杖彩蛋。");
        STAFF_SERVER.number("staff_leaf_drop", "probability", 0.00001D, 0.0D, 1.0D, "树叶手杖彩蛋的掉落概率。");
    }

    private PortConfig() {}

    public static void initialize(File directory, Configuration legacy) {
        clientConfig = directory.toPath();
        if (Loader.isModLoaded("apotheosis")) STAFF_SERVER.flag("apotheosis", "enable", false, "是否允许手杖标记并增幅附魔台。");
        for (PlatformType type : PlatformType.values()) {
            int id = legacy.hasKey("dimensions", type.dimensionName)
                    ? legacy.get("dimensions", type.dimensionName, 17840 + type.ordinal()).getInt()
                    : 17840 + type.ordinal();
            COMMON.number("dimensions", type.dimensionName, id, 2, Integer.MAX_VALUE,
                    "Forge 1.12.2 的维度数字 ID，建档后保持固定。");
        }
        COMMON.load(clientConfig.resolve(COMMON.file));
        CLIENT.load(clientConfig.resolve(CLIENT.file));
    }

    public static void loadWorld(MinecraftServer server, Configuration legacy) {
        Path world = server.getWorld(0).getSaveHandler().getWorldDirectory().toPath();
        MOD_SERVER.load(worldConfig(world, MOD_SERVER.file));
        Map<String, Object> fallback = new LinkedHashMap<>();
        for (String key : new String[] {"staff_acceleration", "range_acceleration", "time_stop"}) {
            if (legacy.hasKey("staff", key)) fallback.put("server_controls." + key, legacy.get("staff", key, true).getBoolean());
        }
        for (String category : new String[] {"summoning", "loot_refresh", "staff_leaf_drop"}) {
            if (legacy.hasKey(category, "enable")) fallback.put(category + ".enable",
                    legacy.get(category, "enable", "staff_leaf_drop".equals(category)).getBoolean());
        }
        if (legacy.hasKey("staff_leaf_drop", "probability")) fallback.put("staff_leaf_drop.probability",
                legacy.get("staff_leaf_drop", "probability", 0.00001D).getDouble());
        if (legacy.hasKey("staff", "entity_disable_ai")) fallback.put("acceleration.entity_disable_ai",
                legacy.get("staff", "entity_disable_ai", true).getBoolean());
        STAFF_SERVER.load(worldConfig(world, STAFF_SERVER.file), fallback);
    }

    private static Path worldConfig(Path world, String name) {
        Path target = world.resolve("serverconfig").resolve(name);
        Path profile = clientConfig.resolveSibling("defaultconfigs").resolve(name);
        if (!Files.exists(target) && Files.isRegularFile(profile)) {
            try {
                Files.createDirectories(target.getParent());
                Files.copy(profile, target);
            } catch (IOException error) {
                UselessMod.LOG.warn("Could not copy default config {}", profile, error);
            }
        }
        return target;
    }

    public static final class Spec {
        public final String file;
        private final Map<String, Entry> entries = new LinkedHashMap<>();
        private final Map<String, Object> current = new LinkedHashMap<>();
        private Path path;

        private Spec(String file) { this.file = file; }

        private void flag(String group, String key, boolean initial, String help) {
            add(new Entry(group, key, initial, 0, 1, help));
        }

        private void number(String group, String key, Number initial, double min, double max, String help) {
            add(new Entry(group, key, initial, min, max, help));
        }

        private void list(String group, String key, String help) {
            list(group, key, Collections.emptyList(), help);
        }

        private void list(String group, String key, List<String> initial, String help) {
            add(new Entry(group, key, initial, 0, 0, help));
        }

        private void add(Entry entry) {
            entries.put(entry.id(), entry);
            current.put(entry.id(), entry.initial);
        }

        private void load(Path file) { load(file, Collections.emptyMap()); }

        private synchronized void load(Path file, Map<String, Object> fallback) {
            path = file;
            Map<String, Object> values = new LinkedHashMap<>();
            entries.forEach((key, entry) -> values.put(key, fallback.getOrDefault(key, entry.initial)));
            try {
                Files.createDirectories(file.getParent());
                try (CommentedFileConfig config = CommentedFileConfig.builder(file).sync().preserveInsertionOrder()
                        .writingMode(WritingMode.REPLACE).build()) {
                    config.load();
                    boolean changed = false;
                    for (Entry entry : entries.values()) {
                        String id = entry.id();
                        Object value = config.get(id);
                        if (value == null) {
                            config.set(id, values.get(id));
                            config.setComment(id, entry.help);
                            changed = true;
                        } else {
                            try {
                                values.put(id, entry.validate(value));
                            } catch (IllegalArgumentException invalid) {
                                UselessMod.LOG.warn("Invalid value for {} in {}; using its default", id, file);
                            }
                        }
                    }
                    if (changed) config.save();
                }
            } catch (IOException | RuntimeException failure) {
                UselessMod.LOG.warn("Could not load {}", file, failure);
            }
            current.clear();
            current.putAll(values);
        }

        public synchronized void save(Map<String, Object> requested) {
            if (path == null) throw new IllegalStateException("The world config has not loaded");
            Map<String, Object> validated = new LinkedHashMap<>(current);
            requested.forEach((key, value) -> {
                Entry entry = entries.get(key);
                if (entry != null) validated.put(key, entry.validate(value));
            });
            try (CommentedFileConfig config = CommentedFileConfig.builder(path).sync()
                    .preserveInsertionOrder().writingMode(WritingMode.REPLACE).build()) {
                config.load();
                validated.forEach(config::set);
                config.save();
                current.clear();
                current.putAll(validated);
            }
        }

        public synchronized Map<String, Object> values() { return new LinkedHashMap<>(current); }
        public List<Entry> entries() { return new ArrayList<>(entries.values()); }
        public synchronized boolean flag(String key) { return Boolean.TRUE.equals(current.get(key)); }
        public synchronized int integer(String key) { return ((Number) current.get(key)).intValue(); }
        public synchronized double number(String key) { return ((Number) current.get(key)).doubleValue(); }

        @SuppressWarnings("unchecked")
        public synchronized List<String> list(String key) { return (List<String>) current.get(key); }
    }

    public static final class Entry {
        public final String group, key, help;
        public final Object initial;
        private final double min, max;

        private Entry(String group, String key, Object initial, double min, double max, String help) {
            this.group = group;
            this.key = key;
            this.initial = initial;
            this.min = min;
            this.max = max;
            this.help = help;
        }

        public String id() { return group + "." + key; }

        private Object validate(Object value) {
            if (initial instanceof Boolean && value instanceof Boolean) return value;
            if (initial instanceof Number && value instanceof Number) {
                double number = ((Number) value).doubleValue();
                if (Double.isFinite(number) && number >= min && number <= max) {
                    if (initial instanceof Integer && number == Math.rint(number)) return (int) number;
                    if (initial instanceof Double) return number;
                }
            }
            if (initial instanceof List && value instanceof List) {
                List<String> result = new ArrayList<>();
                for (Object item : (List<?>) value) {
                    if (!(item instanceof String)) throw new IllegalArgumentException("Invalid list in " + id());
                    result.add((String) item);
                }
                return Collections.unmodifiableList(result);
            }
            throw new IllegalArgumentException("Invalid value for " + id());
        }

        public Object parse(String text) {
            if (initial instanceof Integer) return validate(Integer.valueOf(text));
            if (initial instanceof Double) return validate(Double.valueOf(text));
            if (initial instanceof List) {
                JsonArray elements = new JsonParser().parse(text).getAsJsonArray();
                List<String> strings = new ArrayList<>();
                for (JsonElement element : elements) {
                    if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(id());
                    strings.add(element.getAsString());
                }
                return validate(strings);
            }
            throw new IllegalArgumentException(id());
        }
    }
}
