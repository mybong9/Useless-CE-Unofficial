package com.sorrowmist.useless.mixin.neoeco;

import cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoOutputClaimBridge;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoJobBridge;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.DynamicPatternCpuStateManager;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU", remap = false)
public abstract class NeoEcoCpuMixin implements CoreCraftingOutput.Target, DynamicPatternCpuStateManager.EcoGridOwner {
    @Override
    public Object useless$currentEcoGrid() {
        return ((ECOCraftingCPU) (Object) this).getGrid();
    }

    @org.spongepowered.asm.mixin.Shadow(remap = false) @org.spongepowered.asm.mixin.Final
    private cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster cluster;

    @Inject(method = "getName", at = @At("HEAD"), cancellable = true)
    private void useless$compactName(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<
            net.minecraft.network.chat.Component> cir) {
        if (cluster instanceof com.sorrowmist.useless.compat.neoecoae.compact.cluster.CompactComputationCluster) {
            cir.setReturnValue(net.minecraft.network.chat.Component.translatable("gui.useless_mod.compact.c9.cpu"));
        }
    }

    @Override
    public CoreCraftingOutput.Result claimCoreCraftingOutput(CoreCraftingOutput.Request request) {
        return NeoEcoOutputClaimBridge.claim((ECOCraftingCPU) (Object) this, request);
    }

    // Useless 1.5.0 stored its data next to the job. Import it once into ECO's native
    // attachment map without changing the original save if restoration is deferred.
    @ModifyVariable(method = "readFromNBT", at = @At("HEAD"), argsOnly = true)
    private CompoundTag useless$importJobData(CompoundTag tag) {
        if (!tag.contains("UselessCoreJobAttachments", Tag.TAG_COMPOUND)
                || !tag.contains("job", Tag.TAG_COMPOUND)) return tag;
        String id = NeoEcoJobBridge.ID.toString();
        if (tag.getCompound("job").getCompound("attachments").contains(id)) return tag;
        CompoundTag migrated = tag.copy();
        CompoundTag job = migrated.getCompound("job");
        CompoundTag attachments = job.getCompound("attachments");
        attachments.put(id, migrated.getCompound("UselessCoreJobAttachments"));
        job.put("attachments", attachments);
        migrated.remove("UselessCoreJobAttachments");
        return migrated;
    }
}
