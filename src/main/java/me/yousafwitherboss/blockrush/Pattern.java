package me.yousafwitherboss.blockrush;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

final class Pattern {

    private static final int EMPTY = -1;
    private static final int TAKEN = -2;

    private final int width;
    private final int[] kinds;
    private final int[] starts;
    private int[] used = {};

    Pattern(int width, int length) {
        this.width = width;
        this.kinds = new int[width * length];
        this.starts = new int[kinds.length];
        Arrays.setAll(starts, i -> i);
    }

    int kindAt(int cell) {
        return kinds[cell];
    }

    boolean has(int kind) {
        return used[kind] > 0;
    }

    void shuffle(int amount, int largestGroup) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = starts.length - 1; i > 0; i--) {
            int other = random.nextInt(i + 1);
            int swap = starts[i];
            starts[i] = starts[other];
            starts[other] = swap;
        }

        Arrays.fill(kinds, EMPTY);
        used = new int[amount];
        int[] group = new int[largestGroup];
        for (int start : starts) {
            if (kinds[start] != EMPTY) {
                continue;
            }
            int size = grow(start, group, random.nextInt(largestGroup) + 1, random);
            int kind = rarest(group, size, random);
            for (int i = 0; i < size; i++) {
                kinds[group[i]] = kind;
            }
            used[kind] += size;
        }
    }

    private int grow(int start, int[] group, int wanted, ThreadLocalRandom random) {
        group[0] = start;
        kinds[start] = TAKEN;
        int size = 1;
        for (int tries = wanted * 4; size < wanted && tries > 0; tries--) {
            int next = neighbour(group[random.nextInt(size)], random.nextInt(4));
            if (next >= 0 && kinds[next] == EMPTY) {
                kinds[next] = TAKEN;
                group[size++] = next;
            }
        }
        return size;
    }

    private int rarest(int[] group, int size, ThreadLocalRandom random) {
        boolean[] touching = new boolean[used.length];
        for (int i = 0; i < size; i++) {
            for (int side = 0; side < 4; side++) {
                int next = neighbour(group[i], side);
                if (next >= 0 && kinds[next] >= 0) {
                    touching[kinds[next]] = true;
                }
            }
        }
        int offset = random.nextInt(used.length);
        int best = -1;
        for (int i = 0; i < used.length; i++) {
            int kind = (i + offset) % used.length;
            if (!touching[kind] && (best < 0 || used[kind] < used[best])) {
                best = kind;
            }
        }
        return best < 0 ? offset : best;
    }

    private int neighbour(int cell, int side) {
        int column = cell % width;
        return switch (side) {
            case 0 -> column > 0 ? cell - 1 : -1;
            case 1 -> column < width - 1 ? cell + 1 : -1;
            case 2 -> cell >= width ? cell - width : -1;
            default -> cell + width < kinds.length ? cell + width : -1;
        };
    }
}
