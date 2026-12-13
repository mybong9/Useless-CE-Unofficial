package com.sorrowmist.useless.compat.neoecoae;

import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.api.me.ECOCraftingCPU;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingJobs;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** Converts the native ECO 20 CPU state into the shared Core lifecycle context. */
public final class NeoEcoJobBridge {
    private NeoEcoJobBridge() {}

    // Expose the job identity to shared code without loading the optional ECO implementation.
    public interface Logic {
        @Nullable UUID getProcessingJobId();
        @Nullable GenericStack getFinalJobOutput();
    }

    public static @Nullable CoreCraftingJobs.Context context(ECOCraftingCPU cpu) {
        if (!(cpu.getLogic() instanceof Logic logic)) return null;
        UUID id = logic.getProcessingJobId();
        return id == null ? null : new CoreCraftingJobs.Context(id, cpu, cpu.getGrid(), logic.getFinalJobOutput());
    }
}
