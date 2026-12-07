package com.sorrowmist.useless;

import com.sorrowmist.useless.staff.ChronoshiftStaff;
import com.sorrowmist.useless.world.dimension.PlatformType;
import com.sorrowmist.useless.world.dimension.TeleportPad;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = UselessMod.ID)
public final class ModContent {
    public static final CreativeTabs TAB = new CreativeTabs("useless_mod") {
        @Override
        public ItemStack createIcon() {
            return new ItemStack(STAFF);
        }
    };
    public static final ChronoshiftStaff STAFF = new ChronoshiftStaff();
    private static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    private static final Map<Block, Integer> PLASTIC_COLORS = new IdentityHashMap<>();

    private ModContent() {}

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (PlatformType type : PlatformType.values()) {
            block(type.blockId, new TeleportPad(type));
        }
        plastic("white_glow_plastic", 0xeeeeee, MapColor.SNOW, true);
        plastic("light_gray_glow_plastic", 0x9e9e9e, MapColor.SILVER, true);
        plastic("aqua_glow_plastic", 0x26ccc6, MapColor.DIAMOND, true);
        plastic("black_glow_plastic", 0x282828, MapColor.BLACK, true);
        plastic("yellow_glow_plastic", 0xf4d13e, MapColor.YELLOW, true);
        plastic("black_plastic_ctm", 0x282828, MapColor.BLACK, false);
        plastic("yellow_plastic_ctm", 0xf4d13e, MapColor.YELLOW, false);
        BLOCKS.values().forEach(event.getRegistry()::register);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        String path = "wondrous_staff";
        STAFF.setRegistryName(id(path)).setTranslationKey(UselessMod.ID + "." + path).setCreativeTab(TAB);
        event.getRegistry().register(STAFF);
        for (Block block : BLOCKS.values()) {
            ItemBlock item = new ItemBlock(block);
            item.setRegistryName(block.getRegistryName()).setCreativeTab(TAB);
            event.getRegistry().register(item);
        }
    }

    private static void block(String path, Block block) {
        block.setRegistryName(id(path)).setTranslationKey(UselessMod.ID + "." + path).setCreativeTab(TAB);
        BLOCKS.put(path, block);
    }

    private static void plastic(String path, int color, MapColor mapColor, boolean glowing) {
        Block block = new PlasticBlock(mapColor, glowing);
        block(path, block);
        PLASTIC_COLORS.put(block, color);
    }

    public static Map<String, Block> blocks() {
        return Collections.unmodifiableMap(BLOCKS);
    }

    public static Map<Block, Integer> colors() {
        return Collections.unmodifiableMap(PLASTIC_COLORS);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(UselessMod.ID, path);
    }

    private static final class PlasticBlock extends Block {
        private PlasticBlock(MapColor mapColor, boolean glowing) {
            super(Material.ROCK, mapColor);
            setHardness(1.0F);
            setSoundType(SoundType.STONE);
            if (glowing) setLightLevel(1.0F);
        }
    }
}
