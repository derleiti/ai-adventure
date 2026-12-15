package me.ailinux.adventure;

import java.util.Random;

/** Persist the exact java.util.Random 48-bit LCG state, without reflection.
 * The engine uses nextInt only; keep the same sequence as previous runs. */
final class RunRandom extends Random {
    private static final long MULTIPLIER = 0x5DEECE66DL, ADDEND = 0xBL;
    static final long MASK = (1L << 48) - 1;
    private long state;

    RunRandom(long seed) { super(seed); }
    @Override public synchronized void setSeed(long seed) {
        super.setSeed(seed);
        state = (seed ^ MULTIPLIER) & MASK;
    }
    @Override protected synchronized int next(int bits) {
        state = (state * MULTIPLIER + ADDEND) & MASK;
        return (int)(state >>> (48 - bits));
    }
    synchronized long snapshot() { return state; }
    synchronized void restore(long saved) {
        if (saved < 0 || saved > MASK) throw new IllegalArgumentException("Invalid random state");
        state = saved;
    }
}
