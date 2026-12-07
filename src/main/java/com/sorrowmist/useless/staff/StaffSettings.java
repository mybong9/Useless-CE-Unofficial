package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.config.PortConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;

public final class StaffSettings {
    public static final int[] GEARS = {0, 2, 4, 16, 32, 64, 128, 256, 512, 1024};
    private static final String KEY = "UselessStaff";

    public enum Option {
        ACCELERATE(0, 0, 1), GEAR(1, 0, GEARS.length - 1), MODE(0, 0, 2),
        ENTITY_TIMERS(0, 0, 1), TIMER_GEAR(1, 1, 15),
        RANGE(0, 0, 1), RANGE_RADIUS(3, 1, 15), RANGE_INVERT(0, 0, 1),
        RANGE_X(0, -16, 16), RANGE_Y(0, -16, 16), RANGE_Z(0, -16, 16),
        SUMMON(0, 0, 1), REFRESH_LOOT(0, 0, 1),
        PHASE(0, 0, 1), PHASE_INTERACT(0, 0, 1), FLIGHT_SPEED(100, 10, 1000),
        FLIGHT_INERTIA(100, 0, 100),
        SILK(0, 0, 1), SMELT(0, 0, 1), MAGNET(1, 0, 1), PROTECT(1, 0, 1),
        SHEARS(1, 0, 1), FLINT(1, 0, 1), TILL(0, 0, 1), HARVEST(1, 0, 1),
        RIPEN(0, 0, 1), WRENCH(0, 0, 1), TELEPORT(0, 0, 1),
        AURA(0, 0, 1), MINING_RADIUS(0, 0, 4), TREE(0, 0, 1), CREATIVE_FLIGHT(1, 0, 1),
        FORTUNE(64, 0, 1024), LOOTING(64, 0, 1024), ENCHANT_BOOST(0, 0, 127), ENCHANT_MARK(0, 0, 1),
        RANGE_SIZE_Y(3, 1, 15), RANGE_SIZE_Z(3, 1, 15), RANGE_MARK(0, 0, 1),
        RANGE_SLEEP_LIST(0, 0, 1), RANGE_SLEEP_INVERT(0, 0, 1), AUTO_CLICK(0, 0, 1), AREA_DAMAGE(0, 0, 1),
        AE_STORAGE(0, 0, 1), AE_CONNECT(0, 0, 1), BUILD_WAND(0, 0, 1), BUILD_CORE(0, 0, 2),
        FORCE_MINING(0, 0, 1), FORCE_KILL(0, 0, 1), BEHEADING(0, 0, 1), CAPTURE(0, 0, 1),
        PROTECT_LIST(0, 0, 1), FORCE_GROW(0, 0, 1), BASE_ACCELERATION(0, 0, 1),
        BASE_ENTITY_ACCELERATION(0, 0, 1), ADVANCED_STEALTH(0, 0, 1), LOGISTICS(0, 0, 1), DEMON_WILL(0, 0, 1),
        SOUL_VIAL(0, 0, 1), DRACONIC_SOUL(0, 0, 1), ABSORB_FLUID(0, 0, 1);

        final int initial;
        public final int min;
        public final int max;

        Option(int initial, int min, int max) {
            this.initial = initial;
            this.min = min;
            this.max = max;
        }
    }

    public static final int TEMPORARY = 0;
    public static final int PERMANENT = 1;
    public static final int PERMANENT_FULL_SPEED = 2;

    private StaffSettings() {}

    public static boolean isStaff(ItemStack stack) {
        return stack.getItem() instanceof ChronoshiftStaff;
    }

    public static EnumHand heldHand(EntityPlayer player) {
        if (isStaff(player.getHeldItemMainhand())) return EnumHand.MAIN_HAND;
        return isStaff(player.getHeldItemOffhand()) ? EnumHand.OFF_HAND : null;
    }

    public static ItemStack held(EntityPlayer player) {
        EnumHand hand = heldHand(player);
        return hand == null ? ItemStack.EMPTY : player.getHeldItem(hand);
    }

    public static ItemStack carried(EntityPlayer player, Option setting) {
        ItemStack held = held(player);
        if (matches(held, setting)) return held;
        ItemStack offhand = player.getHeldItemOffhand();
        if (matches(offhand, setting)) return offhand;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (matches(stack, setting)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean matches(ItemStack stack, Option setting) {
        return isStaff(stack) && (setting == null || enabled(stack, setting));
    }

    public static int get(ItemStack stack, Option option) {
        NBTTagCompound tag = stack.getTagCompound();
        int fallback = option == Option.FORTUNE ? PortConfig.MOD_SERVER.integer("beef_tool.fortune_level")
                : option == Option.LOOTING ? PortConfig.MOD_SERVER.integer("beef_tool.looting_level") : option.initial;
        if (tag == null) return fallback;
        NBTTagCompound settings = tag.getCompoundTag(KEY);
        String key = key(option);
        return settings.hasKey(key, 99) ? MathHelper.clamp(settings.getInteger(key), option.min, option.max) : fallback;
    }

    public static boolean enabled(ItemStack stack, Option option) {
        return get(stack, option) != 0;
    }

    public static void set(ItemStack stack, Option option, int value) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        NBTTagCompound settings = tag.getCompoundTag(KEY);
        settings.setInteger(key(option), MathHelper.clamp(value, option.min, option.max));
        tag.setTag(KEY, settings);
    }

    public static void changeMode(ItemStack stack, Option option, int value) {
        set(stack, option, value);
        if (value == 0) {
            if (option == Option.PROTECT) set(stack, Option.ADVANCED_STEALTH, 0);
        } else if (option == Option.ADVANCED_STEALTH) {
            set(stack, Option.PROTECT, 1);
        } else if (option == Option.CAPTURE || option == Option.SOUL_VIAL) {
            set(stack, option == Option.CAPTURE ? Option.SOUL_VIAL : Option.CAPTURE, 0);
        } else if (option == Option.AE_CONNECT || option == Option.LOGISTICS || option == Option.BUILD_WAND) {
            if (option != Option.AE_CONNECT) set(stack, Option.AE_CONNECT, 0);
            if (option != Option.LOGISTICS) set(stack, Option.LOGISTICS, 0);
            if (option != Option.BUILD_WAND) set(stack, Option.BUILD_WAND, 0);
        } else if (option == Option.BASE_ACCELERATION || option == Option.ACCELERATE) {
            set(stack, Option.LOGISTICS, 0);
        }
    }

    public static void shiftGear(ItemStack stack, int direction) {
        set(stack, Option.GEAR, Math.floorMod(get(stack, Option.GEAR) + Integer.signum(direction), GEARS.length));
    }

    public static int speed(ItemStack stack) {
        return GEARS[get(stack, Option.GEAR)];
    }

    private static String key(Option option) {
        return option.name().toLowerCase(java.util.Locale.ROOT);
    }
}
