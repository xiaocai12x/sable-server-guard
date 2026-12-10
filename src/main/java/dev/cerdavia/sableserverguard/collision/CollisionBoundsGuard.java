package dev.cerdavia.sableserverguard.collision;

/**
 * Pure, Minecraft-free math and validation helpers for SubLevel entity collision guarding.
 */
public final class CollisionBoundsGuard {
    private CollisionBoundsGuard() {
    }

    public record IntBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean isEmpty() {
            return minX > maxX || minY > maxY || minZ > maxZ;
        }

        /**
         * Overflow-safe block count enclosed by this inclusive integer box.
         */
        public long volume() {
            if (isEmpty()) {
                return 0L;
            }
            final long dx = (long) maxX - (long) minX + 1L;
            final long dy = (long) maxY - (long) minY + 1L;
            final long dz = (long) maxZ - (long) minZ + 1L;
            if (dx > 1_000_000L || dy > 1_000_000L || dz > 1_000_000L) {
                return Long.MAX_VALUE;
            }
            final long xy = dx * dy;
            if (xy > Long.MAX_VALUE / dz) {
                return Long.MAX_VALUE;
            }
            return xy * dz;
        }
    }

    public static boolean isFiniteVector(final double x, final double y, final double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
    }

    public static boolean exceedsSpeedLimit(
            final double x,
            final double y,
            final double z,
            final double maxSpeed
    ) {
        if (maxSpeed <= 0.0D || !Double.isFinite(maxSpeed)) {
            return false;
        }
        if (!isFiniteVector(x, y, z)) {
            return true;
        }
        final double lenSq = x * x + y * y + z * z;
        if (!Double.isFinite(lenSq)) {
            return true;
        }
        return lenSq > maxSpeed * maxSpeed;
    }

    public static IntBox normalize(
            final int x1, final int y1, final int z1,
            final int x2, final int y2, final int z2
    ) {
        return new IntBox(
                Math.min(x1, x2),
                Math.min(y1, y2),
                Math.min(z1, z2),
                Math.max(x1, x2),
                Math.max(y1, y2),
                Math.max(z1, z2)
        );
    }

    /**
     * Exact intersection of two inclusive integer boxes, or {@code null} if disjoint/empty.
     * Never expands plot bounds outward (avoids stepping across chunk seams into unloaded chunks).
     */
    public static IntBox intersect(final IntBox a, final IntBox b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return null;
        }
        final int minX = Math.max(a.minX, b.minX);
        final int minY = Math.max(a.minY, b.minY);
        final int minZ = Math.max(a.minZ, b.minZ);
        final int maxX = Math.min(a.maxX, b.maxX);
        final int maxY = Math.min(a.maxY, b.maxY);
        final int maxZ = Math.min(a.maxZ, b.maxZ);
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return null;
        }
        return new IntBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static IntBox clampY(final IntBox box, final int minBuildY, final int maxBuildYInclusive) {
        if (box == null || box.isEmpty() || minBuildY > maxBuildYInclusive) {
            return null;
        }
        final int minY = Math.max(box.minY, minBuildY);
        final int maxY = Math.min(box.maxY, maxBuildYInclusive);
        if (minY > maxY) {
            return null;
        }
        if (minY == box.minY && maxY == box.maxY) {
            return box;
        }
        return new IntBox(box.minX, minY, box.minZ, box.maxX, maxY, box.maxZ);
    }

    /**
     * Converts a PlotChunkHolder's chunk-local XZ + world Y bounds into global plot block bounds
     * and intersects them with {@code query}. Returns {@code null} if disjoint or empty.
     */
    public static IntBox intersectChunkLocalHolder(
            final IntBox query,
            final int chunkMinBlockX,
            final int chunkMinBlockZ,
            final int localMinX, final int worldMinY, final int localMinZ,
            final int localMaxX, final int worldMaxY, final int localMaxZ
    ) {
        if (query == null || query.isEmpty()
                || localMinX > localMaxX || worldMinY > worldMaxY || localMinZ > localMaxZ) {
            return null;
        }
        final int hx0 = saturateInt((long) chunkMinBlockX + localMinX);
        final int hz0 = saturateInt((long) chunkMinBlockZ + localMinZ);
        final int hx1 = saturateInt((long) chunkMinBlockX + localMaxX);
        final int hz1 = saturateInt((long) chunkMinBlockZ + localMaxZ);
        if (hx0 > hx1 || hz0 > hz1) {
            return null;
        }
        final int minX = Math.max(query.minX, hx0);
        final int minY = Math.max(query.minY, worldMinY);
        final int minZ = Math.max(query.minZ, hz0);
        final int maxX = Math.min(query.maxX, hx1);
        final int maxY = Math.min(query.maxY, worldMaxY);
        final int maxZ = Math.min(query.maxZ, hz1);
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return null;
        }
        return new IntBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static long saturatingAdd(final long a, final long b) {
        if (a >= Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }

    private static int saturateInt(final long value) {
        if (value < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) value;
    }
}
