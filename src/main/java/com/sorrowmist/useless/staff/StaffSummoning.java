package com.sorrowmist.useless.staff;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.MultiPartEntityPart;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

public final class StaffSummoning {
    private static final String OWNER = "UselessStaffSummoner";
    private StaffSummoning() {}

    public static boolean summonable(EntityEntry entry) {
        return entry != null && EntityLiving.class.isAssignableFrom(entry.getEntityClass());
    }

    static boolean isSummoned(Entity entity) {
        return entity.getEntityData().hasUniqueId(OWNER);
    }

    static void positionFrozenDragon(EntityDragon dragon) {
        // Vanilla skips hitbox placement along with flight AI.
        float yaw = dragon.rotationYaw * ((float) Math.PI / 180.0F);
        float forwardX = MathHelper.sin(yaw);
        float forwardZ = -MathHelper.cos(yaw);
        positionPart(dragon.dragonPartHead, dragon, forwardX * 6.5, -1, forwardZ * 6.5);
        positionPart(dragon.dragonPartNeck, dragon, forwardX * 5.5, -1, forwardZ * 5.5);
        positionPart(dragon.dragonPartBody, dragon, forwardX * 0.5, 0, forwardZ * 0.5);
        positionPart(dragon.dragonPartWing1, dragon, -forwardZ * 4.5, 2, forwardX * 4.5);
        positionPart(dragon.dragonPartWing2, dragon, forwardZ * 4.5, 2, -forwardX * 4.5);
        positionPart(dragon.dragonPartTail1, dragon, -forwardX * 3.5, 1.5, -forwardZ * 3.5);
        positionPart(dragon.dragonPartTail2, dragon, -forwardX * 5.5, 1.5, -forwardZ * 5.5);
        positionPart(dragon.dragonPartTail3, dragon, -forwardX * 7.5, 1.5, -forwardZ * 7.5);
    }

    private static void positionPart(MultiPartEntityPart part, EntityDragon dragon, double x, double y, double z) {
        part.setPosition(dragon.posX + x, dragon.posY + y, dragon.posZ + z);
        part.prevPosX = part.lastTickPosX = part.posX;
        part.prevPosY = part.lastTickPosY = part.posY;
        part.prevPosZ = part.lastTickPosZ = part.posZ;
    }

    public static void summon(EntityPlayerMP player, ItemStack staff, String ids) {
        if (!StaffConfig.summon || !StaffSettings.enabled(staff, StaffSettings.Option.SUMMON)
                || StaffFlight.interactionsBlocked(player) || ids.length() > 4096) return;
        WorldServer world = player.getServerWorld();
        Set<ResourceLocation> unique = new LinkedHashSet<>();
        for (String id : ids.split("\n", 33)) {
            if (id.isEmpty() || id.length() > 128) continue;
            ResourceLocation key = new ResourceLocation(id);
            if (summonable(ForgeRegistries.ENTITIES.getValue(key))) unique.add(key);
            if (unique.size() >= 32) break;
        }
        Vec3d ahead = player.getPositionVector().add(player.getLookVec().scale(3.0));
        int spawned = 0;
        for (ResourceLocation id : unique) {
            Entity entity = EntityList.createEntityByIDFromName(id, world);
            if (!(entity instanceof EntityLiving)) continue;
            EntityLiving living = (EntityLiving) entity;
            for (int attempt = 0; attempt < 24; attempt++) {
                int index = spawned + attempt;
                double angle = index * 2.399963229728653;
                double radius = Math.sqrt(index) * 1.55;
                double x = ahead.x + Math.cos(angle) * radius;
                double z = ahead.z + Math.sin(angle) * radius;
                BlockPos guess = new BlockPos(x, player.posY, z);
                if (!world.isBlockLoaded(guess) || !world.getWorldBorder().contains(guess)
                        || !world.isBlockModifiable(player, guess)) continue;
                double y = guess.getY();
                living.setLocationAndAngles(x, y + 0.01, z, player.rotationYaw, 0.0F);
                if (!world.checkNoEntityCollision(living.getEntityBoundingBox())
                        || !world.getCollisionBoxes(living, living.getEntityBoundingBox()).isEmpty()) continue;
                living.onInitialSpawn(world.getDifficultyForLocation(guess), null);
                living.setNoAI(true);
                if (living instanceof EntityDragon) positionFrozenDragon((EntityDragon) living);
                living.enablePersistence();
                living.getEntityData().setUniqueId(OWNER, player.getUniqueID());
                if (world.spawnEntity(living)) spawned++;
                break;
            }
        }
        player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.summoned", spawned), true);
    }

    public static void recall(EntityPlayerMP player) {
        int removed = 0;
        for (WorldServer world : player.getServer().worlds) {
            for (Entity entity : new java.util.ArrayList<>(world.loadedEntityList)) {
                if (entity.isEntityAlive() && isSummoned(entity)
                        && player.getUniqueID().equals(entity.getEntityData().getUniqueId(OWNER))) {
                    entity.setDead();
                    removed++;
                }
            }
        }
        player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.recalled", removed), true);
    }
}
