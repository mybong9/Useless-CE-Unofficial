package com.sorrowmist.useless.mixin.neoeco;

import cn.dancingsnow.neoecoae.api.me.ECOCraftingCPU;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoOutputClaimBridge;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoJobBridge;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoCompat;
import com.sorrowmist.useless.compat.neoecoae.NeoEcoDynamicJobAttachment;
import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.DynamicPatternCpuStateManager;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingJobs;
import com.sorrowmist.uselesscore.api.crafting.CoreCraftingOutput;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.grid.crafting.execution.cpu.ECOCraftingCPU", remap = false)
public abstract class NeoEcoCpuMixin implements CoreCraftingOutput.Target, DynamicPatternCpuStateManager.EcoGridOwner {
    @Override
    public Object useless$currentEcoGrid() {
        return ((ECOCraftingCPU) (Object) this).getGrid();
    }

    @org.spongepowered.asm.mixin.Shadow(remap = false) @org.spongepowered.asm.mixin.Final
    private cn.dancingsnow.neoecoae.multiblock.cluster.NEComputationCluster cluster;

    @org.spongepowered.asm.mixin.Shadow(remap = false)
    public abstract net.minecraft.world.level.Level getLevel();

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

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void useless$saveAttachments(CompoundTag tag, CallbackInfo ci) {
        CoreCraftingJobs.Context context = NeoEcoJobBridge.context((ECOCraftingCPU) (Object) this);
        if (context == null) return;
        var level = getLevel();
        tag.put("UselessCoreJobAttachments", CoreCraftingJobs.save(context,
                level == null ? RegistryAccess.EMPTY : level.registryAccess()));
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void useless$loadAttachments(CompoundTag tag, CallbackInfo ci) {
        CoreCraftingJobs.Context context = NeoEcoJobBridge.context((ECOCraftingCPU) (Object) this);
        if (context == null) return;
        var level = getLevel();
        // Core reuses the attachment for a restored UUID inside the same server.
        // Rebind before deserialization, including saves with no attachment tag.
        var attachment = CoreCraftingJobs.attachment(context.craftingJobId(),
                NeoEcoCompat.DYNAMIC_OUTPUT_ATTACHMENT, NeoEcoDynamicJobAttachment.class);
        if (attachment != null) attachment.rebind(context);
        CoreCraftingJobs.load(context, tag.getCompound("UselessCoreJobAttachments"),
                level == null ? RegistryAccess.EMPTY : level.registryAccess());
    }
}
