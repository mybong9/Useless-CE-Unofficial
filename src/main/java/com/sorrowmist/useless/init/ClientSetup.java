package com.sorrowmist.useless.init;

import appeng.api.stacks.AEItemKey;
import appeng.crafting.pattern.AEProcessingPattern;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.uselesscore.api.color.EnumColor;
import com.sorrowmist.useless.client.gui.AdvancedAlloyFurnaceScreen;
import com.sorrowmist.useless.client.gui.PagedRecoverableScreen;
import com.sorrowmist.useless.client.gui.PatternAssemblyScreen;
import com.sorrowmist.useless.client.gui.MoldHubScreen;
import com.sorrowmist.useless.client.gui.MultiblockAlloyFurnaceScreen;
import com.sorrowmist.useless.client.gui.PassiveCraftingHatchScreen;
import com.sorrowmist.useless.client.gui.OreGeneratorScreen;
import com.sorrowmist.useless.client.gui.DimensionConfigScreen;
import com.sorrowmist.useless.client.gui.StaffLinkScreen;
import com.sorrowmist.useless.client.render.ctm.CtmModelRegistrar;
import com.sorrowmist.useless.client.render.supervisor.SupervisorModelLoader;
import com.sorrowmist.useless.client.compat.RecipeViewerClient;
import com.sorrowmist.useless.content.blockentities.ThermostatBlockEntity;
import com.sorrowmist.useless.content.blocks.GlowPlasticBlock;
import com.sorrowmist.useless.content.blocks.TemperatureRegulatorBlock;
import com.sorrowmist.useless.content.items.EndlessBeafItem;
import com.sorrowmist.useless.content.menus.AdvancedAlloyFurnaceMenu;
import com.sorrowmist.useless.client.gui.PatternConverterScreen;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.OmniversalPatternDetails;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.OmniversalPatternEncoding;
import com.sorrowmist.useless.content.recipe.AlloyFurnaceRecipeCatalog;
import com.sorrowmist.uselesscore.api.component.OmniversalPatternData;
import com.sorrowmist.uselesscore.api.component.UselessComponents;
import com.sorrowmist.uselesscore.api.component.CoreItemComponents;
import com.sorrowmist.useless.utils.TemperatureColors;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@EventBusSubscriber(modid = UselessMod.MODID, value = Dist.CLIENT)
public class ClientSetup {
    private static RecipeManager observedRecipeManager;
    /** Coalesces recipe and tag updates before rebuilding on the client thread. */
    private static volatile boolean recipeCatalogDirty;
    private static boolean clientRecipesReceived;
    /**
     * 本次客户端会话是否已经收到过标签包。
     *
     * <p>部分可选 adapter 依赖同步下来的物品标签。配方包先于标签包到达，若此时就构建，
     * 依赖标签的 adapter 会全部产出为空，得到一份不完整的目录，并在标签到达后立刻被推翻重建。</p>
     */
    private static volatile boolean clientTagsReceived;
    /** Allows the catalog to warm up even if the initial sync packets are delayed. */
    private static int initialSyncWaitTicks;
    private static final int INITIAL_SYNC_TIMEOUT_TICKS = 100;

    @SubscribeEvent
    public static void modifyBakedModels(ModelEvent.ModifyBakingResult event) {
        CtmModelRegistrar.modifyBakingResult(event);
    }

    @SubscribeEvent
    public static void registerGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register("supervisor", SupervisorModelLoader.INSTANCE);
    }

    @SubscribeEvent
    public static void onItemColor(RegisterColorHandlersEvent.Item event) {
        for (var itemMap : GlowPlasticBlock.ALL_BLOCK_ITEM_MAPS) {
            for (EnumColor color : EnumColor.valuesInOrder()) {
                var item = itemMap.get(color).get();
                event.register((stack, tintIndex) -> tintIndex == 0 ? color.getRgb() : 0xFFFFFFFF,
                        item);
            }
        }
        // 温度调节器物品：无 BE，固定按默认温度（300K = 白色）着色。
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? TemperatureColors.forTemperature(ThermostatBlockEntity.DEFAULT_TEMPERATURE)
                        : 0xFFFFFFFF,
                ModItems.TEMPERATURE_REGULATOR.get());
    }

    @SubscribeEvent
    public static void onBlockColor(RegisterColorHandlersEvent.Block event) {
        for (var blockMap : GlowPlasticBlock.ALL_BLOCK_MAPS) {
            for (EnumColor color : EnumColor.valuesInOrder()) {
                var block = blockMap.get(color).get();
                event.register((state, world, pos, tintIndex) -> tintIndex == 0 ? color.getRgb() : 0xFFFFFFFF,
                        block);
            }
        }
        // 温度调节器：内板（tintindex 0）按温度染色，公式移植自气动工艺压缩铁块。
        //
        // \u26d4 \u8fd9\u91cc\u53ea\u80fd\u8bfb BlockState\uff0c**\u4e0d\u80fd\u53bb\u67e5 BlockEntity**\uff1a
        // \u533a\u5757\u7f51\u683c\u662f\u5728 RenderChunkRegion \u4e0a\u70d8\u7119\u7684\uff0c\u5b83\u7684 getBlockEntity \u6052\u4e3a null\uff0c
        // \u5728\u8fd9\u91cc\u67e5 BE \u53ea\u4f1a\u6c38\u8fdc\u843d\u5230\u9ed8\u8ba4\u6e29\u5ea6\uff08\u75c7\u72b6\uff1a\u4e0d\u7ba1\u8bbe\u591a\u5c11\u5ea6\u989c\u8272\u90fd\u4e00\u6837\uff09\u3002
        // \u6e29\u5ea6\u5df2\u7531 ThermostatBlockEntity \u91cf\u5316\u6210\u6863\u4f4d\u5199\u8fdb\u72b6\u6001\u3002
        event.register((state, world, pos, tintIndex) -> {
            if (tintIndex != 0 || !state.getValue(TemperatureRegulatorBlock.ENABLED)) {
                // \u672a\u5f00\u542f\uff1a\u4e0d\u7740\u8272\uff0c\u4fdd\u7559\u8d34\u56fe\u539f\u8272\u3002
                return 0xFFFFFFFF;
            }
            long kelvin = TemperatureRegulatorBlock.temperatureForLevel(
                    state.getValue(TemperatureRegulatorBlock.TEMPERATURE_LEVEL));
            return TemperatureColors.forTemperature(kelvin);
        }, ModBlocks.TEMPERATURE_REGULATOR.get());
    }

    @SubscribeEvent
    public static void registerScreens(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.ADVANCED_ALLOY_FURNACE_MENU.get(), AdvancedAlloyFurnaceScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.ME_PATTERN_ASSEMBLY_MENU.get(), PatternAssemblyScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.OMNIVERSAL_MOLD_HUB_MENU.get(), MoldHubScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.MULTIBLOCK_ALLOY_FURNACE_MENU.get(), MultiblockAlloyFurnaceScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.PASSIVE_CRAFTING_HATCH_MENU.get(), PassiveCraftingHatchScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.ORE_GENERATOR_MENU.get(), OreGeneratorScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.DIMENSION_CONFIG_MENU.get(), DimensionConfigScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.PATTERN_CONVERTER_MENU.get(), PatternConverterScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(ModMenuType.STAFF_LINK_MENU.get(), StaffLinkScreen::new);
        });
    }

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        clientRecipesReceived = true;
        requestRecipeCatalogRefresh();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (observedRecipeManager != null) {
            AlloyFurnaceRecipeCatalog.invalidateForManager(observedRecipeManager);
            observedRecipeManager = null;
        }
        recipeCatalogDirty = false;
        clientRecipesReceived = false;
        clientTagsReceived = false;
        initialSyncWaitTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) return;
        // Respawn and dimension changes can replace ClientLevel while retaining the same recipes.
        observedRecipeManager = level.getRecipeManager();
        if (!recipeCatalogDirty && AlloyFurnaceRecipeCatalog.isReady(level)) return;
        if ((!clientRecipesReceived || !clientTagsReceived)
                && ++initialSyncWaitTicks < INITIAL_SYNC_TIMEOUT_TICKS) return;
        if (recipeCatalogDirty) AlloyFurnaceRecipeCatalog.invalidateForManager(observedRecipeManager);
        recipeCatalogDirty = false;
        AlloyFurnaceRecipeCatalog.prewarm(level);
        onRecipeCatalogReady();
    }

    /** Queues a rebuild after client recipe data changes. */
    public static void requestRecipeCatalogRefresh() {
        recipeCatalogDirty = true;
    }

    /** 目录已就绪：在客户端线程刷新依赖它的 JEI 展示与物品属性。 */
    private static void onRecipeCatalogReady() {
        RecipeViewerClient.refreshRecipes(ModList.get().isLoaded("jei"));
        if (Minecraft.getInstance().player != null) {
            EndlessBeafItem.refreshAttackDamage(Minecraft.getInstance().player);
        }
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        // Only react to the tag packet the client actually received. The integrated server also
        // fires this event on its own thread for data-pack loads (including /reload); touching the
        // client recipe catalog or JEI from there fails the reload.
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) return;

        // Optional recipe adapters may read synced item tags. Recipes are updated before the
        // clientbound tag packet in some login paths, so refresh the catalog after those tags bind.
        //
        // 先置位「标签已到达」再登记重建：onClientTick 的合并点据此放行，避免在标签缺失时
        // 建出一份依赖标签的 adapter 全空的残缺目录。
        clientTagsReceived = true;
        requestRecipeCatalogRefresh();
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!event.getItemStack().is(ModItems.OMNIVERSAL_PATTERN.get())) return;
        var data = CoreItemComponents.get(event.getItemStack(), UselessComponents.OMNIVERSAL_PATTERN_DATA);
        if (data == null) return;
        List<OmniversalPatternData.MoldTagInputSlot> moldTags =
                resolveMoldTagInputs(event.getItemStack(), data);
        event.getToolTip().add(createRecipeTooltip(data.recipeId()));
        if (!data.requiresMold()) {
            event.getToolTip().add(Component.translatable(
                    "tooltip.useless_mod.omniversal_pattern.mold",
                    Component.translatable("tooltip.useless_mod.omniversal_pattern.no_mold"))
                    .withStyle(ChatFormatting.GOLD));
        } else if (!data.displayMolds().isEmpty()) {
            Set<Integer> tagMoldSlots = new HashSet<>();
            for (var moldTag : moldTags) {
                tagMoldSlots.add(moldTag.moldSlot());
            }
            for (int moldSlot = 0; moldSlot < data.displayMolds().size(); moldSlot++) {
                // Older metadata stored one representative item for every mold slot. A tag-backed
                // mold must be shown by its tag instead of that arbitrary representative.
                if (tagMoldSlots.contains(moldSlot)) continue;
                var mold = data.displayMolds().get(moldSlot);
                if (moldSlot == 1 && "gtceu".equals(data.sourceId())) {
                    mold = resolveGtCoilDisplay(event.getItemStack(), data, mold);
                }
                event.getToolTip().add(Component.translatable(
                        "tooltip.useless_mod.omniversal_pattern.mold",
                        mold.getDisplayName()).withStyle(ChatFormatting.GOLD));
            }
            appendMoldTagTooltips(event, moldTags);
        } else if (!moldTags.isEmpty()) {
            appendMoldTagTooltips(event, moldTags);
        } else {
            Component mold = data.displayMold().<Component>map(key -> key.getDisplayName())
                    .orElseGet(() -> Component.translatable("tooltip.useless_mod.omniversal_pattern.unknown_mold"));
            event.getToolTip().add(Component.translatable(
                    "tooltip.useless_mod.omniversal_pattern.mold", mold).withStyle(ChatFormatting.GOLD));
        }
    }

    private static AEItemKey resolveGtCoilDisplay(ItemStack pattern, OmniversalPatternData data, AEItemKey savedMold) {
        var level = Minecraft.getInstance().level;
        if (level == null || AlloyFurnaceRecipeCatalog.resolve(level, data.sourceId(), data.identity()).isPresent()) {
            return savedMold;
        }
        var details = OmniversalPatternDetails.decode(AEItemKey.of(pattern), level);
        if (details == null || details.recipe().molds().size() < 2) return savedMold;
        // The GT adapter puts the heating coil immediately after the machine mold.
        var coilMold = details.recipe().molds().get(1);
        if (coilMold.test(savedMold.toStack(1))) return savedMold;
        ItemStack[] choices = coilMold.getItems();
        AEItemKey replacement = choices.length == 0 ? null : AEItemKey.of(choices[0]);
        return replacement == null ? savedMold : replacement;
    }

    private static void appendMoldTagTooltips(
            ItemTooltipEvent event, List<OmniversalPatternData.MoldTagInputSlot> moldTags) {
        for (var moldTag : moldTags) {
            event.getToolTip().add(Component.translatable(
                    "tooltip.useless_mod.omniversal_pattern.mold",
                    Component.literal("#" + moldTag.tag().location()))
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    /**
     * Reconstructs mold tags for old metadata that predates the mold-tag field. This also makes
     * an already encoded pattern update its tooltip without requiring the player to encode it
     * again, while the bound recipe remains the source of truth for execution.
     */
    private static List<OmniversalPatternData.MoldTagInputSlot> resolveMoldTagInputs(
            ItemStack pattern, OmniversalPatternData data) {
        if (!data.requiresMold()) return List.of();
        if (!data.moldTagInputSlots().isEmpty()) {
            return data.moldTagInputSlots();
        }
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        try {
            var entry = AlloyFurnaceRecipeCatalog.resolve(level, data.identity());
            if (entry.isEmpty() && pattern != null && !pattern.isEmpty()) {
                AEItemKey definition = AEItemKey.of(pattern);
                if (definition != null) {
                    entry = AlloyFurnaceRecipeCatalog.resolvePattern(
                            level, data.identity(), new AEProcessingPattern(definition));
                }
            }
            if (entry.isEmpty()) {
                List<AlloyFurnaceRecipeCatalog.Entry> byId =
                        AlloyFurnaceRecipeCatalog.entries(level).stream()
                                .filter(candidate -> candidate.identity().recipeId().equals(data.recipeId()))
                                .toList();
                if (byId.size() == 1) {
                    entry = java.util.Optional.of(byId.get(0));
                }
            }
            return entry.map(candidate ->
                            OmniversalPatternEncoding.resolveMoldTagInputSlots(candidate.recipe()))
                    .orElse(List.of());
        } catch (RuntimeException ignored) {
            // Tooltips must remain safe while the client recipe catalog is still loading.
            return List.of();
        }
    }

    static Component createRecipeTooltip(ResourceLocation recipeId) {
        return Component.translatable(
                "tooltip.useless_mod.omniversal_pattern.recipe", recipeId.toString())
                .withStyle(ChatFormatting.DARK_GRAY);
    }
}
