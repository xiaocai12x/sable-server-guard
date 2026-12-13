package dev.cerdavia.sableserverguard.lifecycle;

import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks per-sublevel rapid unload/reload thrashing and load failures in Sable's holding chunk map,
 * applying bounded exponential cooldowns so broken or border-oscillating sub-levels stop burning
 * main-thread CPU without deleting or losing the player's sub-level data.
 */
public final class HoldingThrashGuard {
    public static final int MAX_TRACKED_SUBLEVELS = 1_024;
    public static final long RAPID_UNLOAD_WINDOW_TICKS = 600L; // 30 seconds
    public static final int RAPID_UNLOAD_THRESHOLD = 3;
    public static final long BASE_COOLDOWN_TICKS = 200L;       // 10 seconds
    public static final long MAX_COOLDOWN_TICKS = 2_400L;      // 120 seconds

    private static final Object LOCK = new Object();
    private static final LinkedHashMap<UUID, Entry> ENTRIES = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<UUID, Entry> eldest) {
            return this.size() > MAX_TRACKED_SUBLEVELS;
        }
    };

    private static final class Entry {
        long windowStartTick;
        int rapidUnloadCount;
        int consecutiveFailures;
        long cooldownUntilTick;
    }

    private HoldingThrashGuard() {
    }

    public static boolean isInCooldown(final UUID uuid, final long gameTime) {
        if (uuid == null) {
            return false;
        }
        final boolean blocked;
        synchronized (LOCK) {
            final Entry entry = ENTRIES.get(uuid);
            blocked = entry != null && gameTime < entry.cooldownUntilTick;
        }
        if (blocked) {
            GuardDiagnostics.recordHoldingThrashSkip();
        }
        return blocked;
    }

    public static long recordUnload(final UUID uuid, final long gameTime) {
        if (uuid == null) {
            return 0L;
        }
        long appliedCooldown = 0L;
        int count = 0;
        synchronized (LOCK) {
            final Entry entry = ENTRIES.computeIfAbsent(uuid, ignored -> {
                final Entry created = new Entry();
                created.windowStartTick = gameTime;
                return created;
            });
            if (gameTime < entry.windowStartTick || (gameTime - entry.windowStartTick) > RAPID_UNLOAD_WINDOW_TICKS) {
                entry.windowStartTick = gameTime;
                entry.rapidUnloadCount = 1;
            } else {
                entry.rapidUnloadCount++;
            }
            count = entry.rapidUnloadCount;
            if (count >= RAPID_UNLOAD_THRESHOLD) {
                final int shift = Math.min(4, count - RAPID_UNLOAD_THRESHOLD);
                appliedCooldown = Math.min(MAX_COOLDOWN_TICKS, BASE_COOLDOWN_TICKS << shift);
                entry.cooldownUntilTick = Math.max(entry.cooldownUntilTick, gameTime + appliedCooldown);
            }
        }
        if (appliedCooldown > 0L) {
            GuardDiagnostics.recordHoldingThrashBackoff();
            GuardDiagnostics.warnLimited(
                    "holding-thrash-unload:" + uuid,
                    "Sub-level {} unloaded {} times within {} ticks; applying {}t reload backoff to stop holding-map thrashing",
                    uuid,
                    count,
                    RAPID_UNLOAD_WINDOW_TICKS,
                    appliedCooldown
            );
        }
        return appliedCooldown;
    }

    public static long recordLoadFailure(final UUID uuid, final long gameTime) {
        if (uuid == null) {
            return 0L;
        }
        final long appliedCooldown;
        final int failures;
        synchronized (LOCK) {
            final Entry entry = ENTRIES.computeIfAbsent(uuid, ignored -> {
                final Entry created = new Entry();
                created.windowStartTick = gameTime;
                return created;
            });
            entry.consecutiveFailures++;
            failures = entry.consecutiveFailures;
            final int shift = Math.min(4, failures - 1);
            appliedCooldown = Math.min(MAX_COOLDOWN_TICKS, BASE_COOLDOWN_TICKS << shift);
            entry.cooldownUntilTick = Math.max(entry.cooldownUntilTick, gameTime + appliedCooldown);
        }
        GuardDiagnostics.recordHoldingThrashBackoff();
        GuardDiagnostics.warnLimited(
                "holding-thrash-fail:" + uuid,
                "Sub-level {} failed to load (consecutiveFailures={}); applying {}t reload backoff",
                uuid,
                failures,
                appliedCooldown
        );
        return appliedCooldown;
    }

    public static void recordLoadSuccess(final UUID uuid, final long gameTime) {
        if (uuid == null) {
            return;
        }
        synchronized (LOCK) {
            final Entry entry = ENTRIES.get(uuid);
            if (entry != null) {
                entry.consecutiveFailures = 0;
                if (gameTime >= entry.cooldownUntilTick && (gameTime - entry.windowStartTick) > RAPID_UNLOAD_WINDOW_TICKS) {
                    ENTRIES.remove(uuid);
                }
            }
        }
    }

    public static int trackedCount() {
        synchronized (LOCK) {
            return ENTRIES.size();
        }
    }

    public static void clearAll() {
        synchronized (LOCK) {
            ENTRIES.clear();
        }
    }
}
