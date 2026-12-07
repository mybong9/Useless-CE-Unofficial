package com.sorrowmist.useless.staff;

import com.sorrowmist.useless.UselessMod;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;

final class MachineTicks {
    private static final String MEKANISM = "mekanism.common.tile.prefab.TileEntityBasicBlock";
    private static final String MODULAR = "hellfirepvp.modularmachinery.common.tiles.base.TileMultiblockMachineController";
    private static final String NUCLEAR_PART = "nc.tile.multiblock.TileMultiblockPart";
    private static final ThreadLocal<TileEntity> REPEATING = new ThreadLocal<>();
    private static final Map<TileEntity, Batch> QUEUED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TileEntity, Throwable> FAILED = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean queuedTasks;

    private static final ClassValue<NativeTask> TASKS = new ClassValue<NativeTask>() {
        @Override protected NativeTask computeValue(Class<?> type) {
            if (base(type, MEKANISM) != null) {
                Method task = method(type, "onAsyncUpdateServer");
                Method enabled = method(type, "supportsAsync");
                if (task != null && enabled != null && !MEKANISM.equals(task.getDeclaringClass().getName())) {
                    return new NativeTask(task, enabled);
                }
            } else if (base(type, MODULAR) != null) {
                Method task = method(type, "doSyncStep", boolean.class);
                if (task != null) return new NativeTask(task, null);
            }
            return NativeTask.NONE;
        }
    };
    private static final ClassValue<Method> NUCLEAR_STRUCTURES = new ClassValue<Method>() {
        @Override protected Method computeValue(Class<?> type) {
            Class<?> part = base(type, NUCLEAR_PART);
            return part == null ? null : method(part, "getMultiblock");
        }
    };
    private static final ClassValue<NuclearTask> NUCLEAR_TASKS = new ClassValue<NuclearTask>() {
        @Override protected NuclearTask computeValue(Class<?> type) {
            return new NuclearTask(method(type, "getReferenceCoord"), method(type, "isAssembled"),
                    method(type, "updateMultiblockEntity"));
        }
    };

    private MachineTicks() {}

    static boolean isRepeating(Object tile) { return tile != null && REPEATING.get() == tile; }

    static void repeat(TileEntity tile, int extra, long deadline) {
        Object structure = nuclearStructure(tile);
        NuclearTask nuclear = structure == null ? null : NUCLEAR_TASKS.get(structure.getClass());
        if (!(tile instanceof ITickable) && nuclear == null) return;
        TileEntity prior = REPEATING.get();
        REPEATING.set(tile);
        try {
            for (int i = 0; i < extra && !tile.isInvalid() && System.nanoTime() < deadline; i++) {
                if (nuclear != null) {
                    if (!Boolean.TRUE.equals(invoke(nuclear.assembled, structure))) break;
                    invoke(nuclear.step, structure);
                } else ((ITickable) tile).update();
            }
        } finally {
            restore(prior);
        }
    }

    static boolean defer(TileEntity tile, int extra, long allowance) {
        Throwable failure = FAILED.remove(tile);
        if (failure != null) throw new IllegalStateException("Extra machine tick failed", failure);
        NativeTask task = TASKS.get(tile.getClass());
        if (!task.enabled(tile)) return false;
        synchronized (QUEUED) {
            QUEUED.put(tile, new Batch(task, extra, allowance));
            queuedTasks = true;
        }
        return true;
    }

    static void cancel(TileEntity tile) {
        if (queuedTasks) takeBatch(tile);
    }

    static void completeNativeTask(Object target, boolean modularTiming) {
        if (!queuedTasks || !(target instanceof TileEntity) || isRepeating(target)) return;
        TileEntity tile = (TileEntity) target;
        Batch batch = takeBatch(tile);
        if (batch == null || tile.isInvalid()) return;
        TileEntity prior = REPEATING.get();
        long deadline = System.nanoTime() + batch.allowance;
        REPEATING.set(tile);
        try {
            for (int i = 0; i < batch.ticks && !tile.isInvalid() && System.nanoTime() < deadline; i++) {
                if (batch.task.enabled == null) batch.task.step.invoke(tile, modularTiming);
                else batch.task.step.invoke(tile);
            }
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error && !(cause instanceof LinkageError)) throw (Error) cause;
            FAILED.put(tile, cause);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            FAILED.put(tile, failure);
        } finally {
            restore(prior);
        }
    }

    private static void restore(TileEntity prior) {
        if (prior == null) REPEATING.remove();
        else REPEATING.set(prior);
    }

    private static Batch takeBatch(TileEntity tile) {
        synchronized (QUEUED) {
            Batch batch = QUEUED.remove(tile);
            queuedTasks = !QUEUED.isEmpty();
            return batch;
        }
    }

    static boolean isNuclearPart(TileEntity tile) {
        return NUCLEAR_STRUCTURES.get(tile.getClass()) != null;
    }

    static BlockPos nuclearReference(TileEntity tile) {
        Object structure = nuclearStructure(tile);
        if (structure == null) return null;
        NuclearTask task = NUCLEAR_TASKS.get(structure.getClass());
        return Boolean.TRUE.equals(invoke(task.assembled, structure))
                ? (BlockPos) invoke(task.reference, structure) : null;
    }

    private static Object nuclearStructure(TileEntity tile) {
        Method getter = NUCLEAR_STRUCTURES.get(tile.getClass());
        return getter == null ? null : invoke(getter, tile);
    }

    private static Object invoke(Method method, Object target) {
        try {
            return method.invoke(target);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException("Machine tick failed", cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot access the machine tick", failure);
        }
    }

    static Class<?> base(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            if (name.equals(current.getName())) return current;
        }
        return null;
    }

    static Method method(Class<?> type, String name, Class<?>... arguments) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name, arguments);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Optional mods may provide the method on a superclass.
            } catch (LinkageError ignored) {
                // Unrelated optional types in a mod's method signatures can be absent.
            }
        }
        return null;
    }

    private static final class NativeTask {
        static final NativeTask NONE = new NativeTask(null, null);
        final Method step, enabled;

        NativeTask(Method step, Method enabled) {
            this.step = step;
            this.enabled = enabled;
        }

        boolean enabled(TileEntity tile) {
            if (step == null) return false;
            if (enabled == null) return true;
            try {
                return Boolean.TRUE.equals(enabled.invoke(tile));
            } catch (ReflectiveOperationException failure) {
                UselessMod.LOG.debug("Could not check the native machine scheduler for {}", tile.getClass().getName(), failure);
                return false;
            }
        }
    }

    private static final class NuclearTask {
        final Method reference, assembled, step;

        NuclearTask(Method reference, Method assembled, Method step) {
            this.reference = reference;
            this.assembled = assembled;
            this.step = step;
        }
    }

    private static final class Batch {
        final NativeTask task;
        final int ticks;
        final long allowance;

        Batch(NativeTask task, int ticks, long allowance) {
            this.task = task;
            this.ticks = ticks;
            this.allowance = allowance;
        }
    }
}
