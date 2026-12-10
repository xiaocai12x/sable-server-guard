package dev.cerdavia.sableserverguard;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class SableGuardMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("SableServerGuard");

    private static volatile boolean sableBetterTpsDetected;
    private static volatile boolean simulatedDetected;
    private static volatile boolean createDetected;
    private static volatile boolean aeronauticsDetected;
    private static volatile boolean artOfForgingDetected;
    private static final CopyOnWriteArrayList<String> APPLIED_MIXINS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<String> SKIPPED_MIXINS = new CopyOnWriteArrayList<>();

    @Override
    public void onLoad(final String mixinPackage) {
        sableBetterTpsDetected = detectSableBetterTps();
        simulatedDetected = detectSimulated();
        createDetected = detectCreate();
        aeronauticsDetected = detectAeronautics();
        artOfForgingDetected = detectArtOfForging();
        final SableGuardConfig config = ConfigManager.get();
        if (sableBetterTpsDetected && config.yieldToSableBetterTps()) {
            LOGGER.info("Detected SableBetterTPS; overlapping container/holding-map/collision-prune mixins will yield cleanly");
        }
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        final boolean apply = MixinPolicy.shouldApply(
                mixinClassName,
                ConfigManager.get(),
                sableBetterTpsDetected,
                simulatedDetected,
                createDetected,
                aeronauticsDetected,
                artOfForgingDetected
        );
        final String shortName = MixinPolicy.shortName(mixinClassName);
        if (apply) {
            APPLIED_MIXINS.addIfAbsent(shortName);
        } else {
            SKIPPED_MIXINS.addIfAbsent(shortName);
        }
        return apply;
    }

    public static boolean isSableBetterTpsDetected() {
        return sableBetterTpsDetected;
    }

    public static boolean isSimulatedDetected() {
        return simulatedDetected;
    }

    public static boolean isCreateDetected() {
        return createDetected;
    }

    public static boolean isAeronauticsDetected() {
        return aeronauticsDetected;
    }

    public static boolean isArtOfForgingDetected() {
        return artOfForgingDetected;
    }

    public static List<String> appliedMixins() {
        return Collections.unmodifiableList(APPLIED_MIXINS);
    }

    public static List<String> skippedMixins() {
        return Collections.unmodifiableList(SKIPPED_MIXINS);
    }

    private static boolean detectModOrClass(final String modId, final String classResource) {
        try {
            final LoadingModList list = LoadingModList.get();
            if (list != null && list.getModFileById(modId) != null) {
                return true;
            }
        } catch (final Throwable ignored) {
            // Fall through to classloader probe in non-FML test environments
        }
        final ClassLoader cl = SableGuardMixinPlugin.class.getClassLoader();
        return cl != null && cl.getResource(classResource) != null;
    }

    private static boolean detectSableBetterTps() {
        return detectModOrClass("sablebettertps", "com/moepus/sablebettertps/SableBetterTps.class");
    }

    private static boolean detectSimulated() {
        return detectModOrClass(
                "simulated",
                "dev/simulated_team/simulated/content/entities/launched_plunger/LaunchedPlungerEntity.class"
        );
    }

    private static boolean detectCreate() {
        return detectModOrClass(
                "create",
                "com/simibubi/create/content/contraptions/ControlledContraptionEntity.class"
        );
    }

    private static boolean detectAeronautics() {
        return detectModOrClass(
                "aeronautics",
                "dev/eriksonn/aeronautics/content/blocks/propeller/bearing/contraption/PropellerBearingContraptionEntity.class"
        );
    }

    private static boolean detectArtOfForging() {
        return detectModOrClass(
                "art_of_forging",
                "net/acetheeldritchking/art_of_forging/effects/DragonMistEffect.class"
        );
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {}
    @Override public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {}
}
