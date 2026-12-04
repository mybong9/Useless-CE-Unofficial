package com.sorrowmist.useless.content.recipe.adapters.magic;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.CraftingTaskContext;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.core.config.ConfigManager;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Player requirements for MagiChem and Mana and Artifice recipes. */
public final class MagicRecipeProgression {
    private static final String PLAYER_TAG = "MagiChemSublimationPlayer";
    private static final String MAGI_RECIPE_PACKAGE = "com.aranaira.magichem.recipe.";
    private static final String MNA_RECIPE_PACKAGE = "com.mna.recipes.";
    private static final String CONVERTED = "_converted";
    private static final String DETAIL = "gui.useless_mod.advanced_alloy_furnace.sublimation.";
    private static final Rules NONE = new Rules(null, null, null, null, false);
    private static final Rules UNREADABLE = new Rules(null, null, null, null, true);
    private static final Map<Recipe<?>, Rules> RECIPE_RULES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private MagicRecipeProgression() {}

    public static void bindPlayer(BlockEntity machine, Player player) {
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer || player.isSpectator()
                || !integrationEnabled("magichem") && !integrationEnabled("mna")) {
            return;
        }
        var data = machine.getPersistentData();
        if (!data.hasUUID(PLAYER_TAG)) {
            data.putUUID(PLAYER_TAG, player.getUUID());
            machine.setChanged();
        }
    }

    public static CraftingTaskContext.TaskAvailability check(
            CraftingTaskContext context, @Nullable AdvancedAlloyFurnaceRecipe recipe) {
        Rules rules = rulesFor(context.getLevel(), recipe);
        if (rules.unreadable()) return waiting("unavailable", "");
        boolean arcana = MnaRecipeAdapter.isArcana(recipe);
        if (!rules.needsPlayer() && !arcana) return CraftingTaskContext.TaskAvailability.ready();
        ServerPlayer player = boundPlayer(context);
        if (player == null) return waiting("player", "");
        if (rules.required() != null && !hasAdvancement(player, rules.required())) {
            return waiting("required", rules.required().toString());
        }
        if (rules.forbidden() != null && hasAdvancement(player, rules.forbidden())) {
            return waiting("forbidden", rules.forbidden().toString());
        }
        if (rules.faction() != null && !hasFaction(player, rules.faction())) {
            return waiting("faction", "");
        }
        if (arcana && !MnaRecipeAdapter.canCraftSpell(recipe.outputs().get(0), player)) {
            return waiting("spell", "");
        }
        return CraftingTaskContext.TaskAvailability.ready();
    }

    public static boolean requiresPlayer(CraftingTaskContext context, @Nullable AdvancedAlloyFurnaceRecipe recipe) {
        return MnaRecipeAdapter.isArcana(recipe) || rulesFor(context.getLevel(), recipe).needsPlayer();
    }

    public static boolean singleUse(CraftingTaskContext context, @Nullable AdvancedAlloyFurnaceRecipe recipe) {
        Rules rules = rulesFor(context.getLevel(), recipe);
        return rules.granted() != null && rules.granted().equals(rules.forbidden());
    }

    public static boolean sameSingleUse(CraftingTaskContext context, AdvancedAlloyFurnaceRecipe first,
            AdvancedAlloyFurnaceRecipe second) {
        Rules rules = rulesFor(context.getLevel(), first);
        return rules.granted() != null && rules.granted().equals(rules.forbidden())
                && rules.granted().equals(rulesFor(context.getLevel(), second).granted());
    }

    public static CraftingTaskContext.TaskAvailability singleUseBatch() {
        return waiting("single_use", "");
    }

    public static void complete(CraftingTaskContext context, @Nullable AdvancedAlloyFurnaceRecipe recipe) {
        ResourceLocation granted = rulesFor(context.getLevel(), recipe).granted();
        if (granted == null) return;
        ServerPlayer player = boundPlayer(context);
        if (player == null) return;
        Advancement advancement = player.server.getAdvancements().getAdvancement(granted);
        if (advancement != null) player.getAdvancements().award(advancement, "nexus");
    }

    private static Rules rulesFor(@Nullable Level level, @Nullable AdvancedAlloyFurnaceRecipe recipe) {
        if (level == null || recipe == null || recipe.molds().size() != 1) return NONE;
        var molds = recipe.molds().get(0).getItems();
        if (molds.length == 0) return NONE;
        ResourceLocation moldId = BuiltInRegistries.ITEM.getKey(molds[0].getItem());
        String namespace = moldId.getNamespace();
        if (!namespace.equals("magichem") && !namespace.equals("mna") || !integrationEnabled(namespace)) return NONE;
        ResourceLocation id = recipe.id();
        String path = id.getPath();
        int boundary = path.lastIndexOf(CONVERTED);
        if (boundary <= 0) return NONE;
        ResourceLocation sourceId = id.withPath(path.substring(0, boundary));
        Recipe<?> source = level.getRecipeManager().byKey(sourceId).orElse(null);
        if (source == null) return NONE;
        return RECIPE_RULES.computeIfAbsent(source, MagicRecipeProgression::readRules);
    }

    private static Rules readRules(Recipe<?> source) {
        String name = source.getClass().getName();
        try {
            if (name.startsWith(MNA_RECIPE_PACKAGE)) {
                Object faction = MagicMachineRecipeAdapter.call(source, "getFactionRequirement");
                return faction == null ? NONE : new Rules(null, null, null, faction, false);
            }
            boolean sublimation = name.equals(MAGI_RECIPE_PACKAGE + "SublimationRecipe");
            if (sublimation || name.equals(MAGI_RECIPE_PACKAGE + "DistillationFabricationRecipe")
                    || name.equals(MAGI_RECIPE_PACKAGE + "FluidDistillationFabricationRecipe")) {
                return new Rules((ResourceLocation) MagicMachineRecipeAdapter.call(source, "getRequiredAdvancement"),
                        (ResourceLocation) MagicMachineRecipeAdapter.call(source, "getForbiddenAdvancement"),
                        sublimation ? (ResourceLocation) MagicMachineRecipeAdapter.call(source, "getGrantedAdvancement")
                                : null,
                        null, false);
            }
            return NONE;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            UselessMod.LOGGER.warn("Cannot read magic recipe requirements for {}", source.getId(), exception);
            return UNREADABLE;
        }
    }

    private static @Nullable ServerPlayer boundPlayer(CraftingTaskContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context instanceof BlockEntity machine)) {
            return null;
        }
        if (!level.getServer().isSameThread()) return null;
        var data = machine.getPersistentData();
        return data.hasUUID(PLAYER_TAG) ? level.getServer().getPlayerList().getPlayer(data.getUUID(PLAYER_TAG)) : null;
    }

    private static boolean hasAdvancement(ServerPlayer player, ResourceLocation id) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static boolean hasFaction(ServerPlayer player, Object faction) {
        try {
            Class<?> api = Class.forName("com.mna.api.ManaAndArtificeMod");
            Class<?> progression = Class.forName("com.mna.api.capabilities.IPlayerProgression");
            var capability = (Capability<?>) api.getMethod("getProgressionCapability").invoke(null);
            if (capability == null) return false;
            Object data = player.getCapability(capability).resolve().orElse(null);
            return data != null && progression.getMethod("getAlliedFaction").invoke(data) == faction;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            return false;
        }
    }

    private static boolean integrationEnabled(String modId) {
        return ModList.get().isLoaded(modId) && ConfigManager.isRecipeConversionEnabled(modId);
    }

    private static CraftingTaskContext.TaskAvailability waiting(String key, String detail) {
        return CraftingTaskContext.TaskAvailability.unavailable(DETAIL + key, detail);
    }

    private record Rules(@Nullable ResourceLocation required, @Nullable ResourceLocation forbidden,
                         @Nullable ResourceLocation granted, @Nullable Object faction, boolean unreadable) {
        private boolean needsPlayer() {
            return unreadable || required != null || forbidden != null || granted != null || faction != null;
        }
    }
}
