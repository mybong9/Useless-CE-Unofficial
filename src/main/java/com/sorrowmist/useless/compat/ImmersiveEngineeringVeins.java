package com.sorrowmist.useless.compat;

import blusunrize.immersiveengineering.api.tool.ExcavatorHandler;
import blusunrize.immersiveengineering.api.tool.ExcavatorHandler.MineralMix;
import blusunrize.immersiveengineering.api.tool.ExcavatorHandler.MineralWorldInfo;
import com.sorrowmist.useless.world.dimension.PlatformType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class ImmersiveEngineeringVeins {
    public static final String MOD_ID = "immersiveengineering";
    private static final Map<MineralMix, int[]> ORIGINAL_WHITELISTS = new HashMap<>();

    private ImmersiveEngineeringVeins() {}

    public static void enablePlatformVeins() {
        int[] platforms = Arrays.stream(PlatformType.values()).mapToInt(PlatformType::getId)
                .filter(id -> !contains(ExcavatorHandler.defaultDimensionBlacklist, id)).toArray();
        Set<Integer> extended = new HashSet<>();
        for (MineralMix mineral : ExcavatorHandler.mineralList.keySet()) {
            int[] whitelist = mineral.dimensionWhitelist;
            if (!contains(whitelist, 0)) continue;
            int[] additional = Arrays.stream(platforms)
                    .filter(id -> !contains(whitelist, id) && !contains(mineral.dimensionBlacklist, id)).toArray();
            if (additional.length == 0) continue;

            ORIGINAL_WHITELISTS.put(mineral, whitelist);
            int[] expanded = Arrays.copyOf(whitelist, whitelist.length + additional.length);
            System.arraycopy(additional, 0, expanded, whitelist.length, additional.length);
            mineral.dimensionWhitelist = expanded;
            for (int id : additional) extended.add(id);
        }
        if (extended.isEmpty()) return;

        ExcavatorHandler.recalculateChances(true);
        // Let previously empty samples use the new mineral list. Retain known veins, overrides, and depletion.
        ExcavatorHandler.mineralCache.entrySet().removeIf(entry -> {
            MineralWorldInfo info = entry.getValue();
            return extended.contains(entry.getKey().dimension)
                    && info.mineral == null && info.mineralOverride == null && info.depletion == 0;
        });
    }

    public static void restoreWhitelists() {
        ORIGINAL_WHITELISTS.forEach((mix, whitelist) -> mix.dimensionWhitelist = whitelist);
        ORIGINAL_WHITELISTS.clear();
    }

    private static boolean contains(int[] dimensions, int id) {
        if (dimensions != null) {
            for (int dimension : dimensions) if (dimension == id) return true;
        }
        return false;
    }
}
