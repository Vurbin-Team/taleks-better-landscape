package taleksbetterlandscape;

import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.IntBinaryOperator;

/**
 * Process-wide cache of surface heights per 4x4 block column, shared by all chunks and threads.
 * Without it every chunk re-estimated ~100+ columns around itself that its neighbours had just done too,
 * and outside its own chunk each estimate re-runs the whole terrain stack.
 * One 64-bit slot = 48-bit column key + 16-bit height, so a read can never see half an entry.
 * ponytail: direct-mapped (a collision just recomputes), cleared when the world (noise config) changes.
 */
public final class HeightCache {
    private static final int BITS = 18;
    private static final AtomicLongArray SLOTS = new AtomicLongArray(1 << BITS);
    private static volatile Object owner;

    private HeightCache() {
    }

    public static int get(Object world, int x, int z, IntBinaryOperator compute) {
        if (owner != world) {
            reset(world);
        }
        long key = (((long) (x >> 2) & 0xFFFFFF) << 24) | ((long) (z >> 2) & 0xFFFFFF);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        long e = SLOTS.get(slot);
        if (e != 0 && (e >>> 16) == key) {
            int v = (int) (e & 0xFFFF);
            return v == 0xFFFF ? Integer.MAX_VALUE : v - 2048;
        }
        int h = compute.applyAsInt(x, z);
        int v = h == Integer.MAX_VALUE || h > 60000 ? 0xFFFF : Math.max(h + 2048, 1);
        SLOTS.set(slot, (key << 16) | v);
        return h;
    }

    private static synchronized void reset(Object world) {
        if (owner == world) {
            return;
        }
        for (int i = 0; i < SLOTS.length(); i++) {
            SLOTS.set(i, 0);
        }
        owner = world;
    }
}
