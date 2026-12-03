package com.sorrowmist.useless.content.recipe.adapters.magic;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.content.recipe.AdapterUtils;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.content.recipe.CountedIngredient;
import com.sorrowmist.useless.content.recipe.IRecipeAdapter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MnaRecipeAdapter extends MagicMachineRecipeAdapter {
    private static final int RUNE_PATTERN_USES = 4;

    private enum Machine {
        ARCANE_FURNACE("arcanefurnace.ArcaneFurnaceRecipe", "runeforge"),
        CRUSHING("crush.CrushingRecipe", "runic_anvil"),
        MANAWEAVING("manaweaving.ManaweavingRecipe", "manaweaving_altar"),
        ELDRIN_ALTAR("eldrin.EldrinAltarRecipe", "eldrin_altar"),
        RUNE_FORGING("runeforging.RuneforgingRecipe", "runic_anvil"),
        RUNE_SCRIBING("runeforging.RunescribingRecipe", "runescribing_table");

        private final String recipeClass;
        private final String mold;

        Machine(String recipeClass, String mold) {
            this.recipeClass = recipeClass;
            this.mold = mold;
        }
    }

    private final Machine machine;

    private MnaRecipeAdapter(Machine machine) throws ClassNotFoundException {
        super("mna", "com.mna.recipes." + machine.recipeClass, machine.mold);
        this.machine = machine;
    }

    public static void register(Consumer<IRecipeAdapter<?>> register) {
        for (Machine machine : Machine.values()) {
            try {
                register.accept(new MnaRecipeAdapter(machine));
            } catch (ClassNotFoundException | LinkageError exception) {
                UselessMod.LOGGER.warn("Mana and Artifice recipe type unavailable: {}", machine.recipeClass, exception);
            }
        }
    }

    @Override
    protected List<AdvancedAlloyFurnaceRecipe> convertMachineRecipe(Recipe<?> source, ResourceLocation id)
            throws ReflectiveOperationException {
        if (call(source, "getFactionRequirement") != null || !((List<?>) call(source, "getByproducts")).isEmpty()) {
            return List.of();
        }
        if (machine == Machine.MANAWEAVING
                && ((boolean) call(source, "isEnchantment") || (boolean) call(source, "getCopyNBT"))) {
            return List.of();
        }
        int tier = Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
        ItemStack result = (ItemStack) call(source, "getResultItem");
        return switch (machine) {
            case ARCANE_FURNACE -> itemRecipe(id, inputs((ResourceLocation) call(source, "getInputItem")),
                    result, tier, number(source, "getBurnTime"));
            case CRUSHING -> itemRecipe(id, inputs((ResourceLocation) call(source, "getInputResource")),
                    result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case MANAWEAVING, ELDRIN_ALTAR -> itemRecipe(id, inputs((ResourceLocation[]) call(source, "getRequiredItems")),
                    result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case RUNE_SCRIBING -> itemRecipe(id, inputs(new ResourceLocation("mna", "rune_pattern")),
                    result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case RUNE_FORGING -> convertRuneForging(source, id, tier, result);
        };
    }

    private List<AdvancedAlloyFurnaceRecipe> itemRecipe(ResourceLocation id, List<CountedIngredient> inputs,
            ItemStack result, int tier, int ticks) {
        return recipe(id, inputs, List.of(), List.of(result), List.of(), tier, ticks, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertRuneForging(Recipe<?> source, ResourceLocation id, int tier,
            ItemStack output) throws ReflectiveOperationException {
        ResourceLocation materialId = (ResourceLocation) call(source, "getMaterial");
        ResourceLocation patternId = (ResourceLocation) call(source, "getPatternResource");
        ItemStack pattern = item(patternId);
        int ticks = Math.multiplyExact(Math.max(1, number(source, "getHits")), 20);
        Class<?> runePatternClass = Class.forName("com.mna.items.runes.RunePattern", false, getClass().getClassLoader());
        if (!runePatternClass.isInstance(pattern.getItem())) {
            return itemRecipe(id, inputs(materialId, patternId), output, tier, ticks);
        }

        List<CountedIngredient> materials = inputs(materialId);
        if (materials.isEmpty()) return List.of();
        List<AdvancedAlloyFurnaceRecipe> variants = new ArrayList<>();
        // The native anvil spends one use per operation and destroys the pattern on the fourth use.
        for (int used = 0; used < RUNE_PATTERN_USES; used++) {
            int remaining = RUNE_PATTERN_USES - used;
            ItemStack wornPattern = pattern.copy();
            if (used > 0) wornPattern.getOrCreateTag().putInt("uses", used);
            var required = List.of(new CountedIngredient(materials.get(0).ingredient(), remaining),
                    exactInput(wornPattern));
            ItemStack result = output.copyWithCount(Math.multiplyExact(output.getCount(), remaining));
            ResourceLocation variant = used == 0 ? id : id.withSuffix("_pattern_uses_" + used);
            variants.addAll(recipe(variant, required, List.of(), List.of(result), List.of(), tier,
                    Math.multiplyExact(ticks, remaining), Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, remaining)));
        }
        return List.copyOf(variants);
    }

    private static List<CountedIngredient> inputs(ResourceLocation... ids) {
        Map<ResourceLocation, Long> counts = new LinkedHashMap<>();
        for (ResourceLocation id : ids) {
            if (id == null) return List.of();
            counts.merge(id, 1L, Long::sum);
        }
        return counts.entrySet().stream().map(entry -> {
            ResourceLocation id = entry.getKey();
            ItemStack item = item(id);
            // MNA checks the item registry first, then interprets the same ID as a tag.
            Ingredient ingredient = item.isEmpty()
                    ? Ingredient.of(TagKey.create(Registries.ITEM, id)) : Ingredient.of(item);
            return new CountedIngredient(ingredient, entry.getValue());
        }).toList();
    }
}
