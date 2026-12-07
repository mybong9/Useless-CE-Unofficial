package com.sorrowmist.useless.staff;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

public final class AeLinkData extends WorldSavedData {
    private static final String NAME = "useless_staff_ae_links";
    final List<Link> links = new ArrayList<>();

    public AeLinkData(String name) { super(name); }

    static AeLinkData get(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getMapStorage();
        AeLinkData data = (AeLinkData) storage.getOrLoadData(AeLinkData.class, NAME);
        if (data == null) {
            data = new AeLinkData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    Link forTarget(int dimension, BlockPos pos) {
        for (Link link : links) {
            if (link.targetDimension == dimension && link.target.equals(pos)) return link;
        }
        return null;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        links.clear();
        NBTTagList entries = tag.getTagList("links", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            BlockPos target = BlockPos.fromLong(entry.getLong("target"));
            int dimension = entry.getInteger("target_dimension");
            if (forTarget(dimension, target) == null) {
                links.add(new Link(entry.getInteger("access_dimension"), BlockPos.fromLong(entry.getLong("access")),
                        dimension, target));
            }
        }
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList entries = new NBTTagList();
        for (Link link : links) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("access_dimension", link.accessDimension);
            entry.setLong("access", link.access.toLong());
            entry.setInteger("target_dimension", link.targetDimension);
            entry.setLong("target", link.target.toLong());
            entries.appendTag(entry);
        }
        tag.setTag("links", entries);
        return tag;
    }

    static final class Link {
        final int accessDimension, targetDimension;
        final BlockPos access, target;

        Link(int accessDimension, BlockPos access, int targetDimension, BlockPos target) {
            this.accessDimension = accessDimension;
            this.access = access.toImmutable();
            this.targetDimension = targetDimension;
            this.target = target.toImmutable();
        }

        boolean boundTo(int dimension, BlockPos position) {
            return accessDimension == dimension && access.equals(position);
        }
    }
}
