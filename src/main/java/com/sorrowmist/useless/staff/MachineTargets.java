package com.sorrowmist.useless.staff;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

final class MachineTargets {
    private static final String MODULAR = "hellfirepvp.modularmachinery.common.tiles.base.TileMultiblockMachineController";
    private static final String MEK_MULTIBLOCK = "mekanism.common.tile.multiblock.TileEntityMultiblock";
    private static final String MEK_GLASS = "mekanism.common.tile.TileEntityStructuralGlass";
    private static final String MEK_EVAPORATION_PART = "mekanism.common.tile.multiblock.TileEntityThermalEvaporationBlock";
    private static final String MEK_EVAPORATION_CONTROLLER = "mekanism.common.tile.multiblock.TileEntityThermalEvaporationController";
    private static final String MEK_REACTOR = "mekanism.generators.common.tile.reactor.TileEntityReactorBlock";
    private static final String[] CONTROLLER_METHODS = {"master", "getMaster", "getController", "getControllerTile",
            "getControllerTileEntity", "getReactorInstance", "getReactor"};
    private static final Map<Object, WeakReference<TileEntity>> MEK_RENDERERS = new WeakHashMap<>();

    private static final ClassValue<TargetAccess> TARGETS = new ClassValue<TargetAccess>() {
        @Override protected TargetAccess computeValue(Class<?> type) {
            Class<?> multiblock = MachineTicks.base(type, MEK_MULTIBLOCK);
            if (multiblock != null) return new TargetAccess(field(multiblock, "structure"), null, null, null,
                    field(multiblock, "isRendering"));
            Class<?> glass = MachineTicks.base(type, MEK_GLASS);
            if (glass != null) return new TargetAccess(null, field(glass, "master"), null, null, null);
            Class<?> evaporator = MachineTicks.base(type, MEK_EVAPORATION_PART);
            if (evaporator != null && MachineTicks.base(type, MEK_EVAPORATION_CONTROLLER) == null) {
                return new TargetAccess(null, field(evaporator, "master"), null, null, null);
            }
            Class<?> reactor = MachineTicks.base(type, MEK_REACTOR);
            if (reactor != null) return new TargetAccess(null, null, MachineTicks.method(reactor, "getReactor"), null, null);
            for (String name : CONTROLLER_METHODS) {
                Method method = MachineTicks.method(type, name);
                if (method != null && TileEntity.class.isAssignableFrom(method.getReturnType())) {
                    return new TargetAccess(null, null, null, method, null);
                }
            }
            return new TargetAccess(null, null, null, null, null);
        }
    };

    private static final ClassValue<Method> POSITIONS = new ClassValue<Method>() {
        @Override protected Method computeValue(Class<?> type) { return MachineTicks.method(type, "getPos"); }
    };
    private static final ClassValue<Field> LOCATIONS = new ClassValue<Field>() {
        @Override protected Field computeValue(Class<?> type) { return field(type, "locations"); }
    };
    private static final ClassValue<Field> REACTOR_CONTROLLERS = new ClassValue<Field>() {
        @Override protected Field computeValue(Class<?> type) { return field(type, "controller"); }
    };
    private static final ClassValue<Method> MODULAR_PATTERNS = new ClassValue<Method>() {
        @Override protected Method computeValue(Class<?> type) {
            Class<?> controller = MachineTicks.base(type, MODULAR);
            return controller == null ? null : MachineTicks.method(controller, "getFoundPattern");
        }
    };
    private static final ClassValue<Method> MODULAR_POSITIONS = new ClassValue<Method>() {
        @Override protected Method computeValue(Class<?> type) { return MachineTicks.method(type, "hasBlockAt", BlockPos.class); }
    };

    private MachineTargets() {}

    static TileEntity resolve(WorldServer world, BlockPos pos, boolean findCasing) {
        TileEntity target = resolve(world, at(world, pos));
        return target == null && findCasing ? modularCasing(world, pos) : target;
    }

    static TileEntity resolve(WorldServer world, TileEntity tile) {
        for (int depth = 0; depth < 4 && valid(world, tile); depth++) {
            if (MachineTicks.isNuclearPart(tile)) {
                BlockPos reference = MachineTicks.nuclearReference(tile);
                TileEntity target = reference == null ? null : at(world, reference);
                return valid(world, target) && MachineTicks.isNuclearPart(target)
                        && reference.equals(MachineTicks.nuclearReference(target)) ? target : null;
            }
            TileEntity controller = TARGETS.get(tile.getClass()).controller(world, tile);
            if (controller == tile) return tickable(tile) ? tile : null;
            tile = controller;
        }
        return null;
    }

    static boolean valid(WorldServer world, TileEntity tile) {
        return tile != null && !tile.isInvalid() && tile.getWorld() == world && at(world, tile.getPos()) == tile;
    }

    private static TileEntity at(WorldServer world, BlockPos pos) {
        return world.isBlockLoaded(pos) ? world.getTileEntity(pos) : null;
    }

    private static boolean tickable(TileEntity tile) {
        String type = tile.getClass().getName();
        if (type.startsWith("net.minecraft.tileentity.TileEntityBeacon")
                || type.startsWith("net.minecraft.tileentity.TileEntityEndPortal")) return false;
        return tile instanceof ITickable || AeAcceleration.available(tile);
    }

    private static TileEntity modularCasing(WorldServer world, BlockPos pos) {
        if (!Loader.isModLoaded("modularmachinery")) return null;
        TileEntity nearest = null;
        double distance = Double.MAX_VALUE;
        for (TileEntity tile : world.loadedTileEntityList) {
            Method readPattern = MODULAR_PATTERNS.get(tile.getClass());
            if (readPattern == null || !valid(world, tile)) continue;
            double candidate = pos.distanceSq(tile.getPos());
            if (candidate >= distance) continue;
            Object pattern = invoke(readPattern, tile);
            if (pattern == null) continue;
            Method includes = MODULAR_POSITIONS.get(pattern.getClass());
            if (includes != null && Boolean.TRUE.equals(invoke(includes, pattern, pos.subtract(tile.getPos())))) {
                nearest = tile;
                distance = candidate;
            }
        }
        return nearest;
    }

    private static TileEntity mekanismRenderer(WorldServer world, TileEntity tile, Object structure) {
        TargetAccess access = TARGETS.get(tile.getClass());
        if (Boolean.TRUE.equals(read(access.rendering, tile))) return tile;
        WeakReference<TileEntity> reference = MEK_RENDERERS.get(structure);
        TileEntity cached = reference == null ? null : reference.get();
        if (valid(world, cached) && isRenderer(cached, structure)) return cached;
        Object locations = read(LOCATIONS.get(structure.getClass()), structure);
        if (locations instanceof Iterable) {
            for (Object coordinate : (Iterable<?>) locations) {
                TileEntity candidate = atCoordinate(world, coordinate);
                if (candidate != null && isRenderer(candidate, structure)) {
                    MEK_RENDERERS.put(structure, new WeakReference<>(candidate));
                    return candidate;
                }
            }
        }
        return null;
    }

    private static boolean isRenderer(TileEntity tile, Object structure) {
        TargetAccess access = TARGETS.get(tile.getClass());
        return access.structure != null && read(access.structure, tile) == structure
                && Boolean.TRUE.equals(read(access.rendering, tile));
    }

    private static TileEntity atCoordinate(WorldServer world, Object coordinate) {
        if (coordinate == null) return null;
        Method position = POSITIONS.get(coordinate.getClass());
        Object pos = position == null ? null : invoke(position, coordinate);
        return pos instanceof BlockPos ? at(world, (BlockPos) pos) : null;
    }

    private static Field field(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Compatibility fields may be declared on a superclass.
            }
        }
        return null;
    }

    private static Object read(Field field, Object instance) {
        if (field != null) {
            try { return field.get(instance); } catch (IllegalAccessException ignored) { }
        }
        return null;
    }

    private static Object invoke(Method method, Object instance, Object... arguments) {
        try { return method.invoke(instance, arguments); } catch (ReflectiveOperationException ignored) { return null; }
    }

    private static final class TargetAccess {
        final Field structure, coordinate, rendering;
        final Method reactor, master;

        TargetAccess(Field structure, Field coordinate, Method reactor, Method master, Field rendering) {
            this.structure = structure;
            this.coordinate = coordinate;
            this.reactor = reactor;
            this.master = master;
            this.rendering = rendering;
        }

        TileEntity controller(WorldServer world, TileEntity tile) {
            if (structure != null) {
                Object data = read(structure, tile);
                return data == null ? null : mekanismRenderer(world, tile, data);
            }
            if (coordinate != null) return atCoordinate(world, read(coordinate, tile));
            Object controller;
            if (reactor != null) {
                Object entry = invoke(reactor, tile);
                controller = entry == null ? null : read(REACTOR_CONTROLLERS.get(entry.getClass()), entry);
            } else if (master != null) {
                controller = invoke(master, tile);
            } else return tile;
            return controller instanceof TileEntity ? (TileEntity) controller : null;
        }
    }
}
