package dev.cerdavia.sableserverguard.diagnostics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class GuardDiagnosticsTest {
    @BeforeEach
    void setUp() {
        GuardDiagnostics.reset();
        GuardDiagnostics.configure(SableGuardConfig.defaults());
    }

    @Test
    void warningTableIsStrictlyBoundedAgainstMemoryLeaks() {
        GuardDiagnostics.configure(new SableGuardConfig(
                true, true, true, true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                64, 10, false
        ));
        for (int i = 0; i < 5_000; i++) {
            GuardDiagnostics.nextEmittedCount("unique-uuid-" + i);
        }

        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
        assertEquals(64, snap.maxTrackedWarningKeys());
        assertTrue(snap.trackedWarningKeys() <= 64, "LRU cap exceeded: " + snap.trackedWarningKeys());
    }

    @Test
    void emitsOnFirstAndEveryNthOccurrence() {
        GuardDiagnostics.configure(new SableGuardConfig(
                true, true, true, true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                64, 5, false
        ));
        assertEquals(1, GuardDiagnostics.nextEmittedCount("k"));
        assertEquals(0, GuardDiagnostics.nextEmittedCount("k"));
        assertEquals(0, GuardDiagnostics.nextEmittedCount("k"));
        assertEquals(0, GuardDiagnostics.nextEmittedCount("k"));
        assertEquals(5, GuardDiagnostics.nextEmittedCount("k"));
        assertEquals(0, GuardDiagnostics.nextEmittedCount("k"));
    }

    @Test
    void bypassAndCircuitBreakerCountersRespectConfigFlag() {
        GuardDiagnostics.recordEntityCollisionBypass();
        GuardDiagnostics.recordCollisionPlotPrune();
        GuardDiagnostics.recordCollisionTntBypass();
        GuardDiagnostics.recordCollisionNonFiniteTrip();
        GuardDiagnostics.recordCollisionSpeedLimitTrip();
        GuardDiagnostics.recordCollisionVolumeCapTrip();
        GuardDiagnostics.recordRemovedBodyGuardTrip();

        final GuardDiagnostics.Snapshot disabledHot = GuardDiagnostics.snapshot();
        assertEquals(0L, disabledHot.entityCollisionBypasses());
        assertEquals(0L, disabledHot.collisionPlotPrunes());
        assertEquals(0L, disabledHot.collisionTntBypasses());
        assertEquals(1L, disabledHot.collisionNonFiniteTrips());
        assertEquals(1L, disabledHot.collisionSpeedLimitTrips());
        assertEquals(1L, disabledHot.collisionVolumeCapTrips());
        assertEquals(1L, disabledHot.removedBodyGuardTrips());

        GuardDiagnostics.configure(new SableGuardConfig(
                true, true, true, true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                64, 100, true
        ));
        GuardDiagnostics.recordEntityCollisionBypass();
        GuardDiagnostics.recordSubLevelBlockCollisionBypass();
        GuardDiagnostics.recordCollisionPlotPrune();
        GuardDiagnostics.recordCollisionTntBypass();

        final GuardDiagnostics.Snapshot enabledHot = GuardDiagnostics.snapshot();
        assertEquals(1L, enabledHot.entityCollisionBypasses());
        assertEquals(1L, enabledHot.subLevelBlockCollisionBypasses());
        assertEquals(1L, enabledHot.collisionPlotPrunes());
        assertEquals(1L, enabledHot.collisionTntBypasses());
    }
}
