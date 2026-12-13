package com.sorrowmist.useless.mixin.neoeco;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.me.service.CraftingService;
import cn.dancingsnow.neoecoae.platform.mixin.CraftingServiceEarlyBridge;
import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** CrazyAE2 2.6.2 can return its sorted set before the native ECO append hook. */
@Mixin(value = CraftingService.class, remap = false)
abstract class CrazyAeEcoCpuListMixin {
    @WrapMethod(method = "getCpus")
    private ImmutableSet<ICraftingCPU> useless$includeEcoCpus(Operation<ImmutableSet<ICraftingCPU>> original) {
        var sorted = original.call();
        if (!((Object) this instanceof CraftingServiceEarlyBridge bridge)) return sorted;
        // Keep Crazy's ordering and ECO's ownership/representative checks. The
        // set also deduplicates CPUs when the normal return path ran both hooks.
        var cpus = ImmutableSet.<ICraftingCPU>builder().addAll(sorted);
        var result = new CallbackInfoReturnable<>("getCpus", true, sorted);
        bridge.neoecoae$earlyGetCpus(result, cpus);
        return result.isCancelled() ? result.getReturnValue() : cpus.build();
    }
}
