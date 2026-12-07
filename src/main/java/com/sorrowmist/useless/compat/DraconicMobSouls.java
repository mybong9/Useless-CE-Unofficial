package com.sorrowmist.useless.compat;

import com.brandon3055.draconicevolution.DEConfig;
import com.brandon3055.draconicevolution.items.MobSoul;
import java.util.Arrays;
import java.util.List;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public final class DraconicMobSouls {
    private static final ResourceLocation SOUL = new ResourceLocation("draconicevolution", "mob_soul");

    private DraconicMobSouls() {}

    public static boolean available() {
        return Loader.isModLoaded(SOUL.getNamespace()) && ForgeRegistries.ITEMS.containsKey(SOUL);
    }

    public static ItemStack forMob(EntityLivingBase target) {
        if (!available() || target instanceof EntityPlayer || !target.isNonBoss() && !DEConfig.allowBossSouls) {
            return ItemStack.EMPTY;
        }
        ResourceLocation type = EntityList.getKey(target);
        if (type == null) return ItemStack.EMPTY;

        List<String> configured = Arrays.asList(DEConfig.spawnerList);
        boolean listed = configured.contains(type.toString()) || configured.contains(target.getName());
        if (listed != DEConfig.spawnerListWhiteList) return ItemStack.EMPTY;
        Item item = ForgeRegistries.ITEMS.getValue(SOUL);
        return item instanceof MobSoul ? ((MobSoul) item).getSoulFromEntity(target, false) : ItemStack.EMPTY;
    }
}
