package taleksbetterlandscape;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.IntBinaryOperator;

/**
 * Process-wide cache of surface heights per 4x4 block column, shared by all chunks and threads.
 * Without it every chunk re-estimated ~100+ columns around itself that its neighbours had just done too,
 * and outside its own chunk each estimate re-runs the whole terrain stack.
 * One 64-bit slot = 48-bit column key + 16-bit height, so a read can never see half an entry.
 * ponytail: direct-mapped (a collision just recomputes), one table per world (noise config).
 */
public final class HeightCache {
    private static final int BITS = 18;
    /** worlds (noise configs) kept at once, 2 MB each */
    private static final int MAX_TABLES = 4;

    private record Table(WeakReference<Object> owner, AtomicLongArray slots) {
    }

    // replaced as a whole, never edited: a thread keeps writing into the table of its own world
    private static volatile Table[] tables = new Table[0];

    private HeightCache() {
    }

    public static int get(Object world, int x, int z, IntBinaryOperator compute) {
        AtomicLongArray slots = slots(world);
        long key = (((long) (x >> 2) & 0xFFFFFF) << 24) | ((long) (z >> 2) & 0xFFFFFF);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        long e = slots.get(slot);
        if (e != 0 && (e >>> 16) == key) {
            int v = (int) (e & 0xFFFF);
            return v == 0xFFFF ? Integer.MAX_VALUE : v - 2048;
        }
        int h = compute.applyAsInt(x, z);
        int v = h == Integer.MAX_VALUE || h > 60000 ? 0xFFFF : Math.max(h + 2048, 1);
        slots.set(slot, (key << 16) | v);
        return h;
    }

    private static AtomicLongArray slots(Object world) {
        for (Table t : tables) {
            if (t.owner().get() == world) {
                return t.slots();
            }
        }
        return add(world);
    }

    private static synchronized AtomicLongArray add(Object world) {
        List<Table> next = new ArrayList<>();
        for (Table t : tables) {
            Object o = t.owner().get();
            if (o == world) {
                return t.slots();
            }
            if (o != null) {
                next.add(t);
            }
        }
        if (next.size() >= MAX_TABLES) {
            next.remove(0);
        }
        Table created = new Table(new WeakReference<>(world), new AtomicLongArray(1 << BITS));
        next.add(created);
        tables = next.toArray(new Table[0]);
        return created.slots();
    }

    /**
     * Surface height at one block, blended bilinearly between the 4x4 cells (a cell's value sits at its centre).
     * Without it every height, slope and gradient band built on it is constant per 4x4 square, so painted edges
     * follow the cell grid. Falls back to the raw cell value when a neighbour cell has no height.
     */
    public static double smooth(IntBinaryOperator cell, int x, int z) {
        int i = Math.floorDiv(x - 2, 4);
        int j = Math.floorDiv(z - 2, 4);
        double fx = (x - 2 - i * 4) / 4.0;
        double fz = (z - 2 - j * 4) / 4.0;
        int h00 = cell.applyAsInt(i * 4, j * 4);
        int h10 = cell.applyAsInt(i * 4 + 4, j * 4);
        int h01 = cell.applyAsInt(i * 4, j * 4 + 4);
        int h11 = cell.applyAsInt(i * 4 + 4, j * 4 + 4);
        if (h00 == Integer.MAX_VALUE || h10 == Integer.MAX_VALUE || h01 == Integer.MAX_VALUE || h11 == Integer.MAX_VALUE) {
            return cell.applyAsInt(x, z);
        }
        return (h00 * (1 - fx) + h10 * fx) * (1 - fz) + (h01 * (1 - fx) + h11 * fx) * fz;
    }
}
