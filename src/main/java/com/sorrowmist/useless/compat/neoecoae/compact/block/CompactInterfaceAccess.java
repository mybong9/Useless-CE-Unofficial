package com.sorrowmist.useless.compat.neoecoae.compact.block;

import com.lowdragmc.lowdraglib.gui.factory.UIFactory;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import cn.dancingsnow.neoecoae.api.CraftingPatternMenuHost;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType;
import cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType.BlockUIHolder;
import com.sorrowmist.useless.compat.neoecoae.compact.ui.CompactUiHost;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Use ECO's server-owned menu snapshot for all controllers and the hosted F9 pattern window. */
public final class CompactInterfaceAccess {
    public static final BooleanProperty INTERFACE = BooleanProperty.create("useless_interface");
    public static final String INTERFACE_MENU = "useless_mod:compact_interface";
    private static final CompactFactory FACTORY = new CompactFactory();
    private CompactInterfaceAccess() {}

    public static void register() { UIFactory.register(FACTORY); }

    public static boolean requested(BlockState state) {
        return state.hasProperty(INTERFACE) && state.getValue(INTERFACE);
    }

    public static boolean isPlayerCloseEnough(Block block, Level level, BlockPos pos, Player player) {
        return player.level() == level && level.getBlockState(pos).getBlock() == block
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    public static void open(Block block, BlockState state, BlockPos pos, ServerPlayer player) {
        if (!isPlayerCloseEnough(block, player.level(), pos, player)) return;
        BlockEntity host = player.level().getBlockEntity(pos);
        if (!(host instanceof CompactUiHost compact)) return;
        var target = compact.compactInterfaceTarget();
        if (host instanceof CraftingPatternMenuHost) {
            BlockUIMenuType.openCraftingPatternInterface(player, target);
        } else if (target.supportsComputationInterfaceUi() || target.supportsStorageInterfaceUi()) {
            // C9/L9 have a second non-pattern panel. Its RPCs must never intercept the main panel.
            var holder = new BlockUIHolder(player, pos);
            holder.menuData().putBoolean(INTERFACE_MENU, true);
            FACTORY.openUI(holder, player);
        }
    }

    public static void openMain(Block block, BlockState state, BlockPos pos, ServerPlayer player) {
        if (isPlayerCloseEnough(block, player.level(), pos, player)) {
            BlockUIMenuType.openUI(player, pos);
        }
    }

    private static final class CompactFactory extends UIFactory<BlockUIHolder> {
        private CompactFactory() { super(new ResourceLocation("useless_mod", "compact_machine")); }

        @Override
        protected ModularUI createUITemplate(BlockUIHolder holder, Player player) {
            if (holder == null || holder.player != player || !holder.menuData().getBoolean(INTERFACE_MENU)
                    || !(player.level().getBlockEntity(holder.pos) instanceof CompactUiHost host)
                    || host instanceof CraftingPatternMenuHost) return null;
            var panel = host.compactInterfaceTarget().createUI(holder);
            return panel == null ? null : panel.nativeUI(holder);
        }

        @Override
        protected BlockUIHolder readHolderFromSyncData(FriendlyByteBuf buffer) {
            // Keep ClientLevel bytecode out of the factory loaded during server registration.
            return ClientAccess.read(buffer);
        }

        @Override
        protected void writeHolderToSyncData(FriendlyByteBuf buffer, BlockUIHolder holder) {
            holder.writeToSyncData(buffer);
        }
    }

    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    private static final class ClientAccess {
        private static BlockUIHolder read(FriendlyByteBuf buffer) {
            return BlockUIHolder.readFromSyncData(Minecraft.getInstance().player, buffer);
        }

    }
}
