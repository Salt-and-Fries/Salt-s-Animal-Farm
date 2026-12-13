package org.betterLostItems.salts_animal_farm.entity;

import org.betterLostItems.salts_animal_farm.FarmParticles;
import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;
import org.betterLostItems.salts_animal_farm.debug.AnimalFarmDebugDataSender;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/** One owner and clock per logical server; queues rotate after every bounded slice. */
public final class FarmWorkScheduler {
    private static final Map<MinecraftServer, FarmWorkScheduler> SERVERS = new WeakHashMap<>();
    private final ArrayDeque<Work> normal = new ArrayDeque<>();
    private final ArrayDeque<Work> urgent = new ArrayDeque<>();
    private final ArrayDeque<SweatSpray> sprays = new ArrayDeque<>();
    private int tick = Integer.MIN_VALUE;
    private int paths;
    private int urgentPaths;
    private int candidates;
    private int occupancy;
    private int peakOccupancy;
    private long deadline;
    private boolean urgentFirst;
    private int peakCandidates;
    private int peakPaths;
    private int peakUrgentPaths;
    private long maxSliceNanos;
    private int logTick = Integer.MIN_VALUE;
    private int logs;

    public interface Work {
        /** True when complete or cancelled. False retains all progress for the next slice. */
        boolean advance(FarmWorkScheduler budget);
    }

    private FarmWorkScheduler() { }

    public static void submit(Animal animal, Work work, boolean urgent) {
        if (!(animal.level() instanceof ServerLevel level)) return;
        FarmWorkScheduler scheduler = SERVERS.computeIfAbsent(level.getServer(), ignored -> new FarmWorkScheduler());
        (urgent ? scheduler.urgent : scheduler.normal).addLast(work);
    }

    public boolean candidate() {
        if (candidates >= 4096 || System.nanoTime() >= deadline) return false;
        candidates++;
        return true;
    }

    public boolean occupant() {
        if (occupancy >= 8192 || System.nanoTime() >= deadline) return false;
        occupancy++;
        return true;
    }

    public boolean path(boolean emergency) {
        if (System.nanoTime() >= deadline) return false;
        int limit = Salts_animal_farm.CONFIG.comfortPathfindingBudgetPerTick();
        if (emergency) {
            if (urgentPaths >= Math.max(4, limit / 4)) return false;
            urgentPaths++;
        } else {
            if (paths >= limit) return false;
            paths++;
        }
        return true;
    }

    public static void onEndServerTick(MinecraftServer server) {
        FarmWorkScheduler scheduler = SERVERS.get(server);
        if (scheduler == null) return;
        if (scheduler.tick == server.getTickCount()) return;
        scheduler.tick = server.getTickCount();
        scheduler.paths = scheduler.urgentPaths = scheduler.candidates = scheduler.occupancy = 0;
        long started = System.nanoTime();
        scheduler.deadline = started + 3_000_000L;
        scheduler.urgentFirst = !scheduler.urgentFirst;
        // Reserve admission for urgent work, then alternate queues to prevent starvation.
        int urgentCount = scheduler.urgent.size();
        int normalCount = scheduler.normal.size();
        while (urgentCount > 0 || normalCount > 0) {
            if (System.nanoTime() >= scheduler.deadline || scheduler.candidates >= 4096) break;
            if (scheduler.urgentFirst) {
                if (urgentCount-- > 0) scheduler.runOne(scheduler.urgent);
                if (normalCount-- > 0) scheduler.runOne(scheduler.normal);
            } else {
                if (normalCount-- > 0) scheduler.runOne(scheduler.normal);
                if (urgentCount-- > 0) scheduler.runOne(scheduler.urgent);
            }
        }
        scheduler.peakOccupancy = Math.max(scheduler.peakOccupancy, scheduler.occupancy);
        scheduler.peakCandidates = Math.max(scheduler.peakCandidates, scheduler.candidates);
        scheduler.peakPaths = Math.max(scheduler.peakPaths, scheduler.paths);
        scheduler.peakUrgentPaths = Math.max(scheduler.peakUrgentPaths, scheduler.urgentPaths);
        scheduler.maxSliceNanos = Math.max(scheduler.maxSliceNanos, System.nanoTime() - started);
        scheduler.tickSprays();
    }

    // All sprays share the same interval, so their next emissions stay in FIFO order.
    private static final class SweatSpray {
        private static final int INTERVAL = 4;
        private static final int PAIRS = 5;
        private final WeakReference<Animal> owner;
        private int nextTick;
        private int remaining = PAIRS - 1;

        private SweatSpray(Animal animal, int now) {
            owner = new WeakReference<>(animal);
            nextTick = now + INTERVAL;
        }

        private static void emit(ServerLevel level, Animal animal) {
            level.sendParticles(FarmParticles.SAD, animal.getX(), animal.getY() + animal.getBbHeight() + 0.12,
                    animal.getZ(), 2, 0.0, 0.035, 0.0, 0.0);
        }
    }

    public static void startSweat(Animal animal) {
        if (!(animal.level() instanceof ServerLevel level)) return;
        MinecraftServer server = level.getServer();
        FarmWorkScheduler scheduler = SERVERS.computeIfAbsent(server, ignored -> new FarmWorkScheduler());
        SweatSpray.emit(level, animal);
        scheduler.sprays.addLast(new SweatSpray(animal, server.getTickCount()));
    }

    private void tickSprays() {
        while (!sprays.isEmpty() && tick - sprays.peekFirst().nextTick >= 0) {
            SweatSpray spray = sprays.removeFirst();
            Animal animal = spray.owner.get();
            if (animal == null || !animal.isAlive() || !(animal.level() instanceof ServerLevel level)
                    || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) continue;
            if (FarmFeedbackLimiter.allow(animal)) SweatSpray.emit(level, animal);
            if (--spray.remaining > 0) {
                spray.nextTick = tick + SweatSpray.INTERVAL;
                sprays.addLast(spray);
            }
        }
    }

    public static String statistics(MinecraftServer server) {
        FarmWorkScheduler scheduler = SERVERS.get(server);
        if (scheduler == null) return "Farm work: idle";
        return "Farm work: pending=" + (scheduler.normal.size() + scheduler.urgent.size())
                + " candidates=" + scheduler.candidates + " paths=" + scheduler.paths + " emergencyPaths=" + scheduler.urgentPaths
                + " peakCandidates=" + scheduler.peakCandidates + " peakOccupancy=" + scheduler.peakOccupancy + " peakPaths=" + scheduler.peakPaths
                + " peakEmergencyPaths=" + scheduler.peakUrgentPaths + " maxSliceMicros=" + scheduler.maxSliceNanos / 1000;
    }

    private void runOne(ArrayDeque<Work> queue) {
        Work work = queue.removeFirst();
        if (!work.advance(this)) queue.addLast(work);
    }

    public static Navigation requestMove(Animal animal, Vec3 destination, double speed, boolean emergency) {
        Navigation work = new Navigation(animal, destination, speed, emergency);
        submit(animal, work, emergency);
        return work;
    }

    public static final class Navigation implements Work {
        private final WeakReference<Animal> owner;
        private final WeakReference<net.minecraft.world.level.Level> level;
        private final Object configGeneration;
        private final Vec3 destination;
        private final double speed;
        private final boolean emergency;
        private boolean complete;

        private Navigation(Animal animal, Vec3 destination, double speed, boolean emergency) {
            owner = new WeakReference<>(animal);
            level = new WeakReference<>(animal.level());
            configGeneration = Salts_animal_farm.CONFIG;
            this.destination = destination;
            this.speed = speed;
            this.emergency = emergency;
        }

        public void cancel() { complete = true; }
        public boolean pending() { return !complete; }

        @Override
        public boolean advance(FarmWorkScheduler budget) {
            Animal animal = owner.get();
            if (complete || animal == null || animal.level() != level.get() || configGeneration != Salts_animal_farm.CONFIG || !animal.isAlive() || animal.isRemoved()
                    || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) return complete = true;
            if (!budget.path(emergency)) return false;
            Path path = animal.getNavigation().createPath(net.minecraft.core.BlockPos.containing(destination), 0);
            if (path != null) animal.getNavigation().moveTo(path, speed);
            return complete = true;
        }
    }

    public static boolean allowDiagnostic(Animal animal) {
        if (!(animal.level() instanceof ServerLevel level)) return false;
        FarmWorkScheduler scheduler = SERVERS.computeIfAbsent(level.getServer(), ignored -> new FarmWorkScheduler());
        int tick = level.getServer().getTickCount();
        if (scheduler.logTick != tick) { scheduler.logTick = tick; scheduler.logs = 0; }
        return scheduler.logs++ < 64;
    }

    public static void onServerStopped(MinecraftServer server) {
        SERVERS.remove(server);
        FarmFeedbackLimiter.clear();
        AnimalWeatherComfort.clearCaches();
        FarmAnimalThreatCache.clear();
        FarmAnimalStateSender.clear();
        AnimalFarmDebugDataSender.clear();
        FarmAnimalComfortResultCache.clear();
        ConfigPersistence.flush();
    }
}
