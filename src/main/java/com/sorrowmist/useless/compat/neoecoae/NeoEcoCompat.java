package com.sorrowmist.useless.compat.neoecoae;

import appeng.api.networking.crafting.ICraftingProvider;
import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachmentRegistry;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingCpuContext;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingDispatchPolicy;
import cn.dancingsnow.neoecoae.api.me.dispatch.ECOCraftingDispatchPolicyRegistry;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingDispatchEvent;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingLifecycle;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingLifecycleListener;
import cn.dancingsnow.neoecoae.api.me.pattern.ECOPatternWrappers;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import com.sorrowmist.useless.content.blockentities.AdvancedAlloyFurnaceBlockEntity;
import com.sorrowmist.useless.content.blockentities.multiblock.MePatternAssemblyBlockEntity;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.DynamicPatternCpuStateManager;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.DynamicPatternExecution;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.ScaledPattern;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingJobs;
import net.minecraft.resources.ResourceLocation;

/** Connect the native ECO job lifecycle to Useless Core and the furnace's dynamic outputs. */
public final class NeoEcoCompat {
    public static final ResourceLocation DYNAMIC_OUTPUT_ATTACHMENT =
            new ResourceLocation("useless_mod", "dynamic_component_outputs");
    private static boolean initialized;

    private NeoEcoCompat() {}

    public static synchronized void initialize() {
        if (initialized) return;
        ECOPatternWrappers.register(new ResourceLocation("useless_mod", "smart_doubling"),
                100, ScaledPattern.class, ScaledPattern::getOriginal);
        CoreCraftingJobs.registerAttachment(DYNAMIC_OUTPUT_ATTACHMENT, NeoEcoDynamicJobAttachment::new);
        CoreCraftingJobs.registerListener(new Lifecycle());
        CoreCraftingJobs.registerPolicy((context, provider) -> !isUselessProvider(provider)
                || !DynamicPatternCpuStateManager.INSTANCE.hasEcoPendingOnGrid(context.grid()));
        ECOCraftingJobAttachmentRegistry.register(NeoEcoJobBridge.ID, NeoEcoJobBridge::new);
        ECOCraftingLifecycle.register(new ECOCraftingLifecycleListener() {
            @Override
            public void onPatternDispatched(ECOCraftingDispatchEvent event) {
                CoreCraftingJobs.dispatch(new CoreCraftingJobs.Dispatch(NeoEcoJobBridge.context(event.job()),
                        event.pattern(), event.provider(), event.dispatchedCrafts()));
            }
        });
        ECOCraftingDispatchPolicyRegistry.register(new ECOCraftingDispatchPolicy() {
            @Override
            public boolean isProviderAvailable(ECOCraftingCpuContext context, ICraftingProvider provider) {
                if (!(context.cpu() instanceof ECOCraftingCPU cpu) || context.craftingJobId() == null) {
                    return !provider.isBusy();
                }
                var job = new CoreCraftingJobs.Context(context.craftingJobId(), cpu, cpu.getGrid(),
                        cpu.getLogic().getFinalJobOutput());
                return CoreCraftingJobs.available(job, provider);
            }
        });
        initialized = true;
    }

    private static boolean isUselessProvider(ICraftingProvider provider) {
        return provider instanceof AdvancedAlloyFurnaceBlockEntity
                || provider instanceof MePatternAssemblyBlockEntity;
    }

    private static final class Lifecycle implements CoreCraftingJobs.Listener {
        @Override
        public void onPatternDispatched(CoreCraftingJobs.Dispatch event) {
            if (!isUselessProvider(event.provider())) return;
            var resolved = DynamicPatternExecution.resolve(event.pattern());
            if (resolved == null) return;
            long copies = event.dispatchedCrafts() > Long.MAX_VALUE / resolved.copies()
                    ? Long.MAX_VALUE : resolved.copies() * event.dispatchedCrafts();
            DynamicPatternCpuStateManager.INSTANCE.bindEcoDispatch(
                    event.job().craftingJobId(), event.job().cpu(), event.job().grid(), resolved.pattern(),
                    event.job().finalOutput() == null ? null : event.job().finalOutput().what(), copies);
        }
    }
}
