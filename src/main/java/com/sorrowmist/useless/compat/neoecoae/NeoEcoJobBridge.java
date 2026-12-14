package com.sorrowmist.useless.compat.neoecoae;

import cn.dancingsnow.neoecoae.api.me.attachment.ECOCraftingJobAttachment;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobContext;
import cn.dancingsnow.neoecoae.api.me.lifecycle.ECOCraftingJobResult;
import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingJobs;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** ECO owns the job and its persistence. Core owns the contents of this one attachment. */
public final class NeoEcoJobBridge implements ECOCraftingJobAttachment {
    public static final ResourceLocation ID = new ResourceLocation("useless_mod", "core_job_attachments");
    private final CoreCraftingJobs.Context context;

    public NeoEcoJobBridge(ECOCraftingJobContext job) {
        context = context(job);
        // A chunk can restore a running job on a new CPU before the old instance is released.
        var previous = CoreCraftingJobs.attachment(context.craftingJobId(),
                NeoEcoCompat.DYNAMIC_OUTPUT_ATTACHMENT, NeoEcoDynamicJobAttachment.class);
        if (previous != null) previous.rebind(context);
        CoreCraftingJobs.start(context);
    }

    static CoreCraftingJobs.Context context(ECOCraftingJobContext job) {
        return new CoreCraftingJobs.Context(job.craftingJobId(), job.cpu(),
                job.cpu() instanceof ECOCraftingCPU cpu ? cpu.getGrid() : null, job.finalOutput());
    }

    private RegistryAccess registries() {
        var level = context.cpu() instanceof ECOCraftingCPU cpu ? cpu.getLevel() : null;
        return level == null ? RegistryAccess.EMPTY : level.registryAccess();
    }

    @Override public ResourceLocation id() { return ID; }

    @Override
    public CompoundTag save() {
        return CoreCraftingJobs.save(context, registries());
    }

    @Override
    public void load(CompoundTag tag) {
        CoreCraftingJobs.load(context, tag, registries());
    }

    @Override
    public void clear(ECOCraftingJobResult result) {
        CoreCraftingJobs.finish(context, switch (result.status()) {
            case SUCCESS -> CoreCraftingJobs.Result.COMPLETED;
            case CANCELLED -> CoreCraftingJobs.Result.CANCELLED;
            case FAILURE -> CoreCraftingJobs.Result.FAILED;
        });
    }
}
