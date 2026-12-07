package com.sorrowmist.useless.network;

import com.sorrowmist.useless.UselessMod;
import com.sorrowmist.useless.compat.AstralConstellations;
import com.sorrowmist.useless.staff.ChronoshiftStaff;
import com.sorrowmist.useless.staff.StaffAcceleration;
import com.sorrowmist.useless.staff.StaffConfig;
import com.sorrowmist.useless.staff.StaffFlight;
import com.sorrowmist.useless.staff.StaffSettings;
import com.sorrowmist.useless.staff.StaffRules;
import com.sorrowmist.useless.staff.StaffCombat;
import com.sorrowmist.useless.staff.StaffLogistics;
import com.sorrowmist.useless.staff.StaffSettings.Option;
import com.sorrowmist.useless.staff.StaffStealth;
import com.sorrowmist.useless.staff.StaffSummoning;
import com.sorrowmist.useless.staff.StaffToolEvents;
import com.sorrowmist.useless.staff.TimeStop;
import com.sorrowmist.useless.world.dimension.PlatformType;
import com.sorrowmist.useless.world.dimension.TeleportPad;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

public final class ModNetwork {
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(UselessMod.ID);
    public static final int STATE = 0;
    public static final int DIMENSION = 1;
    public static final int LOGISTICS = 2;
    public static final int CONSTELLATION = 3;
    public static final int STEALTH = 4;

    public enum Action {
        CHANGE_SETTING, SCROLL, PAUSE, PHASE, MARK_KIND, REMOVE_AREA, SUMMON, SAVE_DIMENSION, CLOSE_DIMENSION, RECALL,
        CHAIN_GROUPS, CHAIN_HELD, PROTECT_TYPE, EDIT_LOGISTICS, CHAIN_SHAPE, APPLY_CONSTELLATION, FORCE_BREAK
    }

    private ModNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(ServerHandler.class, Request.class, 0, Side.SERVER);
        CHANNEL.registerMessage(ClientHandler.class, Update.class, 1, Side.CLIENT);
    }

    public static void send(Action action, EnumHand hand, NBTTagCompound payload) {
        CHANNEL.sendToServer(new Request(action.ordinal(), hand == EnumHand.OFF_HAND ? 1 : 0, payload));
    }

    public static void send(Action action, EnumHand hand) {
        send(action, hand, new NBTTagCompound());
    }

    public static void setting(EnumHand hand, Option option, int value) {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("option", option.ordinal());
        payload.setInteger("value", value);
        send(Action.CHANGE_SETTING, hand, payload);
    }

    public static void syncState(EntityPlayerMP player, NBTTagCompound payload) {
        CHANNEL.sendTo(new Update(STATE, payload), player);
    }

    public static void openDimension(EntityPlayerMP player, PlatformType type, NBTTagCompound config, boolean entering) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("type", type.ordinal());
        tag.setBoolean("entering", entering);
        tag.setTag("config", config);
        CHANNEL.sendTo(new Update(DIMENSION, tag), player);
    }

    public static void openLogistics(EntityPlayerMP player, NBTTagCompound state) {
        CHANNEL.sendTo(new Update(LOGISTICS, state), player);
    }

    public static void syncConstellation(EntityPlayerMP player, NBTTagCompound selection) {
        CHANNEL.sendTo(new Update(CONSTELLATION, selection.copy()), player);
    }

    public static void broadcastStealth(EntityPlayerMP player, boolean active) {
        CHANNEL.sendToAllTracking(stealthUpdate(player, player.dimension, active), player);
    }

    public static void sendStealth(EntityPlayerMP viewer, EntityPlayerMP target, boolean active) {
        CHANNEL.sendTo(stealthUpdate(target, viewer.dimension, active), viewer);
    }

    private static Update stealthUpdate(EntityPlayerMP player, int dimension, boolean active) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("entity", player.getEntityId());
        tag.setInteger("dimension", dimension);
        tag.setBoolean("active", active);
        return new Update(STEALTH, tag);
    }

    public static final class Request implements IMessage {
        private int action;
        private int hand;
        private NBTTagCompound payload;

        public Request() {}

        private Request(int action, int hand, NBTTagCompound payload) {
            this.action = action;
            this.hand = hand;
            this.payload = payload;
        }

        @Override public void fromBytes(ByteBuf buf) {
            action = buf.readUnsignedByte();
            hand = buf.readUnsignedByte();
            payload = read(buf, 16384);
        }

        @Override public void toBytes(ByteBuf buf) {
            buf.writeByte(action);
            buf.writeByte(hand);
            new PacketBuffer(buf).writeCompoundTag(payload);
        }
    }

    public static final class Update implements IMessage {
        private int action;
        private NBTTagCompound payload;

        public Update() {}

        private Update(int action, NBTTagCompound payload) {
            this.action = action;
            this.payload = payload;
        }

        @Override public void fromBytes(ByteBuf buf) {
            action = buf.readUnsignedByte();
            payload = read(buf, 65536);
        }

        @Override public void toBytes(ByteBuf buf) {
            buf.writeByte(action);
            new PacketBuffer(buf).writeCompoundTag(payload);
        }
    }

    private static NBTTagCompound read(ByteBuf buf, int maxBytes) {
        if (buf.readableBytes() > maxBytes) return null;
        try {
            return new PacketBuffer(buf).readCompoundTag();
        } catch (IOException | RuntimeException invalid) {
            return null;
        }
    }

    public static final class ServerHandler implements IMessageHandler<Request, IMessage> {
        @Override
        public IMessage onMessage(Request request, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            if (request.payload != null && request.action < Action.values().length && request.hand < EnumHand.values().length) {
                player.getServerWorld().addScheduledTask(() -> handle(player, request));
            }
            return null;
        }

        private static void handle(EntityPlayerMP player, Request request) {
            Action action = Action.values()[request.action];
            NBTTagCompound payload = request.payload;
            if (player.isSpectator() || player.isDead || TimeStop.blocked(player)) return;
            if (action == Action.SAVE_DIMENSION) {
                if (!StaffFlight.interactionsBlocked(player)) TeleportPad.apply(player, payload);
                return;
            }
            if (action == Action.CLOSE_DIMENSION) {
                TeleportPad.close(player);
                return;
            }
            if (action == Action.PHASE) {
                togglePhase(player);
                return;
            }
            if (action == Action.CHAIN_HELD) {
                StaffRules.chainHeld(player, payload.getBoolean("held") && StaffSettings.isStaff(StaffSettings.held(player)));
                syncState(player, StaffAcceleration.snapshot(player));
                return;
            }

            ItemStack stack = player.getHeldItem(EnumHand.values()[request.hand]);
            if (!StaffSettings.isStaff(stack)) return;
            switch (action) {
                case CHANGE_SETTING:
                    int ordinal = payload.getInteger("option");
                    if (ordinal >= 0 && ordinal < Option.values().length) {
                        Option option = Option.values()[ordinal];
                        StaffSettings.changeMode(stack, option, payload.getInteger("value"));
                        if (option == Option.ADVANCED_STEALTH || option == Option.PROTECT) StaffStealth.update(player);
                        ChronoshiftStaff.updateEnchants(stack);
                        StaffFlight.tick(player);
                    }
                    break;
                case SCROLL:
                    StaffSettings.shiftGear(stack, payload.getInteger("direction"));
                    player.sendStatusMessage(new TextComponentTranslation("tooltip.useless_mod.staff_gear",
                            StaffSettings.speed(stack)), true);
                    break;
                case PAUSE:
                    TimeStop.start(player);
                    break;
                case MARK_KIND:
                    if (StaffSettings.enabled(stack, Option.RANGE_MARK) && !StaffFlight.interactionsBlocked(player)) {
                        RayTraceResult target = player.rayTrace(player.interactionManager.getBlockReachDistance(), 1.0F);
                        if (target != null && target.typeOfHit == RayTraceResult.Type.BLOCK) {
                            StaffAcceleration.mark(player, target.getBlockPos(), true, stack);
                        }
                    }
                    break;
                case REMOVE_AREA:
                    StaffAcceleration.removeArea(player, BlockPos.fromLong(payload.getLong("pos")));
                    break;
                case SUMMON:
                    StaffSummoning.summon(player, stack, payload.getString("entities"));
                    break;
                case RECALL:
                    StaffSummoning.recall(player);
                    break;
                case CHAIN_GROUPS:
                    StaffRules.saveChain(player, payload.getTagList("groups", 10));
                    break;
                case CHAIN_SHAPE:
                    StaffRules.cycleChainShape(player, payload.getInteger("direction"));
                    break;
                case FORCE_BREAK:
                    if (request.hand == EnumHand.MAIN_HAND.ordinal()) StaffToolEvents.forceBreak(player, stack, payload.getBoolean("chain"));
                    break;
                case PROTECT_TYPE:
                    if (StaffSettings.enabled(stack, Option.PROTECT_LIST) && !StaffFlight.interactionsBlocked(player)) {
                        net.minecraft.entity.Entity target = player.world.getEntityByID(payload.getInteger("target"));
                        if (target != null && player.getDistanceSq(target) <= 64.0D && player.canEntityBeSeen(target)) {
                            StaffCombat.toggleProtection(player, target, true);
                        }
                    }
                    break;
                case EDIT_LOGISTICS:
                    if (!StaffFlight.interactionsBlocked(player)) StaffLogistics.edit(player, stack, payload);
                    break;
                case APPLY_CONSTELLATION:
                    if (Loader.isModLoaded(AstralConstellations.MOD_ID) && !StaffFlight.interactionsBlocked(player)) {
                        AstralConstellations.apply(player, payload.getString("constellation"));
                    }
                    break;
                default:
                    return;
            }
            player.inventoryContainer.detectAndSendChanges();
            syncState(player, StaffAcceleration.snapshot(player));
        }

        private static void togglePhase(EntityPlayerMP player) {
            if (!StaffConfig.phase) return;
            ItemStack active = StaffSettings.carried(player, Option.PHASE);
            ItemStack stack = active.isEmpty() ? StaffSettings.carried(player, null) : active;
            if (stack.isEmpty()) return;
            StaffSettings.set(stack, Option.PHASE, active.isEmpty() ? 1 : 0);
            StaffFlight.tick(player);
            player.inventoryContainer.detectAndSendChanges();
        }
    }

    public static final class ClientHandler implements IMessageHandler<Update, IMessage> {
        @Override
        public IMessage onMessage(Update update, MessageContext context) {
            if (update.payload != null) UselessMod.proxy.receive(update.action, update.payload);
            return null;
        }
    }
}
