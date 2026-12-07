package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

final class StaffPotionEffects {
    private static final int DURATION = 20000;
    private static final int REFRESH_BELOW = 200;
    private static Map<Potion, Integer> effects = Collections.emptyMap();

    private StaffPotionEffects() {}

    static void reload(PortConfig.Spec config) {
        Map<Potion, Integer> configured = new LinkedHashMap<>();
        if (config.flag("beef_tool.enable_potion_effects")) {
            for (String entry : config.list("beef_tool.custom_potion_effects")) {
                String[] fields = entry.split(",", -1);
                if (fields.length != 2) continue;
                try {
                    int level = Integer.parseInt(fields[1].trim());
                    if (level <= 0 || level > Byte.MAX_VALUE + 1) continue;
                    Potion potion = ForgeRegistries.POTIONS.getValue(new ResourceLocation(fields[0].trim()));
                    if (potion != null) configured.putIfAbsent(potion, level - 1);
                } catch (IllegalArgumentException invalidEntry) {
                    // The list may contain effects from mods that are no longer installed.
                }
            }
        }
        effects = configured;
    }

    static void apply(EntityPlayerMP player, ItemStack held) {
        if (effects.isEmpty() || held.isEmpty() && StaffSettings.carried(player, null).isEmpty()) return;
        for (Map.Entry<Potion, Integer> entry : effects.entrySet()) {
            Potion potion = entry.getKey();
            PotionEffect active = player.getActivePotionEffect(potion);
            if (active == null || active.getDuration() < REFRESH_BELOW) {
                player.addPotionEffect(new PotionEffect(potion, DURATION, entry.getValue(), true, false));
            }
        }
    }
}
