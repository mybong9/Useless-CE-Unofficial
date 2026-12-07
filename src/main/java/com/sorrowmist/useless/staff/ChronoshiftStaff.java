package com.sorrowmist.useless.staff;

import WayofTime.bloodmagic.soul.IDemonWillWeapon;
import com.google.common.collect.Multimap;
import com.sorrowmist.useless.compat.BloodMagicWill;
import com.sorrowmist.useless.config.PortConfig;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

@Optional.Interface(iface = "WayofTime.bloodmagic.soul.IDemonWillWeapon", modid = BloodMagicWill.MOD_ID)
public final class ChronoshiftStaff extends StaffWrenchItem implements IDemonWillWeapon {
    private static final Set<String> TOOLS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("pickaxe", "axe", "shovel", "sword", "hoe")));
    private static final Set<String> WRENCH_TOOLS;

    static {
        Set<String> tools = new HashSet<>(TOOLS);
        Collections.addAll(tools, "wrench", "screwdriver", "hard_hammer", "soft_hammer", "crowbar");
        WRENCH_TOOLS = Collections.unmodifiableSet(tools);
    }

    public ChronoshiftStaff() {
        setMaxStackSize(1);
    }

    @Override
    public List<ItemStack> getRandomDemonWillDrop(EntityLivingBase target, EntityLivingBase attacker,
                                                 ItemStack staff, int looting) {
        return Loader.isModLoaded(BloodMagicWill.MOD_ID) && StaffSettings.enabled(staff, DEMON_WILL)
                ? BloodMagicWill.drops(target, attacker, looting) : Collections.emptyList();
    }

    @Override
    public float getDestroySpeed(ItemStack stack, IBlockState state) {
        return (float) PortConfig.MOD_SERVER.number("beef_tool.beef_tool_mining_speed");
    }

    @Override
    public boolean canHarvestBlock(IBlockState state, ItemStack stack) {
        String tool = state.getBlock().getHarvestTool(state);
        return tool == null || getHarvestLevel(stack, tool, null, state) >= state.getBlock().getHarvestLevel(state);
    }

    @Override
    public int getHarvestLevel(ItemStack stack, String toolClass, @Nullable EntityPlayer player,
                               @Nullable IBlockState state) {
        if (!getToolClasses(stack).contains(toolClass)) return -1;
        return PortConfig.MOD_SERVER.flag("beef_tool.beef_tool_ignores_tool_tier") ? 10 : 3;
    }

    @Override
    public Set<String> getToolClasses(ItemStack stack) {
        return StaffSettings.enabled(stack, WRENCH) ? WRENCH_TOOLS : TOOLS;
    }

    @Override
    public boolean canWrench(ItemStack stack, EntityPlayer player, BlockPos pos) {
        return StaffSettings.enabled(stack, WRENCH) && !StaffFlight.interactionsBlocked(player);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, IBlockAccess world, BlockPos pos, EntityPlayer player) {
        return true;
    }

    @Override
    public Multimap<String, AttributeModifier> getAttributeModifiers(EntityEquipmentSlot slot, ItemStack stack) {
        Multimap<String, AttributeModifier> modifiers = super.getAttributeModifiers(slot, stack);
        if (slot == EntityEquipmentSlot.MAINHAND) {
            modifiers.put(SharedMonsterAttributes.ATTACK_DAMAGE.getName(),
                    new AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Chronoshift Staff", 63.0, 0));
        }
        return modifiers;
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing face,
                                           float hitX, float hitY, float hitZ, EnumHand hand) {
        if (StaffFlight.interactionsBlocked(player)) return EnumActionResult.FAIL;
        ItemStack stack = player.getHeldItem(hand);
        EnumActionResult ae = AeStaff.useBlock(player, world, pos, face, stack);
        if (ae != EnumActionResult.PASS) return ae;
        EnumActionResult logistics = StaffLogistics.bind(player, world, pos, face, stack);
        if (logistics != EnumActionResult.PASS) return logistics;
        if (player instanceof EntityPlayerMP && !player.isSneaking() && StaffConfig.range
                && StaffSettings.enabled(stack, RANGE_MARK) && StaffAcceleration.mark((EntityPlayerMP) player, pos, false, stack)) {
            return EnumActionResult.SUCCESS;
        }
        if (player.isSneaking() && world.isBlockModifiable(player, pos) && player.canPlayerEdit(pos, face, stack)) {
            if (StaffSettings.enabled(stack, ENCHANT_MARK) && StaffToolEvents.markEnchanter(player, pos, stack)) {
                return EnumActionResult.SUCCESS;
            }
            if (!world.isRemote && player instanceof EntityPlayerMP
                    && StaffLoot.refresh((EntityPlayerMP) player, world.getTileEntity(pos), stack)) {
                return EnumActionResult.SUCCESS;
            }
        }
        if (StaffConfig.acceleration && (StaffSettings.enabled(stack, ACCELERATE)
                || StaffSettings.enabled(stack, BASE_ACCELERATION)) && player.isSneaking()) {
            if (world.isRemote) return EnumActionResult.SUCCESS;
            if (player instanceof EntityPlayerMP && world.isBlockModifiable(player, pos)
                    && player.canPlayerEdit(pos, face, stack)) {
                return StaffAcceleration.useBlock((EntityPlayerMP) player, pos, stack)
                        ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
            }
        }
        return StaffBuilding.use(player, world, pos, face, hand, hitX, hitY, hitZ);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face,
                                      float hitX, float hitY, float hitZ) {
        if (StaffFlight.interactionsBlocked(player)) return EnumActionResult.FAIL;
        ItemStack staff = player.getHeldItem(hand);
        if (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, face, staff)) return EnumActionResult.PASS;
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (!player.isSneaking() && StaffSettings.enabled(staff, HARVEST) && StaffToolEvents.harvestCrop(player, pos, state)) {
            if (player instanceof EntityPlayerMP && StaffRules.chainHeld(player)) {
                for (BlockPos other : StaffToolEvents.manualChain((EntityPlayerMP) player, staff, pos, face, false)) {
                    if (world.isBlockModifiable(player, other)) StaffToolEvents.harvestCrop(player, other, world.getBlockState(other));
                }
            }
            return EnumActionResult.SUCCESS;
        }
        if (!player.isSneaking() && StaffSettings.enabled(staff, RIPEN) && block instanceof IGrowable) {
            IGrowable growable = (IGrowable) block;
            if (growable.canGrow(world, pos, state, world.isRemote)) {
                if (!world.isRemote) {
                    for (int i = 0; i < 8 && world.getBlockState(pos).getBlock() == block; i++) {
                        IBlockState current = world.getBlockState(pos);
                        if (!growable.canGrow(world, pos, current, false)) break;
                        growable.grow(world, world.rand, pos, current);
                    }
                }
                return EnumActionResult.SUCCESS;
            }
        }
        if (!player.isSneaking() && StaffSettings.enabled(staff, FORCE_GROW)
                && (block instanceof net.minecraftforge.common.IPlantable || block instanceof IGrowable)) {
            if (!world.isRemote && block.getTickRandomly()) {
                for (int i = 0; i < 24 && world.getBlockState(pos).getBlock() == block; i++) {
                    block.randomTick(world, pos, world.getBlockState(pos), world.rand);
                }
            }
            return EnumActionResult.SUCCESS;
        }
        if (!player.isSneaking()) {
            Item first = StaffSettings.enabled(staff, TILL) ? Items.DIAMOND_HOE : Items.DIAMOND_SHOVEL;
            Item second = first == Items.DIAMOND_HOE ? Items.DIAMOND_SHOVEL : Items.DIAMOND_HOE;
            EnumActionResult used = first.onItemUse(player, world, pos, hand, face, hitX, hitY, hitZ);
            if (used != EnumActionResult.PASS) return used;
            used = second.onItemUse(player, world, pos, hand, face, hitX, hitY, hitZ);
            if (used != EnumActionResult.PASS) return used;
        }
        if (StaffSettings.enabled(staff, FLINT) && player.isSneaking() && world.isAirBlock(pos.offset(face))) {
            return Items.FLINT_AND_STEEL.onItemUse(player, world, pos, hand, face, hitX, hitY, hitZ);
        }
        return EnumActionResult.PASS;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (StaffFlight.interactionsBlocked(player)) return new ActionResult<>(EnumActionResult.FAIL, stack);
        if (player.isSneaking() && StaffSettings.enabled(stack, LOGISTICS)) {
            if (player instanceof EntityPlayerMP) StaffLogistics.open((EntityPlayerMP) player, stack, hand.ordinal());
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (StaffConfig.acceleration && StaffSettings.enabled(stack, ACCELERATE) && player.isSneaking()
                && StaffAcceleration.isLookingAtCelestial(player)) {
            if (player instanceof EntityPlayerMP) StaffAcceleration.useSky((EntityPlayerMP) player, stack);
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (StaffSettings.enabled(stack, TELEPORT) && !player.isSneaking()) {
            if (player instanceof EntityPlayerMP) StaffToolEvents.shortTeleport((EntityPlayerMP) player);
            return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        }
        if (StaffBuilding.useAir(player, hand)) return new ActionResult<>(EnumActionResult.SUCCESS, stack);
        return new ActionResult<>(EnumActionResult.PASS, stack);
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target, EnumHand hand) {
        if (StaffFlight.interactionsBlocked(player)) return true;
        if (player.isSneaking() && StaffConfig.acceleration
                && (StaffSettings.enabled(stack, ACCELERATE) || target instanceof EntityPlayer)) {
            if (player instanceof EntityPlayerMP) StaffAcceleration.useEntity((EntityPlayerMP) player, target, stack);
            return true;
        }
        if (StaffSettings.enabled(stack, SHEARS) && target instanceof IShearable) {
            IShearable shearable = (IShearable) target;
            BlockPos pos = target.getPosition();
            if (!shearable.isShearable(stack, target.world, pos)) return false;
            if (!player.world.isRemote) {
                for (ItemStack drop : shearable.onSheared(stack, target.world, pos, StaffSettings.get(stack, FORTUNE))) {
                    target.entityDropItem(drop, 0.5F);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (!world.isRemote && entity instanceof EntityPlayer && (selected || ((EntityPlayer) entity).getHeldItemOffhand() == stack)) {
            updateEnchants(stack);
            if (entity instanceof EntityPlayerMP) StaffToolEvents.hint((EntityPlayerMP) entity, stack);
        }
    }

    public static void updateEnchants(ItemStack stack) {
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(stack);
        boolean silk = StaffSettings.enabled(stack, SILK);
        boolean changed = setEnchant(enchants, Enchantments.SILK_TOUCH, silk ? 1 : 0);
        changed |= setEnchant(enchants, Enchantments.FORTUNE, silk ? 0 : StaffSettings.get(stack, FORTUNE));
        changed |= setEnchant(enchants, Enchantments.LOOTING, StaffSettings.get(stack, LOOTING));
        if (changed) EnchantmentHelper.setEnchantments(enchants, stack);
    }

    private static boolean setEnchant(Map<Enchantment, Integer> enchantments, Enchantment key, int level) {
        if (enchantments.getOrDefault(key, 0) == level) return false;
        if (level == 0) enchantments.remove(key);
        else enchantments.put(key, level);
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(new TextComponentTranslation("tooltip.useless_mod.staff_settings").getFormattedText());
        tooltip.add(new TextComponentTranslation("tooltip.useless_mod.staff_gear", StaffSettings.speed(stack)).getFormattedText());
        tooltip.add(new TextComponentTranslation("tooltip.useless_mod.staff_controls").getFormattedText());
    }
}
