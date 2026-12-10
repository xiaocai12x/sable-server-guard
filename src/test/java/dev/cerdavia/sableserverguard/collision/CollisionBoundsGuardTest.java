package dev.cerdavia.sableserverguard.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cerdavia.sableserverguard.collision.CollisionBoundsGuard.IntBox;
import org.junit.jupiter.api.Test;

final class CollisionBoundsGuardTest {
    @Test
    void detectsNonFiniteVectors() {
        assertTrue(CollisionBoundsGuard.isFiniteVector(0.0, -1.5, 42.25));
        assertFalse(CollisionBoundsGuard.isFiniteVector(Double.NaN, 0.0, 0.0));
        assertFalse(CollisionBoundsGuard.isFiniteVector(0.0, Double.POSITIVE_INFINITY, 0.0));
        assertFalse(CollisionBoundsGuard.isFiniteVector(0.0, 0.0, Double.NEGATIVE_INFINITY));
    }

    @Test
    void enforcesSpeedLimitAndRespectsZeroDisable() {
        assertFalse(CollisionBoundsGuard.exceedsSpeedLimit(128.0, 0.0, 0.0, 128.0));
        assertTrue(CollisionBoundsGuard.exceedsSpeedLimit(128.01, 0.0, 0.0, 128.0));
        assertTrue(CollisionBoundsGuard.exceedsSpeedLimit(100.0, 100.0, 0.0, 128.0));
        assertTrue(CollisionBoundsGuard.exceedsSpeedLimit(1e200, 0.0, 0.0, 128.0));
        assertTrue(CollisionBoundsGuard.exceedsSpeedLimit(Double.NaN, 0.0, 0.0, 128.0));
        assertFalse(CollisionBoundsGuard.exceedsSpeedLimit(9999.0, 9999.0, 9999.0, 0.0));
    }

    @Test
    void intersectsPlotBoxExactlyWithoutExpandingAcrossChunkSeams() {
        final IntBox sweep = CollisionBoundsGuard.normalize(-100, -10, -100, 100, 200, 100);
        // Ship sitting right at chunk border x=15 (must never expand to x=16)
        final IntBox plot = new IntBox(14, 64, 14, 15, 65, 15);
        final IntBox clipped = CollisionBoundsGuard.intersect(sweep, plot);

        assertNotNull(clipped);
        assertEquals(new IntBox(14, 64, 14, 15, 65, 15), clipped);
        assertEquals(8L, clipped.volume());
    }

    @Test
    void treatsSableEmptyBoxAndDisjointBoxesAsNull() {
        final IntBox sweep = CollisionBoundsGuard.normalize(-50, 50, -50, 50, 150, 50);
        // Matches Sable BoundingBox3i.EMPTY (min = MAX_VALUE, max = MIN_VALUE)
        final IntBox sableEmpty = new IntBox(
                Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE
        );
        assertTrue(sableEmpty.isEmpty());
        assertEquals(0L, sableEmpty.volume());
        assertNull(CollisionBoundsGuard.intersect(sweep, sableEmpty));

        final IntBox disjoint = new IntBox(100, 60, 100, 105, 65, 105);
        assertNull(CollisionBoundsGuard.intersect(sweep, disjoint));
    }

    @Test
    void convertsChunkLocalHolderBoundsIncludingNegativeChunks() {
        // Chunk (-2, -1) has minBlockX = -32, minBlockZ = -16
        final IntBox query = new IntBox(-100, 0, -100, 100, 128, 100);
        final IntBox hit = CollisionBoundsGuard.intersectChunkLocalHolder(
                query,
                -32, -16,
                2, 64, 3,
                5, 66, 7
        );
        assertEquals(new IntBox(-30, 64, -13, -27, 66, -9), hit);
        assertEquals(4L * 3L * 5L, hit.volume());
    }

    @Test
    void volumeCalculationNeverOverflowsOnHugeBounds() {
        final IntBox huge = new IntBox(-10_000_000, -64, -10_000_000, 10_000_000, 319, 10_000_000);
        assertEquals(Long.MAX_VALUE, huge.volume());
        assertEquals(Long.MAX_VALUE, CollisionBoundsGuard.saturatingAdd(Long.MAX_VALUE - 5L, 100L));
    }
}
