package com.sorrowmist.useless.launch;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class StaffTransformer implements IClassTransformer {
    private static final String HOOKS = "com/sorrowmist/useless/staff/StaffHooks";
    private static final String STEALTH = "com/sorrowmist/useless/staff/StaffStealth";
    private static final String TARGET = "Lnet/minecraft/entity/EntityLivingBase;";
    private static final String ASTRAL_SKY = "hellfirepvp.astralsorcery.common.constellation.distribution.WorldSkyHandler";
    private static final String MEKANISM_TICK = "mekanism.common.tile.base.TileEntityRestrictedTick";
    private static final String MEKANISM_MACHINE = "mekanism.common.tile.prefab.TileEntityBasicBlock";
    private static final String MODULAR_TICK = "hellfirepvp.modularmachinery.common.tiles.base.TileEntityRestrictedTick";
    private static final String MODULAR_MACHINE = "hellfirepvp.modularmachinery.common.tiles.TileMachineController";
    private static final String MODULAR_FACTORY = "hellfirepvp.modularmachinery.common.tiles.TileFactoryController";
    private static final String CHAOS_GUARDIAN = "com.brandon3055.draconicevolution.entity.EntityChaosGuardian";
    private static final String SUPERGIANT_PATHING = "ae2.me.service.PathingService";
    private static final String CHANNEL_MODE = "Lae2/api/networking/pathing/ChannelMode;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || transformedName == null) return bytes;
        switch (transformedName) {
            case "net.minecraft.world.WorldServer":
            case "net.minecraft.world.World":
            case "net.minecraft.block.Block":
            case "net.minecraft.entity.Entity":
            case "net.minecraft.entity.EntityLivingBase":
            case "net.minecraft.entity.EntityLiving":
            case "net.minecraft.entity.ai.EntityAITarget":
            case "net.minecraft.client.renderer.entity.RenderManager":
            case "net.minecraft.entity.player.EntityPlayerMP":
            case "net.minecraft.entity.player.EntityPlayer":
            case "net.minecraft.network.NetHandlerPlayServer":
            case "net.minecraft.tileentity.TileEntityLockableLoot":
            case "net.minecraft.entity.item.EntityMinecartContainer":
            case "appeng.hooks.TickHandler":
            case "ae2.hooks.ticking.TickHandler":
            case "appeng.me.GridNode":
            case "ae2.me.GridNode":
            case "appeng.core.AEConfig":
            case SUPERGIANT_PATHING:
            case ASTRAL_SKY:
            case MEKANISM_TICK:
            case MEKANISM_MACHINE:
            case MODULAR_TICK:
            case MODULAR_MACHINE:
            case MODULAR_FACTORY:
            case CHAOS_GUARDIAN:
                break;
            default:
                return bytes;
        }
        ClassReader reader = new ClassReader(bytes);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) changed |= patch(transformedName, method);
        if (MEKANISM_MACHINE.equals(transformedName)) changed |= patchMekanismTask(node);
        if (!changed) return bytes;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean patch(String type, MethodNode method) {
        switch (type) {
            case "appeng.core.AEConfig":
                if (method.name.equals("isFeatureEnabled") && method.desc.equals("(Lappeng/core/features/AEFeature;)Z")) {
                    disableUelChannelRequirement(method);
                    return true;
                }
                break;
            case SUPERGIANT_PATHING:
                return overrideSupergiantChannelMode(method);
            case CHAOS_GUARDIAN:
                if (method.desc.equals("()V") && named(method, "onDeathUpdate", "func_70609_aI")) {
                    return skipChaosCrystalSearch(method);
                }
                break;
            case MEKANISM_TICK:
            case MODULAR_TICK:
                if (method.desc.equals("()V") && named(method, "update", "func_73660_a")) {
                    return patchDuplicateMachineTick(method);
                }
                break;
            case MODULAR_MACHINE:
            case MODULAR_FACTORY:
                if (method.name.equals("doSyncStep") && method.desc.equals("(Z)V")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.RETURN) continue;
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new VarInsnNode(Opcodes.ILOAD, 1));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "afterModularMachineTick", "(Ljava/lang/Object;Z)V", false));
                        method.instructions.insertBefore(instruction, hook);
                    }
                    return true;
                }
                break;
            case ASTRAL_SKY:
                if (method.name.equals("tick") && method.desc.equals("(Lnet/minecraft/world/World;)V")) {
                    String owner = ASTRAL_SKY.replace('.', '/');
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.RETURN) continue;
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new FieldInsnNode(Opcodes.GETFIELD, owner, "activeConstellations", "Ljava/util/LinkedList;"));
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new FieldInsnNode(Opcodes.GETFIELD, owner, "activeDistributions", "Ljava/util/Map;"));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/sorrowmist/useless/compat/AstralConstellations",
                                "afterSkyTick", "(L" + owner + ";Lnet/minecraft/world/World;Ljava/util/LinkedList;Ljava/util/Map;)V", false));
                        method.instructions.insertBefore(instruction, hook);
                    }
                    return true;
                }
                break;
            case "net.minecraft.block.Block":
                if (method.desc.endsWith("BlockPos;)F") && named(method, "getPlayerRelativeBlockHardness", "func_180647_a")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.FRETURN) continue;
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "forceMiningSpeed", "(FLjava/lang/Object;)F", false));
                        method.instructions.insertBefore(instruction, hook);
                    }
                    return true;
                }
                break;
            case "net.minecraft.world.WorldServer":
                if (method.desc.equals("()V") && named(method, "tick", "func_72835_b")) {
                    guard(method, "pauseWorld", 0);
                    return true;
                }
                // The WorldServer override and the World implementation can both be entry points.
            case "net.minecraft.world.World":
                if (method.desc.equals("()V") && named(method, "updateEntities", "func_72939_s")) {
                    guard(method, "pauseEntityLoop", 0);
                    return true;
                }
                if (method.desc.equals("(DDDDDLcom/google/common/base/Function;Lcom/google/common/base/Predicate;)Lnet/minecraft/entity/player/EntityPlayer;")
                        && named(method, "getNearestAttackablePlayer", "func_184150_a")) {
                    filterArgument(method, 12, "visiblePlayers", "Lcom/google/common/base/Predicate;");
                    return true;
                }
                break;
            case "net.minecraft.entity.EntityLivingBase":
                if (method.desc.equals("()Z") && (named(method, "canBeCollidedWith", "func_70067_L")
                        || named(method, "canBePushed", "func_70104_M"))) {
                    guardStealth(method, 0, Opcodes.IRETURN);
                    return true;
                }
                break;
            case "net.minecraft.entity.EntityLiving":
                if (method.desc.equals("(" + TARGET + ")V") && named(method, "setAttackTarget", "func_70624_b")) {
                    filterArgument(method, 1, "visibleTarget", TARGET);
                    return true;
                }
                if (method.desc.equals("()" + TARGET) && named(method, "getAttackTarget", "func_70638_az")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() == Opcodes.ARETURN) {
                            method.instructions.insertBefore(instruction, new MethodInsnNode(Opcodes.INVOKESTATIC,
                                    STEALTH, "visibleTarget", "(" + TARGET + ")" + TARGET, false));
                        }
                    }
                    return true;
                }
                break;
            case "net.minecraft.entity.ai.EntityAITarget":
                if (method.desc.equals("(Lnet/minecraft/entity/EntityLiving;" + TARGET + "ZZ)Z")
                        && named(method, "isSuitableTarget", "func_179445_a")) {
                    guardStealth(method, 1, Opcodes.IRETURN);
                    return true;
                }
                break;
            case "net.minecraft.client.renderer.entity.RenderManager":
                if (method.desc.equals("(Lnet/minecraft/entity/Entity;FZ)V")
                        && named(method, "renderEntityStatic", "func_188388_a")) {
                    guardStealth(method, 1, Opcodes.RETURN);
                    return true;
                }
                break;
            case "net.minecraft.entity.player.EntityPlayerMP":
                if (method.desc.equals("()V") && named(method, "onUpdateEntity", "func_71127_g")) {
                    guard(method, "pausePlayer", 0);
                    return true;
                }
                break;
            case "net.minecraft.network.NetHandlerPlayServer":
                if (method.desc.endsWith("CPacketPlayer;)V") && named(method, "processPlayer", "func_147347_a")) {
                    guard(method, "pauseMovement", 0);
                    return true;
                }
                break;
            case "net.minecraft.entity.Entity":
                if (method.desc.endsWith("DDD)V") && named(method, "move", "func_70091_d")) {
                    method.instructions.insert(call("beforeMove", 0, "(Ljava/lang/Object;)V"));
                    return true;
                }
                break;
            case "net.minecraft.entity.player.EntityPlayer":
                if (method.desc.equals("(FFF)V") && named(method, "travel", "func_191986_a")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.RETURN) continue;
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new VarInsnNode(Opcodes.FLOAD, 1));
                        hook.add(new VarInsnNode(Opcodes.FLOAD, 3));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "afterTravel", "(Ljava/lang/Object;FF)V", false));
                        method.instructions.insertBefore(instruction, hook);
                    }
                    return true;
                }
                break;
            case "net.minecraft.tileentity.TileEntityLockableLoot":
                if (method.desc.endsWith("EntityPlayer;)V") && named(method, "fillWithLoot", "func_184281_d")) {
                    method.instructions.insert(call("rememberLoot", 0, "(Ljava/lang/Object;)V"));
                    return true;
                }
                break;
            case "net.minecraft.entity.item.EntityMinecartContainer":
                if (method.desc.endsWith("EntityPlayer;)V") && named(method, "addLoot", "func_184288_f")) {
                    method.instructions.insert(call("rememberLoot", 0, "(Ljava/lang/Object;)V"));
                    return true;
                }
                break;
            case "appeng.hooks.TickHandler":
            case "ae2.hooks.ticking.TickHandler":
                if (method.desc.endsWith("TickEvent$WorldTickEvent;)V")) {
                    guard(method, "pauseWorldTickEvent", 1);
                    return true;
                }
                break;
            case "appeng.me.GridNode":
            case "ae2.me.GridNode":
                if (method.name.equals("getFlags") && method.desc.equals("()Ljava/util/EnumSet;")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.ARETURN) continue;
                        method.instructions.insertBefore(instruction, call("aeChannelFlags", 0,
                                "(Ljava/util/EnumSet;Ljava/lang/Object;)Ljava/util/EnumSet;"));
                    }
                    return true;
                }
                if (method.name.equals("meetsChannelRequirements") && method.desc.equals("()Z")) {
                    LabelNode normal = new LabelNode();
                    InsnList hook = call("aeIgnoresChannels", 0, "(Ljava/lang/Object;)Z");
                    hook.add(new JumpInsnNode(Opcodes.IFEQ, normal));
                    hook.add(new InsnNode(Opcodes.ICONST_1));
                    hook.add(new InsnNode(Opcodes.IRETURN));
                    hook.add(normal);
                    hook.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                    method.instructions.insert(hook);
                    return true;
                }
                if (method.name.equals("hasFlag") && (method.desc.equals("(Lappeng/api/networking/GridFlags;)Z")
                        || method.desc.equals("(Lae2/api/networking/GridFlags;)Z"))) {
                    LabelNode normal = new LabelNode();
                    InsnList hook = new InsnList();
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "aeIgnoreFlag", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
                    hook.add(new JumpInsnNode(Opcodes.IFEQ, normal));
                    hook.add(new InsnNode(Opcodes.ICONST_0));
                    hook.add(new InsnNode(Opcodes.IRETURN));
                    hook.add(normal);
                    hook.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                    method.instructions.insert(hook);
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    private static boolean skipChaosCrystalSearch(MethodNode method) {
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (instruction.getOpcode() != Opcodes.IFNE || !(instruction.getPrevious() instanceof FieldInsnNode)) continue;
            FieldInsnNode field = (FieldInsnNode) instruction.getPrevious();
            if (field.getOpcode() != Opcodes.GETFIELD || !field.name.equals("deathTicks")) continue;
            InsnList hook = call("skipChaosCrystalSearch", 0, "(Ljava/lang/Object;)Z");
            hook.add(new JumpInsnNode(Opcodes.IFNE, ((JumpInsnNode) instruction).label));
            method.instructions.insert(instruction, hook);
            return true;
        }
        return false;
    }

    private static boolean patchDuplicateMachineTick(MethodNode method) {
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (instruction.getOpcode() != Opcodes.IFNE) continue;
            AbstractInsnNode comparison = instruction.getPrevious();
            AbstractInsnNode earlyReturn = instruction.getNext();
            while (earlyReturn != null && earlyReturn.getOpcode() < 0) earlyReturn = earlyReturn.getNext();
            if (comparison == null || comparison.getOpcode() != Opcodes.LCMP
                    || earlyReturn == null || earlyReturn.getOpcode() != Opcodes.RETURN) continue;
            InsnList hook = call("isRepeatingMachine", 0, "(Ljava/lang/Object;)Z");
            hook.add(new JumpInsnNode(Opcodes.IFNE, ((JumpInsnNode) instruction).label));
            method.instructions.insertBefore(earlyReturn, hook);
            return true;
        }
        return false;
    }

    private static boolean patchMekanismTask(ClassNode node) {
        String bridgeName = "useless$runMachineTask";
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("doRestrictedTick") || !method.desc.equals("()V")) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof InvokeDynamicInsnNode)) continue;
                InvokeDynamicInsnNode lambda = (InvokeDynamicInsnNode) instruction;
                for (int i = 0; i < lambda.bsmArgs.length; i++) {
                    if (!(lambda.bsmArgs[i] instanceof Handle)) continue;
                    Handle task = (Handle) lambda.bsmArgs[i];
                    if (task.getOwner().equals(node.name) && task.getName().equals("onAsyncUpdateServer") && task.getDesc().equals("()V")) {
                        lambda.bsmArgs[i] = new Handle(Opcodes.H_INVOKEVIRTUAL, node.name, bridgeName, "()V", false);
                        changed = true;
                    }
                }
            }
        }
        if (!changed) return false;
        MethodNode bridge = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC, bridgeName, "()V", null, null);
        bridge.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        bridge.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "onAsyncUpdateServer", "()V", false));
        bridge.instructions.add(call("afterMekanismMachineTick", 0, "(Ljava/lang/Object;)V"));
        bridge.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(bridge);
        return true;
    }

    private static boolean named(MethodNode method, String mcp, String srg) {
        return method.name.equals(mcp) || method.name.equals(srg);
    }

    private static void disableUelChannelRequirement(MethodNode method) {
        LabelNode original = new LabelNode();
        InsnList code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new FieldInsnNode(Opcodes.GETSTATIC, "appeng/core/features/AEFeature", "CHANNELS",
                "Lappeng/core/features/AEFeature;"));
        code.add(new JumpInsnNode(Opcodes.IF_ACMPNE, original));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "aeUnlimitedChannels", "()Z", false));
        code.add(new JumpInsnNode(Opcodes.IFEQ, original));
        code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new InsnNode(Opcodes.IRETURN));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
    }

    private static boolean overrideSupergiantChannelMode(MethodNode method) {
        if (method.name.equals("channelMode") && method.desc.equals("()" + CHANNEL_MODE)) {
            LabelNode original = new LabelNode();
            InsnList code = new InsnList();
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "aeUnlimitedChannels", "()Z", false));
            code.add(new JumpInsnNode(Opcodes.IFEQ, original));
            code.add(new FieldInsnNode(Opcodes.GETSTATIC, "ae2/api/networking/pathing/ChannelMode", "INFINITE", CHANNEL_MODE));
            code.add(new InsnNode(Opcodes.ARETURN));
            code.add(original);
            code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(code);
            return true;
        }
        if (!method.name.equals("calculateAdHocChannels") || !method.desc.equals("()I")) return false;
        String owner = SUPERGIANT_PATHING.replace('.', '/');
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (!(instruction instanceof FieldInsnNode) || instruction.getOpcode() != Opcodes.GETFIELD) continue;
            FieldInsnNode field = (FieldInsnNode) instruction;
            if (field.owner.equals(owner) && field.name.equals("channelMode") && field.desc.equals(CHANNEL_MODE)) {
                method.instructions.set(field, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner,
                        "channelMode", "()" + CHANNEL_MODE, false));
                return true;
            }
        }
        return false;
    }

    private static InsnList call(String hook, int argument, String signature) {
        return call(HOOKS, hook, argument, signature);
    }

    private static InsnList call(String owner, String hook, int argument, String signature) {
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, argument));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, hook, signature, false));
        return list;
    }

    private static void filterArgument(MethodNode method, int argument, String hook, String type) {
        InsnList code = call(STEALTH, hook, argument, "(" + type + ")" + type);
        code.add(new VarInsnNode(Opcodes.ASTORE, argument));
        method.instructions.insert(code);
    }

    private static void guardStealth(MethodNode method, int argument, int returnOpcode) {
        guard(method, call(STEALTH, "hidden", argument, "(Lnet/minecraft/entity/Entity;)Z"), returnOpcode);
    }

    private static void guard(MethodNode method, String hook, int argument) {
        guard(method, call(hook, argument, "(Ljava/lang/Object;)Z"), Opcodes.RETURN);
    }

    private static void guard(MethodNode method, InsnList code, int returnOpcode) {
        LabelNode proceed = new LabelNode();
        code.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
        if (returnOpcode == Opcodes.IRETURN) code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new InsnNode(returnOpcode));
        code.add(proceed);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
    }
}
