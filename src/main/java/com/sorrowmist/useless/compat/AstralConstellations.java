package com.sorrowmist.useless.compat;

import com.sorrowmist.useless.network.ModNetwork;
import hellfirepvp.astralsorcery.common.constellation.ConstellationRegistry;
import hellfirepvp.astralsorcery.common.constellation.IConstellation;
import hellfirepvp.astralsorcery.common.constellation.distribution.WorldSkyHandler;
import hellfirepvp.astralsorcery.common.data.DataActiveCelestials;
import hellfirepvp.astralsorcery.common.data.SyncDataHolder;
import hellfirepvp.astralsorcery.common.data.config.Config;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

public final class AstralConstellations {
    public static final String MOD_ID = "astralsorcery";
    private static final Map<WorldSkyHandler, Applied> APPLIED = Collections.synchronizedMap(new WeakHashMap<>());
    private static NBTTagCompound clientSelection = new NBTTagCompound();

    public static List<String> choices() {
        return ConstellationRegistry.getAllConstellations().stream().map(IConstellation::getUnlocalizedName)
                .collect(Collectors.toList());
    }

    public static void receive(NBTTagCompound selection) {
        clientSelection = selection;
    }

    public static String current(World world) {
        if (!world.provider.hasSkyLight()) return "";
        NBTTagCompound selection = world.isRemote ? clientSelection : DaySelection.get(world).tag;
        return selection.getLong("day") == day(world) && selection.getInteger("dimension") == world.provider.getDimension()
                ? selection.getString("constellation") : "";
    }

    private static long day(World world) {
        return world.getWorldTime() / Config.dayLength;
    }

    public static void apply(EntityPlayerMP player, String name) {
        World world = player.getServerWorld();
        IConstellation constellation = ConstellationRegistry.getConstellationByName(name);
        if (constellation == null) return;
        if (!world.provider.hasSkyLight()) {
            player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.constellation_no_sky"), true);
            return;
        }
        DaySelection selection = DaySelection.get(world);
        selection.tag.setLong("day", day(world));
        selection.tag.setInteger("dimension", world.provider.getDimension());
        selection.tag.setString("constellation", name);
        selection.markDirty();
        for (EntityPlayer watcher : world.playerEntities) sync(watcher);
        player.sendStatusMessage(new TextComponentTranslation("message.useless_mod.constellation_applied",
                new TextComponentTranslation(name)), true);
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.player);
    }

    @SubscribeEvent
    public void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.player);
    }

    private static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ModNetwork.syncConstellation((EntityPlayerMP) player, DaySelection.get(player.world).tag);
        }
    }

    public static void afterSkyTick(WorldSkyHandler sky, World world, LinkedList<IConstellation> active,
                                    Map<IConstellation, Float> distribution) {
        String name = current(world);
        Applied previous = APPLIED.get(sky);
        // Astral Sorcery replaces the distribution map when it calculates a new day.
        boolean sameNativeDay = previous != null && previous.distribution == distribution;
        if (sameNativeDay && previous.constellation.getUnlocalizedName().equals(name)) return;

        if (previous != null) {
            APPLIED.remove(sky);
            if (sameNativeDay) {
                if (previous.added) active.remove(previous.constellation);
                if (previous.strength == null) distribution.remove(previous.constellation);
                else distribution.put(previous.constellation, previous.strength);
            }
        }

        IConstellation selected = name.isEmpty() ? null : ConstellationRegistry.getConstellationByName(name);
        if (selected != null) {
            boolean added = !active.contains(selected);
            if (added) active.addLast(selected);
            Float initial = distribution.put(selected, 1.0F);
            APPLIED.put(sky, new Applied(selected, added, distribution, initial));
        }
        if (selected == null && !sameNativeDay) return;
        if (world.isRemote) {
            if (sky.getConstellationPositionMapping() != null) sky.getConstellationPositionMapping().updatePositions(active);
        } else {
            DataActiveCelestials data = SyncDataHolder.getDataServer("AstralConstellations");
            if (data != null) data.setNewConstellations(world.provider.getDimension(), active);
        }
    }

    private static final class Applied {
        final IConstellation constellation;
        final boolean added;
        final Map<IConstellation, Float> distribution;
        final Float strength;

        Applied(IConstellation constellation, boolean added, Map<IConstellation, Float> distribution, Float strength) {
            this.constellation = constellation;
            this.added = added;
            this.distribution = distribution;
            this.strength = strength;
        }
    }

    public static final class DaySelection extends WorldSavedData {
        private static final String NAME = "useless_as_constellation";
        private NBTTagCompound tag = new NBTTagCompound();

        public DaySelection(String name) { super(name); }

        static DaySelection get(World world) {
            MapStorage storage = world.getPerWorldStorage();
            DaySelection data = (DaySelection) storage.getOrLoadData(DaySelection.class, NAME);
            if (data == null) {
                data = new DaySelection(NAME);
                storage.setData(NAME, data);
            }
            return data;
        }

        @Override public void readFromNBT(NBTTagCompound nbt) { tag = nbt.getCompoundTag("selection"); }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setTag("selection", tag);
            return nbt;
        }
    }
}
