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
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
        EXALTATION("ExaltationRecipe", "prime_aggregator"),
        CAULDRON_COLORATION("ColorationRecipe", "coloring_cauldron"),
        VARIEGATOR_COLORATION("ColorationRecipe", "variegator"),
        CONJURATION("ConjurationRecipe", null),
        ANOINTING("AnointingRecipe", "gnostic_orb"),
        EROSION("ProphecyErosionRecipe", "gnostic_orb"),
        CONSTRUCT_STUDY("ConstructStudyMaterialRecipe", "mna:study_desk");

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
        int tier = machine == Machine.EROSION ? 0
                : Math.max(0, Math.min(number(source, "getTier"), AdvancedAlloyFurnaceRecipe.MAX_TIER));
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
            case CAULDRON_COLORATION, VARIEGATOR_COLORATION -> convertColoration(source, id, tier);
            case CONJURATION -> convertConjuration(source, id, tier);
            case ANOINTING -> convertAnointing(source, id, tier);
            case EROSION -> convertErosion(source, id);
            case CONSTRUCT_STUDY -> convertConstructStudy(source, id, tier);
        };
    }

    private List<AdvancedAlloyFurnaceRecipe> convertDistillation(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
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
        if ((boolean) call(source, "getIsDistillOnly")) return List.of();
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
        if (copiesInputNbt(source)) return List.of();
        var inputs = new ArrayList<CountedIngredient>();
        var materia = new ArrayList<ItemStack>();
        int experience = 0;
        var stages = (List<?>) source.getClass().getMethod("getStages", boolean.class).invoke(source, false);
        for (Object stage : stages) {
            var stageClass = stage.getClass();
            experience = Math.addExact(experience, stageClass.getField("experience").getInt(stage));
            for (ItemStack stack : stacks(stageClass.getField("componentItems").get(stage))) {
                if (!stack.isEmpty()) inputs.add(input(stack));
            }
            for (ItemStack stack : stacks(stageClass.getField("componentMateria").get(stage))) {
                if (!stack.isEmpty()) materia.add(stack);
            }
        }
        int stagesUsed = Math.max(1, stages.size());
        return materiaRecipes(id, inputs, materia, sublimationSlurry(experience),
                List.of((ItemStack) call(source, "getAlchemyObject")),
                List.of(), tier, Math.multiplyExact(AdapterUtils.DEFAULT_PROCESS_TIME, stagesUsed),
                Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, stagesUsed));
    }

    private static List<FluidStack> sublimationSlurry(int experience) throws ReflectiveOperationException {
        if (experience == 0) return List.of();
        int millibucketsPerPoint = serverSetting("fluidPerXPPoint");
        if (experience < 0 || millibucketsPerPoint <= 0) {
            throw new IllegalArgumentException("Invalid MagiChem sublimation experience cost");
        }
        return slurry(Math.multiplyExact(experience, millibucketsPerPoint));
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

    private List<AdvancedAlloyFurnaceRecipe> convertColoration(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        boolean variegator = machine == Machine.VARIEGATOR_COLORATION;
        if (!(boolean) call(source, variegator ? "isValidOnVariegator" : "isValidOnCauldron")) return List.of();

        @SuppressWarnings("unchecked")
        var colors = (Map<DyeColor, ItemStack>) source.getClass().getMethod("getResultsAsMap", boolean.class)
                .invoke(source, true);
        var colorless = (ItemStack) call(source, "getColorlessDefault");
        List<ItemStack> alternatives = new ArrayList<>();
        if (!colorless.isEmpty()) alternatives.add(colorless);
        for (DyeColor color : DyeColor.values()) {
            ItemStack option = colors.get(color);
            if (option != null && !option.isEmpty()) alternatives.add(option);
        }

        int charge = number(source, "getChargeUsage");
        if (charge <= 0) return List.of();
        int dyePerItem = serverSetting("variegatorDyePerItem");
        int colorPerItem = serverSetting("variegatorAdmixturePerItem");
        int dyePeriod = dyePerItem / (int) AdapterUtils.gcd(dyePerItem, charge);
        int colorPeriod = colorPerItem / (int) AdapterUtils.gcd(colorPerItem, charge);
        int operations = variegator ? commonMultiple(dyePeriod, colorPeriod)
                : serverSetting("coloringCauldronPositiveCharges");
        int charges = Math.multiplyExact(operations, charge);
        int dyes = variegator ? charges / dyePerItem : 1;
        int ticks = variegator ? Math.multiplyExact(serverSetting("variegatorOperationTimeSlow"), charge)
                : serverSetting("coloringCauldronBaseOperationTime");
        var variants = new ArrayList<AdvancedAlloyFurnaceRecipe>();
        for (DyeColor color : DyeColor.values()) {
            ItemStack result = colors.get(color);
            if (result == null || result.isEmpty()) continue;
            var alts = alternatives.stream().filter(stack -> !stack.isEmpty())
                    .filter(stack -> !ItemStack.isSameItemSameTags(stack, result))
                    .map(stack -> input(stack.copyWithCount(1)).ingredient()).toArray(Ingredient[]::new);
            if (alts.length == 0) continue;
            var inputs = List.of(new CountedIngredient(CompoundIngredient.of(alts), operations),
                    input(new ItemStack(DyeItem.byColor(color), dyes)));
            var materia = variegator
                    ? List.of(magiaItem("admixture_color").copyWithCount(charges / colorPerItem))
                    : List.<ItemStack>of();
            var outputs = List.of(result.copyWithCount(Math.multiplyExact(operations, result.getCount())));
            var variant = id.withSuffix((variegator ? "_variegator_" : "_cauldron_") + color.getName());
            variants.addAll(materiaRecipes(variant, inputs, materia, List.of(), outputs, List.of(), tier,
                    Math.multiplyExact(ticks, operations), batchEnergy(operations)));
        }
        return List.copyOf(variants);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertConjuration(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        ItemStack catalyst = new ItemStack((Item) call(source, "getCatalyst"));
        ItemStack conjurer = magiaItem("conjurer");
        if (catalyst.isEmpty() || conjurer.isEmpty()) return List.of();
        var variants = new ArrayList<AdvancedAlloyFurnaceRecipe>();
        var passive = (Pair<?, ?>) source.getClass().getMethod("getPassiveData", boolean.class).invoke(source, true);
        var inputs = List.of(exactInput(conjurer));
        variants.addAll(recipe(id.withSuffix("_passive"), catalyst, inputs, List.of(),
                List.of((ItemStack) passive.getFirst(), conjurer), List.of(), tier,
                (int) passive.getSecond(), AdapterUtils.DEFAULT_ENERGY));

        var supplied = source.getClass().getMethod("getSuppliedData", boolean.class).invoke(source, true);
        int cost = number(supplied, "getThird");
        int points = serverSetting("conjurerPointsPerDram");
        if (cost <= 0 || points <= 0) return List.copyOf(variants);
        int divisor = (int) AdapterUtils.gcd(cost, points);
        int operations = points / divisor;
        var materia = new ItemStack((Item) call(source, "getMateria"), cost / divisor);
        var suppliedOutput = (ItemStack) call(supplied, "getFirst");
        var outputs = List.of(suppliedOutput.copyWithCount(Math.multiplyExact(suppliedOutput.getCount(), operations)),
                conjurer);
        variants.addAll(materiaRecipes(id.withSuffix("_supplied"), catalyst, inputs, List.of(materia), List.of(),
                outputs, List.of(), tier, Math.multiplyExact(number(supplied, "getSecond"), operations),
                batchEnergy(operations)));
        return List.copyOf(variants);
    }

    private List<AdvancedAlloyFurnaceRecipe> convertAnointing(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        ItemStack target = new ItemStack((Block) call(source, "getTarget"));
        ItemStack result = new ItemStack((Block) call(source, "getResult"));
        if (target.isEmpty() || result.isEmpty()) return List.of();
        double chance = ((Number) call(source, "getChance")).doubleValue() / 100.0;
        if (!(chance > 0 && chance <= 1)) return List.of();
        var batch = ExpectedOutputScaler.scale(List.of(
                new ExpectedOutputScaler.WeightedItemOutput(result, 1, 1, chance)))
                .orElse(null);
        if (batch == null || batch.outputs().isEmpty()) return List.of();
        int operations = batch.operations();
        int failures = operations - batch.outputs().get(0).getCount();
        var outputs = new ArrayList<>(batch.outputs());
        if (failures > 0) outputs.add(target.copyWithCount(failures));
        return materiaRecipes(id, List.of(input(target.copyWithCount(operations))),
                List.of(new ItemStack((Item) call(source, "getMateria"), operations)), List.of(), outputs,
                List.of(), tier, Math.multiplyExact(AdapterUtils.DEFAULT_PROCESS_TIME, operations),
                batchEnergy(operations));
    }

    private List<AdvancedAlloyFurnaceRecipe> convertErosion(Recipe<?> source, ResourceLocation id)
            throws ReflectiveOperationException {
        ItemStack target = new ItemStack((Block) call(source, "getTarget"));
        var choices = (List<?>) call(source, "getResultOptions");
        if (target.isEmpty() || choices.isEmpty()) return List.of();
        // An Erosion prophecy charges for three minutes and can transform up to 120 blocks.
        int operations = commonMultiple(120, choices.size());
        int invocations = operations / 120;
        var outputs = choices.stream().map(Block.class::cast)
                .map(block -> new ItemStack(block, operations / choices.size())).toList();
        return materiaRecipes(id, List.of(input(target.copyWithCount(operations))),
                List.of(magiaItem("admixture_erosion").copyWithCount(50 * invocations)), List.of(), outputs,
                List.of(), 0, Math.multiplyExact(3600, invocations), batchEnergy(operations));
    }

    private List<AdvancedAlloyFurnaceRecipe> convertConstructStudy(Recipe<?> source, ResourceLocation id, int tier)
            throws ReflectiveOperationException {
        ItemStack research = new ItemStack((Item) call(source, "getItem"));
        if (research.isEmpty()) return List.of();
        List<ItemStack> returned = List.of();
        if (!(boolean) call(source, "isConsumed")) {
            ItemStack studied = research.copy();
            studied.getOrCreateTag().putBoolean("alreadyStudied", true);
            returned = List.of(studied);
        }
        // The construct drops ordinary XP orbs, which MagiChem can collect into Academic Slurry.
        return recipe(id, List.of(exactInput(research)), List.of(), returned,
                sublimationSlurry(number(source, "getExperience")), tier,
                AdapterUtils.DEFAULT_PROCESS_TIME, AdapterUtils.DEFAULT_ENERGY);
    }

    private static int commonMultiple(int a, int b) {
        return Math.multiplyExact(a / (int) AdapterUtils.gcd(a, b), b);
    }

    private static long batchEnergy(int operations) {
        return Math.multiplyExact((long) AdapterUtils.DEFAULT_ENERGY, operations);
    }

    private static int serverSetting(String name) throws ReflectiveOperationException {
        return Class.forName("com.aranaira.magichem.config.ServerConfig").getField(name).getInt(null);
    }

    private static ItemStack magiaItem(String path) {
        return item(new ResourceLocation(MOD_ID, path));
    }

    private List<AdvancedAlloyFurnaceRecipe> materiaRecipes(ResourceLocation id, List<CountedIngredient> otherInputs,
            List<ItemStack> materia, List<FluidStack> fluidInputs, List<ItemStack> outputs, List<FluidStack> fluidOutputs,
            int tier, int ticks, long energy) {
        return materiaRecipes(id, getMoldItem(), otherInputs, materia, fluidInputs, outputs, fluidOutputs,
                tier, ticks, energy);
    }

    private List<AdvancedAlloyFurnaceRecipe> materiaRecipes(ResourceLocation id, ItemStack mold,
            List<CountedIngredient> otherInputs, List<ItemStack> materia, List<FluidStack> fluidInputs,
            List<ItemStack> outputs, List<FluidStack> fluidOutputs, int tier, int ticks, long energy) {
        if (materia.stream().anyMatch(ItemStack::isEmpty)) return List.of();
        var looseInputs = new ArrayList<>(otherInputs);
        materia.forEach(stack -> looseInputs.add(exactInput(looseMateria(stack))));
        var converted = new ArrayList<>(recipe(id, mold, looseInputs, fluidInputs, outputs, fluidOutputs,
                tier, ticks, energy));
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
        converted.addAll(recipe(id.withSuffix("_bottled"), mold, bottledInputs, fluidInputs, bottledOutputs,
                fluidOutputs, tier, ticks, energy));
        return List.copyOf(converted);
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
