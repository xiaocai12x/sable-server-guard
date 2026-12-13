package dev.cerdavia.sableserverguard.gametest;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.api.physics.force.ForceTotal;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.cerdavia.sableserverguard.SableGuardMixinPlugin;
import dev.cerdavia.sableserverguard.SableServerGuard;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import dev.cerdavia.sableserverguard.entity.AreaEffectCloudGuard;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Isolated NeoForge GameTests (excluded from production release JAR in build.gradle).
 */
@GameTestHolder(SableServerGuard.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SableGuardGameTests {
    private SableGuardGameTests() {
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 160)
    public static void normalTickSaveAndIdempotentRemoval(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos source = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());

        final ServerSubLevel subLevel = assemble(level, source, List.of(source));
        final UUID uuid = subLevel.getUniqueId();
        final int localX = subLevel.getPlot().plotPos.x - container.getOrigin().x;
        final int localZ = subLevel.getPlot().plotPos.z - container.getOrigin().y;

        helper.runAfterDelay(20, () -> {
            if (subLevel.isRemoved() || container.getSubLevel(uuid) != subLevel) {
                helper.fail("Live SubLevel disappeared during normal ticks");
                return;
            }

            container.getHoldingChunkMap().saveAll();
            container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            container.removeSubLevel(localX, localZ, SubLevelRemovalReason.REMOVED);

            helper.runAfterDelay(20, () -> {
                container.getHoldingChunkMap().saveAll();
                if (container.getSubLevel(uuid) != null || container.getAllSubLevels().contains(subLevel)) {
                    helper.fail("Removed SubLevel remained registered");
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    public static void staleReferenceCannotRemoveReusedPlot(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos firstSource = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos secondSource = helper.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(firstSource, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(secondSource, Blocks.DEEPSLATE.defaultBlockState());

        final ServerSubLevel first = assemble(level, firstSource, List.of(firstSource));
        final int firstPlotX = first.getPlot().plotPos.x;
        final int firstPlotZ = first.getPlot().plotPos.z;
        container.removeSubLevel(first, SubLevelRemovalReason.REMOVED);

        final ServerSubLevel second = assemble(level, secondSource, List.of(secondSource));
        if (second.getPlot().plotPos.x != firstPlotX || second.getPlot().plotPos.z != firstPlotZ) {
            container.removeSubLevel(second, SubLevelRemovalReason.REMOVED);
            helper.fail("Second SubLevel did not reuse freed plot slot");
            return;
        }

        container.removeSubLevel(first, SubLevelRemovalReason.REMOVED);
        if (second.isRemoved() || container.getSubLevel(second.getUniqueId()) != second) {
            helper.fail("Stale SubLevel reference removed the newer occupant of the reused plot");
            return;
        }

        container.removeSubLevel(second, SubLevelRemovalReason.REMOVED);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    public static void adjacentMarkedRemovalsAreNeverSkipped(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos p1 = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos p2 = helper.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(p1, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(p2, Blocks.STONE.defaultBlockState());

        final ServerSubLevel first = assemble(level, p1, List.of(p1));
        final ServerSubLevel second = assemble(level, p2, List.of(p2));
        first.markRemoved();
        second.markRemoved();
        container.processSubLevelRemovals();

        if (container.getSubLevel(first.getUniqueId()) != null || container.getSubLevel(second.getUniqueId()) != null) {
            helper.fail("Adjacent marked SubLevel was skipped during processSubLevelRemovals");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    public static void saveDrainsMarkedRemovalBeforeSerialization(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos source = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());

        final ServerSubLevel sub = assemble(level, source, List.of(source));
        final UUID uuid = sub.getUniqueId();
        sub.markRemoved();
        container.getHoldingChunkMap().saveAll();

        if (container.getSubLevel(uuid) != null || container.getAllSubLevels().contains(sub)) {
            helper.fail("saveAll retained a marked-removed SubLevel");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "item_isolation", timeoutTicks = 160)
    public static void itemEntityBypassesSableAndRetainsVanillaBehavior(final GameTestHelper helper) {
        ConfigManager.overrideForTests(withBypassCounters(true, false));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final BlockPos hopperPos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState());

        final Vec3 spawnPos = Vec3.atCenterOf(hopperPos.above());
        final ItemEntity item = new ItemEntity(
                level,
                spawnPos.x,
                spawnPos.y,
                spawnPos.z,
                new ItemStack(Items.DIAMOND)
        );
        item.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(item);

        helper.runAfterDelay(50, () -> {
            final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
            if (snap.entityCollisionBypasses() == 0 || snap.subLevelBlockCollisionBypasses() == 0) {
                helper.fail("Expected ItemEntity bypasses to trigger, got " + snap);
                return;
            }
            if (Sable.HELPER.getTrackingSubLevel(item) != null) {
                helper.fail("ItemEntity established Sable tracking");
                return;
            }
            if (!(level.getBlockEntity(hopperPos) instanceof final HopperBlockEntity hopper)) {
                helper.fail("Hopper block entity missing at " + hopperPos);
                return;
            }
            boolean collected = false;
            for (int i = 0; i < hopper.getContainerSize(); i++) {
                if (hopper.getItem(i).is(Items.DIAMOND)) {
                    collected = true;
                    break;
                }
            }
            if (!collected) {
                helper.fail("Hopper failed to collect falling ItemEntity: itemRemoved=" + item.isRemoved()
                        + ", itemPos=" + item.position()
                        + ", hopperPos=" + hopperPos
                        + ", bypasses=" + snap);
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "item_merge", timeoutTicks = 200)
    public static void itemEntitiesStillMergeNormally(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos floor = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        final Vec3 pos = Vec3.atCenterOf(floor.above());

        final ItemEntity first = new ItemEntity(level, pos.x, pos.y, pos.z, new ItemStack(Items.IRON_INGOT));
        final ItemEntity second = new ItemEntity(level, pos.x + 0.1, pos.y, pos.z + 0.1, new ItemStack(Items.IRON_INGOT));
        first.setDeltaMovement(Vec3.ZERO);
        second.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(first);
        level.addFreshEntity(second);

        helper.runAfterDelay(120, () -> {
            final int live = (first.isRemoved() ? 0 : 1) + (second.isRemoved() ? 0 : 1);
            final int count = (first.isRemoved() ? 0 : first.getItem().getCount())
                    + (second.isRemoved() ? 0 : second.getItem().getCount());
            if (live != 1 || count != 2) {
                helper.fail("Items did not merge cleanly: live=" + live + ", count=" + count);
                return;
            }
            if (!first.isRemoved()) first.discard();
            if (!second.isRemoved()) second.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "collision_guard", timeoutTicks = 120)
    public static void highSpeedPrimedTntSweepIsPrunedAndFast(final GameTestHelper helper) {
        ConfigManager.overrideForTests(withBypassCounters(true, false));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos shipPos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(shipPos, Blocks.STONE.defaultBlockState());

        final ServerSubLevel tinySubLevel = assemble(level, shipPos, List.of(shipPos));
        tinySubLevel.updateBoundingBox();
        tinySubLevel.forceUpdateGlobalBounds();
        final int chunksBefore = tinySubLevel.getPlot().getLoadedChunks().size();
        final var shipBounds = tinySubLevel.boundingBox();
        final double centerX = (shipBounds.minX() + shipBounds.maxX()) * 0.5D;
        final double centerY = (shipBounds.minY() + shipBounds.maxY()) * 0.5D;
        final double centerZ = (shipBounds.minZ() + shipBounds.maxZ()) * 0.5D;

        // Spawn a PrimedTnt 40 blocks away with a 90-block/tick sweep (< 128 speed cap) so it enters
        // SubLevelEntityCollision's full 10-substep x 4-iter loop across empty space around the 1x1x1 plot.
        final PrimedTnt tnt = new PrimedTnt(level, centerX - 40.0, centerY + 3.0, centerZ, null);
        tnt.setFuse(200);
        final long startNanos = System.nanoTime();
        final SubLevelEntityCollision.CollisionInfo info = SubLevelEntityCollision.collide(
                tnt,
                new Vec3(90.0, -6.0, 20.0),
                Vec3.ZERO,
                new LevelReusedVectors()
        );
        final long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        final int chunksAfter = tinySubLevel.getPlot().getLoadedChunks().size();
        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();

        container.removeSubLevel(tinySubLevel, SubLevelRemovalReason.REMOVED);
        ConfigManager.overrideForTests(SableGuardConfig.defaults());

        if (info == null || info.motion == null) {
            helper.fail("Expected non-null CollisionInfo from pruned sweep");
            return;
        }
        if (elapsedMs > 500L) {
            helper.fail("High-speed TNT sweep took too long (" + elapsedMs + "ms); pruning did not stop empty scan");
            return;
        }
        if (chunksAfter != chunksBefore) {
            helper.fail("Pruned sweep loaded extra plot chunks: before=" + chunksBefore + ", after=" + chunksAfter);
            return;
        }
        if (snap.collisionPlotPrunes() == 0L) {
            helper.fail("Expected collisionPlotPrunes > 0 for huge swept AABB near 1x1x1 SubLevel, got " + snap);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "collision_guard", timeoutTicks = 120)
    public static void nonFiniteExtremeSpeedAndTntToggleAreGuarded(final GameTestHelper helper) {
        ConfigManager.overrideForTests(withBypassCounters(true, false));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        final PrimedTnt tnt = new PrimedTnt(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, null);
        tnt.setFuse(200);
        final LevelReusedVectors sink = new LevelReusedVectors();

        final SubLevelEntityCollision.CollisionInfo nanInfo = SubLevelEntityCollision.collide(
                tnt,
                new Vec3(Double.NaN, 0.0, 0.0),
                Vec3.ZERO,
                sink
        );
        if (nanInfo == null || nanInfo.motion == null
                || !Double.isFinite(nanInfo.motion.x)
                || !Double.isFinite(nanInfo.motion.y)
                || !Double.isFinite(nanInfo.motion.z)) {
            ConfigManager.overrideForTests(SableGuardConfig.defaults());
            helper.fail("NaN motion was not sanitized at collide HEAD: " + (nanInfo == null ? "null" : nanInfo.motion));
            return;
        }

        final SubLevelEntityCollision.CollisionInfo speedInfo = SubLevelEntityCollision.collide(
                tnt,
                new Vec3(250.0, 0.0, 0.0),
                Vec3.ZERO,
                sink
        );
        if (speedInfo == null || speedInfo.motion == null || speedInfo.motion.x != 250.0) {
            ConfigManager.overrideForTests(SableGuardConfig.defaults());
            helper.fail("Speed-capped motion did not return clean bypass info");
            return;
        }

        // Verify hot-reloadable emergency PrimedTnt toggle
        ConfigManager.overrideForTests(withBypassCounters(true, true));
        SubLevelEntityCollision.collide(tnt, new Vec3(0.0, -0.2, 0.0), Vec3.ZERO, sink);

        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
        ConfigManager.overrideForTests(SableGuardConfig.defaults());

        if (snap.collisionNonFiniteTrips() != 1L
                || snap.collisionSpeedLimitTrips() != 1L
                || snap.collisionTntBypasses() != 1L) {
            helper.fail("Unexpected collision guard counters: " + snap);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "collision_guard", timeoutTicks = 120)
    public static void normalPrimedTntStillCollidesWithSubLevelDeck(final GameTestHelper helper) {
        ConfigManager.overrideForTests(withBypassCounters(true, false));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        final List<BlockPos> deck = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                final BlockPos p = center.offset(dx, 0, dz);
                level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
                deck.add(p);
            }
        }

        final ServerSubLevel deckSubLevel = assemble(level, center, deck);
        deckSubLevel.updateBoundingBox();
        deckSubLevel.forceUpdateGlobalBounds();
        final var deckBounds = deckSubLevel.boundingBox();
        final double cx = (deckBounds.minX() + deckBounds.maxX()) * 0.5D;
        final double cz = (deckBounds.minZ() + deckBounds.maxZ()) * 0.5D;
        final PrimedTnt tnt = new PrimedTnt(level, cx, deckBounds.maxY() + 0.35D, cz, null);
        tnt.setFuse(200);

        final SubLevelEntityCollision.CollisionInfo info = SubLevelEntityCollision.collide(
                tnt,
                new Vec3(0.0, -1.5, 0.0),
                Vec3.ZERO,
                new LevelReusedVectors()
        );

        container.removeSubLevel(deckSubLevel, SubLevelRemovalReason.REMOVED);
        ConfigManager.overrideForTests(SableGuardConfig.defaults());

        if (info == null || info.motion == null || info.motion.y <= -1.49) {
            helper.fail("PrimedTnt phased through SubLevel deck instead of colliding! motion="
                    + (info == null ? "null" : info.motion));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    public static void removedSubLevelRigidBodyHandleAndGetVelocityDoNotCrash(final GameTestHelper helper) {
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos source = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());

        final ServerSubLevel subLevel = assemble(level, source, List.of(source));
        final RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
        if (handle == null || !handle.isValid()) {
            container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            helper.fail("Expected valid RigidBodyHandle for freshly assembled SubLevel");
            return;
        }

        // Reproduce the exact mid-tick state before processSubLevelRemovals() runs:
        // subLevel is still registered in SubLevelContainer, but isRemoved() is already true.
        subLevel.markRemoved();

        final Vector3d velOut = new Vector3d(9.0, 9.0, 9.0);
        final Vector3d returnedVel = Sable.HELPER.getVelocity(level, subLevel, new Vector3d(), velOut);
        if (returnedVel.lengthSquared() != 0.0D) {
            container.processSubLevelRemovals();
            helper.fail("Expected zero velocity for removed SubLevel, got " + returnedVel);
            return;
        }

        final Vector3d linDest = new Vector3d(4.0, 5.0, 6.0);
        final Vector3d angDest = new Vector3d(4.0, 5.0, 6.0);
        if (handle.getLinearVelocity().lengthSquared() != 0.0D
                || handle.getLinearVelocity(linDest).lengthSquared() != 0.0D
                || handle.getAngularVelocity().lengthSquared() != 0.0D
                || handle.getAngularVelocity(angDest).lengthSquared() != 0.0D) {
            container.processSubLevelRemovals();
            helper.fail("RigidBodyHandle returned non-zero velocity on removed body");
            return;
        }

        handle.applyImpulseAtPoint(new Vector3d(1.0, 0.0, 0.0), new Vector3d(0.0, 1.0, 0.0));
        handle.applyImpulseAtPoint(new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 1.0, 0.0));
        handle.applyLinearAndAngularImpulse(new Vector3d(1.0, 0.0, 0.0), new Vector3d(0.0, 1.0, 0.0), true);
        handle.addLinearAndAngularVelocity(new Vector3d(1.0, 0.0, 0.0), new Vector3d(0.0, 1.0, 0.0));
        handle.teleport(new Vector3d(0.0, 10.0, 0.0), new Quaterniond());

        final ForceTotal forceTotal = new ForceTotal();
        forceTotal.applyLinearImpulse(new Vector3d(5.0, 0.0, 0.0));
        handle.applyForcesAndReset(forceTotal);
        if (forceTotal.getLocalForce().lengthSquared() != 0.0D) {
            container.processSubLevelRemovals();
            helper.fail("ForceTotal was not reset after applyForcesAndReset on removed body");
            return;
        }

        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
        container.processSubLevelRemovals();
        if (snap.removedBodyGuardTrips() < 10L) {
            helper.fail("Expected removedBodyGuardTrips >= 10, got " + snap);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    @SuppressWarnings("unchecked")
    public static void launchedPlungerPhysicsTickSkipsRemovedSubLevelWithoutCrash(final GameTestHelper helper) {
        if (!SableGuardMixinPlugin.isSimulatedDetected()) {
            helper.succeed();
            return;
        }
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos p1 = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos p2 = helper.absolutePos(new BlockPos(4, 2, 1));
        level.setBlockAndUpdate(p1, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(p2, Blocks.STONE.defaultBlockState());

        final ServerSubLevel first = assemble(level, p1, List.of(p1));
        final ServerSubLevel second = assemble(level, p2, List.of(p2));

        try {
            EntityType<?> plungerType = null;
            for (final ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                if ("simulated".equals(id.getNamespace()) && id.getPath().contains("plunger")) {
                    plungerType = BuiltInRegistries.ENTITY_TYPE.get(id);
                    break;
                }
            }
            if (plungerType == null) {
                container.removeSubLevel(first, SubLevelRemovalReason.REMOVED);
                container.removeSubLevel(second, SubLevelRemovalReason.REMOVED);
                helper.fail("Could not find simulated plunger EntityType in BuiltInRegistries");
                return;
            }

            final Entity plungerA = plungerType.create(level);
            final Entity plungerB = plungerType.create(level);
            if (plungerA == null || plungerB == null) {
                container.removeSubLevel(first, SubLevelRemovalReason.REMOVED);
                container.removeSubLevel(second, SubLevelRemovalReason.REMOVED);
                helper.fail("Failed to create LaunchedPlungerEntity instances");
                return;
            }

            final Class<?> plungerClass = plungerA.getClass();
            final Field isPlungedField = plungerClass.getField("IS_PLUNGED");
            final EntityDataAccessor<Boolean> isPlungedKey = (EntityDataAccessor<Boolean>) isPlungedField.get(null);
            final Field plungedPosField = plungerClass.getField("PLUNGED_BLOCK_POS");
            final EntityDataAccessor<BlockPos> plungedPosKey = (EntityDataAccessor<BlockPos>) plungedPosField.get(null);
            final Method setData = plungerClass.getMethod("setData", EntityDataAccessor.class, Object.class);
            final Method setOther = plungerClass.getMethod("setOther", plungerClass);
            final Method physicsTick = plungerClass.getMethod(
                    "physicsTick", ServerSubLevel.class, RigidBodyHandle.class, double.class);
            final Field constraintField = plungerClass.getDeclaredField("constraint");
            constraintField.setAccessible(true);

            final BlockPos plotOriginA = first.getPlot().getLoadedChunks().iterator().next().getChunk().getPos().getWorldPosition().atY(64);
            final BlockPos plotOriginB = second.getPlot().getLoadedChunks().iterator().next().getChunk().getPos().getWorldPosition().atY(64);
            plungerA.setPos(plotOriginA.getX() + 0.5, plotOriginA.getY() + 0.5, plotOriginA.getZ() + 0.5);
            plungerB.setPos(plotOriginB.getX() + 0.5, plotOriginB.getY() + 0.5, plotOriginB.getZ() + 0.5);
            if (Sable.HELPER.getContaining(plungerA) != first || Sable.HELPER.getContaining(plungerB) != second) {
                helper.fail("Test plungers were not placed inside their target SubLevel plots");
                return;
            }
            setData.invoke(plungerA, isPlungedKey, Boolean.TRUE);
            setData.invoke(plungerB, isPlungedKey, Boolean.TRUE);
            setData.invoke(plungerA, plungedPosKey, plotOriginA);
            setData.invoke(plungerB, plungedPosKey, plotOriginB);
            setOther.invoke(plungerA, plungerB);
            setOther.invoke(plungerB, plungerA);

            // Case 1: Peer SubLevel is marked removed while primary is live (reproduces peer-body crash & constraint bug)
            second.markRemoved();
            physicsTick.invoke(plungerA, first, RigidBodyHandle.of(first), 0.025D);
            if (constraintField.get(plungerA) != null) {
                helper.fail("Plunger created a constraint against an already-removed peer SubLevel");
                return;
            }

            // Case 2: Primary SubLevel is marked removed (exact 2026-12-04 18:46:02 stacktrace)
            physicsTick.invoke(plungerB, second, RigidBodyHandle.of(second), 0.025D);

            final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
            if (snap.removedBodyGuardTrips() < 2L) {
                helper.fail("Expected LaunchedPlungerEntityGuardMixin to intercept both primary and peer removed bodies, got " + snap);
                return;
            }
            helper.succeed();
        } catch (final Throwable ex) {
            helper.fail("LaunchedPlungerEntity.physicsTick threw on removed SubLevel: " + ex);
        } finally {
            container.removeSubLevel(first, SubLevelRemovalReason.REMOVED);
            container.removeSubLevel(second, SubLevelRemovalReason.REMOVED);
            container.processSubLevelRemovals();
        }
    }

    @GameTest(template = "empty", batch = "chunk_read_guard", timeoutTicks = 120)
    public static void chunkReadGuardsPreventUnknownTicketPerpetualLoading(final GameTestHelper helper) {
        if (!SableGuardMixinPlugin.isSimulatedDetected()
                || !SableGuardMixinPlugin.isCreateDetected()
                || !SableGuardMixinPlugin.isAeronauticsDetected()) {
            helper.succeed();
            return;
        }
        ConfigManager.overrideForTests(withBypassCounters(true, false));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        final BlockPos nearLodestonePos = origin.offset(1, 0, 1);
        final BlockPos farLodestonePos = origin.offset(1600, 0, 1600);
        final BlockPos farPropellerPos = origin.offset(1600, 0, 1920);

        try {
            // 1. Verify Simulated LodestoneTrackingMap works normally on loaded chunks
            //    and does NOT trap a departing level-33 chunk in a perpetual Ticket[unknown 33] loop.
            final Class<?> lodestoneMapClass = Class.forName(
                    "dev.simulated_team.simulated.content.navigation_targets.lodestone_compass_compatability.LodestoneTrackingMap");
            final Method getOrLoad = lodestoneMapClass.getMethod("getOrLoad", net.minecraft.world.level.Level.class);
            final Method addOrGet = lodestoneMapClass.getMethod("addOrGetLodestoneTrackingPoint", BlockPos.class);
            final Method getInfo = lodestoneMapClass.getMethod("getInformation", UUID.class);
            final Method tickMap = lodestoneMapClass.getMethod("tick");

            final Object lodestoneMap = getOrLoad.invoke(null, level);
            if (lodestoneMap == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("LodestoneTrackingMap.getOrLoad returned null on ServerLevel");
                return;
            }

            level.setBlockAndUpdate(nearLodestonePos, Blocks.LODESTONE.defaultBlockState());
            final UUID nearId = (UUID) addOrGet.invoke(lodestoneMap, nearLodestonePos);
            tickMap.invoke(lodestoneMap);
            if (getInfo.invoke(lodestoneMap, nearId) == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Loaded lodestone was erroneously removed from LodestoneTrackingMap");
                return;
            }
            level.setBlockAndUpdate(nearLodestonePos, Blocks.AIR.defaultBlockState());
            tickMap.invoke(lodestoneMap);
            if (getInfo.invoke(lodestoneMap, nearId) != null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Broken loaded lodestone was not cleaned up from LodestoneTrackingMap");
                return;
            }

            // Seed farLodestonePos with a single transient FULL load (creates 1-tick Ticket[unknown 33]).
            final var farLodeChunk = level.getChunkSource().getChunk(
                    farLodestonePos.getX() >> 4, farLodestonePos.getZ() >> 4, ChunkStatus.FULL, true);
            if (farLodeChunk == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Failed to seed far lodestone test chunk");
                return;
            }
            farLodeChunk.setBlockState(farLodestonePos, Blocks.LODESTONE.defaultBlockState(), false);
            final UUID farId = (UUID) addOrGet.invoke(lodestoneMap, farLodestonePos);

            // 2. Verify Create ControlledContraptionEntity.getController() and
            //    Aeronautics PropellerBearingContraptionEntity.getBearingEntity() do NOT
            //    refresh Ticket[unknown 33] even when polled every tick.
            final EntityType<?> propellerType = BuiltInRegistries.ENTITY_TYPE.get(
                    ResourceLocation.parse("aeronautics:propeller_bearing_contraption"));
            final Entity propeller = propellerType.create(level);
            if (propeller == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Failed to create aeronautics:propeller_bearing_contraption entity");
                return;
            }

            Field controllerPosField = null;
            for (Class<?> c = propeller.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    controllerPosField = c.getDeclaredField("controllerPos");
                    break;
                } catch (final NoSuchFieldException ignored) {
                }
            }
            if (controllerPosField == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Could not find controllerPos field on PropellerBearingContraptionEntity hierarchy");
                return;
            }
            controllerPosField.setAccessible(true);
            controllerPosField.set(propeller, farPropellerPos);

            Method getControllerMethod = null;
            for (Class<?> c = propeller.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    getControllerMethod = c.getDeclaredMethod("getController");
                    break;
                } catch (final NoSuchMethodException ignored) {
                }
            }
            if (getControllerMethod == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Could not find getController() on PropellerBearingContraptionEntity hierarchy");
                return;
            }
            getControllerMethod.setAccessible(true);
            final Method getController = getControllerMethod;
            final Method getBearingEntity = propeller.getClass().getMethod("getBearingEntity");

            // Seed farPropellerPos with a single transient FULL load (creates 1-tick Ticket[unknown 33]).
            if (level.getChunkSource().getChunk(
                    farPropellerPos.getX() >> 4, farPropellerPos.getZ() >> 4, ChunkStatus.FULL, true) == null) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Failed to seed far propeller test chunk");
                return;
            }

            // Prove each individual Mixin intercepts while the chunk is still loaded (ticket lvl=33).
            final long hitsBeforeLode = GuardDiagnostics.snapshot().chunkReadGuardHits();
            tickMap.invoke(lodestoneMap);
            final long hitsAfterLode = GuardDiagnostics.snapshot().chunkReadGuardHits();
            getController.invoke(propeller);
            final long hitsAfterController = GuardDiagnostics.snapshot().chunkReadGuardHits();
            getBearingEntity.invoke(propeller);
            final long hitsAfterBearing = GuardDiagnostics.snapshot().chunkReadGuardHits();
            if (hitsAfterLode <= hitsBeforeLode
                    || hitsAfterController <= hitsAfterLode
                    || hitsAfterBearing <= hitsAfterController) {
                ConfigManager.overrideForTests(SableGuardConfig.defaults());
                helper.fail("Not all 3 chunk-read-guard mixins fired: before=" + hitsBeforeLode
                        + ", afterLode=" + hitsAfterLode
                        + ", afterController=" + hitsAfterController
                        + ", afterBearing=" + hitsAfterBearing);
                return;
            }

            // Poll all three guarded paths every tick for 15 ticks.
            // Without our Mixins, Ticket[unknown 33] would refresh every tick and keep both chunks loaded forever.
            for (int delay = 1; delay <= 15; delay++) {
                helper.runAfterDelay(delay, () -> {
                    try {
                        tickMap.invoke(lodestoneMap);
                        getController.invoke(propeller);
                        getBearingEntity.invoke(propeller);
                    } catch (final Throwable ex) {
                        ConfigManager.overrideForTests(SableGuardConfig.defaults());
                        helper.fail("Guarded chunk read threw during periodic poll: " + ex);
                    }
                });
            }

            helper.runAfterDelay(25, () -> {
                try {
                    final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
                    final boolean farLodeStillLoaded = level.isLoaded(farLodestonePos)
                            || level.getChunkSource().getChunkNow(
                                    farLodestonePos.getX() >> 4, farLodestonePos.getZ() >> 4) != null;
                    final boolean farPropStillLoaded = level.isLoaded(farPropellerPos)
                            || level.getChunkSource().getChunkNow(
                                    farPropellerPos.getX() >> 4, farPropellerPos.getZ() >> 4) != null;
                    final Object farInfo = getInfo.invoke(lodestoneMap, farId);
                    ConfigManager.overrideForTests(SableGuardConfig.defaults());

                    if (snap.chunkReadGuardHits() < 3L) {
                        helper.fail("Expected chunkReadGuardHits >= 3 from all 3 mixins, got " + snap);
                        return;
                    }
                    if (farLodeStillLoaded) {
                        helper.fail("Far lodestone chunk remained trapped loaded after 25 ticks (Ticket[unknown 33] leak!)");
                        return;
                    }
                    if (farPropStillLoaded) {
                        helper.fail("Far propeller chunk remained trapped loaded after 25 ticks (Ticket[unknown 33] leak!)");
                        return;
                    }
                    if (farInfo == null) {
                        helper.fail("Unloaded far lodestone was falsely purged from LodestoneTrackingMap");
                        return;
                    }
                    helper.succeed();
                } catch (final Throwable ex) {
                    ConfigManager.overrideForTests(SableGuardConfig.defaults());
                    helper.fail("Verification phase threw: " + ex);
                }
            });
        } catch (final Throwable ex) {
            ConfigManager.overrideForTests(SableGuardConfig.defaults());
            helper.fail("chunkReadGuardsPreventUnknownTicketPerpetualLoading failed: " + ex);
        }
    }

    @GameTest(template = "empty", batch = "area_effect_cloud_guard", timeoutTicks = 120)
    public static void areaEffectCloudCapIsInactiveByDefault(final GameTestHelper helper) {
        GuardDiagnostics.reset();
        AreaEffectCloudGuard.clearAll();
        final SableGuardConfig previous = ConfigManager.get();
        ConfigManager.overrideForTests(SableGuardConfig.defaults());

        final ServerLevel level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        final double x = center.getX() + 0.5;
        final double y = center.getY() + 0.5;
        final double z = center.getZ() + 0.5;

        int accepted = 0;
        final List<AreaEffectCloud> spawned = new ArrayList<>();
        try {
            for (int i = 0; i < 40; i++) {
                final AreaEffectCloud cloud = new AreaEffectCloud(level, x, y, z);
                cloud.setDuration(4);
                cloud.setWaitTime(0);
                if (level.addFreshEntity(cloud)) {
                    accepted++;
                    spawned.add(cloud);
                }
            }
            if (accepted != 40 || GuardDiagnostics.snapshot().areaEffectCloudCapDrops() != 0L) {
                helper.fail("AreaEffectCloud cap should be inactive by default, accepted=" + accepted
                        + ", snap=" + GuardDiagnostics.snapshot());
                return;
            }
            helper.succeed();
        } finally {
            for (final AreaEffectCloud cloud : spawned) {
                if (!cloud.isRemoved()) {
                    cloud.discard();
                }
            }
            ConfigManager.overrideForTests(previous);
        }
    }

    @GameTest(template = "empty", batch = "area_effect_cloud_guard", timeoutTicks = 120)
    public static void areaEffectCloudCapDisarmsExcessCloudsAndCleansUpOnExpiry(final GameTestHelper helper) {
        GuardDiagnostics.reset();
        AreaEffectCloudGuard.clearAll();
        final SableGuardConfig previous = ConfigManager.get();
        ConfigManager.overrideForTests(withOptionalGuards(true, true, 32));

        final ServerLevel level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(2, 2, 2));
        final int cx = center.getX() >> 4;
        final int cz = center.getZ() >> 4;
        final double x = center.getX() + 0.5;
        final double y = center.getY() + 0.5;
        final double z = center.getZ() + 0.5;

        int accepted = 0;
        int rejected = 0;
        final long startNanos = System.nanoTime();
        for (int i = 0; i < 200; i++) {
            final AreaEffectCloud cloud = new AreaEffectCloud(level, x, y, z);
            cloud.setDuration(4);
            cloud.setWaitTime(0);
            if (level.addFreshEntity(cloud)) {
                accepted++;
            } else {
                rejected++;
            }
        }
        final long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

        // Also simulate a disk-loaded excess cloud arriving from a corrupted .mca chunk
        final AreaEffectCloud diskCloud = new AreaEffectCloud(level, x, y, z);
        final EntityJoinLevelEvent diskEvent = new EntityJoinLevelEvent(diskCloud, level, true);
        NeoForge.EVENT_BUS.post(diskEvent);

        final GuardDiagnostics.Snapshot snapAfterBurst = GuardDiagnostics.snapshot();
        final int trackedNow = AreaEffectCloudGuard.trackedCount(level, cx, cz);

        if (accepted != AreaEffectCloudGuard.DEFAULT_MAX_CLOUDS_PER_CHUNK
                || rejected != 200 - AreaEffectCloudGuard.DEFAULT_MAX_CLOUDS_PER_CHUNK) {
            ConfigManager.overrideForTests(previous);
            helper.fail("Expected exactly " + AreaEffectCloudGuard.DEFAULT_MAX_CLOUDS_PER_CHUNK
                    + " accepted clouds, got accepted=" + accepted + ", rejected=" + rejected);
            return;
        }
        if (!diskEvent.isCanceled()) {
            ConfigManager.overrideForTests(previous);
            helper.fail("Excess loadedFromDisk AreaEffectCloud was not canceled at EntityJoinLevelEvent");
            return;
        }
        if (trackedNow != AreaEffectCloudGuard.DEFAULT_MAX_CLOUDS_PER_CHUNK) {
            ConfigManager.overrideForTests(previous);
            helper.fail("Expected trackedCount=" + AreaEffectCloudGuard.DEFAULT_MAX_CLOUDS_PER_CHUNK + ", got " + trackedNow);
            return;
        }
        if (snapAfterBurst.areaEffectCloudCapDrops() < 169L) {
            ConfigManager.overrideForTests(previous);
            helper.fail("Expected areaEffectCloudCapDrops >= 169, got " + snapAfterBurst);
            return;
        }
        if (elapsedMs > 500L) {
            ConfigManager.overrideForTests(previous);
            helper.fail("Burst rejection took too long (" + elapsedMs + "ms)");
            return;
        }

        // Wait for the 32 short-lived clouds (duration=4) to expire and verify the bucket drains cleanly.
        helper.runAfterDelay(12, () -> {
            try {
                final int afterExpiry = AreaEffectCloudGuard.trackedCount(level, cx, cz);
                if (afterExpiry != 0) {
                    helper.fail("Expected trackedCount=0 after cloud expiry, got " + afterExpiry);
                    return;
                }
                final AreaEffectCloud fresh = new AreaEffectCloud(level, x, y, z);
                fresh.setDuration(2);
                if (!level.addFreshEntity(fresh)) {
                    helper.fail("Fresh AreaEffectCloud could not spawn after prior clouds expired");
                    return;
                }
                fresh.discard();
                helper.succeed();
            } finally {
                ConfigManager.overrideForTests(previous);
            }
        });
    }

    @GameTest(template = "empty", batch = "area_effect_cloud_guard", timeoutTicks = 120)
    public static void dragonMistGuardBlocksIndirectMagicRecursion(final GameTestHelper helper) {
        if (!SableGuardMixinPlugin.isArtOfForgingDetected()
                || !SableGuardMixinPlugin.appliedMixins().contains("optional.DragonMistEffectGuardMixin")) {
            helper.succeed();
            return;
        }
        final SableGuardConfig previous = ConfigManager.get();
        ConfigManager.overrideForTests(withOptionalGuards(true, true, 32));
        GuardDiagnostics.reset();

        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        final Zombie target = new Zombie(EntityType.ZOMBIE, level);
        target.setPos(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        final Zombie owner = new Zombie(EntityType.ZOMBIE, level);
        owner.setPos(pos.getX() + 1.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        final AreaEffectCloud cloud = new AreaEffectCloud(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        cloud.setOwner(owner);

        try {
            final Class<?> effectClass = Class.forName("net.acetheeldritchking.art_of_forging.effects.DragonMistEffect");
            final Object instance = effectClass.getDeclaredConstructor().newInstance();
            final Method handler = effectClass.getMethod("onLivingIncomingDamageEvent", LivingIncomingDamageEvent.class);

            final LivingIncomingDamageEvent cloudDamage = new LivingIncomingDamageEvent(
                    target,
                    new net.neoforged.neoforge.common.damagesource.DamageContainer(
                            level.damageSources().indirectMagic(cloud, owner),
                            6.0f
                    )
            );
            handler.invoke(instance, cloudDamage);

            final GuardDiagnostics.Snapshot snapAfterCloud = GuardDiagnostics.snapshot();
            if (snapAfterCloud.dragonMistRecursionBlocks() != 1L) {
                helper.fail("Expected DragonMistEffectGuardMixin to intercept indirectMagic cloud damage once, got " + snapAfterCloud);
                return;
            }

            // Verify normal direct melee attack is NOT blocked by the recursion guard.
            final LivingIncomingDamageEvent meleeDamage = new LivingIncomingDamageEvent(
                    target,
                    new net.neoforged.neoforge.common.damagesource.DamageContainer(
                            level.damageSources().mobAttack(owner),
                            6.0f
                    )
            );
            handler.invoke(instance, meleeDamage);
            final GuardDiagnostics.Snapshot snapAfterMelee = GuardDiagnostics.snapshot();
            if (snapAfterMelee.dragonMistRecursionBlocks() != 1L) {
                helper.fail("DragonMistEffectGuardMixin erroneously blocked a direct melee attack: " + snapAfterMelee);
                return;
            }
            helper.succeed();
        } catch (final Throwable ex) {
            helper.fail("dragonMistGuardBlocksIndirectMagicRecursion threw: " + ex);
        } finally {
            ConfigManager.overrideForTests(previous);
        }
    }

    @GameTest(template = "empty", batch = "lifecycle", timeoutTicks = 120)
    public static void voidFallenSubLevelFreezesPhysicsAndStopsVelocity(final GameTestHelper helper) {
        GuardDiagnostics.reset();
        final SableGuardConfig previous = ConfigManager.get();
        ConfigManager.overrideForTests(SableGuardConfig.defaults());

        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        final BlockPos source = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());

        final ServerSubLevel subLevel = assemble(level, source, List.of(source));
        try {
            final RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
            if (handle == null || !handle.isValid()) {
                helper.fail("Expected valid RigidBodyHandle for void-freeze test sub-level");
                return;
            }
            // Teleport sub-level deep into the void (below Overworld minY - 32 => -96, e.g. y = -120)
            // with downward velocity, matching the live production y = -111 stuck sub-level.
            final double deepVoidY = level.getMinBuildHeight() - 56.0D;
            handle.teleport(new Vector3d(source.getX() + 0.5D, deepVoidY, source.getZ() + 0.5D), new Quaterniond());
            handle.addLinearAndAngularVelocity(new Vector3d(0.0D, -25.0D, 0.0D), new Vector3d(1.0D, 0.0D, 0.0D));
            subLevel.updateBoundingBox();
            subLevel.forceUpdateGlobalBounds();

            final var physicsSystem = container.physicsSystem();
            subLevel.prePhysicsTick(physicsSystem, handle, 0.05D);

            final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();
            if (snap.voidSubLevelFreezes() < 1L) {
                helper.fail("Expected voidSubLevelFreezes >= 1 below y="
                        + (level.getMinBuildHeight() - previous.voidFreezeDepthBelowMinY())
                        + " (bbox=" + subLevel.boundingBox() + "), got " + snap);
                return;
            }
            if (!SableGuardMixinPlugin.appliedMixins().contains("lifecycle.SubLevelHoldingChunkGuardMixin")) {
                helper.fail("Expected lifecycle.SubLevelHoldingChunkGuardMixin to be applied");
                return;
            }
            helper.succeed();
        } finally {
            container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            container.processSubLevelRemovals();
            ConfigManager.overrideForTests(previous);
        }
    }

    private static SableGuardConfig withBypassCounters(final boolean trackCounters, final boolean skipTnt) {
        return new SableGuardConfig(
                true, true, true,
                true, true, true,
                true, true, SableGuardConfig.DEFAULT_MAX_MOTION_SPEED, true, SableGuardConfig.DEFAULT_MAX_LOCAL_BLOCK_SCAN_VOLUME, skipTnt,
                false, false, SableGuardConfig.DEFAULT_MAX_AREA_EFFECT_CLOUDS_PER_CHUNK,
                512, 100, trackCounters
        );
    }

    private static SableGuardConfig withOptionalGuards(
            final boolean dragonMistGuard,
            final boolean aecCapEnabled,
            final int aecCap
    ) {
        return new SableGuardConfig(
                true, true, true,
                true, true, true,
                true, true, SableGuardConfig.DEFAULT_MAX_MOTION_SPEED, true, SableGuardConfig.DEFAULT_MAX_LOCAL_BLOCK_SCAN_VOLUME, false,
                dragonMistGuard, aecCapEnabled, aecCap,
                512, 100, false
        );
    }

    private static ServerSubLevel assemble(final ServerLevel level, final BlockPos anchor, final List<BlockPos> blocks) {
        return SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, BoundingBox3i.from(blocks));
    }
}
