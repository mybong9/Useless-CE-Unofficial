package com.sorrowmist.useless;

import com.sorrowmist.useless.staff.StaffConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

public class CommonProxy {
    public void setup() {}
    public void receive(int action, NBTTagCompound payload) {}
    public boolean clientPhaseAllowed() { return StaffConfig.phase; }
    public boolean clientFlightAllowed() { return true; }
    public boolean isStaffStealthActive(EntityPlayer player) { return false; }
    public float clientFlightSpeed() { return 0.05F; }
}
