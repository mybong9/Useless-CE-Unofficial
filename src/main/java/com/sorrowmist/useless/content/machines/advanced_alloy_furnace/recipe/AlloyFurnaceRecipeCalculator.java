package com.sorrowmist.useless.content.machines.advanced_alloy_furnace.recipe;

import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.catalyst.CatalystEffectResolver;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.catalyst.ResolvedCatalystEffect;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.io.FurnaceInputPort;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.chemical.ChemicalKeyProvider;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.chemical.ChemicalStackView;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.chemical.ChemicalKeyProviders;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.chemical.FurnaceChemicalStorage;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.parallel.AlloyFurnaceParallelCalculator;
import com.sorrowmist.useless.content.recipe.AdvancedAlloyFurnaceRecipe;
import com.sorrowmist.useless.content.recipe.AdapterUtils;
import com.sorrowmist.useless.content.recipe.AlloyFurnaceRecipeManager;
import com.sorrowmist.useless.core.config.AlloyFurnaceTierRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.CATALYST_SLOT;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.FLUID_TANK_COUNT;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.INPUT_SLOTS_COUNT;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.INPUT_SLOTS_START;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.MOLD_SLOT;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.OUTPUT_SLOTS_COUNT;
import static com.sorrowmist.useless.content.machines.advanced_alloy_furnace.layout.AdvancedAlloyFurnaceLayout.OUTPUT_SLOTS_START;

/**
 * 高级合金炉配方匹配与并行数计算器。
 * <p>
 * 承担纯粹的只读计算职责：配方匹配、可处理性校验、并行数计算。
 * 不持有任何机器运行状态（进度、缓存等），这些仍由方块实体管理。
 */
public final class AlloyFurnaceRecipeCalculator {

    private final ItemStackHandler itemHandler;
    private final FluidTank[] inputFluidTanks;
    private final FluidTank[] outputFluidTanks;
    private final FurnaceChemicalStorage inputChemicalStorage;
    private final FurnaceChemicalStorage outputChemicalStorage;
    private final ChemicalKeyProvider chemicalKeyProvider;
    public AlloyFurnaceRecipeCalculator(ItemStackHandler itemHandler, FluidTank[] inputFluidTanks,
                                        FluidTank[] outputFluidTanks) {
        this(itemHandler, inputFluidTanks, outputFluidTanks,
                FurnaceChemicalStorage.DISABLED, FurnaceChemicalStorage.DISABLED,
                ChemicalKeyProvider.NONE);
    }

    public AlloyFurnaceRecipeCalculator(ItemStackHandler itemHandler, FluidTank[] inputFluidTanks,
                                        FluidTank[] outputFluidTanks,
                                        FurnaceChemicalStorage inputChemicalStorage,
                                        FurnaceChemicalStorage outputChemicalStorage,
                                        ChemicalKeyProvider chemicalKeyProvider) {
        this.itemHandler = itemHandler;
        this.inputFluidTanks = inputFluidTanks;
        this.outputFluidTanks = outputFluidTanks;
        this.inputChemicalStorage = inputChemicalStorage == null ? FurnaceChemicalStorage.DISABLED : inputChemicalStorage;
        this.outputChemicalStorage = outputChemicalStorage == null ? FurnaceChemicalStorage.DISABLED : outputChemicalStorage;
        this.chemicalKeyProvider = chemicalKeyProvider == null ? ChemicalKeyProvider.NONE : chemicalKeyProvider;
    }

    /**
     * 查找匹配的配方（统一匹配，支持物品+流体+模具优先级）。
     * <p>
     * 每次都通过统一管理器取得当前最具体配方；管理器的不可变输入键负责缓存，
     * 避免复用旧配方导致后来变得可用的更具体配方长期饥饿。
     *
     * @param level 世界
     * @return 匹配的配方，如果没有则返回空
     */
    public Optional<AdvancedAlloyFurnaceRecipe> findMatchingRecipe(@Nullable Level level) {
        return findMatchingRecipe(level, AlloyFurnaceTierRules.NO_MACHINE_TIER);
    }

    public Optional<AdvancedAlloyFurnaceRecipe> findMatchingRecipe(
            @Nullable Level level, int machineTier) {
        if (level == null) return Optional.empty();

        // 构建输入列表（用于 AlloyFurnaceRecipeManager 查找）
        List<ItemStack> currentInputs = new ArrayList<>();
        for (int i = INPUT_SLOTS_START; i < INPUT_SLOTS_START + INPUT_SLOTS_COUNT; i++) {
            ItemStack stack = this.itemHandler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                currentInputs.add(stack);
            }
        }

        List<FluidStack> currentFluids = new ArrayList<>();
        for (int i = 0; i < FLUID_TANK_COUNT; i++) {
            FluidStack fluid = this.inputFluidTanks[i].getFluid();
            if (!fluid.isEmpty()) {
                currentFluids.add(fluid.copy());
            }
        }

        List<appeng.api.stacks.GenericStack> currentChemicals = new ArrayList<>();
        ChemicalKeyProvider provider = currentChemicalKeyProvider();
        for (int i = 0; i < this.inputChemicalStorage.size(); i++) {
            var generic = provider.toGenericStack(this.inputChemicalStorage.getStackInSlot(i));
            if (generic != null && generic.amount() > 0L) currentChemicals.add(generic);
        }

        if (currentInputs.isEmpty() && currentFluids.isEmpty() && currentChemicals.isEmpty()) return Optional.empty();

        ItemStack moldStack = this.itemHandler.getStackInSlot(MOLD_SLOT);

        AdvancedAlloyFurnaceRecipe bestRecipe = AlloyFurnaceRecipeManager.getInstance().findRecipe(
                level, currentInputs, currentFluids, currentChemicals, moldStack, machineTier
        );

        if (bestRecipe != null && canProcessRecipe(bestRecipe, machineTier)) {
            return Optional.of(bestRecipe);
        }

        return Optional.empty();
    }

    /**
     * 检查配方是否可处理（直接遍历slot，不构建中间列表）。
     * <p>
     * 模具检查提前，便于快速失败。
     */
    public boolean canProcessRecipe(AdvancedAlloyFurnaceRecipe recipe) {
        return this.canProcessRecipe(recipe, AlloyFurnaceTierRules.NO_MACHINE_TIER);
    }

    public boolean canProcessRecipe(AdvancedAlloyFurnaceRecipe recipe, int machineTier) {
        return this.canConsumeRecipeInputs(recipe, 1, machineTier);
    }

    /**
     * 检查是否有足够的输入材料支持指定的并行数。
     *
     * @param recipe   配方
     * @param parallel 并行数
     * @return 如果有足够的材料返回true
     */
    public boolean canConsumeRecipeInputs(AdvancedAlloyFurnaceRecipe recipe, int parallel) {
        return canConsumeRecipeInputs(recipe, parallel, AlloyFurnaceTierRules.NO_MACHINE_TIER);
    }

    public boolean canConsumeRecipeInputs(
            AdvancedAlloyFurnaceRecipe recipe, int parallel, int machineTier) {
        if (recipe == null || parallel <= 0) return false;
        // Addons may mark fluid outputs that require the multiblock furnace.
        // Keep this gate in input validation so both manual and AE execution respect it.
        var multiblockOnly = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.FLUID,
                new net.minecraft.resources.ResourceLocation("useless_mod", "multiblock_only_recipe_outputs"));
        if (recipe.outputFluids().stream().anyMatch(fluid -> fluid.getFluid().is(multiblockOnly))) return false;
        if (!AlloyFurnaceTierRules.allows(recipe.id(), recipe.tier(), machineTier)) return false;
        if (recipe.molds().size() > 1) return false;
        if (!recipe.mold().isEmpty()) {
            ItemStack moldStack = this.itemHandler.getStackInSlot(MOLD_SLOT);
            if (!AdapterUtils.matchesMold(recipe.mold(), moldStack)) return false;
        }
        return FurnaceInputPort.canConsumeRecipeInputs(
                recipe, parallel, this.itemHandler, INPUT_SLOTS_START, INPUT_SLOTS_COUNT,
                this.inputFluidTanks, FLUID_TANK_COUNT,
                this.inputChemicalStorage, currentChemicalKeyProvider());
    }

    /**
     * 检查是否有足够的输入材料支持至少一次配方
     * （用于开始新配方前的检查）。
     */
    public boolean canConsumeRecipeInputs(AdvancedAlloyFurnaceRecipe recipe) {
        return canConsumeRecipeInputs(recipe, 1, AlloyFurnaceTierRules.NO_MACHINE_TIER);
    }

    /**
     * 计算实际可用的并行数。
     * 按照以下顺序计算，避免数据溢出：
     * 1. 通过配方及能量上限，计算当前配方理论允许的最大并行
     * 2. 通过催化剂获取当前催化剂允许的并行量
     * 3. 通过输入物品，匹配配方实际能运行的并行量
     * 4. 通过输出空间，计算能容纳的并行量
     * <p>
     * 所有计算都遵循"先除再乘"原则，避免溢出。
     */
    public int calculateActualParallel(AdvancedAlloyFurnaceRecipe recipe) {
        ItemStack catalystStack = this.itemHandler.getStackInSlot(CATALYST_SLOT);
        ResolvedCatalystEffect resolvedCatalystEffect = CatalystEffectResolver.resolve(recipe, catalystStack, recipe.processTime());
        long energyParallel = AlloyFurnaceParallelCalculator.calculateEnergyParallel(recipe, resolvedCatalystEffect);
        long catalystParallel = resolvedCatalystEffect.recipeParallel();
        int materialParallel = this.calculateMaterialParallel(recipe);
        int outputParallel = this.calculateOutputParallel(recipe);
        return AlloyFurnaceParallelCalculator.calculateStartableParallel(energyParallel, catalystParallel, materialParallel, outputParallel);
    }

    /**
     * 计算催化剂允许的并行数。
     * 优先使用传入的缓存催化剂效果，避免重复解析。
     *
     * @param recipe               配方
     * @param cachedCatalystEffect 已缓存的催化剂效果（可为 null）
     */
    public int calculateCatalystParallel(AdvancedAlloyFurnaceRecipe recipe,
                                         @Nullable ResolvedCatalystEffect cachedCatalystEffect) {
        if (cachedCatalystEffect != null) {
            return clampParallelToInt(cachedCatalystEffect.recipeParallel());
        }
        ItemStack catalystStack = this.itemHandler.getStackInSlot(CATALYST_SLOT);
        return clampParallelToInt(
                CatalystEffectResolver.resolve(recipe, catalystStack, recipe.processTime()).recipeParallel());
    }

    private static int clampParallelToInt(long parallel) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, parallel));
    }

    /**
     * 计算输入材料允许的并行数。
     * 对于每种材料: 可用数量 / 配方需求数量 = 该材料允许的并行数，取所有材料的最小值。
     */
    public int calculateMaterialParallel(AdvancedAlloyFurnaceRecipe recipe) {
        return FurnaceInputPort.calculateMaterialParallel(
                recipe, this.itemHandler, INPUT_SLOTS_START, INPUT_SLOTS_COUNT,
                this.inputFluidTanks, FLUID_TANK_COUNT,
                this.inputChemicalStorage, currentChemicalKeyProvider());
    }

    /**
     * 计算输出空间允许的并行数。
     * 对于每种输出: 可用空间 / 单次产出数量 = 该输出允许的并行数，取所有输出的最小值。
     */
    public int calculateOutputParallel(AdvancedAlloyFurnaceRecipe recipe) {
        int parallel = Integer.MAX_VALUE;
        if (!recipe.outputs().isEmpty()) {
            var items = new SharedOutputCapacity<ItemStack>(OUTPUT_SLOTS_COUNT, ItemStack::isSameItemSameTags);
            for (ItemStack output : recipe.outputs()) items.require(output, output.getCount());
            for (int slot = OUTPUT_SLOTS_START; slot < OUTPUT_SLOTS_START + OUTPUT_SLOTS_COUNT; slot++) {
                ItemStack stored = itemHandler.getStackInSlot(slot);
                items.offer(stored.isEmpty() ? null : stored, (long) itemHandler.getSlotLimit(slot) - stored.getCount());
            }
            parallel = items.limit(parallel);
            if (parallel == 0) return 0;
        }

        if (!recipe.outputFluids().isEmpty()) {
            var fluids = new SharedOutputCapacity<FluidStack>(FLUID_TANK_COUNT,
                    com.sorrowmist.uselesscore.api.fluid.CoreFluidStacks::isSameFluidSameComponents);
            for (FluidStack output : recipe.outputFluids()) fluids.require(output, output.getAmount());
            for (int index = 0; index < FLUID_TANK_COUNT; index++) {
                FluidTank tank = outputFluidTanks[index];
                FluidStack stored = tank.getFluid();
                fluids.offer(stored.isEmpty() ? null : stored, (long) tank.getCapacity() - stored.getAmount());
            }
            parallel = fluids.limit(parallel);
            if (parallel == 0) return 0;
        }

        if (recipe.keyOutputs().isEmpty()) return parallel;
        ChemicalKeyProvider provider = currentChemicalKeyProvider();
        var chemicals = new SharedOutputCapacity<ChemicalStackView>(
                outputChemicalStorage.size(), ChemicalStackView::isSameType);
        for (var output : recipe.keyOutputs()) {
            if (output == null || output.what() == null || output.amount() <= 0L
                    || !provider.isChemicalKey(output.what())) continue;
            var view = provider.fromGenericStack(output);
            if (view == null) return 0;
            chemicals.require(view, output.amount());
        }
        for (int slot = 0; slot < outputChemicalStorage.size(); slot++) {
            var stored = outputChemicalStorage.getStackInSlot(slot);
            chemicals.offer(stored.isEmpty() ? null : stored, outputChemicalStorage.capacity(slot) - stored.amount());
        }
        return chemicals.limit(parallel);
    }

    private ChemicalKeyProvider currentChemicalKeyProvider() {
        ChemicalKeyProvider registered = ChemicalKeyProviders.get();
        return registered == ChemicalKeyProvider.NONE ? this.chemicalKeyProvider : registered;
    }

}
