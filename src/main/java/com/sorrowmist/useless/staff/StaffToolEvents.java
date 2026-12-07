package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.compat.DraconicMobSouls;
import com.sorrowmist.useless.compat.EnderIoSoulVials;
import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.world.dimension.TeleportPad;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.advancements.Advancement;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.dragon.phase.PhaseList;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent.LivingUpdateEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.oredict.OreDictionary;

import static com.sorrowmist.useless.staff.StaffSettings.Option.*;

public final class StaffToolEvents {
    private static final String LEAF = "UselessStaffLeafReward";
    private static final String ENCHANTMENT_BOOST = "UselessStaffEnchantmentBoost";
    private static final String DRAGON_HEAD_DROPPED = "UselessStaffDragonHeadDropped";
    private static final UUID REACH = UUID.fromString("bbae8d15-ff10-4786-ba60-52a59633fe87");
    private static final Set<UUID> EXTRA_MINING = new HashSet<>();
    private static final Set<UUID> AREA_ATTACK = new HashSet<>();
    private static final Map<UUID, Mining> MINING = new HashMap<>();
    private static final Map<UUID, Boost> BOOSTS = new HashMap<>();

    @SubscribeEvent
    public void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.world instanceof net.minecraft.world.WorldServer) {
            StaffAcceleration.tick((net.minecraft.world.WorldServer) event.world);
        }
    }

    @SubscribeEvent
    public void entityLoaded(EntityJoinWorldEvent event) {
        StaffAcceleration.onEntityLoad(event.getEntity());
    }

    @SubscribeEvent
    public void frozenDragon(LivingUpdateEvent event) {
        if (event.getEntityLiving() instanceof EntityDragon) {
            EntityDragon dragon = (EntityDragon) event.getEntityLiving();
            if (dragon.isAIDisabled() && dragon.isEntityAlive()) StaffSummoning.positionFrozenDragon(dragon);
        }
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            StaffStealth.update(player);
            ModNetwork.syncState(player, StaffAcceleration.snapshot(player));
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        StaffFlight.restore(event.player);
        StaffStealth.logout(event.player);
        clearBoost(event.player);
        MINING.remove(event.player.getUniqueID());
        StaffBuilding.clear(event.player);
        StaffRules.chainHeld(event.player, false);
        TeleportPad.close(event.player);
    }

    @SubscribeEvent
    public void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        TeleportPad.close(event.player);
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            StaffStealth.update(player);
            ModNetwork.syncState(player, StaffAcceleration.snapshot(player));
        }
    }

    @SubscribeEvent
    public void startTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && event.getTarget() instanceof EntityPlayerMP) {
            EntityPlayerMP target = (EntityPlayerMP) event.getTarget();
            ModNetwork.sendStealth((EntityPlayerMP) event.getEntityPlayer(), target, StaffStealth.enabled(target));
        }
    }

    @SubscribeEvent
    public void stopTracking(net.minecraftforge.event.entity.player.PlayerEvent.StopTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && event.getTarget() instanceof EntityPlayerMP) {
            ModNetwork.sendStealth((EntityPlayerMP) event.getEntityPlayer(), (EntityPlayerMP) event.getTarget(), false);
        }
    }

    @SubscribeEvent
    public void playerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;
        if (event.phase == TickEvent.Phase.START) {
            StaffFlight.tick(player);
            return;
        }
        if (!(player instanceof EntityPlayerMP)) return;
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        StaffStealth.update(serverPlayer);
        if (TimeStop.blocked(player)) return;
        ItemStack staff = StaffSettings.held(player);
        boolean hasStaff = StaffSettings.isStaff(staff);
        StaffPotionEffects.apply(serverPlayer, staff);
        updateReach(serverPlayer, hasStaff);
        processMining(serverPlayer);
        Boost boost = BOOSTS.get(player.getUniqueID());
        if (boost != null && --boost.remaining <= 0) clearBoost(player);
        if (player.ticksExisted % 10 == 0) {
            deliverLeaf(serverPlayer);
            if (hasStaff) StaffFluidAbsorption.tick(serverPlayer, staff);
            if (hasStaff && StaffSettings.enabled(staff, MAGNET)) {
                AxisAlignedBB area = toolRange(player, "beef_magnet_range_");
                for (EntityItem drop : player.world.getEntitiesWithinAABB(EntityItem.class, area,
                        item -> !item.cannotPickup())) drop.onCollideWithPlayer(player);
            }
        }
        if (hasStaff && StaffSettings.enabled(staff, AURA) && !StaffSettings.enabled(staff, PROTECT_LIST)
                && !StaffFlight.interactionsBlocked(player)
                && player.ticksExisted % toolInt("beef_kill_aura_interval") == 0
                && player.getCooledAttackStrength(0.5F) >= 1.0F) {
            List<EntityLivingBase> targets = player.world.getEntitiesWithinAABB(EntityLivingBase.class,
                    toolRange(player, "beef_aoe_damage_range_"),
                    mob -> mob instanceof IMob && eligibleTarget(player, mob) && player.canEntityBeSeen(mob));
            targets.stream().min(java.util.Comparator.comparingDouble(player::getDistanceSq))
                    .ifPresent(serverPlayer::attackTargetEntityWithCurrentItem);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void interaction(PlayerInteractEvent event) {
        if (!event.isCancelable()) return;
        Entity target = null;
        if (event instanceof PlayerInteractEvent.EntityInteract) target = ((PlayerInteractEvent.EntityInteract) event).getTarget();
        if (event instanceof PlayerInteractEvent.EntityInteractSpecific) target = ((PlayerInteractEvent.EntityInteractSpecific) event).getTarget();
        if (StaffFlight.interactionsBlocked(event.getEntityPlayer()) || StaffStealth.hidden(target)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void rightEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || !StaffSettings.isStaff(event.getItemStack())) return;
        if (StaffCombat.interact(event.getEntityPlayer(), event.getTarget(), event.getItemStack())) {
            event.setCancellationResult(EnumActionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (!event.getEntityPlayer().isSneaking()) return;
        if (event.getEntityPlayer() instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
            boolean changed = StaffLoot.refresh(player, event.getTarget(), event.getItemStack());
            if (!changed && StaffConfig.acceleration && (event.getTarget() instanceof EntityPlayer
                    || StaffSettings.enabled(event.getItemStack(), ACCELERATE)
                    || StaffSettings.enabled(event.getItemStack(), BASE_ENTITY_ACCELERATION)
                    || StaffSettings.enabled(event.getItemStack(), BASE_ACCELERATION))) {
                StaffAcceleration.useEntity(player, event.getTarget(), event.getItemStack());
                changed = true;
            }
            if (!changed) return;
        } else if (!StaffSettings.enabled(event.getItemStack(), ACCELERATE)
                && !StaffSettings.enabled(event.getItemStack(), BASE_ACCELERATION)
                && !StaffSettings.enabled(event.getItemStack(), BASE_ENTITY_ACCELERATION)
                && !StaffSettings.enabled(event.getItemStack(), REFRESH_LOOT)) {
            return;
        }
        event.setCancellationResult(EnumActionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void attackTarget(AttackEntityEvent event) {
        if (StaffFlight.interactionsBlocked(event.getEntityPlayer()) || StaffStealth.hidden(event.getTarget())) {
            event.setCanceled(true);
        }
        if (event.isCanceled() || !(event.getEntityPlayer() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        ItemStack staff = player.getHeldItemMainhand();
        if (StaffSettings.isStaff(staff) && !StaffSettings.enabled(staff, PROTECT_LIST)
                && StaffSettings.enabled(staff, FORCE_KILL) && StaffCombat.forceKill(player, event.getTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void areaDamage(AttackEntityEvent event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !(event.getTarget() instanceof EntityLivingBase)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        ItemStack staff = player.getHeldItemMainhand();
        if (!StaffSettings.isStaff(staff) || !StaffSettings.enabled(staff, AREA_DAMAGE) || StaffSettings.enabled(staff, PROTECT_LIST)
                || !AREA_ATTACK.add(player.getUniqueID())) return;
        Entity primary = event.getTarget();
        try {
            List<EntityLivingBase> targets = player.world.getEntitiesWithinAABB(EntityLivingBase.class,
                    toolRange(primary, "beef_aoe_damage_range_"),
                    mob -> mob != primary && eligibleTarget(player, mob) && player.canEntityBeSeen(mob));
            targets.sort(java.util.Comparator.comparingDouble(primary::getDistanceSq));
            float damage = (float) player.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).getAttributeValue()
                    * player.getCooledAttackStrength(0.5F);
            int count = Math.min(targets.size(), toolInt("beef_aoe_damage_max_targets"));
            for (int i = 0; i < count; i++) targets.get(i).attackEntityFrom(net.minecraft.util.DamageSource.causePlayerDamage(player), damage);
        } finally {
            AREA_ATTACK.remove(player.getUniqueID());
        }
    }

    private static boolean eligibleTarget(EntityPlayer player, EntityLivingBase mob) {
        return !(mob instanceof EntityPlayer) && mob.isEntityAlive() && !player.isOnSameTeam(mob)
                && !player.isRidingSameEntity(mob)
                && !StaffRules.protectedMob(player, mob)
                && (!(mob instanceof IEntityOwnable) || !player.getUniqueID().equals(((IEntityOwnable) mob).getOwnerId()));
    }

    private static int toolInt(String key) { return PortConfig.MOD_SERVER.integer("beef_tool." + key); }

    private static AxisAlignedBB toolRange(Entity center, String prefix) {
        return center.getEntityBoundingBox().grow(toolInt(prefix + "x"), toolInt(prefix + "y"), toolInt(prefix + "z"));
    }

    private static void updateReach(EntityPlayer player, boolean hasStaff) {
        IAttributeInstance reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
        double distance = PortConfig.MOD_SERVER.number("beef_tool.beef_tool_block_interaction_range");
        double addition = hasStaff ? Math.max(0, distance - reach.getBaseValue()) : 0;
        AttributeModifier current = reach.getModifier(REACH);
        if (current != null && current.getAmount() == addition) return;
        if (current != null) reach.removeModifier(current);
        if (addition > 0) reach.applyModifier(new AttributeModifier(REACH, "Chronoshift Staff reach", addition, 0).setSaved(false));
    }

    @SubscribeEvent
    public void protect(LivingAttackEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) event.getEntityLiving();
            if (!StaffSettings.carried(player, PROTECT).isEmpty()) event.setCanceled(true);
        } else if (event.getEntityLiving() instanceof EntityDragon) {
            EntityDragon dragon = (EntityDragon) event.getEntityLiving();
            if (dragon.isAIDisabled() && StaffSummoning.isSummoned(dragon) && !dragon.world.isRemote) {
                dragon.getPhaseManager().setPhase(PhaseList.HOVER);
            }
        }
    }

    @SubscribeEvent
    public void flyingBreakSpeed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed event) {
        EntityPlayer player = event.getEntityPlayer();
        if (!player.onGround && (player.capabilities.isFlying || player.isElytraFlying())
                && StaffSettings.isStaff(player.getHeldItemMainhand())) {
            event.setNewSpeed(event.getNewSpeed() * 5.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void blockHarvested(BlockEvent.HarvestDropsEvent event) {
        if (!(event.getHarvester() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getHarvester();
        ItemStack staff = StaffSettings.held(player);
        if (StaffSettings.isStaff(staff)) {
            if (StaffSettings.enabled(staff, SHEARS) && !event.isSilkTouching()) {
                Block block = event.getState().getBlock();
                if (block.isLeaves(event.getState(), event.getWorld(), event.getPos())) {
                    ItemStack leaves = new ItemStack(block, 1, block.damageDropped(event.getState()));
                    if (!leaves.isEmpty()) {
                        event.getDrops().clear();
                        event.getDrops().add(leaves);
                    }
                } else if (block instanceof IShearable && event.getWorld().getBlockState(event.getPos()).getBlock() == block
                        && ((IShearable) block).isShearable(staff, event.getWorld(), event.getPos())) {
                    List<ItemStack> sheared = ((IShearable) block).onSheared(staff, event.getWorld(),
                            event.getPos(), event.getFortuneLevel());
                    event.getDrops().clear();
                    event.getDrops().addAll(sheared);
                }
            }
            if (StaffSettings.enabled(staff, SMELT)) smelt(event.getDrops());
            if (event.getDropChance() == 1.0F && StaffSettings.enabled(staff, AE_STORAGE)) {
                event.getDrops().removeIf(stack -> {
                    AeStaff.storeDrop(player, staff, stack);
                    return stack.isEmpty();
                });
            }
            if (StaffSettings.enabled(staff, MAGNET) && event.getDropChance() == 1.0F) magnet(player, event.getDrops());
        }
        leafReward(player, event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void dropDragonHead(LivingDeathEvent event) {
        EntityLivingBase dragon = event.getEntityLiving();
        if (dragon.world.isRemote || !BossRewards.isEnderDragon(dragon)
                || dragon.getEntityData().getBoolean(DRAGON_HEAD_DROPPED)
                || !dragon.world.getGameRules().getBoolean("doMobLoot")) return;
        Entity source = event.getSource().getTrueSource();
        EntityPlayerMP player = source instanceof EntityPlayerMP ? (EntityPlayerMP) source
                : source == null && event.getSource().isExplosion() ? BossRewards.recentAttacker(dragon) : null;
        if (player == null || player.world != dragon.world) return;
        ItemStack staff = StaffSettings.held(player);
        if (!StaffSettings.isStaff(staff) || !StaffSettings.enabled(staff, BEHEADING)) return;
        EntityItem head = StaffCombat.head(player, dragon);
        if (head != null && (collectDrop(player, staff, head) || dragon.world.spawnEntity(head))) {
            dragon.getEntityData().setBoolean(DRAGON_HEAD_DROPPED, true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void collectMobDrops(LivingDropsEvent event) {
        Entity source = event.getSource().getTrueSource();
        if (!(source instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) source;
        ItemStack held = StaffSettings.held(player);
        if (!StaffSettings.isStaff(held)) return;
        boolean wielded = held == player.getHeldItemMainhand();
        boolean soulCapture = wielded && StaffSettings.enabled(held, SOUL_VIAL) && EnderIoSoulVials.available();
        if (wielded) StaffLoot.festiveDrops(player, event.getEntityLiving(), event.getDrops());
        if (StaffSettings.enabled(held, BEHEADING) && !BossRewards.isEnderDragon(event.getEntityLiving())) {
            EntityItem head = StaffCombat.head(player, event.getEntityLiving());
            if (head != null && event.getDrops().stream().noneMatch(drop -> drop.getItem().isItemEqual(head.getItem()))) event.getDrops().add(head);
        }
        if (wielded && StaffSettings.enabled(held, DRACONIC_SOUL)) {
            ItemStack soul = DraconicMobSouls.forMob(event.getEntityLiving());
            if (!soul.isEmpty()) StaffCombat.addCaptureDrop(event.getEntityLiving(), event.getDrops(), soul);
        }
        if (soulCapture) StaffCombat.captureSoulVial(player, event.getEntityLiving(), held, event.getDrops());
        event.getDrops().removeIf(drop -> collectDrop(player, held, drop));
        if (wielded && !soulCapture && StaffSettings.enabled(held, CAPTURE)) {
            StaffCombat.capture(player, event.getEntityLiving(), held, event.getDrops());
        }
    }

    private static boolean collectDrop(EntityPlayerMP player, ItemStack staff, EntityItem drop) {
        ItemStack stack = drop.getItem();
        AeStaff.storeDrop(player, staff, stack);
        if (!stack.isEmpty() && StaffSettings.enabled(staff, MAGNET)) player.inventory.addItemStackToInventory(stack);
        return stack.isEmpty();
    }

    static boolean allowFluidRemoval(EntityPlayerMP player, BlockPos pos, IBlockState state) {
        UUID id = player.getUniqueID();
        if (!EXTRA_MINING.add(id)) return false;
        try {
            return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(player.world, pos, state, player));
        } finally {
            EXTRA_MINING.remove(id);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void breakBlock(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getPlayer();
        if (EXTRA_MINING.contains(player.getUniqueID())) return;
        ItemStack staff = player.getHeldItemMainhand();
        if (!StaffSettings.isStaff(staff) || StaffFlight.interactionsBlocked(player)) return;
        boolean manual = StaffRules.chainHeld(player);
        if (player.isCreative() && !manual) return;
        boolean chain = StaffSettings.enabled(staff, TREE) && isLog(event.getState());
        int radius = StaffSettings.get(staff, MINING_RADIUS);
        if (!manual && !chain && radius == 0) return;
        BlockPos root = event.getPos();
        RayTraceResult hit = player.rayTrace(player.interactionManager.getBlockReachDistance(), 1.0F);
        EnumFacing face = hit != null && root.equals(hit.getBlockPos()) ? hit.sideHit : player.getHorizontalFacing().getOpposite();
        List<BlockPos> targets = manual ? manualChain(player, staff, root, face, true)
                : chain ? chainTargets(player, root, event.getState(), true) : miningPlane(player, root, event.getState(), radius);
        if (targets.isEmpty()) return;
        MINING.put(player.getUniqueID(), new Mining(player.dimension, event.getPos().toImmutable(), staff, targets));
    }

    public static void forceBreak(EntityPlayerMP player, ItemStack staff, boolean chain) {
        if (!StaffSettings.enabled(staff, FORCE_MINING) || StaffFlight.interactionsBlocked(player)) return;
        World world = player.world;
        RayTraceResult hit = player.rayTrace(player.interactionManager.getBlockReachDistance(), 1.0F);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        BlockPos root = hit.getBlockPos();
        if (!world.isBlockLoaded(root) || !world.getWorldBorder().contains(root) || world.isAirBlock(root)
                || !world.isBlockModifiable(player, root) || !player.canPlayerEdit(root, hit.sideHit, staff)) return;

        UUID id = player.getUniqueID();
        if (!EXTRA_MINING.add(id)) return;
        try {
            List<BlockPos> targets = chain ? manualChain(player, staff, root, hit.sideHit, true) : java.util.Collections.emptyList();
            if (player.interactionManager.tryHarvestBlock(root) && !targets.isEmpty()) {
                MINING.put(id, new Mining(player.dimension, root, staff, targets));
            }
        } finally {
            EXTRA_MINING.remove(id);
        }
    }

    static void appendChainPreview(EntityPlayerMP player, ItemStack tool, NBTTagCompound snapshot) {
        if (!StaffRules.chainHeld(player) || StaffFlight.interactionsBlocked(player)) return;
        int limit = toolInt("chain_mining_max_blocks");
        snapshot.setInteger("chain_limit", limit);
        snapshot.setInteger("chain_shape", StaffRules.chainShape(player).ordinal());
        RayTraceResult hit = player.rayTrace(player.interactionManager.getBlockReachDistance(), 1.0F);
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        BlockPos root = hit.getBlockPos();
        IBlockState state = player.world.getBlockState(root);
        if (state.getBlock().isAir(state, player.world, root) || state.getBlockHardness(player.world, root) < 0
                && !StaffSettings.enabled(tool, FORCE_MINING) && !player.isCreative()) return;
        List<BlockPos> blocks = manualChain(player, tool, root, hit.sideHit, true);
        snapshot.setLong("chain_origin", root.toLong());
        snapshot.setInteger("chain_count", blocks.size() + 1);
        int[] view = new int[Math.min(blocks.size(), 2048) * 3];
        for (int i = 0; i < view.length / 3; i++) {
            BlockPos pos = blocks.get(i);
            view[3 * i] = pos.getX();
            view[3 * i + 1] = pos.getY();
            view[3 * i + 2] = pos.getZ();
        }
        snapshot.setIntArray("chain_preview", view);
    }

    static List<BlockPos> manualChain(EntityPlayerMP player, ItemStack tool, BlockPos root, EnumFacing face, boolean mining) {
        World world = player.world;
        IBlockState original = world.getBlockState(root);
        if (original.getBlock().isAir(original, world, root)) return java.util.Collections.emptyList();
        List<StaffRules.BlockRule> rules = StaffRules.chainRules(player, original);
        boolean enhanced = StaffSettings.enabled(tool, TREE);
        boolean force = !mining || player.isCreative() || StaffSettings.enabled(tool, FORCE_MINING);
        int rx = toolInt("chain_mining_range_x"), ry = toolInt("chain_mining_range_y"), rz = toolInt("chain_mining_range_z");
        int limit = toolInt("chain_mining_max_blocks") - 1;
        if (limit <= 0) return java.util.Collections.emptyList();
        java.util.function.Predicate<BlockPos> matches = pos -> {
            if (Math.abs(pos.getX() - root.getX()) > rx || Math.abs(pos.getY() - root.getY()) > ry
                    || Math.abs(pos.getZ() - root.getZ()) > rz || pos.getY() < 0 || pos.getY() >= world.getHeight()
                    || !world.isBlockLoaded(pos) || !world.getWorldBorder().contains(pos)) return false;
            IBlockState state = world.getBlockState(pos);
            return !state.getBlock().isAir(state, world, pos)
                    && (state.getBlock() == original.getBlock() || rules.stream().anyMatch(rule -> rule.matches(state)))
                    && (force || state.getBlockHardness(world, pos) >= 0 && tool.canHarvestBlock(state));
        };
        ChainMiningShape shape = StaffRules.chainShape(player);
        if (shape != ChainMiningShape.SHAPELESS) return shape.targets(root, face, player.getHorizontalFacing(), limit, matches);
        List<BlockPos> result = new ArrayList<>();
        if (enhanced) {
            for (BlockPos pos : BlockPos.getAllInBoxMutable(root.add(-rx, -ry, -rz), root.add(rx, ry, rz))) {
                if (!pos.equals(root) && matches.test(pos)) result.add(pos.toImmutable());
            }
            result.sort(java.util.Comparator.comparingDouble(pos -> pos.distanceSq(root)));
            return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(root);
        queue.add(root);
        while (!queue.isEmpty() && result.size() < limit) {
            BlockPos next = queue.removeFirst();
            for (BlockPos pos : BlockPos.getAllInBoxMutable(next.add(-1, -1, -1), next.add(1, 1, 1))) {
                if (seen.contains(pos)) continue;
                BlockPos stable = pos.toImmutable();
                seen.add(stable);
                if (!matches.test(stable)) continue;
                queue.add(stable);
                result.add(stable);
                if (result.size() == limit) break;
            }
        }
        return result;
    }

    static List<BlockPos> chainTargets(EntityPlayerMP player, BlockPos root, IBlockState original, boolean enhanced) {
        World world = player.world;
        List<StaffRules.BlockRule> rules = enhanced ? StaffRules.chainRules(player, original) : java.util.Collections.emptyList();
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> results = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(root);
        seen.add(root);
        int radiusX = toolInt("chain_mining_range_x");
        int radiusY = toolInt("chain_mining_range_y");
        int radiusZ = toolInt("chain_mining_range_z");
        int limit = toolInt("chain_mining_max_blocks");
        while (!queue.isEmpty() && results.size() < limit) {
            BlockPos next = queue.removeFirst();
            if (!next.equals(root)) results.add(next);
            for (BlockPos adjacent : BlockPos.getAllInBox(next.add(-1, -1, -1), next.add(1, 1, 1))) {
                BlockPos pos = adjacent.toImmutable();
                if (!enhanced && pos.distanceSq(next) != 1 || pos.getY() < 0 || pos.getY() >= world.getHeight()) continue;
                if (Math.abs(pos.getX() - root.getX()) <= radiusX && Math.abs(pos.getY() - root.getY()) <= radiusY
                        && Math.abs(pos.getZ() - root.getZ()) <= radiusZ && seen.add(pos) && world.isBlockLoaded(pos)) {
                    IBlockState state = world.getBlockState(pos);
                    if (state.getBlock() == original.getBlock() || rules.stream().anyMatch(rule -> rule.matches(state))) queue.add(pos);
                }
            }
        }
        return results;
    }

    private static List<BlockPos> miningPlane(EntityPlayerMP player, BlockPos root, IBlockState state, int radius) {
        List<BlockPos> result = new ArrayList<>();
        EnumFacing.Axis axis = EnumFacing.getFacingFromVector((float) player.getLookVec().x,
                (float) player.getLookVec().y, (float) player.getLookVec().z).getAxis();
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                if (a == 0 && b == 0) continue;
                BlockPos pos = axis == EnumFacing.Axis.Y ? root.add(a, 0, b)
                        : axis == EnumFacing.Axis.X ? root.add(0, a, b) : root.add(a, b, 0);
                if (player.world.isBlockLoaded(pos) && player.world.getBlockState(pos).getBlock() == state.getBlock()) {
                    result.add(pos);
                }
            }
        }
        return result;
    }

    private static void processMining(EntityPlayerMP player) {
        UUID id = player.getUniqueID();
        Mining mining = MINING.remove(id);
        if (mining == null || mining.dimension != player.dimension || player.getHeldItemMainhand() != mining.staff
                || !player.world.isAirBlock(mining.root) || !EXTRA_MINING.add(id)) return;
        try {
            int end = Math.min(mining.targets.size(), mining.next + 128);
            for (; mining.next < end; mining.next++) {
                BlockPos pos = mining.targets.get(mining.next);
                if (player.world.isBlockLoaded(pos) && player.world.isBlockModifiable(player, pos)
                        && (player.world.getBlockState(pos).getBlockHardness(player.world, pos) >= 0
                        || player.isCreative() || StaffSettings.enabled(mining.staff, FORCE_MINING))
                        && !player.world.isAirBlock(pos)) player.interactionManager.tryHarvestBlock(pos);
            }
            if (mining.next < mining.targets.size()) MINING.put(id, mining);
        } finally {
            EXTRA_MINING.remove(id);
        }
    }

    private static boolean isLog(IBlockState state) {
        Block block = state.getBlock();
        if (block instanceof BlockLog) return true;
        for (int id : OreDictionary.getOreIDs(new ItemStack(block, 1, block.getMetaFromState(state)))) {
            if ("logWood".equals(OreDictionary.getOreName(id))) return true;
        }
        return false;
    }

    public static boolean harvestCrop(EntityPlayer player, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        IBlockState replanted;
        if (block instanceof BlockCrops && ((BlockCrops) block).isMaxAge(state)) replanted = ((BlockCrops) block).withAge(0);
        else if (block instanceof net.minecraft.block.BlockNetherWart && state.getValue(net.minecraft.block.BlockNetherWart.AGE) == 3)
            replanted = state.withProperty(net.minecraft.block.BlockNetherWart.AGE, 0);
        else if (block instanceof net.minecraft.block.BlockCocoa && state.getValue(net.minecraft.block.BlockCocoa.AGE) == 2)
            replanted = state.withProperty(net.minecraft.block.BlockCocoa.AGE, 0);
        else return false;
        World world = player.world;
        if (!world.isRemote) {
            NonNullList<ItemStack> drops = NonNullList.create();
            ItemStack staff = StaffSettings.held(player);
            block.getDrops(drops, world, pos, state, StaffSettings.get(staff, FORTUNE));
            ItemStack seed = block.getItem(world, pos, state);
            for (ItemStack drop : drops) {
                if (drop.isItemEqual(seed)) {
                    drop.shrink(1);
                    break;
                }
            }
            if (!world.setBlockState(pos, replanted, 3)) return false;
            for (ItemStack drop : drops) {
                if (player instanceof EntityPlayerMP) AeStaff.storeDrop((EntityPlayerMP) player, staff, drop);
                if (!drop.isEmpty() && StaffSettings.enabled(staff, MAGNET)) player.inventory.addItemStackToInventory(drop);
                if (!drop.isEmpty()) Block.spawnAsEntity(world, pos, drop);
            }
        }
        return true;
    }

    public static void shortTeleport(EntityPlayerMP player) {
        Vec3d look = player.getLookVec();
        World world = player.world;
        for (int distance = toolInt("beef_short_teleport_range"); distance >= 2; distance--) {
            Vec3d offset = look.scale(distance);
            Vec3d target = player.getPositionVector().add(offset);
            BlockPos pos = new BlockPos(target);
            AxisAlignedBB bounds = player.getEntityBoundingBox().offset(offset);
            if (!world.isBlockLoaded(pos) || !world.getWorldBorder().contains(pos) || target.y < 1.0
                    || target.y + player.height > world.getHeight() || !world.getCollisionBoxes(player, bounds).isEmpty()) continue;
            player.connection.setPlayerLocation(target.x, target.y, target.z, player.rotationYaw, player.rotationPitch);
            player.fallDistance = 0.0F;
            return;
        }
    }

    public static void hint(EntityPlayerMP player, ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && !tag.getBoolean("UselessHint")) {
            tag.setBoolean("UselessHint", true);
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.staff_hint"), true);
        }
    }

    public static boolean markEnchanter(EntityPlayer player, BlockPos pos, ItemStack staff) {
        if (player.world.getBlockState(pos).getBlock() != Blocks.ENCHANTING_TABLE) return false;
        TileEntity table = player.world.getTileEntity(pos);
        if (!player.world.isRemote && table != null) {
            int boost = StaffSettings.get(staff, ENCHANT_BOOST);
            if (boost == 0) table.getTileData().removeTag(ENCHANTMENT_BOOST);
            else table.getTileData().setInteger(ENCHANTMENT_BOOST, boost);
            table.markDirty();
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.enchant_boost", boost), true);
        }
        return true;
    }

    @SubscribeEvent
    public void enchant(EnchantmentLevelSetEvent event) {
        TileEntity table = event.getWorld().getTileEntity(event.getPos());
        if (table != null && event.getLevel() > 0) {
            event.setLevel(event.getLevel() + table.getTileData().getInteger(ENCHANTMENT_BOOST));
        }
    }

    public static void boost(EntityPlayerMP target, int speed) {
        clearBoost(target);
        if (speed == 0) return;
        int amplifier = Math.max(0, Integer.numberOfTrailingZeros(Integer.highestOneBit(speed)) - 1);
        BOOSTS.put(target.getUniqueID(), new Boost(amplifier, copyEffect(target, MobEffects.SPEED),
                copyEffect(target, MobEffects.HASTE)));
        target.addPotionEffect(new PotionEffect(MobEffects.SPEED, 600, amplifier));
        target.addPotionEffect(new PotionEffect(MobEffects.HASTE, 600, amplifier));
        target.sendStatusMessage(new TextComponentTranslation("message.useless_mod.player_boost", speed), true);
    }

    private static PotionEffect copyEffect(EntityPlayer target, Potion potion) {
        PotionEffect effect = target.getActivePotionEffect(potion);
        return effect == null ? null : new PotionEffect(effect);
    }

    private static void clearBoost(EntityPlayer target) {
        Boost previous = BOOSTS.remove(target.getUniqueID());
        if (previous == null) return;
        restoreEffect(target, MobEffects.SPEED, previous.speed, previous);
        restoreEffect(target, MobEffects.HASTE, previous.haste, previous);
    }

    private static void restoreEffect(EntityPlayer target, Potion potion, PotionEffect original, Boost boost) {
        PotionEffect active = target.getActivePotionEffect(potion);
        if (active != null && active.getAmplifier() == boost.amplifier && active.getDuration() <= 600) {
            target.removePotionEffect(potion);
        }
        int elapsed = 600 - boost.remaining;
        if (original != null && original.getDuration() > elapsed) {
            target.addPotionEffect(new PotionEffect(potion, original.getDuration() - elapsed, original.getAmplifier(),
                    original.getIsAmbient(), original.doesShowParticles()));
        }
    }

    private static NBTTagCompound playerData(EntityPlayer player) {
        NBTTagCompound root = player.getEntityData();
        if (!root.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) root.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        return root.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    private static void leafReward(EntityPlayerMP player, BlockEvent.HarvestDropsEvent event) {
        if (!StaffConfig.leafDrop || player.isCreative()
                || !event.getState().getBlock().isLeaves(event.getState(), event.getWorld(), event.getPos())) return;
        NBTTagCompound data = playerData(player);
        if (data.hasKey(LEAF) || player.world.rand.nextDouble() >= StaffConfig.leafProbability) return;
        data.setBoolean(LEAF, false);
        Advancement advancement = player.getServer().getAdvancementManager().getAdvancement(ModContent.id("staff_leaf_drop"));
        if (advancement != null) player.getAdvancements().grantCriterion(advancement, "main");
        deliverLeaf(player);
    }

    private static void deliverLeaf(EntityPlayerMP player) {
        NBTTagCompound data = playerData(player);
        if (!data.hasKey(LEAF) || data.getBoolean(LEAF)) return;
        ItemStack reward = new ItemStack(ModContent.STAFF);
        ChronoshiftStaff.updateEnchants(reward);
        if (player.inventory.addItemStackToInventory(reward) && reward.isEmpty()) {
            data.setBoolean(LEAF, true);
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.leaf_reward"), false);
        }
    }

    private static void magnet(EntityPlayerMP player, Collection<ItemStack> drops) {
        drops.removeIf(stack -> {
            player.inventory.addItemStackToInventory(stack);
            return stack.isEmpty();
        });
    }

    private static void smelt(List<ItemStack> drops) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack raw : drops) {
            ItemStack cooked = FurnaceRecipes.instance().getSmeltingResult(raw);
            if (cooked.isEmpty()) {
                items.add(raw);
            } else {
                int amount = raw.getCount() * cooked.getCount();
                while (amount > 0) {
                    ItemStack item = cooked.copy();
                    item.setCount(Math.min(amount, cooked.getMaxStackSize()));
                    amount -= item.getCount();
                    items.add(item);
                }
            }
        }
        drops.clear();
        drops.addAll(items);
    }

    private static final class Mining {
        private final int dimension;
        private final BlockPos root;
        private final ItemStack staff;
        private final List<BlockPos> targets;
        private int next;

        private Mining(int dimension, BlockPos root, ItemStack staff, List<BlockPos> targets) {
            this.dimension = dimension;
            this.root = root;
            this.staff = staff;
            this.targets = targets;
        }
    }

    private static final class Boost {
        private final int amplifier;
        private final PotionEffect speed;
        private final PotionEffect haste;
        private int remaining = 600;

        private Boost(int amplifier, PotionEffect speed, PotionEffect haste) {
            this.amplifier = amplifier;
            this.speed = speed;
            this.haste = haste;
        }
    }
}
