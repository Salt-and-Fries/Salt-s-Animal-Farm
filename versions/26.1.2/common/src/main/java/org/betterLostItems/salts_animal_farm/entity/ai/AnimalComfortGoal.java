package org.betterLostItems.salts_animal_farm.entity.ai;

import org.betterLostItems.salts_animal_farm.entity.FarmFeedbackLimiter;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalComfortResultCache;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalThreatCache;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;
import org.betterLostItems.salts_animal_farm.mixin.LivingEntitySoundAccessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Supplier;

public class AnimalComfortGoal extends Goal {
    private static final double FRIEND_COMPLETION_DISTANCE_SQR = 16.0D;
    private static final double FRIEND_RETARGET_DISTANCE_SQR = 4.0D;
    private static final double SPACE_CLEAR_RADIUS = 1.5D;
    private static final double SPACE_MOB_CLEAR_RADIUS = 1.5D;
    private static final int COVER_TARGET_DEEPEN_RADIUS = 2;


    private static final List<ComfortTask> DAY_TASKS = List.of(
            ComfortTask.SHADE,
            ComfortTask.SUNLIGHT,
            ComfortTask.WATER,
            ComfortTask.SPACE,
            ComfortTask.FRIEND
    );
    private static final List<ComfortTask> DAY_RAIN_TASKS = List.of(
            ComfortTask.SHADE,
            ComfortTask.SUNLIGHT,
            ComfortTask.WATER,
            ComfortTask.FRIEND
    );
    private static final List<ComfortTask> NIGHT_TASKS = List.of(
            ComfortTask.LIGHT,
            ComfortTask.NAP,
            ComfortTask.STARS,
            ComfortTask.WATER,
            ComfortTask.SPACE,
            ComfortTask.FRIEND
    );
    private static final List<ComfortTask> NIGHT_RAIN_TASKS = List.of(
            ComfortTask.LIGHT,
            ComfortTask.NAP,
            ComfortTask.STARS,
            ComfortTask.WATER,
            ComfortTask.FRIEND
    );

    private final Animal animal;
    private final WeightedFarmAnimal weightedAnimal;
    private ComfortTask activeTask;
    private BlockPos targetPos;
    private Animal targetFriend;
    private long nextAttemptTick;
    private long nextRainCoverAttemptTick;
    private int activeTicks;
    private int lingerTicks;
    private SearchAttempt search;
    private Path validatedPath;
    private long nextRepathTick;
    private boolean seekingRain;
    private FarmWorkScheduler.Navigation navigationRequest;

    public AnimalComfortGoal(Animal animal) {
        this.animal = animal;
        this.weightedAnimal = (WeightedFarmAnimal) animal;
        setFlags(EnumSet.of(Flag.MOVE));
        scheduleNextAttempt();
    }

    @Override
    public boolean canUse() {
        String forcedTaskName = weightedAnimal.salts_animal_farm$consumeForcedComfortTask();
        boolean forced = forcedTaskName != null;
        if (!SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) || weightedAnimal.salts_animal_farm$isFrantic() || animal.hurtTime > 0) {
            cancelSearch();
            weightedAnimal.salts_animal_farm$setCurrentComfortTask("");
            return false;
        }
        if (forced) cancelSearch();
        ComfortTask task;
        if (search != null) {
            if (!search.valid()) {
                cancelSearch();
                weightedAnimal.salts_animal_farm$setCurrentComfortTask("");
                nextAttemptTick = animal.level().getGameTime() + 20;
                nextRainCoverAttemptTick = animal.level().getGameTime() + 20;
                return false;
            }
            task = search.task;
            if (!search.done) return false;
        } else {
            boolean rainCoverNeeded = !forced && AnimalWeatherComfort.shouldSeekRainCover(animal);
            if (rainCoverNeeded && !seekingRain) nextRainCoverAttemptTick = animal.level().getGameTime() + Math.floorMod(animal.getId(), 20);
            seekingRain = rainCoverNeeded;
            if (!forced && rainCoverNeeded && animal.level().getGameTime() < nextRainCoverAttemptTick) return false;
            if (!forced && !rainCoverNeeded && animal.level().getGameTime() < nextAttemptTick) return false;
            if (hasVisibleScaryMob()) {
                nextAttemptTick = animal.level().getGameTime() + 20;
                nextRainCoverAttemptTick = animal.level().getGameTime() + 20;
                return false;
            }
            task = rainCoverNeeded ? ComfortTask.COVER : forced && !forcedTaskName.isBlank()
                    ? ComfortTask.byName(forcedTaskName) : pickTask();
            if (!rainCoverNeeded) scheduleNextAttempt();
            if (task == null) return false;
            activeTask = task;
            targetFriend = null;
            weightedAnimal.salts_animal_farm$setCurrentComfortTask(task.taskName());
            if (!forced && task != ComfortTask.COVER && copyRecentComfortOutcome(task)) return false;
            if (isCompletionSpot(task, animal.blockPosition())) {
                targetPos = animal.blockPosition().immutable();
                return true;
            }
        }
        activeTask = task;
        targetPos = findTarget(task);
        if (search != null) return false;
        if (targetPos == null) {
            if (task == ComfortTask.COVER) scheduleNextRainCoverAttempt();
            else recordTaskFailure("no reachable target");
            activeTask = null;
            weightedAnimal.salts_animal_farm$setCurrentComfortTask("");
            return false;
        }
        if (!isValidStandingSpot(targetPos) || task != ComfortTask.FRIEND && !matchesTask(task, targetPos)) {
            targetPos = null;
            validatedPath = null;
            findTarget(task);
            return false;
        }
        return true;
    }

    private void cancelSearch() {
        if (search != null) search.cancelled = true;
        search = null;
        validatedPath = null;
    }

    @Override
    public boolean canContinueToUse() {
        if (!SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            return false;
        }

        int maxTaskTicks = taskTimeoutTicks();
        if (targetPos == null || activeTicks >= maxTaskTicks && search == null) {
            if (activeTask != null) {
                debug(() -> "canContinue=false task=" + activeTask.taskName()
                        + " target=" + posString(targetPos)
                        + " targetNull=" + (targetPos == null)
                        + " dangerInterrupt=" + hasDangerInterrupt()
                        + " frantic=" + weightedAnimal.salts_animal_farm$isFrantic()
                        + " hurtTime=" + animal.hurtTime
                        + " activeTicks=" + activeTicks
                        + " maxTicks=" + Salts_animal_farm.CONFIG.comfortMaxTaskTicks()
                        + " reachTimeoutTicks=" + Salts_animal_farm.CONFIG.comfortTaskReachTimeoutTicks());
            }
            return false;
        }

        boolean dangerInterrupt = hasDangerInterrupt();

        if (dangerInterrupt && activeTask != null) {
            if (debugEnabled()) debug(() -> "canContinue=false task=" + activeTask.taskName()
                    + " target=" + posString(targetPos)
                    + " targetNull=false"
                    + " dangerInterrupt=" + dangerInterrupt
                    + " frantic=" + weightedAnimal.salts_animal_farm$isFrantic()
                    + " hurtTime=" + animal.hurtTime
                    + " activeTicks=" + activeTicks
                    + " maxTicks=" + Salts_animal_farm.CONFIG.comfortMaxTaskTicks()
                    + " reachTimeoutTicks=" + Salts_animal_farm.CONFIG.comfortTaskReachTimeoutTicks());
        }

        return !dangerInterrupt;
    }

    @Override
    public boolean isInterruptable() {
        return hasDangerInterrupt();
    }

    @Override
    public void start() {
        activeTicks = 0;
        lingerTicks = 0;
        if (!isCompletionSpot(activeTask, animal.blockPosition())) moveToTarget();
        if (debugEnabled()) debug(() -> "start task=" + taskNameOrNull()
                + " target=" + posString(targetPos)
                + " speed=" + Salts_animal_farm.CONFIG.comfortMoveSpeed()
                + " navDoneAfterMove=" + animal.getNavigation().isDone());
    }

    @Override
    public void stop() {
        cancelSearch();
        if (navigationRequest != null) navigationRequest.cancel();
        navigationRequest = null;
        if (targetPos != null && activeTask != null) {
            BlockPos currentPos = animal.blockPosition();
            double targetDistanceSqr = distanceToCenterSqr(targetPos);
            boolean currentCompletion = isCompletionSpot(activeTask, currentPos);
            boolean targetCompletion = canCompleteFromTarget(activeTask) && targetDistanceSqr <= 4.0D && isCompletionSpot(activeTask, targetPos);
            boolean dangerInterrupt = hasDangerInterrupt();
            boolean timeout = activeTicks >= taskTimeoutTicks() && search == null;

            if (currentCompletion || targetCompletion) {
                if (lingerTicks > 0) {
                    debug(() -> "stop interrupted task while condition is satisfied -> recording success task=" + activeTask.taskName()
                            + " target=" + posString(targetPos)
                            + " activeTicks=" + activeTicks
                            + " lingerTicks=" + lingerTicks
                            + " currentPos=" + posString(currentPos)
                            + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                            + " currentCompletion=" + currentCompletion
                            + " targetCompletion=" + targetCompletion
                            + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                            + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
                    if (activeTask == ComfortTask.COVER) {
                        recordNeutralTaskCompletion("interrupted_while_satisfied");
                    } else {
                        recordTaskSuccess("interrupted_while_satisfied");
                    }
                } else {
                    debug(() -> "stop interrupted task before linger but condition is satisfied -> neutral stop task=" + activeTask.taskName()
                            + " target=" + posString(targetPos)
                            + " activeTicks=" + activeTicks
                            + " lingerTicks=" + lingerTicks
                            + " currentPos=" + posString(currentPos)
                            + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                            + " currentCompletion=" + currentCompletion
                            + " targetCompletion=" + targetCompletion
                            + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                            + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
                }
            } else if (dangerInterrupt) {
                debug(() -> "stop interrupted by danger -> neutral stop task=" + activeTask.taskName()
                        + " target=" + posString(targetPos)
                        + " activeTicks=" + activeTicks
                        + " lingerTicks=" + lingerTicks
                        + " currentPos=" + posString(currentPos)
                        + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                        + " currentCompletion=" + currentCompletion
                        + " targetCompletion=" + targetCompletion
                        + " frantic=" + weightedAnimal.salts_animal_farm$isFrantic()
                        + " hurtTime=" + animal.hurtTime
                        + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                        + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
            } else if (!timeout) {
                debug(() -> "stop interrupted unfinished task before timeout -> neutral stop task=" + activeTask.taskName()
                        + " target=" + posString(targetPos)
                        + " activeTicks=" + activeTicks
                        + " lingerTicks=" + lingerTicks
                        + " currentPos=" + posString(currentPos)
                        + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                        + " currentCompletion=" + currentCompletion
                        + " targetCompletion=" + targetCompletion
                        + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                        + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
            } else if (activeTask == ComfortTask.COVER) {
                debug(() -> "stop unfinished cover task after timeout -> neutral stop target=" + posString(targetPos)
                        + " activeTicks=" + activeTicks
                        + " lingerTicks=" + lingerTicks
                        + " rainExposureTicks=" + weightedAnimal.salts_animal_farm$getRainExposureTicks()
                        + " currentPos=" + posString(currentPos)
                        + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                        + " currentCompletion=" + currentCompletion
                        + " targetCompletion=" + targetCompletion
                        + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                        + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
            } else {
                debug(() -> "stop with unfinished task after timeout -> recording failure task=" + activeTask.taskName()
                        + " target=" + posString(targetPos)
                        + " activeTicks=" + activeTicks
                        + " lingerTicks=" + lingerTicks
                        + " currentPos=" + posString(currentPos)
                        + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                        + " currentCompletion=" + currentCompletion
                        + " targetCompletion=" + targetCompletion
                        + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                        + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
                recordTaskFailure("timed out");
            }
        } else {
            if (debugEnabled()) debug(() -> "stop without failure activeTask=" + taskNameOrNull()
                    + " target=" + posString(targetPos)
                    + " activeTicks=" + activeTicks
                    + " lingerTicks=" + lingerTicks);
        }

        activeTask = null;
        weightedAnimal.salts_animal_farm$setCurrentComfortTask("");
        targetPos = null;
        targetFriend = null;
        activeTicks = 0;
        lingerTicks = 0;
        animal.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (targetPos == null) {
            return;
        }

        if (search == null || search.done) activeTicks++;
        updateFriendTarget();
        updateSpaceTarget();
        BlockPos currentPos = animal.blockPosition();
        double targetDistanceSqr = distanceToCenterSqr(targetPos);
        boolean currentCompletion = activeTask != null && isCompletionSpot(activeTask, currentPos);
        boolean targetCompletion = activeTask != null && canCompleteFromTarget(activeTask) && targetDistanceSqr <= 4.0D && isCompletionSpot(activeTask, targetPos);
        boolean navigationDone = animal.getNavigation().isDone();

        if (debugEnabled() && (activeTicks <= 5 || activeTicks % 20 == 0 || currentCompletion || targetCompletion || navigationDone)) {
            if (debugEnabled()) debug(() -> "tick task=" + taskNameOrNull()
                    + " activeTicks=" + activeTicks
                    + " lingerTicks=" + lingerTicks
                    + " currentPos=" + posString(currentPos)
                    + " target=" + posString(targetPos)
                    + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                    + " navDone=" + navigationDone
                    + " currentCompletion=" + currentCompletion
                    + " targetCompletion=" + targetCompletion
                    + " currentCheck={" + (activeTask == null ? "no active task" : taskCheckDetails(activeTask, currentPos)) + "}"
                    + " targetCheck={" + (activeTask == null ? "no active task" : taskCheckDetails(activeTask, targetPos)) + "}");
        }

        if (activeTask != null && (currentCompletion || targetCompletion)) {
            animal.getNavigation().stop();
            if (navigationRequest != null) navigationRequest.cancel();
            lingerTicks++;
            debug(() -> "completion condition reached during path -> completing immediately task=" + activeTask.taskName()
                    + " currentCompletion=" + currentCompletion
                    + " targetCompletion=" + targetCompletion
                    + " currentPos=" + posString(currentPos)
                    + " target=" + posString(targetPos)
                    + " distSqr=" + String.format(java.util.Locale.ROOT, "%.3f", targetDistanceSqr)
                    + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}"
                    + " targetCheck={" + taskCheckDetails(activeTask, targetPos) + "}");
            completeTask("condition_reached");
            return;
        }

        if (navigationDone && animal.level().getGameTime() >= nextRepathTick) {
            if (activeTask == ComfortTask.COVER) {
                BlockPos betterTarget = findCoverTarget();
                if (search != null) return;
                if (betterTarget != null && !betterTarget.equals(targetPos)) {
                    debug(() -> "cover navigation ended exposed, retargeting deeper cover oldTarget=" + posString(targetPos)
                            + " newTarget=" + posString(betterTarget)
                            + " currentPos=" + posString(currentPos)
                            + " currentCheck={" + taskCheckDetails(activeTask, currentPos) + "}");
                    targetPos = betterTarget;
                    moveToTarget();
                    return;
                }
            }

            if (debugEnabled()) debug(() -> "navigation done before completion, repathing to target=" + posString(targetPos));
            moveToTarget();
        }
    }

    public ComfortTask getActiveTask() {
        return activeTask;
    }

    private ComfortTask pickTask() {
        boolean daytime = isDaytime();
        List<ComfortTask> tasks;

        if (AnimalWeatherComfort.isRainingInRainBiome(animal)) {
            tasks = daytime ? DAY_RAIN_TASKS : NIGHT_RAIN_TASKS;
        } else {
            tasks = daytime ? DAY_TASKS : NIGHT_TASKS;
        }

        return tasks.get(animal.getRandom().nextInt(tasks.size()));
    }

    private int taskTimeoutTicks() {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        return Math.min(config.comfortMaxTaskTicks(), config.comfortTaskReachTimeoutTicks());
    }

    private boolean isDaytime() {
        long timeOfDay = animal.level().getOverworldClockTime() % 24000L;
        return timeOfDay >= 0L && timeOfDay < 12000L;
    }

    private BlockPos findTarget(ComfortTask task) {
        return pollSearch(task);
    }

    private BlockPos findCoverTarget() { return pollSearch(ComfortTask.COVER); }
    private BlockPos findSpaceTarget() { return pollSearch(ComfortTask.SPACE); }

    private BlockPos pollSearch(ComfortTask task) {
        if (search == null || search.task != task || !search.valid()) {
            if (search != null) search.cancelled = true;
            search = new SearchAttempt(task);
            FarmWorkScheduler.submit(animal, search, task == ComfortTask.COVER);
        }
        if (!search.done) return null;
        BlockPos result = search.result;
        validatedPath = search.resultPath;
        search = null;
        return result;
    }

    private final class SearchAttempt implements FarmWorkScheduler.Work {
        private final ComfortTask task;
        private final net.minecraft.world.level.Level searchLevel = animal.level();
        private final SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        private final BlockPos origin = animal.blockPosition().immutable();
        private PerimeterCursor cursor = new PerimeterCursor(config.comfortSearchRadius(), config.comfortVerticalSearch());
        private final List<BlockPos> randomPositions = new ArrayList<>();
        private final RankedBatch<RankedPosition> ranked = new RankedBatch<>(
                Comparator.comparingDouble(RankedPosition::score).reversed().thenComparingInt(RankedPosition::order), 64);
        private final java.util.ArrayDeque<RankedPosition> frontier = new java.util.ArrayDeque<>();
        private double awayX;
        private double awayZ;
        private boolean directionReady;
        private SpaceProbe spaceProbe;
        private BlockPos spaceCandidate;
        private final it.unimi.dsi.fastutil.longs.LongOpenHashSet coverTested = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        private final BlockPos.MutableBlockPos candidateCursor = new BlockPos.MutableBlockPos();
        private final java.util.ArrayDeque<BlockPos> coverNeighbors = new java.util.ArrayDeque<>();
        private SpaceSearchContext context;
        private BlockPos pending;
        private BlockPos result;
        private Path resultPath;
        private int randomIndex;
        private int sequence;
        private int bestCoverScore = Integer.MIN_VALUE;
        private int coverPaths;
        private boolean scanDone;
        private boolean done;
        private boolean cancelled;

        private SearchAttempt(ComfortTask task) {
            this.task = task;
            // Snapshot random samples once so slicing or ranked refills cannot resample an attempt.
            for (int i = 0; i < config.comfortSearchSamples(); i++) {
                randomPositions.add(origin.offset(
                        animal.getRandom().nextInt(config.comfortSearchRadius() * 2 + 1) - config.comfortSearchRadius(),
                        animal.getRandom().nextInt(config.comfortVerticalSearch() * 2 + 1) - config.comfortVerticalSearch(),
                        animal.getRandom().nextInt(config.comfortSearchRadius() * 2 + 1) - config.comfortSearchRadius()));
            }
        }

        private boolean valid() {
            return !cancelled && animal.level() == searchLevel && animal.isAlive() && !animal.isRemoved() && config == Salts_animal_farm.CONFIG
                    && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)
                    && !weightedAnimal.salts_animal_farm$isFrantic() && animal.hurtTime <= 0
                    && origin.distSqr(animal.blockPosition()) <= 16.0D;
        }

        @Override
        public boolean advance(FarmWorkScheduler budget) {
            if (!valid() || hasDangerInterrupt()) { cancelled = done = true; return true; }
            if (task == ComfortTask.SPACE) {
                if (!budget.candidate()) return false;
                if (context == null) context = SpaceSearchContext.create(animal, config.comfortSearchRadius(), config.comfortVerticalSearch());
                if (!context.prepare(budget)) return false;
                if (!directionReady) {
                    Vec3 crowd = context.crowdCenter();
                    if (crowd != null) {
                        double dx = origin.getX() + 0.5D - crowd.x, dz = origin.getZ() + 0.5D - crowd.z;
                        double length = Math.sqrt(dx * dx + dz * dz);
                        if (length > 0.01D) { awayX = dx / length; awayZ = dz / length; }
                    }
                    directionReady = true;
                }
            }
            int pathsThisSlice = 0;
            for (int work = 0; work < 64; work++) {
                if (!budget.candidate()) return false;
                if (spaceProbe != null) {
                    int occupied = spaceProbe.advance(budget);
                    if (occupied == -1) return false;
                    if (occupied == 0) ranked.offer(new RankedPosition(spaceCandidate, scoreSpace(spaceCandidate), sequence));
                    spaceProbe = null; spaceCandidate = null;
                    continue;
                }
                if (task == ComfortTask.FRIEND) {
                    if (pending == null) pending = findFriendTarget();
                    if (pending == null) return done = true;
                } else if (task == ComfortTask.SPACE && scanDone) {
                    if (pending == null) {
                        RankedPosition candidate = frontier.pollFirst();
                        if (candidate == null) {
                            if (!ranked.canRefill()) return done = true;
                            cursor = new PerimeterCursor(config.comfortSearchRadius(), config.comfortVerticalSearch());
                            randomIndex = sequence = 0;
                            scanDone = false;
                            continue;
                        }
                        pending = candidate.pos();
                    }
                } else if (task == ComfortTask.COVER && !coverNeighbors.isEmpty()) {
                    pending = coverNeighbors.peekFirst();
                    if (coverTested.contains(pending.asLong()) || !isValidStandingSpot(pending) || !matchesTask(task, pending)) {
                        coverTested.add(pending.asLong());
                        coverNeighbors.removeFirst(); pending = null; continue;
                    }
                } else if (pending == null) {
                    BlockPos candidate = nextCandidate();
                    if (candidate == null) {
                        scanDone = true;
                        if (task == ComfortTask.SPACE) { frontier.addAll(ranked.finish()); continue; }
                        return done = true;
                    }
                    if (!isValidStandingSpot(candidate)) continue;
                    if (task == ComfortTask.SPACE) {
                        if (hasPassableOpenSpaceBlocks(candidate)) {
                            spaceCandidate = candidate.immutable();
                            spaceProbe = context.probe(centeredAabb(candidate));
                        }
                        continue;
                    }
                    if (!matchesTask(task, candidate)) continue;
                    if (task == ComfortTask.COVER) {
                        coverNeighbors.add(candidate.immutable());
                        for (int dx = -COVER_TARGET_DEEPEN_RADIUS; dx <= COVER_TARGET_DEEPEN_RADIUS; dx++) {
                            for (int dz = -COVER_TARGET_DEEPEN_RADIUS; dz <= COVER_TARGET_DEEPEN_RADIUS; dz++) {
                                if (dx != 0 || dz != 0) coverNeighbors.add(candidate.offset(dx, 0, dz));
                            }
                        }
                        continue;
                    }
                    pending = candidate.immutable();
                }
                if (pathsThisSlice >= config.comfortMaxPathChecksPerSearch() || !budget.path(false)) return false;
                pathsThisSlice++;
                Path path = animal.getNavigation().createPath(pending, 0);
                boolean reachable = task == ComfortTask.COVER ? isPathExact(path, pending) : path != null && path.canReach();
                if (reachable) {
                    if (task != ComfortTask.COVER) {
                        result = pending; resultPath = path; return done = true;
                    }
                    int score = coverScore(origin, pending);
                    if (result == null || score > bestCoverScore) {
                        result = pending; resultPath = path; bestCoverScore = score;
                    }
                }
                if (task == ComfortTask.COVER) {
                    coverTested.add(pending.asLong());
                    coverNeighbors.removeFirst();
                    if (++coverPaths >= config.comfortMaxPathChecksPerSearch() && result != null) return done = true;
                }
                pending = null;
                if (task == ComfortTask.FRIEND) return done = true;
            }
            return false;
        }

        private double scoreSpace(BlockPos candidate) {
            double dx = candidate.getX() - origin.getX(), dy = candidate.getY() - origin.getY(), dz = candidate.getZ() - origin.getZ();
            double score = -Math.sqrt(dx * dx + dy * dy + dz * dz);
            Vec3 crowd = context.crowdCenter();
            if (crowd != null) {
                double cx = candidate.getX() + 0.5D - crowd.x, cy = candidate.getY() + 0.5D - crowd.y, cz = candidate.getZ() + 0.5D - crowd.z;
                score += (dx * awayX + dz * awayZ) * 12.0D + Math.sqrt(cx * cx + cy * cy + cz * cz) * 4.0D;
            }
            return score;
        }

        private BlockPos nextCandidate() {
            if (cursor.hasNext()) {
                BlockPos candidate = candidateCursor.set(origin.getX() + cursor.x(), origin.getY() + cursor.y(), origin.getZ() + cursor.z());
                cursor.advance();
                sequence++;
                return candidate;
            }
            if (randomIndex >= randomPositions.size()) return null;
            sequence++;
            return randomPositions.get(randomIndex++);
        }
    }

    private record RankedPosition(BlockPos pos, double score, int order) { }

    private void moveToTarget() {
        if (targetPos == null) return;
        if (navigationRequest != null && navigationRequest.pending()) return;
        if (validatedPath != null && validatedPath.canReach() && isValidStandingSpot(targetPos)) {
            animal.getNavigation().moveTo(validatedPath, Salts_animal_farm.CONFIG.comfortMoveSpeed());
            validatedPath = null;
            nextRepathTick = animal.level().getGameTime() + 10;
            return;
        }
        if (animal.level().getGameTime() < nextRepathTick) return;
        nextRepathTick = animal.level().getGameTime() + 20 + Math.floorMod(animal.getId(), 11);
        navigationRequest = FarmWorkScheduler.requestMove(
                animal, new Vec3(targetPos.getX() + 0.5D, targetPos.getY(), targetPos.getZ() + 0.5D),
                Salts_animal_farm.CONFIG.comfortMoveSpeed(), false);
    }

    private int coverScore(BlockPos origin, BlockPos pos) {
        int score = 0;

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos oneStep = pos.relative(direction);
            BlockPos twoSteps = oneStep.relative(direction);

            if (isRainCoverSpotForAnimalAt(oneStep)) {
                score += 100;
            }
            if (isRainCoverSpotForAnimalAt(twoSteps)) {
                score += 35;
            }
            if (AnimalWeatherComfort.isRainFallingAt(animal.level(), oneStep)) {
                score -= 60;
            }
        }

        score += Math.min(40, (int) Math.round(Math.sqrt(pos.distSqr(origin))));
        return score;
    }

    private BlockPos findFriendTarget() {
        int radius = Salts_animal_farm.CONFIG.comfortSearchRadius();
        AABB area = animal.getBoundingBox().inflate(radius);
        List<Animal> friends = animal.level().getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Animal.class),
                area,
                friend -> friend != animal && friend.isAlive() && friend.getType() == animal.getType()
        );

        if (friends.isEmpty()) {
            if (debugEnabled()) debug(() -> "findFriendTarget failed no same-type friends radius=" + radius);
            return null;
        }

        Animal friend = friends.get(animal.getRandom().nextInt(friends.size()));
        targetFriend = friend;
        BlockPos friendPos = friend.blockPosition();
        debug(() -> "findFriendTarget found friends=" + friends.size()
                + " chosen=" + friend.getType().toShortString() + "#" + friend.getId()
                + " friendPos=" + posString(friendPos)
                + " distanceSqr=" + String.format(java.util.Locale.ROOT, "%.3f", friend.distanceToSqr(animal)));

        BlockPos target = findStandingSpotNearFriend(friend);
        if (target != null) {
            return target;
        }

        debug(() -> "findFriendTarget failed friend block is not standing spot friendPos=" + posString(friendPos) + " standing={" + standingSpotDetails(friendPos) + "}");
        return null;
    }

    private BlockPos findStandingSpotNearFriend(Animal friend) {
        BlockPos friendPos = friend.blockPosition();

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos candidate = friendPos.relative(direction);

            if (isValidStandingSpot(candidate)) {
                debug(() -> "findFriendTarget success adjacent direction=" + direction + " target=" + posString(candidate) + " friendPos=" + posString(friendPos) + " standing={" + standingSpotDetails(candidate) + "}");
                return candidate;
            } else {
                debug(() -> "findFriendTarget rejected adjacent direction=" + direction + " target=" + posString(candidate) + " friendPos=" + posString(friendPos) + " standing={" + standingSpotDetails(candidate) + "}");
            }
        }

        if (isValidStandingSpot(friendPos)) {
            debug(() -> "findFriendTarget using friend's current block target=" + posString(friendPos) + " standing={" + standingSpotDetails(friendPos) + "}");
            return friendPos;
        }

        return null;
    }

    private void updateFriendTarget() {
        if (activeTask != ComfortTask.FRIEND || targetFriend == null || !targetFriend.isAlive()) {
            return;
        }

        if (animal.level().getGameTime() < nextRepathTick) return;
        BlockPos updatedTarget = findStandingSpotNearFriend(targetFriend);
        if (updatedTarget == null || updatedTarget.equals(targetPos)) {
            return;
        }

        double oldTargetDistanceSqr = blockDistanceSqr(targetPos, updatedTarget);
        if (oldTargetDistanceSqr < FRIEND_RETARGET_DISTANCE_SQR && !animal.getNavigation().isDone()) {
            return;
        }

        debug(() -> "friend target moved, retargeting oldTarget=" + posString(targetPos)
                + " newTarget=" + posString(updatedTarget)
                + " friend=" + targetFriend.getType().toShortString() + "#" + targetFriend.getId()
                + " friendPos=" + posString(targetFriend.blockPosition())
                + " oldTargetDistanceSqr=" + String.format(java.util.Locale.ROOT, "%.3f", oldTargetDistanceSqr));
        targetPos = updatedTarget;
        moveToTarget();
    }

    private void updateSpaceTarget() {
        if (activeTask != ComfortTask.SPACE || targetPos == null) {
            return;
        }

        int retargetInterval = Salts_animal_farm.CONFIG.comfortSpaceRetargetIntervalTicks();
        boolean targetStillStandable = isValidStandingSpot(targetPos);
        boolean intervalElapsed = activeTicks % retargetInterval == 0;

        if (search == null && targetStillStandable && !intervalElapsed) {
            return;
        }

        boolean targetStillOpen = targetStillStandable && matchesTask(ComfortTask.SPACE, targetPos);
        BlockPos updatedTarget = findSpaceTarget();
        if (updatedTarget == null) {
            debug(() -> "space target refresh found no open target currentTarget=" + posString(targetPos)
                    + " targetStillOpen=" + targetStillOpen
                    + " intervalElapsed=" + intervalElapsed
                    + " pathSearchDeferred=" + pathSearchDeferred()
                    + " currentCheck={" + taskCheckDetails(ComfortTask.SPACE, animal.blockPosition()) + "}"
                    + " targetCheck={" + taskCheckDetails(ComfortTask.SPACE, targetPos) + "}");
            return;
        }

        if (updatedTarget.equals(targetPos) && !animal.getNavigation().isDone()) {
            return;
        }

        debug(() -> "space target refresh oldTarget=" + posString(targetPos)
                + " newTarget=" + posString(updatedTarget)
                + " targetStillOpen=" + targetStillOpen
                + " currentPos=" + posString(animal.blockPosition())
                + " newTargetCheck={" + taskCheckDetails(ComfortTask.SPACE, updatedTarget) + "}");
        targetPos = updatedTarget;
        moveToTarget();
    }

    private boolean matchesTask(ComfortTask task, BlockPos pos) {
        return switch (task) {
            case SHADE -> !canSeeSkyAt(pos);
            case SUNLIGHT, STARS -> canSeeSkyAt(pos);
            case WATER -> hasAdjacentWater(pos);
            case SPACE -> hasOpenSpace(pos);
            case COVER -> isRainCoverSpotForAnimalAt(pos);
            case LIGHT -> animal.level().getBrightness(LightLayer.BLOCK, pos.above()) >= 10;
            case NAP -> isNapBlock(pos.below());
            case FRIEND -> false;
        };
    }

    private boolean isValidStandingSpot(BlockPos pos) {
        return animal.level().isInWorldBounds(pos)
                && animal.level().hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 2, 1))
                && isDryStandingSpot(pos)
                && isPassableForAnimal(pos)
                && isPassableForAnimal(pos.above())
                && animal.getNavigation().isStableDestination(pos);
    }

    private boolean pathSearchDeferred() { return search != null; }

    private boolean isPathExact(Path path, BlockPos pos) {
        return path != null && path.canReach() && path.getEndNode() != null && path.getEndNode().asBlockPos().equals(pos);
    }

    private boolean isCompletionSpot(ComfortTask task, BlockPos pos) {
        if (task == ComfortTask.FRIEND) {
            return hasNearbyFriend();
        }

        if (task == ComfortTask.COVER) {
            return AnimalWeatherComfort.isFullyCovered(animal);
        }

        return matchesTask(task, pos);
    }

    private boolean canCompleteFromTarget(ComfortTask task) {
        return task != ComfortTask.COVER && task != ComfortTask.SPACE && task != ComfortTask.FRIEND;
    }

    private boolean hasNearbyFriend() {
        if (targetFriend != null && targetFriend.isAlive() && targetFriend.getType() == animal.getType()) {
            return animal.distanceToSqr(targetFriend) <= FRIEND_COMPLETION_DISTANCE_SQR;
        }

        AABB area = animal.getBoundingBox().inflate(2.25D, 1.0D, 2.25D);
        return animal.level().hasEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Animal.class),
                area,
                friend -> friend != animal && friend.isAlive() && friend.getType() == animal.getType()
        );
    }

    private boolean hasDangerInterrupt() {
        return weightedAnimal.salts_animal_farm$isFrantic()
                || animal.hurtTime > 0
                || hasVisibleScaryMob();
    }

    private boolean hasVisibleScaryMob() {
        return FarmAnimalThreatCache.hasVisibleScaryMob(animal);
    }

    private boolean canSeeSkyAt(BlockPos pos) {
        return hasOpenSkyProbe(pos.above()) || hasOpenSkyProbe(pos.above(2));
    }

    private boolean hasOpenSkyProbe(BlockPos pos) {
        BlockState state = animal.level().getBlockState(pos);
        return (state.isAir() || state.canBeReplaced() || state.getCollisionShape(animal.level(), pos).isEmpty())
                && animal.level().canSeeSky(pos);
    }

    private boolean isRainCoverSpot(BlockPos pos) {
        return isDryStandingSpot(pos)
                && !canSeeSkyAt(pos)
                && AnimalWeatherComfort.isCoveredAt(animal.level(), pos);
    }

    private boolean isRainCoverSpotForAnimalAt(BlockPos pos) {
        AABB box = animal.getBoundingBox();
        double halfX = Math.max((box.maxX - box.minX) * 0.5D - 0.05D, 0.05D);
        double halfZ = Math.max((box.maxZ - box.minZ) * 0.5D - 0.05D, 0.05D);
        double centerX = pos.getX() + 0.5D;
        double centerZ = pos.getZ() + 0.5D;
        double y = pos.getY();

        return isRainCoverSpot(BlockPos.containing(centerX - halfX, y, centerZ - halfZ))
                && isRainCoverSpot(BlockPos.containing(centerX - halfX, y, centerZ + halfZ))
                && isRainCoverSpot(BlockPos.containing(centerX + halfX, y, centerZ - halfZ))
                && isRainCoverSpot(BlockPos.containing(centerX + halfX, y, centerZ + halfZ))
                && isRainCoverSpot(pos);
    }

    private boolean isDryStandingSpot(BlockPos pos) {
        return !isWater(pos) && !isWater(pos.above()) && !isWater(pos.below());
    }

    private boolean isPassableForAnimal(BlockPos pos) {
        BlockState state = animal.level().getBlockState(pos);
        return state.isAir()
                || state.canBeReplaced()
                || state.isPathfindable(PathComputationType.LAND)
                || state.getCollisionShape(animal.level(), pos).isEmpty();
    }

    private boolean hasAdjacentWater(BlockPos pos) {
        if (isWater(pos) || isWater(pos.below())) {
            return true;
        }

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos adjacent = pos.relative(direction);
            if (isWater(adjacent) || isWater(adjacent.below())) {
                return true;
            }
        }

        return false;
    }

    private boolean isWater(BlockPos pos) {
        return animal.level().getFluidState(pos).typeHolder().is(FluidTags.WATER);
    }

    private boolean hasOpenSpace(BlockPos pos) {
        if (!hasPassableOpenSpaceBlocks(pos)) {
            return false;
        }

        AABB animalArea = centeredAabb(pos).inflate(SPACE_CLEAR_RADIUS, 1.5D, SPACE_CLEAR_RADIUS);
        if (animal.level().hasEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Animal.class),
                animalArea,
                nearbyAnimal -> nearbyAnimal != animal && nearbyAnimal.isAlive()
        )) {
            return false;
        }

        AABB mobArea = centeredAabb(pos).inflate(SPACE_MOB_CLEAR_RADIUS, 1.0D, SPACE_MOB_CLEAR_RADIUS);
        return !animal.level().hasEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Mob.class),
                mobArea,
                mob -> mob != animal && mob.isAlive()
        );
    }

    private boolean hasPassableOpenSpaceBlocks(BlockPos pos) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos floor = pos.offset(x, 0, z);

                if (!isPassableForAnimal(floor) || !isPassableForAnimal(floor.above())) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isNapBlock(BlockPos pos) {
        BlockState state = animal.level().getBlockState(pos);
        return SaltsAnimalFarmConfigLists.isSoftBlock(state);
    }

    private void completeTask(String reason) {
        if (activeTask == ComfortTask.COVER) {
            recordNeutralTaskCompletion(reason);
        } else {
            recordTaskSuccess(reason);
        }

        activeTask = null;
        targetPos = null;
    }

    private void recordNeutralTaskCompletion(String reason) {
        if (debugEnabled()) debug(() -> "completeTask neutral reason=" + reason
                + " task=" + taskNameOrNull()
                + " target=" + posString(targetPos)
                + " activeTicks=" + activeTicks
                + " lingerTicks=" + lingerTicks
                + " weight=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streak=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " rainExposureTicks=" + weightedAnimal.salts_animal_farm$getRainExposureTicks());
        playTaskSuccessFeedback();
        weightedAnimal.salts_animal_farm$setLastComfortTask(taskNameOrNull());
        weightedAnimal.salts_animal_farm$setLastComfortTaskResult("Covered");
        weightedAnimal.salts_animal_farm$setCurrentComfortTask("");
    }

    private boolean copyRecentComfortOutcome(ComfortTask task) {
        int radius = Salts_animal_farm.CONFIG.comfortOutcomeCopyRadius();
        if (radius <= 0) {
            return false;
        }

        FarmAnimalComfortResultCache.Entry source = FarmAnimalComfortResultCache.findRecentDirectResultToCopy(animal, radius);
        if (source == null) {
            return false;
        }

        long ageTicks = animal.level().getGameTime() - source.completedTick();
        if (debugEnabled()) debug(() -> "copying recent comfort outcome task=" + task.taskName()
                + " sourceTask=" + source.taskName()
                + " sourceEntityId=" + source.sourceEntityId()
                + " sourceUuid=" + source.sourceUuid()
                + " sourceAgeTicks=" + ageTicks
                + " result=" + (source.success() ? "success" : "failed")
                + " radius=" + radius);

        if (source.success()) {
            recordCopiedTaskSuccess(source);
        } else {
            recordCopiedTaskFailure(source);
        }

        activeTask = null;
        targetPos = null;
        targetFriend = null;
        return true;
    }

    private void recordTaskSuccess(String reason) {
        String taskName = taskNameOrNull();
        if (debugEnabled()) debug(() -> "completeTask success reason=" + reason
                + " task=" + taskName
                + " target=" + posString(targetPos)
                + " activeTicks=" + activeTicks
                + " lingerTicks=" + lingerTicks
                + " weightBefore=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streakBefore=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " totalSuccessBefore=" + weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks());
        weightedAnimal.salts_animal_farm$recordComfortSuccess();
        FarmAnimalComfortResultCache.recordDirectResult(animal, taskName, true);
        playTaskSuccessFeedback();
        if (debugEnabled()) debug(() -> "completeTask recorded success weightAfter=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streakAfter=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " totalSuccessAfter=" + weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks());
    }

    private void recordTaskFailure(String reason) {
        String taskName = taskNameOrNull();
        weightedAnimal.salts_animal_farm$recordComfortFailure();
        weightedAnimal.salts_animal_farm$setLastComfortTaskResult("Failed: " + reason);
        if (activeTask != null) {
            FarmAnimalComfortResultCache.recordDirectResult(animal, taskName, false);
        }
        playTaskFailureFeedback();
    }

    private void recordCopiedTaskSuccess(FarmAnimalComfortResultCache.Entry source) {
        if (debugEnabled()) debug(() -> "completeTask copied success sourceTask=" + source.taskName()
                + " sourceEntityId=" + source.sourceEntityId()
                + " weightBefore=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streakBefore=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " totalSuccessBefore=" + weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks());
        weightedAnimal.salts_animal_farm$recordComfortSuccess();
        weightedAnimal.salts_animal_farm$setLastComfortTaskResult("Copied Success");
        FarmAnimalComfortResultCache.clearDirectResult(animal);
        playTaskSuccessFeedback();
        if (debugEnabled()) debug(() -> "completeTask copied success recorded weightAfter=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streakAfter=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " totalSuccessAfter=" + weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks());
    }

    private void recordCopiedTaskFailure(FarmAnimalComfortResultCache.Entry source) {
        if (debugEnabled()) debug(() -> "completeTask copied failure sourceTask=" + source.taskName()
                + " sourceEntityId=" + source.sourceEntityId()
                + " weightBefore=" + weightedAnimal.salts_animal_farm$getWeight()
                + " failedStreakBefore=" + weightedAnimal.salts_animal_farm$getFailedTaskStreak()
                + " totalFailedBefore=" + weightedAnimal.salts_animal_farm$getTotalFailedTasks());
        weightedAnimal.salts_animal_farm$recordComfortFailure();
        weightedAnimal.salts_animal_farm$setLastComfortTaskResult("Copied Failed");
        FarmAnimalComfortResultCache.clearDirectResult(animal);
        playTaskFailureFeedback();
        if (debugEnabled()) debug(() -> "completeTask copied failure recorded weightAfter=" + weightedAnimal.salts_animal_farm$getWeight()
                + " failedStreakAfter=" + weightedAnimal.salts_animal_farm$getFailedTaskStreak()
                + " totalFailedAfter=" + weightedAnimal.salts_animal_farm$getTotalFailedTasks());
    }

    private void playTaskSuccessFeedback() {
        if (!FarmFeedbackLimiter.allow(animal)) return;
        if (animal.level() instanceof ServerLevel level) {
            level.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    animal.getX(),
                    animal.getY() + animal.getBbHeight() + 0.25D,
                    animal.getZ(),
                    8,
                    0.35D,
                    0.25D,
                    0.35D,
                    0.02D
            );
        }

        animal.playAmbientSound();
    }

    private void playTaskFailureFeedback() {
        if (!FarmFeedbackLimiter.allow(animal)) return;
        if (animal.level() instanceof ServerLevel level) {
            level.sendParticles(
                    ParticleTypes.ANGRY_VILLAGER,
                    animal.getX(),
                    animal.getY() + animal.getBbHeight() + 0.25D,
                    animal.getZ(),
                    6,
                    0.25D,
                    0.2D,
                    0.25D,
                    0.01D
            );
        }

        animal.makeSound(((LivingEntitySoundAccessor) animal).salts_animal_farm$getHurtSound(animal.damageSources().generic()));
    }

    private void scheduleNextAttempt() {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        int jitter = config.comfortTaskDelayJitterTicks();
        int minimumDelay = Math.max(20, config.comfortTaskAverageDelayTicks() - jitter);
        int randomExtra = jitter <= 0 ? 0 : animal.getRandom().nextInt(jitter * 2 + 1);
        nextAttemptTick = animal.level().getGameTime() + minimumDelay + randomExtra;
        if (debugEnabled()) debug(() -> "scheduleNextAttempt nextAttemptTick=" + nextAttemptTick
                + " currentTick=" + animal.tickCount
                + " minimumDelay=" + minimumDelay
                + " randomExtra=" + randomExtra
                + " averageDelay=" + config.comfortTaskAverageDelayTicks()
                + " jitter=" + jitter);
    }

    private void scheduleNextRainCoverAttempt() {
        nextRainCoverAttemptTick = animal.level().getGameTime() + 100 + animal.getRandom().nextInt(41);
        if (debugEnabled()) debug(() -> "scheduleNextRainCoverAttempt nextRainCoverAttemptTick=" + nextRainCoverAttemptTick
                + " currentTick=" + animal.tickCount);
    }

    private void debugCandidate(String phase, ComfortTask task, BlockPos candidate, int checked, boolean validStandingSpot, boolean matchesTask) {
        if (!debugEnabled()) {
            return;
        }

        if (debugEnabled()) debug(() -> "candidate phase=" + phase
                + " checked=" + checked
                + " task=" + task.taskName()
                + " pos=" + posString(candidate)
                + " validStandingSpot=" + validStandingSpot
                + " matchesTask=" + matchesTask
                + " standing={" + standingSpotDetails(candidate) + "}"
                + " taskCheck={" + taskCheckDetails(task, candidate) + "}");
    }

    private String taskCheckDetails(ComfortTask task, BlockPos pos) {
        if (pos != null && (!animal.level().isInWorldBounds(pos)
                || !animal.level().hasChunksAt(pos.offset(-2, -1, -2), pos.offset(2, 2, 2)))) {
            return "unloaded_or_out_of_world";
        }
        if (pos == null) {
            return "pos=null";
        }

        return switch (task) {
            case SHADE -> {
                boolean sky = canSeeSkyAt(pos);
                yield "shade skyAtPos=" + sky + " result=" + !sky + " aboveState=" + blockName(pos.above()) + " above2State=" + blockName(pos.above(2));
            }
            case SUNLIGHT, STARS -> {
                boolean sky = canSeeSkyAt(pos);
                yield task.taskName() + " skyAtPos=" + sky + " result=" + sky + " aboveState=" + blockName(pos.above()) + " above2State=" + blockName(pos.above(2));
            }
            case WATER -> "water adjacentWater=" + hasAdjacentWater(pos)
                    + " selfFluid=" + fluidDebug(pos)
                    + " belowFluid=" + fluidDebug(pos.below())
                    + " northFluid=" + fluidDebug(pos.north())
                    + " northBelowFluid=" + fluidDebug(pos.north().below())
                    + " southFluid=" + fluidDebug(pos.south())
                    + " southBelowFluid=" + fluidDebug(pos.south().below())
                    + " eastFluid=" + fluidDebug(pos.east())
                    + " eastBelowFluid=" + fluidDebug(pos.east().below())
                    + " westFluid=" + fluidDebug(pos.west())
                    + " westBelowFluid=" + fluidDebug(pos.west().below());
            case SPACE -> "space openSpace=" + hasOpenSpace(pos) + " detail=" + openSpaceDetails(pos);
            case COVER -> "cover coveredAtPos=" + AnimalWeatherComfort.isCoveredAt(animal.level(), pos)
                    + " rainingInRainBiome=" + AnimalWeatherComfort.isRainingInRainBiome(animal)
                    + " rainFallingAtPos=" + AnimalWeatherComfort.isRainFallingAt(animal.level(), pos)
                    + " dryStanding=" + isDryStandingSpot(pos)
                    + " underBlock=" + !canSeeSkyAt(pos)
                    + " fullyUnderCover=" + AnimalWeatherComfort.isFullyCovered(animal)
                    + " aboveState=" + blockName(pos.above())
                    + " above2State=" + blockName(pos.above(2));
            case LIGHT -> {
                int blockLight = animal.level().getBrightness(LightLayer.BLOCK, pos.above());
                yield "light blockLightAbove=" + blockLight + " result=" + (blockLight >= 10) + " aboveState=" + blockName(pos.above());
            }
            case NAP -> "nap below=" + blockName(pos.below()) + " softBlock=" + isNapBlock(pos.below());
            case FRIEND -> "friend nearbyFriendCount=" + nearbyFriendCount() + " result=" + hasNearbyFriend();
        };
    }

    private String standingSpotDetails(BlockPos pos) {
        if (pos != null && (!animal.level().isInWorldBounds(pos)
                || !animal.level().hasChunksAt(pos.offset(-2, -1, -2), pos.offset(2, 2, 2)))) {
            return "unloaded_or_out_of_world";
        }
        if (pos == null) {
            return "pos=null";
        }

        boolean inWorld = animal.level().isInWorldBounds(pos);
        boolean loaded = inWorld && animal.level().isLoaded(pos);
        boolean dry = loaded && isDryStandingSpot(pos);
        boolean passable = loaded && isPassableForAnimal(pos);
        boolean abovePassable = loaded && isPassableForAnimal(pos.above());
        boolean stable = loaded && animal.getNavigation().isStableDestination(pos);
        return "inWorld=" + inWorld
                + " loaded=" + loaded
                + " block=" + blockName(pos)
                + " above=" + blockName(pos.above())
                + " dryStanding=" + dry
                + " passable=" + passable
                + " abovePassable=" + abovePassable
                + " stableDestination=" + stable;
    }

    private String openSpaceDetails(BlockPos pos) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos floor = pos.offset(x, 0, z);

                if (!isPassableForAnimal(floor)) {
                    return "blockedFloor pos=" + posString(floor) + " block=" + blockName(floor);
                }

                if (!isPassableForAnimal(floor.above())) {
                    return "blockedAbove pos=" + posString(floor.above()) + " block=" + blockName(floor.above());
                }
            }
        }

        int mobCount = nearbySpaceMobCount(pos);
        int animalCount = nearbySpaceAnimalCount(pos);
        if (animalCount > 0) {
            return "nearbyAnimalCount=" + animalCount + " clearRadius=" + SPACE_CLEAR_RADIUS;
        }

        return mobCount == 0 ? "clear" : "nearbyMobCount=" + mobCount;
    }

    private int nearbySpaceAnimalCount(BlockPos pos) {
        AABB area = centeredAabb(pos).inflate(SPACE_CLEAR_RADIUS, 1.5D, SPACE_CLEAR_RADIUS);
        return animal.level().getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Animal.class),
                area,
                nearbyAnimal -> nearbyAnimal != animal && nearbyAnimal.isAlive()
        ).size();
    }

    private int nearbySpaceMobCount(BlockPos pos) {
        AABB area = centeredAabb(pos).inflate(SPACE_MOB_CLEAR_RADIUS, 1.0D, SPACE_MOB_CLEAR_RADIUS);
        return animal.level().getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Mob.class),
                area,
                mob -> mob != animal && mob.isAlive()
        ).size();
    }

    private int nearbyFriendCount() {
        AABB area = animal.getBoundingBox().inflate(2.25D, 1.0D, 2.25D);
        return animal.level().getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(Animal.class),
                area,
                friend -> friend != animal && friend.isAlive() && friend.getType() == animal.getType()
        ).size();
    }

    private String fluidDebug(BlockPos pos) {
        return animal.level().getFluidState(pos).typeHolder().is(FluidTags.WATER) ? "water" : "not_water";
    }

    private String blockName(BlockPos pos) {
        if (!animal.level().isInWorldBounds(pos) || !animal.level().isLoaded(pos)) {
            return "unloaded_or_out_of_world";
        }

        BlockState state = animal.level().getBlockState(pos);
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()) + "[air=" + state.isAir()
                + ",replaceable=" + state.canBeReplaced()
                + ",pathfindable=" + state.isPathfindable(PathComputationType.LAND)
                + ",emptyCollision=" + state.getCollisionShape(animal.level(), pos).isEmpty()
                + "]";
    }

    private String taskNameOrNull() {
        return activeTask == null ? "Null" : activeTask.taskName();
    }

    private boolean debugEnabled() {
        return Salts_animal_farm.CONFIG.enableDetailedDebugInformation()
                && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal);
    }

    private void debug(Supplier<String> messageSupplier) {
        if (!debugEnabled() || !FarmWorkScheduler.allowDiagnostic(animal)) {
            return;
        }

        Salts_animal_farm.LOGGER.info("[AnimalComfort] {} {}", animalDebugName(), messageSupplier.get());
    }

    private String animalDebugName() {
        return animal.getType().toShortString()
                + "#" + animal.getId()
                + " uuid=" + animal.getUUID()
                + " tick=" + animal.tickCount
                + " pos=" + posString(animal.blockPosition())
                + " weight=" + weightedAnimal.salts_animal_farm$getWeight()
                + " streak=" + weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak()
                + " success=" + weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks()
                + " fail=" + weightedAnimal.salts_animal_farm$getTotalFailedTasks();
    }

    private static String posString(BlockPos pos) {
        return pos == null ? "null" : "(" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + ")";
    }

    private static String vecString(Vec3 vec) {
        return vec == null
                ? "null"
                : "(" + String.format(java.util.Locale.ROOT, "%.2f", vec.x)
                + "," + String.format(java.util.Locale.ROOT, "%.2f", vec.y)
                + "," + String.format(java.util.Locale.ROOT, "%.2f", vec.z) + ")";
    }

    private double distanceToCenterSqr(BlockPos pos) {
        double dx = animal.getX() - (pos.getX() + 0.5D);
        double dy = animal.getY() - (pos.getY() + 0.5D);
        double dz = animal.getZ() - (pos.getZ() + 0.5D);
        return dx * dx + dy * dy + dz * dz;
    }

    private static double blockDistanceSqr(BlockPos first, BlockPos second) {
        double dx = first.getX() - second.getX();
        double dy = first.getY() - second.getY();
        double dz = first.getZ() - second.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static AABB centeredAabb(BlockPos pos) {
        double centerX = pos.getX() + 0.5D;
        double centerY = pos.getY() + 0.5D;
        double centerZ = pos.getZ() + 0.5D;
        return new AABB(centerX, centerY, centerZ, centerX, centerY, centerZ);
    }

    public enum ComfortTask {
        SHADE("shade"),
        SUNLIGHT("sunlight"),
        WATER("water"),
        SPACE("space"),
        FRIEND("friend"),
        COVER("cover"),
        LIGHT("light"),
        NAP("nap"),
        STARS("stars");

        private static final String[] NAMES = java.util.Arrays.stream(values()).map(ComfortTask::taskName).toArray(String[]::new);
        private final String taskName;

        ComfortTask(String taskName) {
            this.taskName = taskName;
        }

        public String taskName() {
            return taskName;
        }

        public static String[] taskNames() {
            return NAMES;
        }

        public static ComfortTask byName(String name) {
            for (ComfortTask task : values()) {
                if (task.taskName.equalsIgnoreCase(name)) {
                    return task;
                }
            }

            return null;
        }
    }

    private static final class SpaceSearchContext {
        private List<Mob> source;
        private final OccupancyIndex animals = new OccupancyIndex();
        private final OccupancyIndex mobs = new OccupancyIndex();
        private int next;
        private int animalCount;
        private double x, y, z;
        private Vec3 crowdCenter;
        private boolean ready;

        private static SpaceSearchContext create(Animal animal, int radius, int vertical) {
            SpaceSearchContext context = new SpaceSearchContext();
            double horizontal = radius + SPACE_MOB_CLEAR_RADIUS + 2.0D;
            context.source = animal.level().getEntities(EntityTypeTest.forClass(Mob.class),
                    animal.getBoundingBox().inflate(horizontal, vertical + 2.0D, horizontal),
                    mob -> mob != animal && mob.isAlive());
            return context;
        }

        private boolean prepare(FarmWorkScheduler budget) {
            for (int count = 0; !ready && count < 128; count++) {
                if (next == source.size()) {
                    crowdCenter = animalCount == 0 ? null : new Vec3(x / animalCount, y / animalCount, z / animalCount);
                    source = null;
                    ready = true;
                    break;
                }
                if (!budget.occupant()) return false;
                Mob mob = source.get(next++);
                mobs.add(mob.getBoundingBox());
                if (mob instanceof Animal) {
                    animals.add(mob.getBoundingBox());
                    animalCount++; x += mob.getX(); y += mob.getY(); z += mob.getZ();
                }
            }
            return ready;
        }

        private Vec3 crowdCenter() { return crowdCenter; }
        private SpaceProbe probe(AABB center) {
            return new SpaceProbe(animals.probe(center.inflate(SPACE_CLEAR_RADIUS, 1.5D, SPACE_CLEAR_RADIUS)),
                    mobs.probe(center.inflate(SPACE_MOB_CLEAR_RADIUS, 1.0D, SPACE_MOB_CLEAR_RADIUS)));
        }
    }

    private static final class SpaceProbe {
        private final OccupancyIndex.Probe animals;
        private final OccupancyIndex.Probe mobs;
        private boolean animalsClear;
        private SpaceProbe(OccupancyIndex.Probe animals, OccupancyIndex.Probe mobs) { this.animals = animals; this.mobs = mobs; }
        /** -1 waits, 0 is clear, 1 is occupied. */
        private int advance(FarmWorkScheduler budget) {
            if (!animalsClear) {
                int result = animals.advance(budget);
                if (result != 0) return result;
                animalsClear = true;
            }
            return mobs.advance(budget);
        }
    }

    private static final class OccupancyIndex {
        private final java.util.Map<Long, List<AABB>> cells = new java.util.HashMap<>();
        private final List<AABB> oversized = new ArrayList<>();

        private void add(AABB box) {
            int minX = cell(box.minX), maxX = cell(box.maxX), minZ = cell(box.minZ), maxZ = cell(box.maxZ);
            if ((long) (maxX - minX + 1) * (maxZ - minZ + 1) > 256) { oversized.add(box); return; }
            for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
                cells.computeIfAbsent(key(x,z), ignored -> new ArrayList<>()).add(box);
        }

        private Probe probe(AABB area) { return new Probe(area); }

        private final class Probe {
            private final AABB area;
            private final int minX, maxX, maxZ;
            private int x, z;
            private List<AABB> current = oversized;
            private int index;
            private Probe(AABB area) {
                this.area = area;
                minX = x = cell(area.minX); maxX = cell(area.maxX);
                z = cell(area.minZ); maxZ = cell(area.maxZ);
            }
            private int advance(FarmWorkScheduler budget) {
                while (true) {
                    while (current != null && index < current.size()) {
                        if (!budget.occupant()) return -1;
                        if (current.get(index++).intersects(area)) return 1;
                    }
                    if (z > maxZ) return 0;
                    if (!budget.occupant()) return -1;
                    current = cells.get(key(x,z)); index = 0;
                    if (++x > maxX) { x = minX; z++; }
                }
            }
        }
        private static int cell(double coordinate) { return (int) Math.floor(coordinate / 4.0D); }
        private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }
    }
}
