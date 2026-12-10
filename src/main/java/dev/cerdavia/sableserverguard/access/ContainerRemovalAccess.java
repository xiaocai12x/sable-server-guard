package dev.cerdavia.sableserverguard.access;

import dev.ryanhcode.sable.sublevel.SubLevel;

/**
 * Coordinates incomplete cleanup quarantine across {@code ServerSubLevelContainer} and {@code SubLevelContainer}.
 */
public interface ContainerRemovalAccess {
    void sableGuard$markCleanupIncomplete(SubLevel subLevel);

    boolean sableGuard$consumeCleanupIncomplete(SubLevel subLevel);
}
