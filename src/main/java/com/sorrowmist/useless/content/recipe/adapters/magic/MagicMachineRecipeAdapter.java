package com.sorrowmist.useless.content.recipe.adapters.magic;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.content.recipe.AdapterUtils;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.content.recipe.CountedIngredient;
import com.sorrowmist.useless.content.recipe.FluidIngredientAllocator;
import com.sorrowmist.useless.content.recipe.IRecipeAdapter;
import com.sorrowmist.useless.content.recipe.LongSizedFluidIngredient;
import com.sorrowmist.uselesscore.api.enums.AlloyFurnaceMode;
import com.sorrowmist.uselesscore.api.recipe.CoreRecipeHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared catalog and machine lookup for the optional magic recipe integrations. */
abstract class MagicMachineRecipeAdapter implements IRecipeAdapter<Recipe<?>> {
    private final String modId;
    private final ResourceLocation moldId;
    private final Class<Recipe<?>> recipeClass;

    @SuppressWarnings("unchecked")
    MagicMachineRecipeAdapter(String modId, String className, String mold) throws ClassNotFoundException {
        this.modId = modId;
        this.moldId = mold == null ? null : mold.indexOf(':') >= 0
                ? new ResourceLocation(mold) : new ResourceLocation(modId, mold);
        this.recipeClass = (Class<Recipe<?>>) Class.forName(
                className, false, MagicMachineRecipeAdapter.class.getClassLoader());
    }

    @Override
    public final String sourceId() {
        return modId;
    }

    @Override
    public final Class<Recipe<?>> getRecipeClass() {
        return recipeClass;
    }

    @Override
    public final ItemStack getMoldItem() {
        return item(moldId);
    }

    @Override
    public final List<AdvancedAlloyFurnaceRecipe> convertAll(CoreRecipeHolder<Recipe<?>> holder, Level level) {
        if (holder == null || !recipeClass.isInstance(holder.value())
                || moldId != null && getMoldItem().isEmpty()) {
            return List.of();
        }
        try {
            return convertMachineRecipe(holder.value(), AdapterUtils.convertedId(holder.id()));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            UselessMod.LOGGER.debug("Cannot convert {} recipe {}", modId, holder.id(), exception);
            return List.of();
        }
    }

    protected abstract List<AdvancedAlloyFurnaceRecipe> convertMachineRecipe(Recipe<?> source, ResourceLocation id)
            throws ReflectiveOperationException;

    @Override
    public final List<CoreRecipeHolder<Recipe<?>>> findMatchingRecipes(Level level, Map<Ingredient, Long> items,
            Map<FluidStack, Long> fluids, ItemStack mold) {
        if (level == null || !matchesMold(mold) || items.isEmpty() && fluids.isEmpty()) {
            return List.of();
        }
        List<CoreRecipeHolder<Recipe<?>>> matches = new ArrayList<>();
        for (Recipe<?> source : level.getRecipeManager().getRecipes()) {
            if (!recipeClass.isInstance(source)) continue;
            var holder = new CoreRecipeHolder<Recipe<?>>(source.getId(), source);
            for (var converted : convertAll(holder, level)) {
                Map<Ingredient, Long> required = new LinkedHashMap<>();
                for (CountedIngredient input : converted.inputs()) {
                    AdapterUtils.mergeIngredient(required, input.ingredient(), input.count());
                }
                if (AdapterUtils.matchesMold(converted.mold(), mold) && AdapterUtils.matchesRequired(items, required)
                        && FluidIngredientAllocator.matchesLong(converted.inputFluids(), fluids, 1L)) {
                    matches.add(holder);
                    break;
                }
            }
        }
        return matches;
    }

    protected final List<AdvancedAlloyFurnaceRecipe> recipe(ResourceLocation id, List<CountedIngredient> inputs,
            List<FluidStack> fluidInputs, List<ItemStack> outputs, List<FluidStack> fluidOutputs,
            int tier, int ticks, long energy) {
        return recipe(id, getMoldItem(), inputs, fluidInputs, outputs, fluidOutputs, tier, ticks, energy);
    }

    protected final List<AdvancedAlloyFurnaceRecipe> recipe(ResourceLocation id, ItemStack mold,
            List<CountedIngredient> inputs, List<FluidStack> fluidInputs, List<ItemStack> outputs,
            List<FluidStack> fluidOutputs, int tier, int ticks, long energy) {
        if (mold.isEmpty() || inputs.isEmpty() && fluidInputs.isEmpty() || outputs.isEmpty() && fluidOutputs.isEmpty()
                || inputs.stream().anyMatch(input -> input.ingredient().isEmpty() || input.count() <= 0)
                || fluidInputs.stream().anyMatch(FluidStack::isEmpty)
                || outputs.stream().anyMatch(ItemStack::isEmpty)
                || fluidOutputs.stream().anyMatch(FluidStack::isEmpty)) {
            return List.of();
        }
        return List.of(new AdvancedAlloyFurnaceRecipe(id, List.copyOf(inputs),
                fluidInputs.stream().map(LongSizedFluidIngredient::from).toList(), List.of(),
                outputs.stream().map(ItemStack::copy).toList(), fluidOutputs.stream().map(FluidStack::copy).toList(),
                List.of(), energy, Math.max(1, ticks), Ingredient.EMPTY, 0,
                List.of(AdapterUtils.toMoldIngredient(mold)), AlloyFurnaceMode.NORMAL, tier));
    }

    protected static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    protected static int number(Object target, String method) throws ReflectiveOperationException {
        return ((Number) call(target, method)).intValue();
    }

    protected static ItemStack item(ResourceLocation id) {
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    protected static CountedIngredient exactInput(ItemStack stack) {
        return new CountedIngredient(stack.isEmpty() ? Ingredient.EMPTY : StrictNBTIngredient.of(stack.copyWithCount(1)),
                stack.getCount());
    }
}
