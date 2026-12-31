package com.kadamitas.warlockery.brew;

import java.util.ArrayDeque;

/** One entry per paid bottle, never per bonus copy. Automatic withdrawals use the already credited copies. */
final class KettleBottleRolls {
    private static final int RANGE = 10_000;
    private final ArrayDeque<Integer> pending = new ArrayDeque<>();
    private int count;

    static int copies(final int roll, final int first, final int second) {
        return (roll % 100 < first ? 1 : 0) + (roll / 100 < second ? 1 : 0);
    }

    void record(final int roll, final int credited) {
        pending.addLast(credited * RANGE + roll);
    }

    void reconcile(final int current) {
        if (current > count || current <= 0) pending.clear();
        for (int i = current; i < count && !pending.isEmpty(); i++) pending.removeFirst();
        count = current;
    }

    void afterBatch(final int size) {
        count = size;
    }

    int collect(final int current, final int first, final int second) {
        reconcile(current);
        if (pending.isEmpty()) return 0;
        final int entry = pending.removeFirst();
        final int delta = copies(entry % RANGE, first, second) - entry / RANGE;
        count = Math.max(0, current - 1 + delta);
        return Math.max(1 - current, delta);
    }

    boolean isEmpty() {
        return pending.isEmpty();
    }

    int[] save() {
        final int[] data = new int[1 + pending.size()];
        data[0] = count;
        int i = 1;
        for (final int entry : pending) data[i++] = entry;
        return data;
    }

    void load(final int[] data) {
        pending.clear();
        count = 0;
        if (data.length < 2 || data.length > 100 || data[0] < data.length - 1 || data[0] > 99) return;
        count = data[0];
        for (int i = 1; i < data.length; i++) {
            if (data[i] >= 0 && data[i] < 3 * RANGE) pending.addLast(data[i]);
        }
    }
}
