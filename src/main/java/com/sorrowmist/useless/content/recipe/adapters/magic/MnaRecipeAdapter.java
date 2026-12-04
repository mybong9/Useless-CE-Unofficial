package com.sorrowmist.useless.content.recipe.adapters.magic;

import appeng.api.stacks.AEKey;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.content.recipe.AdapterUtils;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.content.recipe.AlloyFurnaceRecipeManager;
import com.sorrowmist.useless.content.recipe.CountedIngredient;
import com.sorrowmist.useless.content.recipe.ExpectedOutputScaler;
import com.sorrowmist.useless.content.recipe.IRecipeAdapter;
import com.sorrowmist.useless.content.recipe.ItemIngredientAllocator;
import com.sorrowmist.uselesscore.api.recipe.CoreRecipeHolder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MnaRecipeAdapter extends MagicMachineRecipeAdapter {
    private static final int RUNE_PATTERN_USES = 4;
    private static final ResourceLocation ARCANA = new ResourceLocation("mna", "rituals/arcana");
    public static final String TAGGED_SUFFIX = "_converted_tagged";

    private enum Machine {
        ARCANE_FURNACE("arcanefurnace.ArcaneFurnaceRecipe", "runeforge"),
        CRUSHING("crush.CrushingRecipe", "runic_anvil"),
        MANAWEAVING("manaweaving.ManaweavingRecipe", "manaweaving_altar"),
        ELDRIN_ALTAR("eldrin.EldrinAltarRecipe", "eldrin_altar"),
        RUNE_FORGING("runeforging.RuneforgingRecipe", "runic_anvil"),
        RUNE_SCRIBING("runeforging.RunescribingRecipe", "runescribing_table"),
        TRANSMUTATION("manaweaving.TransmutationRecipe", "manaweaver_wand_advanced"),
        RITUAL("rituals.RitualRecipe", "ritual_focus_minor"),
        MANAWEAVE_BOTTLE("manaweaving.ManaweavingPattern", "pedestal"),
        STONECUTTING("net.minecraft.world.item.crafting.StonecutterRecipe", "minecraft:stonecutter");

        private final String recipeClass;
        private final String mold;

        Machine(String recipeClass, String mold) {
            this.recipeClass = recipeClass;
            this.mold = mold;
        }
    }

    private final Machine machine;

    private MnaRecipeAdapter(Machine machine) throws ClassNotFoundException {
        super("mna", machine == Machine.STONECUTTING ? machine.recipeClass : "com.mna.recipes." + machine.recipeClass,
                machine.mold);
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
        if (machine == Machine.STONECUTTING) return convertStonecutting((StonecutterRecipe) source, id);
        int tier = Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
        ItemStack result = (ItemStack) call(source, "getResultItem");
        return switch (machine) {
            case ARCANE_FURNACE -> itemRecipe(id, inputs((ResourceLocation) call(source, "getInputItem")),
                    result, tier, number(source, "getBurnTime"));
            case CRUSHING -> itemRecipe(id, inputs((ResourceLocation) call(source, "getInputResource")),
                    result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case MANAWEAVING -> convertManaweaving(source, id, result, tier, List.of());
            case ELDRIN_ALTAR -> itemRecipeWithByproducts(source, id,
                    inputs((ResourceLocation[]) call(source, "getRequiredItems")), result, tier);
            case RUNE_SCRIBING -> itemRecipe(id, inputs(new ResourceLocation("mna", "rune_pattern")),
                    result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case RUNE_FORGING -> convertRuneForging(source, id, tier, result);
            case TRANSMUTATION -> convertTransmutation(source, id, tier);
            case RITUAL -> convertRitual(source, id, result, tier, List.of());
            case MANAWEAVE_BOTTLE -> convertManaweaveBottle(source, id, tier);
            case STONECUTTING -> throw new IllegalStateException("Stonecutting is handled separately");
        };
    }

    private List<AdvancedAlloyFurnaceRecipe> convertManaweaveBottle(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        ItemStack output = item(new ResourceLocation("mna", "manaweave_bottle"));
        if (output.isEmpty()) return List.of();
        Class<?> bottle = Class.forName("com.mna.items.manaweaving.ItemManaweaveBottle");
        Class<?> pattern = Class.forName("com.mna.api.recipes.IManaweavePattern");
        bottle.getMethod("setPattern", pattern, ItemStack.class).invoke(null, source, output);
        return itemRecipe(id, List.of(exactInput(new ItemStack(Items.GLASS_BOTTLE))),
                output, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
    }

    @Override
    public List<AdvancedAlloyFurnaceRecipe> convertAll(
            CoreRecipeHolder<Recipe<?>> holder, Level level, List<ItemStack> actualInputs) {
        if (actualInputs == null || actualInputs.stream().noneMatch(ItemStack::hasTag)) return convertAll(holder, level);
        var specialized = convertWithContents(holder.value(), actualInputs);
        return specialized.isEmpty() ? convertAll(holder, level) : specialized;
    }

    private List<AdvancedAlloyFurnaceRecipe> convertWithContents(Recipe<?> source, List<ItemStack> actualInputs) {
        if (getMoldItem().isEmpty() || !getRecipeClass().isInstance(source)) return List.of();
        try {
            var id = AdapterUtils.convertedId(source.getId());
            int tier;
            if (machine == Machine.MANAWEAVING && (boolean) call(source, "getCopyNBT")) {
                tier = Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
                return convertManaweaving(source, id, (ItemStack) call(source, "getResultItem"), tier, actualInputs);
            }
            if (machine == Machine.RITUAL && source.getId().equals(ARCANA)) {
                tier = Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
                return convertRitual(source, id, (ItemStack) call(source, "getResultItem"), tier, actualInputs);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            UselessMod.LOGGER.debug("Cannot use tagged inputs for MNA recipe {}", source.getId(), exception);
        }
        return List.of();
    }

    @Override
    public List<CoreRecipeHolder<Recipe<?>>> findMatchingRecipes(Level level, Map<Ingredient, Long> items,
            Map<FluidStack, Long> fluids, Map<AEKey, Long> keys, ItemStack mold, List<ItemStack> actualInputs) {
        var ordinary = super.findMatchingRecipes(level, items, fluids, mold);
        if (level == null || !matchesMold(mold) || actualInputs == null
                || actualInputs.stream().noneMatch(ItemStack::hasTag) || !acceptsTaggedInputs()) {
            return ordinary;
        }
        var matches = new LinkedHashMap<ResourceLocation, CoreRecipeHolder<Recipe<?>>>();
        ordinary.forEach(holder -> matches.put(holder.id(), holder));
        for (Recipe<?> source : level.getRecipeManager().getRecipes()) {
            if (getRecipeClass().isInstance(source) && convertWithContents(source, actualInputs).stream()
                    .anyMatch(recipe -> ItemIngredientAllocator.matches(recipe.inputs(), actualInputs, 1L))) {
                matches.putIfAbsent(source.getId(), new CoreRecipeHolder<>(source.getId(), source));
            }
        }
        return List.copyOf(matches.values());
    }

    public static List<AdvancedAlloyFurnaceRecipe> taggedRecipes(Level level, List<ItemStack> inputs,
            ResourceLocation boundId) {
        List<Recipe<?>> sources;
        if (boundId == null) {
            sources = new ArrayList<>(level.getRecipeManager().getRecipes());
        } else {
            String path = boundId.getPath();
            if (!path.endsWith(TAGGED_SUFFIX) || path.length() == TAGGED_SUFFIX.length()) return List.of();
            var nativeId = boundId.withPath(path.substring(0, path.length() - TAGGED_SUFFIX.length()));
            Recipe<?> source = level.getRecipeManager().byKey(nativeId).orElse(null);
            sources = source == null ? List.of() : List.of(source);
        }
        var recipes = new ArrayList<AdvancedAlloyFurnaceRecipe>();
        for (var adapter : AlloyFurnaceRecipeManager.getInstance().getRegisteredAdapters()) {
            if (!(adapter instanceof MnaRecipeAdapter magic) || !magic.acceptsTaggedInputs()) continue;
            for (var source : sources) {
                if (magic.getRecipeClass().isInstance(source)) recipes.addAll(magic.convertWithContents(source, inputs));
            }
        }
        return List.copyOf(recipes);
    }

    private boolean acceptsTaggedInputs() {
        return machine == Machine.MANAWEAVING || machine == Machine.RITUAL;
    }

    private List<AdvancedAlloyFurnaceRecipe> convertManaweaving(Recipe<?> source, ResourceLocation id,
            ItemStack result, int tier, List<ItemStack> actualInputs) throws ReflectiveOperationException {
        var materials = inputs((ResourceLocation[]) call(source, "getRequiredItems"));
        if (materials.isEmpty() || result.isEmpty()) return List.of();
        if ((boolean) call(source, "getCopyNBT")) {
            result = result.copy();
            if (actualInputs.isEmpty()) {
                // A preview can only promise its output for untagged ingredients.
                materials = materials.stream().map(requirement -> new CountedIngredient(
                        exactUntagged(requirement.ingredient()), requirement.count())).toList();
            } else {
                var allocation = ItemIngredientAllocator.allocate(materials, actualInputs, 1L);
                if (allocation == null) return List.of();
                var concrete = new ArrayList<CountedIngredient>();
                CompoundTag outputData = result.getOrCreateTag();
                for (int slot = 0; slot < actualInputs.size(); slot++) {
                    long count = allocation.consumedFromInput(slot);
                    if (count == 0L) continue;
                    ItemStack stack = actualInputs.get(slot);
                    concrete.add(exactInput(stack.copyWithCount(Math.toIntExact(count))));
                    if (stack.hasTag()) outputData.merge(stack.getTag());
                }
                materials = List.copyOf(concrete);
                id = id.withSuffix("_tagged");
            }
        }
        return itemRecipeWithByproducts(source, id, materials, result, tier);
    }

    private static Ingredient exactUntagged(Ingredient ingredient) {
        Ingredient[] options = Arrays.stream(ingredient.getItems())
                .map(stack -> exactInput(new ItemStack(stack.getItem())).ingredient()).toArray(Ingredient[]::new);
        return options.length == 0 ? Ingredient.EMPTY : CompoundIngredient.of(options);
    }

    private List<AdvancedAlloyFurnaceRecipe> itemRecipeWithByproducts(Recipe<?> source, ResourceLocation id,
            List<CountedIngredient> inputs, ItemStack result, int tier) throws ReflectiveOperationException {
        if (result.isEmpty()) return List.of();
        var byproducts = (List<?>) call(source, "getByproducts");
        if (byproducts.isEmpty()) return itemRecipe(id, inputs, result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
        var weighted = new ArrayList<ExpectedOutputScaler.WeightedItemOutput>();
        weighted.add(new ExpectedOutputScaler.WeightedItemOutput(result, result.getCount(), result.getCount(), 1));
        for (Object byproduct : byproducts) {
            var choices = (List<?>) call(byproduct, "getItems");
            if (choices.isEmpty()) continue;
            double chance = ((Number) call(byproduct, "getChance")).doubleValue() / choices.size();
            int rolls = number(byproduct, "getRolls");
            for (Object choice : choices) {
                ItemStack stack = (ItemStack) choice;
                int count = Math.multiplyExact(rolls, stack.getCount());
                weighted.add(new ExpectedOutputScaler.WeightedItemOutput(stack, count, count, chance));
            }
        }
        var batch = ExpectedOutputScaler.scale(weighted).orElse(null);
        if (batch == null) return List.of();
        var scaled = inputs.stream().map(input -> new CountedIngredient(input.ingredient(),
                Math.multiplyExact(input.count(), batch.operations()))).toList();
        return recipe(id, scaled, List.of(), batch.outputs(), List.of(), tier,
                Math.multiplyExact(AdapterUtils.DEFAULT_PROCESS_TIME, batch.operations()),
                Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, batch.operations()));
    }

    private List<AdvancedAlloyFurnaceRecipe> convertStonecutting(StonecutterRecipe source, ResourceLocation id) {
        String namespace = source.getId().getNamespace();
        if (!namespace.equals("mna") && !namespace.equals("magichem")) return List.of();
        var materials = source.getIngredients().stream().map(ingredient -> new CountedIngredient(ingredient, 1L)).toList();
        return itemRecipe(id, materials, source.getResultItem(net.minecraft.core.RegistryAccess.EMPTY), 0,
                AdapterUtils.DEFAULT_PROCESS_TIME);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertTransmutation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        var target = (ResourceLocation) call(source, "getTargetBlock");
        ItemStack result;
        if ((boolean) call(source, "hasReplaceBlock")) {
            result = item((ResourceLocation) call(source, "getReplaceBlock"));
        } else if ((boolean) call(source, "hasLootTable")) {
            var table = (ResourceLocation) call(source, "getLootTable");
            if (table == null || !table.getNamespace().equals("mna")) return List.of();
            // The two native tables are unconditional: one flint or nine silver ingots.
            result = switch (table.getPath()) {
                case "transmutation/flint" -> item(new ResourceLocation("minecraft", "flint"));
                case "transmutation/transmuted_silver" -> item(new ResourceLocation("mna", "transmuted_silver"))
                        .copyWithCount(9);
                default -> ItemStack.EMPTY;
            };
        } else {
            return List.of();
        }
        ItemStack block = item(target);
        return itemRecipe(id, block.isEmpty() ? List.of() : List.of(exactInput(block)),
                result, tier, AdapterUtils.DEFAULT_PROCESS_TIME);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertRitual(Recipe<?> source, ResourceLocation id,
            ItemStack result, int tier, List<ItemStack> actualInputs) throws ReflectiveOperationException {
        if (result.isEmpty() || result.is(item(new ResourceLocation("mna", "rune_ritual_metal")).getItem())
                || (boolean) call(source, "hasCommand")) return List.of();
        if (result.is(item(new ResourceLocation("mna", "spell")).getItem())) {
            return convertArcana(source, id, result, tier, actualInputs);
        }

        var materials = new ArrayList<CountedIngredient>();
        var products = new ArrayList<ItemStack>();
        products.add(result);
        for (Object[] row : (Object[][]) call(source, "getReagents")) {
            for (Object reagent : row) {
                if (reagent == null || (boolean) call(reagent, "isEmpty")
                        || (boolean) call(reagent, "isOptional")) continue;
                if ((boolean) call(reagent, "isDynamic") || (boolean) call(reagent, "isDynamicSource")) return List.of();
                var ingredientId = (ResourceLocation) call(reagent, "getResourceLocation");
                if ((boolean) call(reagent, "shouldConsumeReagent")) {
                    if (ingredientId == null) return List.of();
                    materials.addAll(inputs(ingredientId));
                } else {
                    ItemStack catalyst = item(ingredientId);
                    if (catalyst.isEmpty()) return List.of();
                    materials.add(exactInput(catalyst));
                    products.add(catalyst);
                }
            }
        }
        if (source.getId().equals(new ResourceLocation("magichem", "rituals/reborn_rose"))) {
            return convertRebornRose(id, materials, products, tier);
        }
        return recipe(id, materials, List.of(), products, List.of(), tier,
                AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertRebornRose(ResourceLocation id, List<CountedIngredient> materials,
            List<ItemStack> products, int tier) {
        ItemStack abjuration = item(new ResourceLocation("magichem", "abjuration_dendritic"));
        if (abjuration.isEmpty()) return List.of();
        var variants = new ArrayList<AdvancedAlloyFurnaceRecipe>();
        for (int used = 0; used < 3; used++) {
            ItemStack before = abjuration.copy();
            if (used > 0) before.getOrCreateTag().putInt("uses", used);
            var required = materials.stream().map(ingredient -> ingredient.ingredient().test(abjuration)
                    ? new CountedIngredient(exactInput(before).ingredient(), ingredient.count()) : ingredient).toList();
            var outputs = new ArrayList<>(products);
            if (used < 2) {
                ItemStack after = abjuration.copy();
                after.getOrCreateTag().putInt("uses", used + 1);
                outputs.add(after);
            }
            variants.addAll(recipe(id.withSuffix("_abjuration_" + used), required, List.of(), outputs, List.of(), tier,
                    AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY));
        }
        return List.copyOf(variants);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertArcana(Recipe<?> source, ResourceLocation id, ItemStack result,
            int tier, List<ItemStack> actualInputs) throws ReflectiveOperationException {
        if (!source.getId().equals(ARCANA) || actualInputs.isEmpty()) return List.of();
        var vellumItem = item(new ResourceLocation("mna", "enchanted_vellum")).getItem();
        var vellum = actualInputs.stream().filter(stack -> stack.is(vellumItem) && stack.hasTag())
                .findFirst().orElse(ItemStack.EMPTY);
        if (vellum.isEmpty()) return List.of();
        Class<?> spellType = Class.forName("com.mna.spells.crafting.SpellRecipe");
        if (!(boolean) spellType.getMethod("isReagentContainer", ItemStack.class).invoke(null, vellum)) return List.of();
        Object spell = spellType.getMethod("fromNBT", CompoundTag.class).invoke(null, vellum.getTag().copy());
        if (spell == null || !(boolean) call(spell, "isValid")) return List.of();

        var reagentIds = new ArrayList<ResourceLocation>();
        addSpellReagents(reagentIds, spellType.getMethod("getShapeReagents", ItemStack.class).invoke(null, vellum));
        addSpellReagents(reagentIds, spellType.getMethod("getComponentReagents", ItemStack.class).invoke(null, vellum));
        var modifiers = spellType.getMethod("getModifierReagents", ItemStack.class, int.class);
        for (int slot = 0; slot < 3; slot++) addSpellReagents(reagentIds, modifiers.invoke(null, vellum, slot));
        var materials = new ArrayList<>(inputs(reagentIds.toArray(ResourceLocation[]::new)));
        materials.add(exactInput(vellum.copyWithCount(1)));
        ItemStack output = result.copy();
        spellType.getMethod("setMysterious", boolean.class).invoke(spell, false);
        spellType.getMethod("writeToNBT", CompoundTag.class).invoke(spell, output.getOrCreateTag());
        return recipe(id.withSuffix("_tagged"), materials, List.of(), List.of(output), List.of(), tier,
                AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private static void addSpellReagents(List<ResourceLocation> target, Object reagents) {
        for (Object reagent : (List<?>) reagents) {
            if (reagent instanceof ResourceLocation id) target.add(id);
        }
    }

    static boolean canCraftSpell(ItemStack output, net.minecraft.world.entity.player.Player player) {
        try {
            Class<?> spellType = Class.forName("com.mna.spells.crafting.SpellRecipe");
            Class<?> contextType = Class.forName("com.mna.api.spells.SpellCraftingContext");
            Class<?> partType = Class.forName("com.mna.api.spells.base.ISpellComponent");
            Object spell = spellType.getMethod("fromNBT", CompoundTag.class).invoke(null, output.getTag());
            if (spell == null || !(boolean) call(spell, "isValid")) return false;
            Object context = contextType.getConstructor(net.minecraft.world.entity.player.Player.class).newInstance(player);
            var isCraftable = partType.getMethod("isCraftable", contextType);
            if (!(boolean) isCraftable.invoke(call(call(spell, "getShape"), "getPart"), context)) return false;
            for (Object modifier : (List<?>) call(spell, "getModifiers")) {
                if (!(boolean) isCraftable.invoke(modifier, context)) return false;
            }
            for (Object component : (List<?>) call(spell, "getComponents")) {
                if (!(boolean) isCraftable.invoke(call(component, "getPart"), context)) return false;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            UselessMod.LOGGER.debug("Unable to validate Mana and Artifice spell requirements", exception);
            return false;
        }
    }

    static boolean isArcana(AdvancedAlloyFurnaceRecipe recipe) {
        return recipe != null && recipe.id().equals(ARCANA.withSuffix(TAGGED_SUFFIX));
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
