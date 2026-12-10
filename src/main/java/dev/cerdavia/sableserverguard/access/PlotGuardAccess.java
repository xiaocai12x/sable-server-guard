package dev.cerdavia.sableserverguard.access;

/**
 * Zero-allocation plot chunk presence check implemented on {@code LevelPlot}.
 */
public interface PlotGuardAccess {
    boolean sableGuard$hasChunkHolder(int globalChunkX, int globalChunkZ);
}
