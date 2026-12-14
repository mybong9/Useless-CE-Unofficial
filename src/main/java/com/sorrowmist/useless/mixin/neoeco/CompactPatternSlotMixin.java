package com.sorrowmist.useless.mixin.neoeco;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.sorrowmist.useless.compat.neoecoae.compact.entity.CompactF9BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** A hosted F9 bus shares its controller's position. Preserve ECO's identity, grid and epoch checks. */
@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.blocks.entity.ECOMachineInterfaceBlockEntity$1", remap = false)
public abstract class CompactPatternSlotMixin {
    @ModifyExpressionValue(method = "bound", require = 1, allow = 1, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_7702_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;")
    })
    private BlockEntity useless$resolveHostedBus(BlockEntity actual) {
        if (actual instanceof CompactF9BlockEntity host && !host.isRemoved()) {
            var bus = host.compactMenuBus();
            if (bus != null && bus.getLevel() == host.getLevel()
                    && bus.getBlockPos().equals(host.getBlockPos())) return bus;
        }
        return actual;
    }
}
