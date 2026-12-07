package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;

public final class StaffConfig {
    public static boolean acceleration;
    public static boolean range;
    public static boolean timeStop;
    public static boolean phase;
    public static boolean summon;
    public static boolean refreshLoot;
    public static boolean disableMobAi;
    public static boolean idleThrottle;
    public static boolean highlightSeeThrough;
    public static boolean enchantBoost;
    public static boolean leafDrop;
    public static double leafProbability;
    public static int budgetMillis = 8;

    private StaffConfig() {}

    public static void apply() {
        PortConfig.Spec spec = PortConfig.STAFF_SERVER;
        acceleration = spec.flag("server_controls.staff_acceleration");
        range = spec.flag("server_controls.range_acceleration");
        timeStop = spec.flag("server_controls.time_stop");
        phase = true;
        summon = spec.flag("summoning.enable");
        refreshLoot = spec.flag("loot_refresh.enable");
        highlightSeeThrough = spec.flag("highlight.highlight_see_through");
        idleThrottle = spec.flag("acceleration.idle_throttle");
        disableMobAi = spec.flag("acceleration.entity_disable_ai");
        leafDrop = spec.flag("staff_leaf_drop.enable");
        leafProbability = spec.number("staff_leaf_drop.probability");
        enchantBoost = spec.flag("apotheosis.enable");
        StaffPotionEffects.reload(PortConfig.MOD_SERVER);
        AeStaff.applyChannelOverride(PortConfig.MOD_SERVER.flag(PortConfig.AE_UNLIMITED_CHANNELS));
    }

    public static int featureFlags() {
        return (acceleration ? 1 : 0) | (range ? 2 : 0) | (timeStop ? 4 : 0) | (phase ? 8 : 0)
                | (summon ? 16 : 0) | (refreshLoot ? 32 : 0) | (highlightSeeThrough ? 64 : 0) | (enchantBoost ? 128 : 0);
    }
}
