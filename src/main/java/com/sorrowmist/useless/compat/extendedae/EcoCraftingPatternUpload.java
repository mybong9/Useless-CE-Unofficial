package com.sorrowmist.useless.compat.extendedae;

import appeng.api.inventories.InternalInventory;
import appeng.core.definitions.AEItems;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.menu.me.items.PatternEncodingTermMenu;
import cn.dancingsnow.neoecoae.api.PatternEncodingTermMenuExtension;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity;
import com.sorrowmist.useless.UselessMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.util.HashSet;
import java.util.List;

/** Routes a newly encoded crafting pattern through the installed upload handlers. */
public final class EcoCraftingPatternUpload {
    private EcoCraftingPatternUpload() {}

    public static void upload(PatternEncodingTermMenu menu, ServerPlayer player, InternalInventory output) {
        var mods = ModList.get();
        if (!mods.isLoaded("neoecoae")) return;
        ItemStack encoded = output.getStackInSlot(0);
        if (!AEItems.CRAFTING_PATTERN.isSameAs(encoded)) return;

        ItemStack original = encoded.copy();
        boolean handled = mods.isLoaded("extendedae_plus") && tryEaep(menu, player, output, original);
        if (!handled && ItemStack.matches(original, output.getStackInSlot(0))) {
            try {
                NativeEco.upload(menu);
            } catch (LinkageError | RuntimeException exception) {
                UselessMod.LOGGER.debug("Native ECO crafting pattern upload unavailable", exception);
            }
        }
        if (!ItemStack.matches(original, output.getStackInSlot(0))) {
            menu.broadcastChanges();
        }
    }

    private static boolean tryEaep(PatternEncodingTermMenu menu, ServerPlayer player,
            InternalInventory output, ItemStack original) {
        try {
            var util = Class.forName("com.extendedae_plus.util.uploadPattern.ProviderUploadUtil");
            var terminals = Class.forName("com.extendedae_plus.util.PatternTerminalUtil");
            var providers = (List<?>) terminals.getMethod("listAvailableProvidersFromGrid",
                    PatternEncodingTermMenu.class).invoke(null, menu);
            var upload = util.getMethod("uploadFromEncodingMenuToProviderByIndex",
                    ServerPlayer.class, PatternEncodingTermMenu.class, int.class);
            var displayName = Class.forName("com.extendedae_plus.util.PatternProviderDataUtil")
                    .getMethod("getProviderDisplayName", PatternContainer.class);
            // EAEP can retry another provider with the same display name.
            var otherProviderNames = new HashSet<>();
            for (Object provider : providers) {
                if (provider != null && !NativeEco.isCraftingBus(provider)) {
                    otherProviderNames.add(displayName.invoke(null, provider));
                }
            }
            otherProviderNames.remove(null);
            for (int index = 0; index < providers.size(); index++) {
                Object provider = providers.get(index);
                if (!NativeEco.isCraftingBus(provider) || !otherProviderNames.isEmpty()
                        && otherProviderNames.contains(displayName.invoke(null, provider))) continue;
                Object result = upload.invoke(null, player, menu, index);
                if (Boolean.TRUE.equals(result)
                        || result instanceof Enum<?> outcome
                           && (outcome.name().equals("SUCCESS") || outcome.name().equals("DUPLICATE"))
                        || !ItemStack.matches(original, output.getStackInSlot(0))) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            UselessMod.LOGGER.debug("EAEP ECO crafting pattern upload unavailable", exception);
        }
        return false;
    }

    // Keep ECO's optional classes out of the encoding path when ECO is absent.
    private static final class NativeEco {
        static boolean isCraftingBus(Object provider) {
            return provider instanceof ECOCraftingPatternBusBlockEntity;
        }

        static void upload(PatternEncodingTermMenu menu) {
            if (menu instanceof PatternEncodingTermMenuExtension extension) {
                extension.neoecoae$uploadPattern();
            }
        }
    }
}
