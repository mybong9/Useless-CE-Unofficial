package com.sorrowmist.useless.compat.neoecoae.compact.entity;

import appeng.api.networking.IGridNode;
import appeng.api.orientation.BlockOrientation;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.storage.IStorageProvider;

import cn.dancingsnow.neoecoae.api.ECOTier;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.multiblock.calculator.NEStorageClusterCalculator;
import cn.dancingsnow.neoecoae.multiblock.cluster.NEStorageCluster;
import com.sorrowmist.useless.compat.neoecoae.compact.ui.CompactUiHost;
import net.minecraft.world.entity.player.Player;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;

import com.sorrowmist.useless.compat.neoecoae.compact.block.CompactTicker;
import com.sorrowmist.useless.compat.neoecoae.compact.calculator.CompactHost;
import com.sorrowmist.useless.compat.neoecoae.compact.cluster.CompactStorageCluster;
import com.sorrowmist.useless.compat.neoecoae.compact.shadow.CompactInterfaceAttachment;
import com.sorrowmist.useless.compat.neoecoae.compact.ui.CompactSingleBlockUI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 无用型紧凑 L9 —— 等价于一台「无限存储模式已迁移完成」的 L9 存储子系统。
 *
 * <p>自己不实现任何存储逻辑：容量、编解码、注入抽取全部来自 ECO 的
 * {@code ECOInfiniteStorageEngine} / {@code ECOInfiniteStorage}。</p>
 *
 * <p><b>成形方式</b>：ECO 的主机基类在构造函数里把 {@code calculator} 硬编码成了多方块计算器
 * （字段 final，无法替换），所以这里不依赖计算器，而是自己接管成形生命周期：
 * {@link #onReady()} 之后调用 {@link #formCompactStructure()} 建出只含自己的集群；
 * 同时停用 {@code updateMultiBlock} / {@code rebuildMultiBlock}，
 * 否则邻居变化时 ECO 的多方块计算器会判定结构不合法并拆除集群。</p>
 */
public class CompactL9BlockEntity extends ECOStorageSystemBlockEntity
        implements CompactUiHost, CompactHost<NEStorageCluster>, CompactTicker, IGridTickable {

    /** 等待网格就绪的最大重试次数。 */
    private static final int ANNOUNCE_MAX_ATTEMPTS = 100;

    private boolean pendingStorageAnnounce = true;
    private int storageAnnounceAttempts;
    private appeng.api.networking.IGrid lastCompactGrid;
    private long lastCompactTick = Long.MIN_VALUE;

    /** 通讯接口界面（影子接口）的全部接线；普通右键仍然走主机自己的面板。 */
    private final CompactInterfaceAttachment<NEStorageCluster> compactInterface =
            new CompactInterfaceAttachment<>(this, NEStorageClusterCalculator::new);


    public CompactL9BlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, ECOTier.L9);
        // 双保险：世界 ticker 与 AE2 网格 ticker 都会驱动本机逻辑（同一 tick 去重）。
        getMainNode().addService(IGridTickable.class, this);
    }

    // ------------------------------------------------------------- 成形生命周期

    @Override
    public void onReady() {
        super.onReady();
        formCompactStructure();
        onGridConnectableSidesChanged();
    }

    @Override
    public void updateMultiBlock(BlockPos changedPos) {
        // 紧凑方块的结构与邻居无关：ECO 的多方块计算器在这里只会误判并拆掉集群。
        if (cluster == null || cluster.isDestroyed()) {
            formCompactStructure();
        }
    }

    @Override
    public void rebuildMultiblock() {
        if (cluster == null || cluster.isDestroyed()) {
            formCompactStructure();
        }
    }

    private void formCompactStructure() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (cluster != null && !cluster.isDestroyed() && formed) {
            return;
        }
        CompactStorageCluster compact = new CompactStorageCluster(worldPosition, worldPosition);
        compact.addBlockEntity(this);
        installCompactComponents(compact, serverLevel);
        linkAll(compact);

        compact.updateFormed(true);
        compact.updateStatus(true);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void linkAll(NEStorageCluster cluster) {
        cluster.getBlockEntities().forEachRemaining(blockEntity -> {
            ((cn.dancingsnow.neoecoae.blocks.entity.NEBlockEntity) blockEntity).updateCluster(cluster);
        });
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick(Level level, BlockPos pos, BlockState state) {
        super.tick(level, pos, state);
        if (level instanceof ServerLevel serverLevel) {
            compactServerTick(serverLevel);
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 10, false, true);
    }

    /** AE2 网格 ticker 通道：世界 ticker 万一没跑，存储重挂在这里兜底。 */
    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (level instanceof ServerLevel serverLevel) {
            compactServerTick(serverLevel);
        }
        return TickRateModulation.IDLE;
    }

    /** 两个 tick 来源共用；同一个游戏 tick 只处理一次。 */
    private void compactServerTick(ServerLevel serverLevel) {
        long now = serverLevel.getGameTime();
        if (now == lastCompactTick) {
            return;
        }
        lastCompactTick = now;
        appeng.api.networking.IGrid currentGrid = getMainNode().getGrid();
        if (currentGrid != lastCompactGrid) {
            lastCompactGrid = currentGrid;
            requestStorageUpdate();
        }
        compactInterface.tick();
        // 主机自己的 IStorageProvider 是在节点入网那一刻被 AE2 读取的，那时 formed 还是 false，
        // 无限存储会被跳过；所以入网后必须补一次「重挂存储」。
        if (pendingStorageAnnounce && storageAnnounceAttempts++ < ANNOUNCE_MAX_ATTEMPTS) {
            pendingStorageAnnounce = !requestStorageUpdate();
        }
    }

    private boolean requestStorageUpdate() {
        IGridNode node = getActionableNode();
        if (node == null || node.getGrid() == null) {
            // requestUpdate 内部不做空值判断，网格未就绪时必须等待。
            return false;
        }
        IStorageProvider.requestUpdate(getMainNode());
        return true;
    }

    // The compact machine provides its own non-removable components. ECO owns
    // the domain, binding token and migration state, including during power loss.
    @Override
    public boolean canExtractInfiniteComponents() {
        return false;
    }

    @Override
    protected boolean hasBuiltInInfiniteComponents() {
        return true;
    }

    @Override
    protected int getBuiltInInfiniteComponentCount() {
        return INFINITE_COMPONENT_REQUIRED;
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return formed ? EnumSet.allOf(Direction.class) : EnumSet.noneOf(Direction.class);
    }

    @Override
    public int getSelectedBuildLength() {
        return getMaxBuildLength();
    }

    @Override
    public void setSelectedBuildLength(int length) {
        // 紧凑方块没有「建造长度」概念，固定为结构上限。
    }

    /**
     * 内建的 64 个无限组件属于方块本体，不能作为掉落物被复制出去。
     *
     * <p>域本身通过 ECO 原生的 {@code applyInfiniteDomainToControllerDrop} 写进方块物品，
     * 放回来时由 {@code ECOStorageSystemBlock#setPlacedBy} 恢复，所以这里不产生额外掉落是安全的。</p>
     */
    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
    }

    // ------------------------------------------------------------- 集群装配

    @Override
    public void installCompactComponents(NEStorageCluster cluster, ServerLevel level) {
        compactInterface.release();
        compactInterface.attach(level, cluster, getMainNode());
    }

    // ------------------------------------------------ 通讯接口界面（影子接口）入口

    @Override
    public ModularUI createUI(Player player) {
        return createCompactUI(player, false);
    }

    @Override
    public ModularUI createCompactUI(Player player, boolean interfaceMode) {
        ModularUI interfaceUI = compactInterface.createUI(player, interfaceMode);
        return interfaceUI == null ? super.createUI(new cn.dancingsnow.neoecoae.platform.ui.runtime.gui.factory.BlockUIMenuType.BlockUIHolder(player, getBlockPos())).nativeUI(this) : interfaceUI;
    }





    @Override
    public void saveAdditional(CompoundTag data) {
        net.minecraft.core.HolderLookup.Provider registries = com.sorrowmist.uselesscore.api.registry.CoreRegistries.lookup(this);
        super.saveAdditional(data);
        compactInterface.save(registries, data);
    }

    @Override
    public void loadTag(CompoundTag data) {
        net.minecraft.core.HolderLookup.Provider registries = com.sorrowmist.uselesscore.api.registry.CoreRegistries.lookup(this);
        super.loadTag(data);
        compactInterface.load(registries, data);
    }

    @Override
    public void onChunkUnloaded() {
        compactInterface.dispose();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        compactInterface.dispose();
        super.setRemoved();
    }

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> capability, net.minecraft.core.Direction side) {
        net.minecraftforge.common.util.LazyOptional<T> registered =
                com.sorrowmist.uselesscore.api.capability.CoreCapabilities
                        .getRegisteredBlockProvider(this, capability, side);
        return registered.isPresent() ? registered : super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        com.sorrowmist.uselesscore.api.capability.CoreCapabilities.invalidateBlockProviders(this);
        super.invalidateCaps();
    }
    @Override public net.minecraft.world.level.block.entity.BlockEntity compactInterfaceTarget() {
        return compactInterface.interfaceTarget();
    }

}
