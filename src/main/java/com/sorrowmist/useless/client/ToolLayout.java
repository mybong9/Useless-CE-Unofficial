package com.sorrowmist.useless.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonParseException;
import com.sorrowmist.useless.compat.AstralConstellations;
import com.sorrowmist.useless.compat.BloodMagicWill;
import com.sorrowmist.useless.compat.DraconicMobSouls;
import com.sorrowmist.useless.compat.EnderIoSoulVials;
import com.sorrowmist.useless.staff.AeStaff;
import com.sorrowmist.useless.staff.StaffSettings.Option;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.common.Loader;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

final class ToolLayout {
    static final int PAGE_LIMIT = 32;
    static final int GROUP_LIMIT = 16;
    static final int NAME_LIMIT = 32;
    private static final int VERSION = 6;
    private static final int ASTRAL_LAYOUT_VERSION = 4;
    private static final int SOUL_LAYOUT_VERSION = 5;
    private static final String AWAKENING_DUST = "mode.beef_mystical_agriculture";
    private static final Gson GSON = new Gson();

    enum Module {
        SILK_TOUCH("enchant.silk_touch", SILK, "silk_touch_mode", 1),
        FORTUNE_MODE("enchant.fortune", SILK, "fortune_mode", 0),
        ROTATE("tool.wrench", WRENCH, "wrench_mode", 1),
        TILL_SOIL("mode.beef_farmland", TILL, "beef_farmland_mode"),
        HARVEST_CROP("mode.beef_crop_harvest", HARVEST, "beef_crop_harvest_mode"),
        CLIP("mode.beef_shears", SHEARS, "beef_shears_mode"),
        IGNITE("mode.beef_flint_and_steel", FLINT, "beef_flint_and_steel_mode"),
        GROW("mode.beef_ripen", RIPEN, "beef_ripen_mode"),
        GROW_FORCE("mode.beef_force_grow", FORCE_GROW, "beef_force_grow_mode"),
        KILL_FORCE("mode.force_kill", FORCE_KILL, "force_kill_enabled_mode"),
        HEADS("mode.beef_beheading", BEHEADING, "beef_beheading_mode"),
        CAPTURE_MOB("mode.beef_capture", CAPTURE, "beef_capture_mode"),
        AOE("mode.beef_aoe_damage", AREA_DAMAGE, "beef_aoe_damage_mode"),
        KILL_AURA("mode.beef_kill_aura", AURA, "beef_kill_aura_mode"),
        PROTECT_MOB("mode.beef_protect_mode", PROTECT_LIST, "beef_protect_toggle_mode"),
        DROP_DEMON_WILL("mode.beef_demon_will", DEMON_WILL, "beef_demon_will_mode"),
        CAPTURE_SOUL("mode.beef_soul_vial", SOUL_VIAL, "beef_soul_vial_mode"),
        DROP_DRACONIC_SOUL("mode.beef_draconic_soul", DRACONIC_SOUL, "beef_draconic_soul_mode"),
        CONSTRUCTION("mode.construction_wand", BUILD_WAND, "construction_wand_mode"),
        ANGEL("mode.construction_wand_angel", BUILD_CORE, "construction_wand_angel_core", 1),
        DESTRUCTION("mode.construction_wand_destruction", BUILD_CORE, "construction_wand_destruction_core", 2),
        CHAIN("mode.enhanced_chain_mining", TREE, "enhanced_chain_mining_mode"),
        MINE_FORCE("mode.force_mining", FORCE_MINING, "force_mining_mode"),
        AUTO_SMELT("mode.auto_smelt", SMELT, "auto_smelt_mode"),
        STORE_ME("mode.ae_storage_priority", AE_STORAGE, "ae_storage_priority_mode"),
        LINK_ME("mode.ae_network_connect", AE_CONNECT, "ae_network_connect_mode"),
        ABSORB_ME_FLUID("mode.ae_fluid_absorption", ABSORB_FLUID, "ae_fluid_absorption_mode"),
        ACCELERATION("mode.beef_time_acceleration", BASE_ACCELERATION, "time_acceleration_mode"),
        TIMERS("mode.beef_entity_time_acceleration", BASE_ENTITY_ACCELERATION, "beef_entity_time_acceleration_mode"),
        INVULNERABLE("mode.beef_invulnerability", PROTECT, "beef_invulnerability_mode"),
        STEALTH("mode.beef_advanced_stealth", ADVANCED_STEALTH, "beef_advanced_stealth_mode"),
        SHORT_TELEPORT("mode.beef_teleport", TELEPORT, "beef_teleport_mode"),
        ITEM_MAGNET("mode.beef_magnet", MAGNET, "beef_magnet_mode"),
        CLICKER("mode.beef_auto_click", AUTO_CLICK, "beef_auto_click_mode"),
        WIRELESS("mode.beef_wireless_logistics", LOGISTICS, "beef_wireless_logistics_mode"),
        ASTRAL("mode.astral_constellation", null, "astral_constellation_mode");

        final String id;
        final Option option;
        final String label;
        final int selection;
        Module(String id, Option option, String label) { this(id, option, label, -1); }
        Module(String id, Option option, String label, int selection) {
            this.id = id;
            this.option = option;
            this.label = label;
            this.selection = selection;
        }
        boolean available() {
            if (this == DROP_DEMON_WILL) return Loader.isModLoaded(BloodMagicWill.MOD_ID);
            if (this == CAPTURE_SOUL) return EnderIoSoulVials.available();
            if (this == DROP_DRACONIC_SOUL) return DraconicMobSouls.available();
            if (this == ASTRAL) return Loader.isModLoaded(AstralConstellations.MOD_ID);
            return (this != STORE_ME && this != LINK_ME && this != ABSORB_ME_FLUID) || AeStaff.installed();
        }
        static Module find(String id) {
            for (Module module : values()) if (module.id.equals(id)) return module;
            return null;
        }
    }

    int version = VERSION;
    int selectedPage;
    List<Page> pages = new ArrayList<>();
    List<String> unassigned = new ArrayList<>();
    JsonArray chainGroups = new JsonArray();
    JsonArray protectedTypes = new JsonArray();
    JsonArray protectedEntities = new JsonArray();

    static ToolLayout defaults(List<String> order) {
        ToolLayout layout = new ToolLayout();
        Page first = new Page("Page 1");
        layout.pages.add(first);
        List<Group> groups = Arrays.asList(
                new Group("Tools", Module.SILK_TOUCH, Module.FORTUNE_MODE, Module.ROTATE),
                new Group("Vanilla", Module.TILL_SOIL, Module.HARVEST_CROP, Module.CLIP, Module.IGNITE, Module.GROW, Module.GROW_FORCE),
                new Group("Combat", Module.KILL_FORCE, Module.HEADS, Module.CAPTURE_MOB, Module.AOE, Module.KILL_AURA,
                        Module.PROTECT_MOB, Module.DROP_DEMON_WILL, Module.CAPTURE_SOUL, Module.DROP_DRACONIC_SOUL),
                new Group("Mining", Module.CONSTRUCTION, Module.ANGEL, Module.DESTRUCTION, Module.CHAIN,
                        Module.MINE_FORCE, Module.AUTO_SMELT, Module.STORE_ME, Module.LINK_ME, Module.ABSORB_ME_FLUID),
                new Group("Auxiliary", Module.ACCELERATION, Module.TIMERS, Module.INVULNERABLE, Module.STEALTH,
                        Module.SHORT_TELEPORT, Module.ITEM_MAGNET, Module.CLICKER, Module.WIRELESS, Module.ASTRAL));
        if (order != null) {
            for (String previous : order) {
                for (Group group : groups) {
                    if (group.name.equalsIgnoreCase(previous) && !first.groups.contains(group)) first.groups.add(group);
                }
            }
        }
        for (Group group : groups) if (!first.groups.contains(group)) first.groups.add(group);
        return layout;
    }

    static ToolLayout load(String json) {
        if (json == null || json.length() > 65536) throw new IllegalArgumentException("Invalid tool layout length");
        try {
            ToolLayout layout = GSON.fromJson(json, ToolLayout.class);
            if (layout == null) throw new IllegalArgumentException("Empty tool layout");
            layout.validate();
            return layout;
        } catch (JsonParseException error) {
            throw new IllegalArgumentException("Invalid tool layout", error);
        }
    }

    String json() { return GSON.toJson(this); }
    Page page() { return pages.get(selectedPage); }

    private void validate() {
        if (version < 1 || version > VERSION || pages == null || pages.isEmpty() || pages.size() > PAGE_LIMIT
                || selectedPage < 0 || selectedPage >= pages.size()) throw new IllegalArgumentException("Invalid tool layout pages");
        Set<String> used = new HashSet<>();
        List<String> previousDropGroup = null;
        Group combat = null;
        Group auxiliary = null;
        Group mining = null;
        for (Page page : pages) {
            if (page == null || !nameValid(page.name) || page.groups == null || page.groups.size() > GROUP_LIMIT) {
                throw new IllegalArgumentException("Invalid tool layout groups");
            }
            for (Group group : page.groups) {
                if (group == null || !nameValid(group.name)) throw new IllegalArgumentException("Invalid tool group name");
                collect(group.modules, used, 32);
                if (group.modules.contains(AWAKENING_DUST)) previousDropGroup = group.modules;
                if (combat == null && ("Combat".equalsIgnoreCase(group.name) || group.modules.contains(Module.KILL_FORCE.id))) {
                    combat = group;
                }
                if (auxiliary == null && ("Auxiliary".equalsIgnoreCase(group.name) || group.modules.contains(Module.ACCELERATION.id))) {
                    auxiliary = group;
                }
                if (mining == null && ("Mining".equalsIgnoreCase(group.name) || group.modules.contains(Module.MINE_FORCE.id))) {
                    mining = group;
                }
            }
        }
        collect(unassigned, used, 128);
        if (used.size() > 128) throw new IllegalArgumentException("Too many tool modules");
        if (unassigned.contains(AWAKENING_DUST)) previousDropGroup = unassigned;
        if (previousDropGroup != null) {
            int oldSlot = previousDropGroup.indexOf(AWAKENING_DUST);
            if (used.add(Module.DROP_DEMON_WILL.id)) previousDropGroup.set(oldSlot, Module.DROP_DEMON_WILL.id);
            else previousDropGroup.remove(oldSlot);
        } else if (version < ASTRAL_LAYOUT_VERSION && combat != null && combat.modules.size() < 32
                && used.add(Module.DROP_DEMON_WILL.id)) {
            combat.modules.add(Module.DROP_DEMON_WILL.id);
        }
        if (version < ASTRAL_LAYOUT_VERSION && auxiliary != null && auxiliary.modules.size() < 32 && used.add(Module.ASTRAL.id)) {
            auxiliary.modules.add(Module.ASTRAL.id);
        }
        if (version < SOUL_LAYOUT_VERSION && combat != null) {
            for (Module module : new Module[] {Module.CAPTURE_SOUL, Module.DROP_DRACONIC_SOUL}) {
                if (combat.modules.size() < 32 && used.add(module.id)) combat.modules.add(module.id);
            }
        }
        if (version < VERSION && mining != null && mining.modules.size() < 32 && used.add(Module.ABSORB_ME_FLUID.id)) {
            mining.modules.add(Module.ABSORB_ME_FLUID.id);
        }
        for (Module module : Module.values()) if (!used.contains(module.id)) unassigned.add(module.id);
        version = VERSION;
    }

    private static boolean nameValid(String name) {
        return name != null && !name.trim().isEmpty() && name.length() <= NAME_LIMIT
                && name.indexOf('\n') < 0 && name.indexOf('\r') < 0;
    }

    private static void collect(List<String> modules, Set<String> seen, int max) {
        if (modules == null || modules.size() > max) throw new IllegalArgumentException("Too many tool modules");
        for (String module : modules) {
            if (module == null || !module.matches("[a-z0-9_.:-]{1,96}") || !seen.add(module)) {
                throw new IllegalArgumentException("Invalid or duplicate tool module");
            }
        }
    }

    static final class Page {
        String name;
        List<Group> groups = new ArrayList<>();
        Page(String name) { this.name = name; }
    }

    static final class Group {
        String name;
        List<String> modules = new ArrayList<>();
        Group(String name, Module... initial) {
            this.name = name;
            for (Module module : initial) modules.add(module.id);
        }
    }
}
