package dev.cerdavia.sableserverguard;

import com.mojang.logging.LogUtils;
import dev.cerdavia.sableserverguard.command.GuardCommands;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import dev.cerdavia.sableserverguard.entity.AreaEffectCloudGuard;
import dev.cerdavia.sableserverguard.lifecycle.HoldingThrashGuard;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;

@Mod(SableServerGuard.MOD_ID)
public final class SableServerGuard {
    public static final String MOD_ID = "sable_server_guard";
    public static final String VERSION = "1.2.2";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SableServerGuard(final IEventBus modBus, final ModContainer container) {
        final SableGuardConfig config = ConfigManager.get();
        NeoForge.EVENT_BUS.addListener(GuardCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(SableServerGuard::onServerStopping);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AreaEffectCloudGuard::onEntityJoinPreCheck);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AreaEffectCloudGuard::onEntityJoinCommit);
        NeoForge.EVENT_BUS.addListener(AreaEffectCloudGuard::onEntityLeave);
        NeoForge.EVENT_BUS.addListener(AreaEffectCloudGuard::onLevelUnload);

        LOGGER.info(
                "Sable Server Guard {} initialized (sableBetterTps={}, appliedMixins={}, skippedMixins={}, config={})",
                VERSION,
                SableGuardMixinPlugin.isSableBetterTpsDetected(),
                SableGuardMixinPlugin.appliedMixins(),
                SableGuardMixinPlugin.skippedMixins(),
                config
        );
    }

    private static void onServerStopping(final ServerStoppingEvent event) {
        AreaEffectCloudGuard.clearAll();
        HoldingThrashGuard.clearAll();
        GuardDiagnostics.reset();
    }
}
