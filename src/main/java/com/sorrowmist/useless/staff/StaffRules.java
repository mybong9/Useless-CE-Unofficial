package com.sorrowmist.useless.staff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Pattern;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.oredict.OreDictionary;

public final class StaffRules {
    private static final String ROOT = "UselessStaffRules";
    private static final Set<UUID> CHAIN_HELD = new HashSet<>();
    public static final int GROUP_LIMIT = 16, MEMBERS_LIMIT = 16, RULE_LENGTH_LIMIT = 96;

    private StaffRules() {}

    private static NBTTagCompound data(EntityPlayer player, boolean create) {
        NBTTagCompound main = player.getEntityData();
        if (!create) return main.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG).getCompoundTag(ROOT);
        if (!main.hasKey(EntityPlayer.PERSISTED_NBT_TAG, Constants.NBT.TAG_COMPOUND)) {
            main.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        NBTTagCompound saved = main.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!saved.hasKey(ROOT, Constants.NBT.TAG_COMPOUND)) saved.setTag(ROOT, new NBTTagCompound());
        return saved.getCompoundTag(ROOT);
    }

    public static NBTTagList chain(EntityPlayer player) {
        return data(player, false).getTagList("chain", Constants.NBT.TAG_COMPOUND);
    }

    public static void chainHeld(EntityPlayer player, boolean held) {
        if (held) CHAIN_HELD.add(player.getUniqueID());
        else CHAIN_HELD.remove(player.getUniqueID());
    }

    static boolean chainHeld(EntityPlayer player) { return CHAIN_HELD.contains(player.getUniqueID()); }

    static ChainMiningShape chainShape(EntityPlayer player) {
        return ChainMiningShape.byIndex(data(player, false).getInteger("shape"));
    }

    public static void cycleChainShape(EntityPlayer player, int direction) {
        if (!chainHeld(player) || direction == 0) return;
        ChainMiningShape shape = chainShape(player).cycle(direction);
        data(player, true).setInteger("shape", shape.ordinal());
        player.sendStatusMessage(new TextComponentTranslation("gui.useless_mod.shape_switched",
                new TextComponentTranslation(shape.label()), new TextComponentTranslation(shape.label() + ".desc")), true);
    }

    public static void saveChain(EntityPlayer player, NBTTagList requested) {
        NBTTagList clean = new NBTTagList();
        int total = 0;
        for (int i = 0; i < Math.min(GROUP_LIMIT, requested.tagCount()) && total < 128; i++) {
            NBTTagList input = requested.getCompoundTagAt(i).getTagList("members", Constants.NBT.TAG_STRING);
            NBTTagList list = new NBTTagList();
            for (int j = 0; j < Math.min(MEMBERS_LIMIT, input.tagCount()) && total < 128; j++) {
                String value = input.getStringTagAt(j).trim();
                if (validRule(value) && !contains(list, value)) {
                    list.appendTag(new NBTTagString(value));
                    total++;
                }
            }
            NBTTagCompound group = new NBTTagCompound();
            group.setTag("members", list);
            clean.appendTag(group);
        }
        data(player, true).setTag("chain", clean);
    }

    public static boolean validRule(String rule) {
        return rule.length() <= RULE_LENGTH_LIMIT && rule.matches("(?:[a-z0-9_:.?*\\/-]+|#[a-zA-Z0-9_:./-]+)");
    }

    static List<BlockRule> chainRules(EntityPlayer player, IBlockState source) {
        NBTTagList groups = chain(player);
        for (int i = 0; i < groups.tagCount(); i++) {
            NBTTagList members = groups.getCompoundTagAt(i).getTagList("members", Constants.NBT.TAG_STRING);
            List<BlockRule> rules = new ArrayList<>();
            for (int j = 0; j < members.tagCount(); j++) rules.add(new BlockRule(members.getStringTagAt(j)));
            if (rules.stream().anyMatch(rule -> rule.matches(source))) return rules;
        }
        return Collections.emptyList();
    }

    static boolean protectedMob(EntityPlayer player, Entity target) {
        NBTTagCompound rules = data(player, false);
        ResourceLocation id = EntityList.getKey(target);
        return (id != null && contains(rules.getTagList("protected_types", 8), id.toString()))
                || contains(rules.getTagList("protected_entities", 8), target.getUniqueID().toString());
    }

    static boolean toggleProtection(EntityPlayer player, Entity target, boolean type) {
        NBTTagCompound rules = data(player, true);
        ResourceLocation id = EntityList.getKey(target);
        String key = type ? "protected_types" : "protected_entities";
        String value = type && id != null ? id.toString() : target.getUniqueID().toString();
        if (type && id == null) return false;
        NBTTagList entries = rules.getTagList(key, Constants.NBT.TAG_STRING);
        for (int i = 0; i < entries.tagCount(); i++) {
            if (entries.getStringTagAt(i).equals(value)) {
                entries.removeTag(i);
                rules.setTag(key, entries);
                return false;
            }
        }
        if (entries.tagCount() < (type ? 64 : 128)) {
            entries.appendTag(new NBTTagString(value));
            rules.setTag(key, entries);
            return true;
        }
        return false;
    }

    private static boolean contains(NBTTagList list, String value) {
        for (int i = 0; i < list.tagCount(); i++) if (value.equals(list.getStringTagAt(i))) return true;
        return false;
    }

    static final class BlockRule {
        private final String ore;
        private final Pattern id;
        BlockRule(String rule) {
            if (rule.startsWith("#")) {
                ore = rule.substring(rule.indexOf(':') >= 0 ? rule.indexOf(':') + 1 : 1);
                id = null;
            } else {
                ore = null;
                String name = rule.indexOf(':') < 0 && rule.indexOf('*') < 0 && rule.indexOf('?') < 0 ? "minecraft:" + rule : rule;
                StringBuilder regex = new StringBuilder();
                for (char c : name.toCharArray()) regex.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
                id = Pattern.compile(regex.toString());
            }
        }
        boolean matches(IBlockState state) {
            Block block = state.getBlock();
            if (id != null) return block.getRegistryName() != null && id.matcher(block.getRegistryName().toString()).matches();
            for (int entry : OreDictionary.getOreIDs(new ItemStack(block, 1, block.getMetaFromState(state)))) {
                if (ore.equals(OreDictionary.getOreName(entry))) return true;
            }
            return false;
        }
    }
}
