package com.sorrowmist.useless.mixin.neoeco;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLLoader;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Keeps Neo Eco integration optional on installations without the mod. */
public final class NeoEcoMixinPlugin implements IMixinConfigPlugin {
    private static final DefaultArtifactVersion MIN_ECO = new DefaultArtifactVersion("20.5.11");

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        var mods = FMLLoader.getLoadingModList();
        var eco = mods.getModFileById("neoecoae");
        // Forge reports an unsupported installed version via mods.toml. Do not
        // resolve any grid.* targets in an older or absent installation.
        if (eco == null || eco.getMods().stream().noneMatch(mod ->
                mod.getModId().equals("neoecoae") && mod.getVersion().compareTo(MIN_ECO) >= 0)) return false;
        if (mixinClassName.endsWith(".CrazyAeEcoCpuListMixin")) {
            var crazy = mods.getModFileById("crazyae2addons");
            return crazy != null && crazy.getMods().stream().anyMatch(mod ->
                    mod.getModId().equals("crazyae2addons") && mod.getVersion().toString().equals("2.6.2"));
        }
        return true;
    }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
