package com.sorrowmist.useless.compat;

import WayofTime.bloodmagic.core.RegistrarBloodMagicItems;
import WayofTime.bloodmagic.item.soul.ItemSentientSword;
import WayofTime.bloodmagic.soul.EnumDemonWillType;
import java.util.List;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

public final class BloodMagicWill {
    public static final String MOD_ID = "bloodmagic";

    private BloodMagicWill() {}

    public static List<ItemStack> drops(EntityLivingBase target, EntityLivingBase attacker, int looting) {
        ItemSentientSword sword = (ItemSentientSword) RegistrarBloodMagicItems.SENTIENT_SWORD;
        ItemStack uncharged = new ItemStack(sword);
        sword.recalculatePowers(uncharged, EnumDemonWillType.DEFAULT, 0.0);
        return sword.getRandomDemonWillDrop(target, attacker, uncharged, looting);
    }
}
