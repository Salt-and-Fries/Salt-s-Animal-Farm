package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort.Rain;
import org.betterLostItems.salts_animal_farm.entity.FarmComfortMemory;
import org.betterLostItems.salts_animal_farm.entity.ShelterPlaces;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import java.util.EnumSet;
import java.util.List;

/** Owns one comfort attempt from the initial local check to a single outcome. */
public final class AnimalComfortGoal extends Goal {
    private static final int MAX_WALKS = 2;
    private static final int MAX_RETARGETS = 2;
    private static final int RECHECK_TICKS = 10;
    private static final List<ComfortTask> DAY = List.of(ComfortTask.SHADE, ComfortTask.SUNLIGHT,
            ComfortTask.WATER, ComfortTask.FRIEND, ComfortTask.SPACE);
    private static final List<ComfortTask> NIGHT = List.of(ComfortTask.LIGHT, ComfortTask.NAP,
            ComfortTask.STARS, ComfortTask.WATER, ComfortTask.FRIEND, ComfortTask.SPACE);

    private static final List<ComfortTask> RAIN = List.of(ComfortTask.NAP, ComfortTask.WATER, ComfortTask.FRIEND);

    private final Animal animal;
    private final WeightedFarmAnimal weighted;
    private long nextAttempt;
    private long nextCover;
    private ShelterRetry shelterRetry;
    private ComfortTask waitingTask;
    private Continuation continuation;

    // A busy chunk can delay the next leg. Keep the attempt's progress, never a stale path.
    private record Continuation(int walks, int retargets, BlockPos scanned, boolean explore) { }

    private ComfortTask task;
    private SaltsAnimalFarmConfig config;
    private Level level;
    private long deadline;
    private long reachDeadline;
    private long nextCheck;
    private int walks;
    private int retargets;

    // Only one job may be pending. Navigation consumes its validated path directly.
    private ComfortSearch search;
    private ComfortWander wander;
    private BlockPos previousOrigin;
    private boolean exhaustedArea;
    private BlockPos target;
    private Animal friend;
    private boolean exploring;

    public AnimalComfortGoal(Animal animal) {
        this.animal = animal;
        this.weighted = (WeightedFarmAnimal) animal;
        setFlags(EnumSet.of(Flag.MOVE));
        scheduleNextAttempt(animal.level().getGameTime(), Salts_animal_farm.CONFIG);
    }

    @Override
    public boolean canUse() {
        if (!SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) || weighted.salts_animal_farm$isFrantic()
                || animal.hurtTime > 0) return false;
        long now = animal.level().getGameTime();
        Rain rain = AnimalWeatherComfort.state(animal);
        boolean cover = rain == Rain.EXPOSED;
        if (rain != Rain.INACTIVE && waitingTask != null && !RAIN.contains(waitingTask)) {
            waitingTask = null;
            continuation = null;
        }
        if (cover && shelterRetry == null) shelterRetry = new ShelterRetry();
        boolean coverReady = shelterRetry != null && shelterRetry.ready(animal, cover, now);
        if (!cover) nextCover = 0;
        boolean forced = weighted.salts_animal_farm$hasForcedComfortTask();
        if (cover && (!coverReady || now < nextCover)) return false;
        if (!cover && !forced && now < nextAttempt) return false;
        if (ComfortChecks.danger(animal)) {
            nextAttempt = nextCover = now + 20;
            return false;
        }

        ComfortTask requested;
        if (cover) {
            requested = ComfortTask.COVER;
        } else if (forced) {
            String name = weighted.salts_animal_farm$consumeForcedComfortTask();
            waitingTask = null;
            continuation = null;
            requested = name == null || name.isBlank() ? pickTask(rain) : ComfortTask.byName(name);
            if (requested == null || (rain == Rain.SHELTERED && requested != ComfortTask.COVER
                    && !RAIN.contains(requested))) return false;
        } else {
            requested = waitingTask != null ? waitingTask : pickTask(rain);
        }

        // Do not take MOVE or start a deadline while waiting. Already-satisfied
        // tasks need no search slot, even if this chunk is busy.
        if (!FarmWorkScheduler.canSearch(animal, requested == ComfortTask.COVER)
                && !ComfortChecks.satisfied(animal, requested)) {
            retryLater(requested, now);
            return false;
        }

        task = requested;
        if (task != ComfortTask.COVER) {
            waitingTask = null;
            scheduleNextAttempt(now, Salts_animal_farm.CONFIG);
        }
        return true;
    }

    private void retryLater(ComfortTask requested, long now) {
        long retry = now + 20 + animal.getRandom().nextInt(41);
        if (requested == ComfortTask.COVER) {
            nextCover = retry;
        } else {
            waitingTask = requested;
            nextAttempt = retry;
        }
    }

    private ComfortTask pickTask(Rain rain) {
        long time = Math.floorMod(animal.level().getOverworldClockTime(), 24_000L);
        List<ComfortTask> choices = rain == Rain.SHELTERED ? RAIN : time < 12_000L ? DAY : NIGHT;
        return choices.get(animal.getRandom().nextInt(choices.size()));
    }

    private void scheduleNextAttempt(long now, SaltsAnimalFarmConfig settings) {
        int jitter = settings.comfortTaskDelayJitterTicks();
        int minimum = Math.max(20, settings.comfortTaskAverageDelayTicks() - jitter);
        nextAttempt = now + minimum + (jitter == 0 ? 0 : animal.getRandom().nextInt(jitter * 2 + 1));
    }

    @Override
    public void start() {
        level = animal.level();
        config = Salts_animal_farm.CONFIG;
        deadline = level.getGameTime() + config.comfortMaxTaskTicks();
        walks = retargets = 0;
        weighted.salts_animal_farm$setCurrentComfortTask(task.taskName());
        animal.getNavigation().stop();
        debug("starting");
        Continuation saved = task == ComfortTask.COVER ? null : continuation;
        if (task != ComfortTask.COVER) continuation = null;
        if (completeHere()) return;
        if (saved == null) {
            search(null, true);
        } else {
            walks = saved.walks();
            retargets = saved.retargets();
            if (saved.explore() && animal.blockPosition().distSqr(saved.scanned()) < 4) {
                explore(saved.scanned(), true);
            } else {
                search(saved.scanned(), false);
            }
        }
    }

    // The goal owns danger checks, including while a search is queued. A scheduler
    // job only finds a path and never moves the animal or awards a result.
    @Override
    public boolean canContinueToUse() {
        if (task == null || level != animal.level() || config != Salts_animal_farm.CONFIG
                || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) return false;
        if (task != ComfortTask.COVER && (weighted.salts_animal_farm$hasForcedComfortTask()
                || !weatherAllowsTask())) return false;
        return !ComfortChecks.danger(animal);
    }

    // Rain can start mid-search or mid-walk. Interrupt neutrally, before evaluating any failure.
    private boolean weatherAllowsTask() {
        return switch (AnimalWeatherComfort.state(animal)) {
            case INACTIVE -> true;
            case EXPOSED -> false;
            case SHELTERED -> RAIN.contains(task);
        };
    }

    @Override
    public boolean isInterruptable() {
        return task == null || ComfortChecks.danger(animal);
    }

    @Override
    public void stop() {
        if (task != null) debug("interrupted");
        reset();
    }

    private void releasePlace() {
        if (task == ComfortTask.COVER && target != null) ShelterPlaces.release(animal, level, target);
    }

    private void reset() {
        releasePlace();
        if (search != null) search.cancel();
        if (wander != null) wander.cancel();
        search = null;
        wander = null;
        task = null;
        config = null;
        level = null;
        target = previousOrigin = null;
        friend = null;
        exploring = false;
        animal.getNavigation().stop();
        weighted.salts_animal_farm$setCurrentComfortTask("");
    }

    @Override
    public void tick() {
        if (task == null) return;
        long now = level.getGameTime();
        // Vanilla doesn't run this goal every tick. Deadlines use the server clock.
        if (now >= deadline) {
            if (completeHere()) return;
            if (search != null || wander != null) {
                // A busy scheduler must never cost the animal a point.
                defer();
            } else {
                fail("timed out");
            }
            return;
        }
        if (search != null) {
            if (search.done()) consumeSearch();
            else if (task == ComfortTask.COVER) completeHere();
        } else if (wander != null) {
            if (wander.done()) consumeWander();
        } else if (!completeHere()) {
            followRoute(now);
        }
    }

    private void search(BlockPos exhaustedOrigin, boolean useMemory) {
        animal.getNavigation().stop();
        target = null;
        friend = null;
        exploring = false;
        search = new ComfortSearch(animal, task, config.comfortSearchRadius(), useMemory, exhaustedOrigin);
        if (!FarmWorkScheduler.submitSearch(animal, search, task == ComfortTask.COVER)) {
            if (task != ComfortTask.COVER) continuation = new Continuation(walks, retargets, exhaustedOrigin, false);
            defer();
        }
    }

    private void consumeSearch() {
        ComfortSearch completed = search;
        if (completeHere()) return;
        if (!completed.valid()) {
            defer();
            return;
        }
        search = null;
        if (completed.result() == null) {
            if (task == ComfortTask.COVER || walks >= MAX_WALKS) {
                fail("no reachable target");
                return;
            }
            explore(completed.origin(), completed.exhaustedArea());
            return;
        }

        target = completed.result();
        friend = completed.friend();
        if (!validDestination() || !startRoute(completed.path())) retarget();
    }

    private void explore(BlockPos origin, boolean exhausted) {
        wander = new ComfortWander(animal, previousOrigin, config.comfortSearchRadius(), walks + 1);
        if (!FarmWorkScheduler.submitSearch(animal, wander, false)) {
            continuation = new Continuation(walks, retargets, exhausted ? origin : null, exhausted);
            defer();
            return;
        }
        debug("exploring");
        walks++;
        previousOrigin = origin;
        exhaustedArea = exhausted;
    }

    private void consumeWander() {
        ComfortWander completed = wander;
        wander = null;
        if (completeHere()) return;
        if (completed.cancelled() || completed.origin().distSqr(animal.blockPosition()) > 16.0D) {
            defer();
            return;
        }
        target = completed.result();
        if (target == null || !ComfortChecks.standable(animal, target) || !startRoute(completed.path())) {
            fail("no reachable area to explore");
            return;
        }
        exploring = true;
    }

    private boolean startRoute(Path path) {
        if (path == null || !path.canReach()) return false;
        if (!animal.getNavigation().moveTo(path, config.comfortMoveSpeed())
                && (task != ComfortTask.COVER || !nearShelterCenter())) return false;
        long now = level.getGameTime();
        // A cow covers about 18 blocks in the default ten seconds. Give long routes
        // proportionally more time, without extending the whole attempt.
        int timeout = config.comfortTaskReachTimeoutTicks();
        reachDeadline = now + (long) timeout * Math.max(16, path.getNodeCount() - 1) / 16;
        nextCheck = now + checkInterval();
        debug("walking");
        return true;
    }

    private int checkInterval() {
        return task == ComfortTask.SPACE ? config.comfortSpaceRetargetIntervalTicks() : RECHECK_TICKS;
    }

    private boolean nearShelterCenter() {
        double offset = AnimalWeatherComfort.nodeOffset(animal);
        double dx = target.getX() + offset - animal.getX(), dz = target.getZ() + offset - animal.getZ();
        return Math.abs(animal.getY() - target.getY()) < 0.6 && dx * dx + dz * dz <= 0.81;
    }

    private void followRoute(long now) {
        // Vanilla declares arrival up to half a block early. Finish the last fraction
        // by walking to the center, especially for a 0.9-wide animal under a 1x1 roof.
        if (task == ComfortTask.COVER && animal.getNavigation().isDone() && now < reachDeadline
                && nearShelterCenter()) {
            if (now >= nextCheck) {
                if (!validDestination()) {
                    retarget();
                    return;
                }
                nextCheck = now + RECHECK_TICKS;
            }
            double offset = AnimalWeatherComfort.nodeOffset(animal);
            animal.getMoveControl().setWantedPosition(target.getX() + offset, target.getY(), target.getZ() + offset,
                    Math.min(0.35D, config.comfortMoveSpeed()));
            return;
        }
        boolean stopped = animal.getNavigation().isDone() || now >= reachDeadline;
        if (exploring) {
            if (!stopped && !animal.blockPosition().equals(target)) return;
            if (previousOrigin.distSqr(animal.blockPosition()) < 4) {
                fail("could not reach a new area");
            } else {
                search(exhaustedArea ? previousOrigin : null, false);
            }
            return;
        }
        if (stopped || now >= nextCheck) {
            nextCheck = now + checkInterval();
            if (!validDestination() || stopped) retarget();
        }
    }

    private boolean validDestination() {
        if (!ComfortChecks.standable(animal, target)) return false;
        if (task == ComfortTask.COVER && !ShelterPlaces.available(animal, target)) return false;
        if (task == ComfortTask.FRIEND) return ComfortFriends.stillNear(animal, friend, target);
        if (ComfortChecks.matches(animal, task, target)) return true;
        // A resource can disappear after we have already started walking.
        FarmComfortMemory.forget(animal, task, target);
        return false;
    }

    private void retarget() {
        releasePlace();
        // A full shelter is temporary. Do not blacklist it for the normal memory cooldown.
        if (task != ComfortTask.COVER) FarmComfortMemory.suppress(animal, task, target);
        if (retargets++ >= MAX_RETARGETS) {
            fail("destination unreachable");
            return;
        }
        debug("finding another destination");
        search(null, false);
    }

    /** Only the animal's own position can satisfy a task, including during a walk. */
    private boolean completeHere() {
        if (!ComfortChecks.satisfied(animal, task)) return false;
        debug("satisfied");
        // Rain ending is neutral. It cannot teach exposed sky as a shelter.
        if (task != ComfortTask.COVER || AnimalWeatherComfort.isRainingInRainBiome(animal)) {
            BlockPos spot = task == ComfortTask.WATER ? ComfortChecks.waterAccess(animal) : animal.blockPosition();
            FarmComfortMemory.remember(animal, task, spot);
        }
        if (task == ComfortTask.COVER) {
            if (shelterRetry != null) shelterRetry.clear();
            weighted.salts_animal_farm$setLastComfortTask(task.taskName());
            weighted.salts_animal_farm$setLastComfortTaskResult("Covered");
        } else {
            weighted.salts_animal_farm$recordComfortSuccess();
        }
        ComfortFeedback.success(animal);
        reset();
        return true;
    }

    private void defer() {
        debug("deferred");
        retryLater(task, level.getGameTime());
        reset();
    }

    private void fail(String reason) {
        debug(reason);
        if (task == ComfortTask.COVER) {
            if (shelterRetry != null) shelterRetry.failed(animal, level.getGameTime());
        } else {
            weighted.salts_animal_farm$recordComfortFailure();
            weighted.salts_animal_farm$setLastComfortTaskResult("Failed: " + reason);
            ComfortFeedback.failure(animal);
        }
        reset();
    }

    private void debug(String action) {
        if (config == Salts_animal_farm.CONFIG && config.enableDetailedDebugInformation()
                && FarmWorkScheduler.allowDiagnostic(animal)) {
            Salts_animal_farm.LOGGER.info("[AnimalComfort] {}#{} task={} {} pos={} target={} walks={} retargets={}",
                    animal.getType().toShortString(), animal.getId(), task.taskName(), action,
                    animal.blockPosition(), target, walks, retargets);
        }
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
}
