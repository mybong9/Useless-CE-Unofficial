package com.sorrowmist.useless.client;

import com.sorrowmist.useless.compat.AstralConstellations;
import com.sorrowmist.useless.CommonProxy;
import com.sorrowmist.useless.ModContent;
import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.config.PortConfig;
import com.sorrowmist.useless.network.ModNetwork;
import com.sorrowmist.useless.staff.StaffSettings;
import com.sorrowmist.useless.staff.StaffStealth;
import com.sorrowmist.useless.world.dimension.PlatformType;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

public final class ClientProxy extends CommonProxy {
    private static final String KEYS = "key.categories.useless_mod";
    private static final String IRIS_RELOAD = "iris.keybind.reload";
    private static final KeyBinding TOOL = new KeyBinding("key.useless_mod.tool", Keyboard.KEY_G, KEYS);
    private static final KeyBinding CONFIG = new KeyBinding("key.useless_mod.staff", Keyboard.KEY_X, KEYS);
    private static final KeyBinding PAUSE = new KeyBinding("key.useless_mod.pause", Keyboard.KEY_P, KEYS);
    private static final KeyBinding PHASE = new KeyBinding("key.useless_mod.phase", Keyboard.KEY_NONE, KEYS);
    private static final KeyBinding AUTO_CLICK = new KeyBinding("key.useless_mod.toggle_auto_click", Keyboard.KEY_NONE, KEYS);
    private static final KeyBinding CHAIN = new KeyBinding("key.useless_mod.chain_mining", Keyboard.KEY_TAB, KEYS);
    private static final KeyBinding FORCE_BREAK = new KeyBinding("key.useless_mod.trigger_force_mining", Keyboard.KEY_R, KEYS);
    static NBTTagCompound snapshot = new NBTTagCompound();
    private static long lastUpdate;
    private static long snapshotTick;
    private java.lang.reflect.Field cloudTicks;
    private Method rightClick;
    static boolean autoClick;
    private boolean heldChain;
    private final Set<Integer> hiddenPlayers = new HashSet<>();
    private WorldClient stealthWorld;

    @Override
    public void setup() {
        ClientRegistry.registerKeyBinding(TOOL);
        ClientRegistry.registerKeyBinding(CONFIG);
        ClientRegistry.registerKeyBinding(PAUSE);
        ClientRegistry.registerKeyBinding(PHASE);
        ClientRegistry.registerKeyBinding(AUTO_CLICK);
        ClientRegistry.registerKeyBinding(CHAIN);
        ClientRegistry.registerKeyBinding(FORCE_BREAK);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void receive(int action, NBTTagCompound payload) {
        Minecraft client = Minecraft.getMinecraft();
        client.addScheduledTask(() -> {
            if (action == ModNetwork.STATE) {
                snapshot = payload;
                lastUpdate = System.currentTimeMillis();
                if (client.world != null) snapshotTick = client.world.getTotalWorldTime();
            } else if (action == ModNetwork.DIMENSION) {
                int id = payload.getInteger("type");
                if (id >= 0 && id < PlatformType.values().length) {
                    client.displayGuiScreen(new DimensionScreen(PlatformType.values()[id], payload.getCompoundTag("config"),
                            payload.getBoolean("entering")));
                }
            } else if (action == ModNetwork.LOGISTICS) {
                client.displayGuiScreen(new LogisticsScreen(payload));
            } else if (action == ModNetwork.CONSTELLATION && Loader.isModLoaded(AstralConstellations.MOD_ID)) {
                AstralConstellations.receive(payload);
            } else if (action == ModNetwork.STEALTH && client.world != null
                    && client.world.provider.getDimension() == payload.getInteger("dimension")) {
                if (stealthWorld != client.world) hiddenPlayers.clear();
                stealthWorld = client.world;
                int entityId = payload.getInteger("entity");
                if (payload.getBoolean("active")) hiddenPlayers.add(entityId);
                else hiddenPlayers.remove(entityId);
            }
        });
    }

    @Override
    public boolean clientPhaseAllowed() {
        return (snapshot.getInteger("flags") & 8) != 0 && hasSnapshot();
    }

    @Override public boolean clientFlightAllowed() { return snapshot.getBoolean("staff_flight"); }
    @Override public float clientFlightSpeed() { return snapshot.hasKey("staff_flight_speed") ? snapshot.getFloat("staff_flight_speed") : 0.05F; }

    @Override
    public boolean isStaffStealthActive(EntityPlayer player) {
        if (player == Minecraft.getMinecraft().player) return StaffStealth.enabled(player);
        return player.world == stealthWorld && hiddenPlayers.contains(player.getEntityId());
    }

    @SubscribeEvent
    public void unloadStealthWorld(WorldEvent.Unload event) {
        if (event.getWorld() == stealthWorld) {
            stealthWorld = null;
            hiddenPlayers.clear();
        }
    }

    @SubscribeEvent
    public void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            autoClick = false;
            snapshot = new NBTTagCompound();
            stealthWorld = null;
            hiddenPlayers.clear();
            if (Loader.isModLoaded(AstralConstellations.MOD_ID)) AstralConstellations.receive(new NBTTagCompound());
        });
    }

    @SubscribeEvent
    public void autoClick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !autoClick) return;
        Minecraft client = Minecraft.getMinecraft();
        if (client.player == null || client.currentScreen != null || client.isGamePaused() || client.player.isHandActive()) return;
        try {
            if (rightClick == null) rightClick = ReflectionHelper.findMethod(Minecraft.class, "rightClickMouse", "func_147121_ag");
            int clicks = PortConfig.CLIENT.integer("beef_tool.beef_autoclick_clicks_per_tick");
            for (int i = 0; i < clicks && !client.player.isHandActive() && client.currentScreen == null; i++) rightClick.invoke(client);
        } catch (IllegalAccessException | InvocationTargetException | RuntimeException error) {
            autoClick = false;
            UselessMod.LOG.warn("Stopped staff auto click", error);
        }
    }

    @SubscribeEvent
    public void chainKey(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft client = Minecraft.getMinecraft();
        if (client.player == null || client.getConnection() == null) { heldChain = false; return; }
        EnumHand hand = StaffSettings.heldHand(client.player);
        boolean now = chainActive(client);
        if (now == heldChain) return;
        heldChain = now;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("held", now);
        ModNetwork.send(ModNetwork.Action.CHAIN_HELD, hand == null ? EnumHand.MAIN_HAND : hand, tag);
    }

    @SubscribeEvent
    public void animateClouds(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !hasSnapshot()) return;
        int extra = snapshot.getInteger("sky") - 1;
        if (extra <= 0) return;
        RenderGlobal renderer = Minecraft.getMinecraft().renderGlobal;
        try {
            if (cloudTicks == null) cloudTicks = ReflectionHelper.findField(RenderGlobal.class, "cloudTickCounter", "field_72773_u");
            cloudTicks.setInt(renderer, cloudTicks.getInt(renderer) + extra);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot advance the legacy cloud animation", exception);
        }
    }

    @SubscribeEvent
    public void keys(InputEvent.KeyInputEvent event) {
        int key = Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent() ? Keyboard.getEventKey() : Keyboard.KEY_NONE;
        handleKeyInput(key);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void suppressConflictingShaderReload(InputEvent.KeyInputEvent event) {
        if (!Keyboard.getEventKeyState()) return;
        int key = Keyboard.getEventKey();
        Minecraft client = Minecraft.getMinecraft();
        if (client.player == null || client.currentScreen != null || !FORCE_BREAK.isActiveAndMatches(key)) return;
        ItemStack staff = client.player.getHeldItemMainhand();
        if (!StaffSettings.isStaff(staff) || !StaffSettings.enabled(staff, StaffSettings.Option.FORCE_MINING)) return;

        String localized = I18n.format(IRIS_RELOAD);
        for (KeyBinding binding : client.gameSettings.keyBindings) {
            if (binding.getKeyCode() != key || binding.getKeyModifier() != FORCE_BREAK.getKeyModifier()) continue;
            String description = binding.getKeyDescription();
            // Actinium's Iris backport registers the already translated key name.
            if (IRIS_RELOAD.equals(description) || localized.equals(description)
                    || "Reload Shaders".equals(description) || "重新加载光影包".equals(description)) {
                while (binding.isPressed()) {
                    // The shader handler consumes this queue at the default event priority.
                }
            }
        }
    }

    void handleKeyInput(int key) {
        Minecraft client = Minecraft.getMinecraft();
        if (client.player == null || client.currentScreen != null) return;
        if (PHASE.isPressed()) ModNetwork.send(ModNetwork.Action.PHASE, EnumHand.MAIN_HAND);
        if (AUTO_CLICK.isPressed()) autoClick = !autoClick;
        EnumHand hand = StaffSettings.heldHand(client.player);
        boolean tool = pressed(TOOL, key);
        boolean config = pressed(CONFIG, key);
        boolean pause = pressed(PAUSE, key);
        boolean forceBreak = pressed(FORCE_BREAK, key);
        if (hand == null) return;
        if (tool) client.displayGuiScreen(new ToolScreen(hand));
        else if (config) client.displayGuiScreen(new StaffScreen(hand));
        if (pause) ModNetwork.send(ModNetwork.Action.PAUSE, hand);
        if (forceBreak && hand == EnumHand.MAIN_HAND
                && StaffSettings.enabled(client.player.getHeldItemMainhand(), StaffSettings.Option.FORCE_MINING)) {
            NBTTagCompound payload = new NBTTagCompound();
            payload.setBoolean("chain", chainActive(client));
            ModNetwork.send(ModNetwork.Action.FORCE_BREAK, hand, payload);
        }
    }

    private static boolean pressed(KeyBinding binding, int key) {
        return binding.isPressed() || key != Keyboard.KEY_NONE && binding.isActiveAndMatches(key);
    }

    @SubscribeEvent
    public void mouse(MouseEvent event) {
        Minecraft client = Minecraft.getMinecraft();
        if (client.player == null || client.currentScreen != null) return;
        EnumHand hand = StaffSettings.heldHand(client.player);
        if (hand == null) return;
        if (event.getDwheel() != 0 && (client.player.isSneaking() || client.gameSettings.keyBindSneak.isKeyDown())) {
            NBTTagCompound data = new NBTTagCompound();
            data.setInteger("direction", Integer.signum(event.getDwheel()));
            ModNetwork.send(chainActive(client) ? ModNetwork.Action.CHAIN_SHAPE : ModNetwork.Action.SCROLL, hand, data);
            event.setCanceled(true);
        }
        ItemStack held = client.player.getHeldItem(hand);
        if (event.isButtonstate() && client.gameSettings.keyBindUseItem.getKeyCode() == event.getButton() - 100
                && GuiScreen.isCtrlKeyDown() && StaffSettings.enabled(held, StaffSettings.Option.PROTECT_LIST)
                && client.objectMouseOver != null && client.objectMouseOver.entityHit != null) {
            NBTTagCompound data = new NBTTagCompound();
            data.setInteger("target", client.objectMouseOver.entityHit.getEntityId());
            ModNetwork.send(ModNetwork.Action.PROTECT_TYPE, hand, data);
            event.setCanceled(true);
            return;
        }
        if (event.isButtonstate() && client.gameSettings.keyBindUseItem.getKeyCode() == event.getButton() - 100
                && GuiScreen.isCtrlKeyDown() && StaffSettings.enabled(held, StaffSettings.Option.RANGE_MARK)) {
            ModNetwork.send(ModNetwork.Action.MARK_KIND, hand);
            event.setCanceled(true);
        }
    }

    static boolean chainActive(Minecraft mc) {
        return mc.player != null && mc.currentScreen == null && CHAIN.isKeyDown()
                && StaffSettings.heldHand(mc.player) != null;
    }

    static int remainingTicks(Minecraft mc, int received) {
        if (received < 0 || mc.world == null) return received;
        long elapsed = Math.max(0L, mc.world.getTotalWorldTime() - snapshotTick);
        return (int) Math.max(0, received - elapsed);
    }

    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft client = Minecraft.getMinecraft();
        if (!hasSnapshot()) return;
        StaffWorldOverlay.renderHud(client, event.getResolution(), snapshot, event.getPartialTicks());
        ChainMiningOverlay.renderHud(client, snapshot);
        int paused = snapshot.getInteger("pause");
        if (paused > 0) {
            String label = I18n.format("hud.useless_mod.paused", (paused + 19) / 20);
            client.fontRenderer.drawStringWithShadow(label, 8, 12, 0xffd482);
        }
    }

    @SubscribeEvent
    public void markers(RenderWorldLastEvent event) {
        if (hasSnapshot()) StaffWorldOverlay.render(Minecraft.getMinecraft(), snapshot, event.getPartialTicks());
    }

    private static boolean hasSnapshot() {
        Minecraft client = Minecraft.getMinecraft();
        return client.player != null && client.world != null && client.player.dimension == snapshot.getInteger("dimension")
                && System.currentTimeMillis() - lastUpdate < 2200;
    }

    @Mod.EventBusSubscriber(modid = UselessMod.ID, value = Side.CLIENT)
    public static final class Models {
        private static final ModelResourceLocation STAFF_MODEL = new ModelResourceLocation(ModContent.id("chronoshift_staff"), "inventory");

        private Models() {}

        @SubscribeEvent
        public static void models(ModelRegistryEvent event) {
            ModelLoader.setCustomModelResourceLocation(ModContent.STAFF, 0, STAFF_MODEL);
            ModContent.blocks().values().forEach(block -> model(Item.getItemFromBlock(block)));
        }

        private static void model(Item item) {
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
        }

        @SubscribeEvent
        public static void stitch(TextureStitchEvent.Pre event) {
            if (event.getMap() == Minecraft.getMinecraft().getTextureMapBlocks()) {
                event.getMap().registerSprite(StaffAtlasSprite.NAME);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void bake(ModelBakeEvent event) {
            StaffDirectRenderer.installIfMissing(event, STAFF_MODEL);
        }

        @SubscribeEvent
        public static void colors(ColorHandlerEvent.Block event) {
            ModContent.colors().forEach((block, color) -> event.getBlockColors().registerBlockColorHandler(
                    (state, world, pos, index) -> color, block));
        }

        @SubscribeEvent
        public static void colors(ColorHandlerEvent.Item event) {
            ModContent.colors().forEach((block, color) -> event.getItemColors().registerItemColorHandler(
                    (stack, index) -> color, Item.getItemFromBlock(block)));
        }
    }
}
