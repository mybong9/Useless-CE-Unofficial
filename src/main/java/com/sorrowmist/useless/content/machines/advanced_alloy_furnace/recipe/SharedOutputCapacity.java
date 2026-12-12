package com.sorrowmist.useless.content.machines.advanced_alloy_furnace.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Non-mutating capacity check for homogeneous slots (item, fluid or chemical).
 * A partially occupied slot only helps its own type. Empty slots are shared:
 * after one type claims a slot its spare room cannot be used by another.
 */
public final class SharedOutputCapacity<T> {
    private static final class Demand<T> {
        final T key;
        long perCraft;
        long matchingRoom;

        Demand(T key, long amount) {
            this.key = key;
            this.perCraft = amount;
        }
    }

    private final BiPredicate<T, T> same;
    private final List<Demand<T>> demands = new ArrayList<>();
    private final long[] emptySlots;
    private int emptyCount;
    private long emptyRoom;
    private boolean overflow;

    public SharedOutputCapacity(int slots, BiPredicate<T, T> same) {
        this.emptySlots = new long[slots];
        this.same = same;
    }

    public void require(T key, long amount) {
        if (amount <= 0) return;
        for (Demand<T> demand : demands) {
            if (same.test(demand.key, key)) {
                if (amount > Long.MAX_VALUE - demand.perCraft) overflow = true;
                else demand.perCraft += amount;
                return;
            }
        }
        demands.add(new Demand<>(key, amount));
    }

    /** Call after registering all outputs, in physical slot order. Null denotes an empty slot. */
    public void offer(T stored, long free) {
        if (free <= 0) return;
        if (stored == null) {
            emptySlots[emptyCount++] = free;
            emptyRoom = saturatingAdd(emptyRoom, free);
            return;
        }
        for (Demand<T> demand : demands) {
            if (same.test(demand.key, stored)) {
                demand.matchingRoom = saturatingAdd(demand.matchingRoom, free);
                return;
            }
        }
    }

    public int limit(int upper) {
        if (overflow || upper <= 0) return 0;
        for (Demand<T> demand : demands) {
            long room = saturatingAdd(demand.matchingRoom, emptyRoom);
            upper = (int) Math.min(upper, room / demand.perCraft);
        }
        // This also bounds the products in fits() to signed long range.
        if (demands.size() <= 1 || upper == 0 || fits(upper)) return upper;
        int lower = 0;
        while (lower < upper) {
            int middle = lower + (int) (((long) upper - lower + 1) / 2);
            if (fits(middle)) lower = middle;
            else upper = middle - 1;
        }
        return lower;
    }

    private boolean fits(int crafts) {
        int next = 0;
        for (Demand<T> demand : demands) {
            long needed = demand.perCraft * crafts - demand.matchingRoom;
            while (needed > 0) {
                if (next == emptyCount) return false;
                needed -= emptySlots[next++];
            }
        }
        return true;
    }

    private static long saturatingAdd(long a, long b) {
        return b > Long.MAX_VALUE - a ? Long.MAX_VALUE : a + b;
    }
}
