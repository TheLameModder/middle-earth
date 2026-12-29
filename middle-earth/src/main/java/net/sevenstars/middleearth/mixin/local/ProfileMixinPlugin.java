package net.sevenstars.middleearth.mixin.local;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * The worldgen profiler's timing hooks sit on every placed feature and generation stage, and each costs a callback
 * object per call even while the profiler is idle; they are applied only for a profiling run
 * (-Dmiddleearth.genProfile=true, as WorldgenProfileTests needs). The game test server's Middle-earth dimension is
 * applied for a profiling run or for a test run that asks for it (-Dmiddleearth.testWorldDimension=true).
 */
public class ProfileMixinPlugin implements IMixinConfigPlugin {
    private static final boolean PROFILING = Boolean.getBoolean("middleearth.genProfile");
    private static final boolean TEST_DIMENSION = PROFILING || Boolean.getBoolean("middleearth.testWorldDimension");

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return mixinClassName.endsWith(".GenProfileTestServerMixin") ? TEST_DIMENSION : PROFILING;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
