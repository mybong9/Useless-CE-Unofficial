package com.sorrowmist.useless;

import com.sorrowmist.useless.compat.AstralConstellations;
import com.sorrowmist.useless.compat.ImmersiveEngineeringVeins;
import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.staff.StaffConfig;
import com.sorrowmist.useless.staff.AeStaff;
import com.sorrowmist.useless.staff.StaffLogistics;
import com.sorrowmist.useless.staff.StaffToolEvents;
import com.sorrowmist.useless.staff.TimeStop;
import com.sorrowmist.useless.world.dimension.PlatformType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = UselessMod.ID, name = "Useless Mod", acceptedMinecraftVersions = "[1.12.2]",
        guiFactory = "com.sorrowmist.useless.client.UselessConfigFactory",
        dependencies = "after:bloodmagic;after:immersiveengineering;after:astralsorcery")
public final class UselessMod {
    public static final String ID = "useless_mod";
    public static final Logger LOG = LogManager.getLogger(ID);

    @SidedProxy(clientSide = "com.sorrowmist.useless.client.ClientProxy", serverSide = "com.sorrowmist.useless.CommonProxy")
    public static CommonProxy proxy;
    private Configuration legacy;

    @Mod.EventHandler
    public void setup(FMLPreInitializationEvent event) {
        legacy = new Configuration(event.getSuggestedConfigurationFile());
        legacy.load();
        PortConfig.initialize(event.getModConfigurationDirectory(), legacy);
        StaffConfig.apply();
        PlatformType.register();
        ModNetwork.register();
        MinecraftForge.EVENT_BUS.register(new StaffToolEvents());
        if (Loader.isModLoaded(AstralConstellations.MOD_ID)) MinecraftForge.EVENT_BUS.register(new AstralConstellations());
        MinecraftForge.EVENT_BUS.register(this);
        proxy.setup();
    }

    @Mod.EventHandler
    public void worldConfig(FMLServerStartingEvent event) {
        PortConfig.loadWorld(event.getServer(), legacy);
        StaffConfig.apply();
        if (Loader.isModLoaded(ImmersiveEngineeringVeins.MOD_ID)) ImmersiveEngineeringVeins.enablePlatformVeins();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            TimeStop.tick(server);
            AeStaff.tick(server);
            StaffLogistics.tick(server);
        }
    }

    @Mod.EventHandler
    public void shutdown(FMLServerStoppedEvent event) {
        if (Loader.isModLoaded(ImmersiveEngineeringVeins.MOD_ID)) ImmersiveEngineeringVeins.restoreWhitelists();
        AeStaff.clearChannelOverride();
        TimeStop.clear(FMLCommonHandler.instance().getMinecraftServerInstance());
    }
}
