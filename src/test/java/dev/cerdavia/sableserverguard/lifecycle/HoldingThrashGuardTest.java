package dev.cerdavia.sableserverguard.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class HoldingThrashGuardTest {
    @BeforeEach
    void setUp() {
        HoldingThrashGuard.clearAll();
        GuardDiagnostics.reset();
        GuardDiagnostics.configure(SableGuardConfig.defaults());
    }

    @Test
    void rapidUnloadTriggersExponentialBackoffAndExpiresCleanly() {
        final UUID id = UUID.randomUUID();
        assertEquals(0L, HoldingThrashGuard.recordUnload(id, 100L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 100L));

        assertEquals(0L, HoldingThrashGuard.recordUnload(id, 200L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 200L));

        // 3rd rapid unload within 600 ticks triggers 200t base cooldown
        assertEquals(200L, HoldingThrashGuard.recordUnload(id, 300L));
        assertTrue(HoldingThrashGuard.isInCooldown(id, 350L));
        assertTrue(HoldingThrashGuard.isInCooldown(id, 499L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 500L));

        // 4th rapid unload inside the same window doubles cooldown to 400t
        assertEquals(400L, HoldingThrashGuard.recordUnload(id, 510L));
        assertTrue(HoldingThrashGuard.isInCooldown(id, 909L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 910L));

        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
        assertEquals(2L, snap.holdingThrashBackoffs());
        assertEquals(3L, snap.holdingThrashSkips());
    }

    @Test
    void loadFailureBacksOffImmediatelyAndResetsOnSuccess() {
        final UUID id = UUID.randomUUID();
        assertEquals(200L, HoldingThrashGuard.recordLoadFailure(id, 1000L));
        assertTrue(HoldingThrashGuard.isInCooldown(id, 1199L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 1200L));

        assertEquals(400L, HoldingThrashGuard.recordLoadFailure(id, 1200L));
        assertTrue(HoldingThrashGuard.isInCooldown(id, 1599L));
        assertFalse(HoldingThrashGuard.isInCooldown(id, 1600L));

        // Successful load after cooldown resets failure streak
        HoldingThrashGuard.recordLoadSuccess(id, 1700L);
        assertEquals(200L, HoldingThrashGuard.recordLoadFailure(id, 1800L));
    }

    @Test
    void lruMapIsStrictlyBounded() {
        for (int i = 0; i < HoldingThrashGuard.MAX_TRACKED_SUBLEVELS + 250; i++) {
            HoldingThrashGuard.recordLoadFailure(UUID.randomUUID(), 100L + i);
        }
        assertTrue(HoldingThrashGuard.trackedCount() <= HoldingThrashGuard.MAX_TRACKED_SUBLEVELS);
    }
}
