package com.sorrowmist.useless.recipe;

import com.sorrowmist.useless.content.machines.advanced_alloy_furnace.recipe.SharedOutputCapacity;

import java.util.Random;

/** Exercises the actual output planner without Minecraft, AE2 or a world. */
public final class SharedOutputCapacityChecks {
    private SharedOutputCapacityChecks() {}

    public static void main(String[] args) {
        run();
    }

    static void run() {
        var shared = new SharedOutputCapacity<String>(2, String::equals);
        shared.require("plank", 6);
        shared.require("sawdust", 1);
        shared.offer(null, 64);
        expect(0, shared.limit(Integer.MAX_VALUE));
        shared.offer("plank", 18);
        expect(3, shared.limit(Integer.MAX_VALUE));
        expect(2, shared.limit(2));

        var duplicate = new SharedOutputCapacity<String>(1, String::equals);
        duplicate.require("water", 250);
        duplicate.require("water", 250);
        duplicate.offer(null, 1000);
        expect(2, duplicate.limit(Integer.MAX_VALUE));

        var large = new SharedOutputCapacity<String>(2, String::equals);
        large.require("oxygen", Long.MAX_VALUE);
        large.offer(null, Long.MAX_VALUE);
        expect(1, large.limit(Integer.MAX_VALUE));
        large.require("oxygen", 1);
        expect(0, large.limit(Integer.MAX_VALUE));

        var items = new SharedOutputCapacity<String>(2, String::equals);
        items.require("potion#1", 1);
        items.require("potion#2", 1);
        items.offer(null, Integer.MAX_VALUE);
        items.offer(null, Integer.MAX_VALUE);
        expect(Integer.MAX_VALUE, items.limit(Integer.MAX_VALUE));

        // Check against an independent exhaustive assignment of small, equal-sized tanks.
        var random = new Random(0x1f0a);
        for (int i = 0; i < 500; i++) {
            var tanks = new SharedOutputCapacity<Integer>(6, Integer::equals);
            int[] rates = {random.nextInt(5) + 1, random.nextInt(4) + 1, random.nextInt(3) + 1};
            for (int type = 0; type < 3; type++) tanks.require(type, rates[type]);
            int[] matching = new int[3];
            int empty = 0;
            for (int slot = 0; slot < 6; slot++) {
                int type = random.nextInt(4);
                if (type == 3) {
                    tanks.offer(null, 8);
                    empty++;
                } else {
                    int space = random.nextInt(8);
                    matching[type] += space;
                    tanks.offer(type, space);
                }
            }
            int expected = 0;
            for (int a = 0; a <= empty; a++) {
                for (int b = 0; b <= empty - a; b++) {
                    int c = empty - a - b;
                    expected = Math.max(expected, Math.min((matching[0] + 8 * a) / rates[0],
                            Math.min((matching[1] + 8 * b) / rates[1], (matching[2] + 8 * c) / rates[2])));
                }
            }
            expect(expected, tanks.limit(Integer.MAX_VALUE));
        }
        System.out.println("Furnace shared output capacity checks passed (507 cases).");
    }

    private static void expect(int expected, int actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + " but got " + actual);
    }
}
