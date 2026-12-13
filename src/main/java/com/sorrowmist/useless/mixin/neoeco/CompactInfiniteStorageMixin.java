package com.sorrowmist.useless.mixin.neoeco;

import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.sorrowmist.useless.compat.neoecoae.compact.cluster.CompactStorageCluster;
import com.sorrowmist.useless.compat.neoecoae.compact.entity.CompactL9BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A compact L9 has a full set of built-in, already migrated disks and no physical drives. */
@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.blocks.entity.storage.ECOInfiniteStorageModeController", remap = false)
public abstract class CompactInfiniteStorageMixin {
    @Shadow @Final private ECOStorageSystemBlockEntity host;

    @Unique
    private int useless$builtInDisks() {
        return host instanceof CompactL9BlockEntity && host.getCluster() instanceof CompactStorageCluster cluster
                && !cluster.isDestroyed() && cluster.getDrives().isEmpty() ? host.getRequiredInfiniteDisks() : 0;
    }

    // Keep the eligibility test, progress denominator and reported capacity consistent.
    // ECO still owns the claim token, power check, migration safety and actual storage mounts.
    @ModifyExpressionValue(method = {"update", "missingDisks", "qualifiedDisks"},
            at = @At(value = "INVOKE", target = "Ljava/util/Set;size()I"))
    private int useless$countBuiltInDisks(int physical) {
        return physical == 0 ? useless$builtInDisks() : physical;
    }

    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;count()J"))
    private long useless$countReadyBuiltInDisks(long ready) {
        return ready == 0 ? useless$builtInDisks() : ready;
    }
}
