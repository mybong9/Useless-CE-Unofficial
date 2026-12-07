package com.sorrowmist.useless.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

public enum ChainMiningShape {
    SHAPELESS("shapeless"),
    SMALL_TUNNEL("small_tunnel"),
    SMALL_SQUARE("small_square"),
    LARGE_TUNNEL("large_tunnel"),
    MINING_TUNNEL("mining_tunnel"),
    ESCAPE_TUNNEL("escape_tunnel");

    private final String path;

    ChainMiningShape(String path) { this.path = path; }

    public String label() { return "gui.useless_mod.shape." + path; }

    public static ChainMiningShape byIndex(int index) {
        ChainMiningShape[] shapes = values();
        return index >= 0 && index < shapes.length ? shapes[index] : SHAPELESS;
    }

    ChainMiningShape cycle(int direction) {
        ChainMiningShape[] shapes = values();
        return shapes[Math.floorMod(ordinal() + Integer.signum(direction), shapes.length)];
    }

    List<BlockPos> targets(BlockPos origin, EnumFacing face, EnumFacing playerFacing, int limit, Predicate<BlockPos> matches) {
        List<BlockPos> blocks = new ArrayList<>();
        if (this == SMALL_SQUARE || this == LARGE_TUNNEL) {
            BlockPos layer = origin;
            int depth = 0;
            while (blocks.size() < limit) {
                int before = blocks.size();
                for (int a = -1; a <= 1 && blocks.size() < limit; a++) {
                    for (int b = -1; b <= 1 && blocks.size() < limit; b++) {
                        if (depth == 0 && a == 0 && b == 0) continue;
                        BlockPos pos = face.getAxis() == EnumFacing.Axis.X ? layer.add(0, a, b)
                                : face.getAxis() == EnumFacing.Axis.Y ? layer.add(a, 0, b) : layer.add(a, b, 0);
                        if (matches.test(pos)) blocks.add(pos);
                    }
                }
                if (this == SMALL_SQUARE || blocks.size() == before) break;
                layer = layer.offset(face.getOpposite());
                depth++;
            }
        } else {
            boolean diagonal = this == MINING_TUNNEL || this == ESCAPE_TUNNEL;
            EnumFacing direction = face.getOpposite();
            if (diagonal && face.getAxis().isVertical()) direction = playerFacing;
            for (int step = 1; step <= limit; step++) {
                int rise = !diagonal ? 0 : this == MINING_TUNNEL ? -step : step;
                BlockPos pos = origin.offset(direction, step).up(rise);
                if (!matches.test(pos)) break;
                blocks.add(pos);
            }
        }
        return blocks;
    }
}
