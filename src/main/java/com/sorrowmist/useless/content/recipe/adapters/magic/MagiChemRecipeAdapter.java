package com.sorrowmist.useless.content.recipe.adapters.magic;

import com.mojang.datafixers.util.Pair;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.content.recipe.AdapterUtils;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.content.recipe.CountedIngredient;
import com.sorrowmist.useless.content.recipe.ExpectedOutputScaler;
import com.sorrowmist.useless.content.recipe.IRecipeAdapter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class MagiChemRecipeAdapter extends MagicMachineRecipeAdapter {
    private static final String MOD_ID = "magichem";
    private static final ResourceLocation SLURRY = new ResourceLocation(MOD_ID, "academic_slurry");

    private enum Machine {
        DISTILLING("DistillationFabricationRecipe", "distillery"),
        FLUID_DISTILLING("FluidDistillationFabricationRecipe", "distillery"),
        FABRICATING("DistillationFabricationRecipe", "circle_fabrication"),
        FLUID_FABRICATING("FluidDistillationFabricationRecipe", "circle_fabrication"),
        FIXATION("FixationSeparationRecipe", "fusery"),
        SEPARATION("FixationSeparationRecipe", "centrifuge"),
        SUBLIMATION("SublimationRecipe", "alchemical_nexus"),
        SUBLIMATION_RITUAL("SublimationRitualRecipe", "sublimation_primer"),
        FULMINATION("FulminationRecipe", "skywrath_altar"),
        ILLUMINATION("IlluminationRecipe", "astral_observer"),
        VITRIOLATION("VitriolationRecipe", "acid_basin"),
        EXALTATION("ExaltationRecipe", "prime_aggregator");

        private final String recipeClass;
        private final String mold;

        Machine(String recipeClass, String mold) {
            this.recipeClass = recipeClass;
            this.mold = mold;
        }
    }

    private final Machine machine;

    private MagiChemRecipeAdapter(Machine machine) throws ClassNotFoundException {
        super(MOD_ID, "com.aranaira.magichem.recipe." + machine.recipeClass, machine.mold);
        this.machine = machine;
    }

    public static void register(Consumer<IRecipeAdapter<?>> register) {
        for (Machine machine : Machine.values()) {
            try {
                register.accept(new MagiChemRecipeAdapter(machine));
            } catch (ClassNotFoundException | LinkageError exception) {
                UselessMod.LOGGER.warn("MagiChem recipe type unavailable: {}", machine.recipeClass, exception);
            }
        }
    }

    @Override
    protected List<AdvancedAlloyFurnaceRecipe> convertMachineRecipe(Recipe<?> source, ResourceLocation id)
            throws ReflectiveOperationException {
        int tier = Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
        return switch (machine) {
            case DISTILLING, FLUID_DISTILLING -> convertDistillation(source, id, tier);
            case FABRICATING, FLUID_FABRICATING -> convertFabrication(source, id, tier);
            case FIXATION, SEPARATION -> convertFixationSeparation(source, id, tier);
            case SUBLIMATION -> convertSublimation(source, id, tier);
            case SUBLIMATION_RITUAL -> convertSublimationRitual(source, id, tier);
            case FULMINATION -> simple(source, id, "getInput", "getResult", tier, AdapterUtils.DEFAULT_PROCESS_TIME);
            case ILLUMINATION -> simple(source, id, "getInputItem", "getResultItem", tier,
                    Math.multiplyExact(number(source, "getCraftTime"), 1200));
            case VITRIOLATION -> convertVitriolation(source, id, tier);
            case EXALTATION -> convertExaltation(source, id, tier);
        };
    }

    private List<AdvancedAlloyFurnaceRecipe> convertDistillation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        if (hasAdvancementCondition(source)) return List.of();
        double rate = ((Number) call(source, "getOutputRate")).doubleValue();
        if (!(rate > 0 && rate <= 1)) return List.of();
        var weighted = new ArrayList<ExpectedOutputScaler.WeightedItemOutput>();
        for (ItemStack component : stacks(call(source, "getComponentMateria"))) {
            if (component.isEmpty()) return List.of();
            weighted.add(new ExpectedOutputScaler.WeightedItemOutput(
                    looseMateria(component), component.getCount(), component.getCount(), rate));
        }
        var batch = ExpectedOutputScaler.scale(weighted).orElse(null);
        if (batch == null || batch.outputs().isEmpty()) return List.of();

        int runs = batch.operations();
        List<CountedIngredient> items = List.of();
        List<FluidStack> fluids = List.of();
        if (machine == Machine.FLUID_DISTILLING) {
            FluidStack fluid = (FluidStack) call(source, "getAlchemyFluid");
            if (fluid.isEmpty()) return List.of();
            FluidStack scaled = fluid.copy();
            scaled.setAmount(Math.multiplyExact(fluid.getAmount(), runs));
            fluids = List.of(scaled);
        } else {
            ItemStack item = (ItemStack) call(source, "getAlchemyObject");
            if (item.isEmpty()) return List.of();
            // The distillery processes one item per operation, even when fabrication produces several.
            items = List.of(input(item.copyWithCount(runs)));
        }
        return recipe(id.withSuffix("_distilling"), items, fluids, batch.outputs(), List.of(), tier,
                Math.multiplyExact(AdapterUtils.DEFAULT_PROCESS_TIME, runs),
                Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, runs));
    }

    private List<AdvancedAlloyFurnaceRecipe> convertFabrication(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        if ((boolean) call(source, "getIsDistillOnly") || hasAdvancementCondition(source)) return List.of();
        double rate = ((Number) call(source, "getOutputRate")).doubleValue();
        if (!(rate > 0 && rate <= 1)) return List.of();
        List<ItemStack> materia = stacks(call(source, "getComponentMateria"));
        List<ItemStack> outputs = List.of();
        List<FluidStack> fluids = List.of();
        if (machine == Machine.FLUID_FABRICATING) {
            fluids = List.of((FluidStack) call(source, "getAlchemyFluid"));
        } else {
            ItemStack result = (ItemStack) call(source, "getAlchemyObject");
            outputs = List.of(result.copyWithCount(Math.toIntExact(Math.round(result.getCount() / rate))));
        }
        return materiaRecipes(id.withSuffix("_fabricating"), List.of(), materia, List.of(), outputs, fluids, tier,
                AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertFixationSeparation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        ItemStack admixture = (ItemStack) call(source, "getResultAdmixture");
        if (admixture.isEmpty()) return List.of();
        List<ItemStack> components = stacks(call(source, "getComponentMateria"));
        if (machine == Machine.FIXATION) {
            int amount = number(source, "getSlurryCost");
            return materiaRecipes(id.withSuffix("_fixation"), List.of(), components, slurry(amount),
                    List.of(looseMateria(admixture)), List.of(), tier, AdapterUtils.DEFAULT_PROCESS_TIME,
                    AdapterUtils.DEFAULT_ENERGY);
        }
        return materiaRecipes(id.withSuffix("_separation"), List.of(), List.of(admixture.copyWithCount(1)),
                List.of(), components.stream().map(MagiChemRecipeAdapter::looseMateria).toList(), List.of(), tier,
                AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertSublimation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        if (hasAdvancementCondition(source) || call(source, "getGrantedAdvancement") != null
                || copiesInputNbt(source)) {
            return List.of();
        }
        var inputs = new ArrayList<CountedIngredient>();
        var materia = new ArrayList<ItemStack>();
        var stages = (List<?>) source.getClass().getMethod("getStages", boolean.class).invoke(source, false);
        for (Object stage : stages) {
            var stageClass = stage.getClass();
            if (stageClass.getField("experience").getInt(stage) != 0) return List.of();
            for (ItemStack stack : stacks(stageClass.getField("componentItems").get(stage))) {
                if (!stack.isEmpty()) inputs.add(input(stack));
            }
            for (ItemStack stack : stacks(stageClass.getField("componentMateria").get(stage))) {
                if (!stack.isEmpty()) materia.add(stack);
            }
        }
        int stagesUsed = Math.max(1, stages.size());
        return materiaRecipes(id, inputs, materia, List.of(), List.of((ItemStack) call(source, "getAlchemyObject")),
                List.of(), tier, Math.multiplyExact(AdapterUtils.DEFAULT_PROCESS_TIME, stagesUsed),
                Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, stagesUsed));
    }

    private List<AdvancedAlloyFurnaceRecipe> convertSublimationRitual(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        var pair = (Pair<?, ?>) call(source, "getComponentMateria");
        var materia = List.of((ItemStack) pair.getFirst(), (ItemStack) pair.getSecond());
        var inputs = stacks(call(source, "getIngredientItemStacks")).stream()
                .filter(stack -> !stack.isEmpty()).map(MagiChemRecipeAdapter::input).toList();
        return materiaRecipes(id, inputs, materia, List.of(), List.of((ItemStack) call(source, "getAlchemyObject")),
                List.of(), tier, AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertVitriolation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        if (copiesInputNbt(source)) return List.of();
        List<CountedIngredient> inputs = List.of(input((ItemStack) call(source, "getInputItem")));
        // A fluid-only recipe can expose a bucket icon through getResultItem() for the codex.
        List<ItemStack> outputs = (boolean) call(source, "hasResultItem")
                ? List.of((ItemStack) call(source, "getResultItem")) : List.of();
        List<FluidStack> fluids = (boolean) call(source, "hasResultFluid")
                ? List.of((FluidStack) call(source, "getResultFluid")) : List.of();
        int ticks = number(source, "getCraftTicks");
        if ((boolean) call(source, "hasInputFluidOverride")) {
            Fluid fluid = (Fluid) call(source, "getInputFluidOverride");
            int amount = number(source, "getBaseFluidConsumed");
            return recipe(id, inputs, List.of(new FluidStack(fluid, amount)), outputs, fluids, tier, ticks,
                    AdapterUtils.DEFAULT_ENERGY);
        }

        List<AdvancedAlloyFurnaceRecipe> converted = new ArrayList<>();
        int minimum = number(source, "getMinimumAcidStrength");
        var acidStrength = source.getClass().getMethod("getFluidAcidStrength", Fluid.class);
        var acidCost = source.getClass().getMethod("getFluidConsumed", int.class);
        // Stronger acids can be non-consumable. The furnace has no reusable fluid slot.
        for (Fluid fluid : ForgeRegistries.FLUIDS.getValues()) {
            if (!fluid.defaultFluidState().isSource()) continue;
            int strength = (int) acidStrength.invoke(null, fluid);
            if (strength < minimum || strength > minimum + 1) continue;
            int amount = (int) acidCost.invoke(source, strength);
            if (amount <= 0) continue;
            ResourceLocation fluidId = BuiltInRegistries.FLUID.getKey(fluid);
            ResourceLocation variant = id.withSuffix("/acid/" + fluidId.getNamespace() + "/" + fluidId.getPath());
            converted.addAll(recipe(variant, inputs, List.of(new FluidStack(fluid, amount)),
                    outputs, fluids, tier, ticks, AdapterUtils.DEFAULT_ENERGY));
        }
        return List.copyOf(converted);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertExaltation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        if (copiesInputNbt(source)) return List.of();
        ItemStack ingredient = ((ItemStack) call(source, "getInputItemAsStack"))
                .copyWithCount(number(source, "getItemsRequired"));
        ItemStack materia = ((ItemStack) call(source, "getMateriaTypeAsStack"))
                .copyWithCount(number(source, "getMateriaRequired"));
        return materiaRecipes(id, List.of(input(ingredient)), List.of(materia),
                slurry(number(source, "getSlurryRequired")), List.of((ItemStack) call(source, "getResult")), List.of(),
                tier, AdapterUtils.DEFAULT_PROCESS_TIME,
                Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, Math.max(1, number(source, "getEldrinRequired"))));
    }

    private List<AdvancedAlloyFurnaceRecipe> simple(Recipe<?> source, ResourceLocation id, String inputMethod,
            String outputMethod, int tier, int ticks) throws ReflectiveOperationException {
        if (copiesInputNbt(source)) return List.of();
        return recipe(id, List.of(input((ItemStack) call(source, inputMethod))), List.of(),
                List.of((ItemStack) call(source, outputMethod)), List.of(), tier, ticks, AdapterUtils.DEFAULT_ENERGY);
    }

    private List<AdvancedAlloyFurnaceRecipe> materiaRecipes(ResourceLocation id, List<CountedIngredient> otherInputs,
            List<ItemStack> materia, List<FluidStack> fluidInputs, List<ItemStack> outputs, List<FluidStack> fluidOutputs,
            int tier, int ticks, long energy) {
        if (materia.stream().anyMatch(ItemStack::isEmpty)) return List.of();
        var looseInputs = new ArrayList<>(otherInputs);
        materia.forEach(stack -> looseInputs.add(exactInput(looseMateria(stack))));
        var converted = new ArrayList<>(recipe(id, looseInputs, fluidInputs, outputs, fluidOutputs, tier, ticks, energy));
        if (materia.isEmpty()) return List.copyOf(converted);

        var bottledInputs = new ArrayList<>(otherInputs);
        var bottledOutputs = new ArrayList<>(outputs);
        int bottles = 0;
        for (ItemStack stack : materia) {
            ItemStack bottled = stack.copy();
            if (bottled.hasTag()) {
                bottled.getTag().remove("CustomModelData");
                if (bottled.getTag().isEmpty()) bottled.setTag(null);
            }
            bottledInputs.add(exactInput(bottled));
            bottles = Math.addExact(bottles, bottled.getCount());
        }
        bottledOutputs.add(new ItemStack(Items.GLASS_BOTTLE, bottles));
        converted.addAll(recipe(id.withSuffix("_bottled"), bottledInputs, fluidInputs, bottledOutputs, fluidOutputs,
                tier, ticks, energy));
        return List.copyOf(converted);
    }

    private static boolean hasAdvancementCondition(Recipe<?> recipe) throws ReflectiveOperationException {
        return (boolean) call(recipe, "isAdvancementRequired") || (boolean) call(recipe, "isForbiddenByAdvancement");
    }

    private static boolean copiesInputNbt(Recipe<?> recipe) throws ReflectiveOperationException {
        try {
            return call(recipe, "getNbtSource") != null;
        } catch (NoSuchMethodException ignored) {
            // MagiChem 0.5.2 predates recipe-specific NBT copy sources.
            return false;
        }
    }

    private static CountedIngredient input(ItemStack stack) {
        return stack.hasTag() ? exactInput(stack) : new CountedIngredient(Ingredient.of(stack), stack.getCount());
    }

    private static ItemStack looseMateria(ItemStack stack) {
        ItemStack result = stack.copy();
        if (!result.isEmpty()) result.getOrCreateTag().putInt("CustomModelData", 1);
        return result;
    }

    private static List<FluidStack> slurry(int amount) {
        return amount <= 0 ? List.of() : List.of(new FluidStack(BuiltInRegistries.FLUID.get(SLURRY), amount));
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> stacks(Object value) {
        return (List<ItemStack>) value;
    }
}
