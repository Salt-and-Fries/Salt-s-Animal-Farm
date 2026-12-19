package org.betterLostItems.salts_animal_farm.entity;

import org.betterLostItems.salts_animal_farm.FarmParticles;
import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;
import org.betterLostItems.salts_animal_farm.debug.AnimalFarmDebugDataSender;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** One owner and clock per logical server; queues rotate after every bounded slice. */
public final class FarmWorkScheduler {
    private static final Map<MinecraftServer, FarmWorkScheduler> SERVERS = new WeakHashMap<>();
    private final ArrayDeque<Work> normal = new ArrayDeque<>();
    private final ArrayDeque<Work> urgent = new ArrayDeque<>();
    private final ArrayDeque<SweatSpray> sprays = new ArrayDeque<>();
    private static final int MAX_CANDIDATES = 4096;
    private final SearchCounts searches = new SearchCounts();
    private final Map<SearchOrigin, SearchCounts> searchesByChunk = new HashMap<>();
    private int peakSearches;
    private int peakCoverSearches;
    private int peakChunkSearches;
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

    private record SearchOrigin(ResourceKey<Level> dimension, int x, int z) {
        static SearchOrigin of(Animal animal) {
            return new SearchOrigin(animal.level().dimension(), animal.getBlockX() >> 4, animal.getBlockZ() >> 4);
        }
    }

    private static final class SearchCounts {
        int active;
        int cover;

        boolean allows(boolean rain, int ordinaryLimit, int reserve) {
            if (active >= ordinaryLimit + reserve) return false;
            // Cover can borrow half the ordinary slots. The other half stays available in a storm.
            return rain ? cover < reserve + ordinaryLimit / 2 : active - cover < ordinaryLimit;
        }

        void adjust(boolean rain, int delta) {
            active += delta;
            if (rain) cover += delta;
        }
    }

    /** Server-thread preflight before allocating a search. Only submitSearch takes a slot. */
    public static boolean canSearch(Animal animal, boolean cover) {
        if (!(animal.level() instanceof ServerLevel level)) return false;
        FarmWorkScheduler scheduler = SERVERS.get(level.getServer());
        return scheduler == null || scheduler.canSearch(SearchOrigin.of(animal), cover);
    }

    private boolean canSearch(SearchOrigin origin, boolean cover) {
        var config = Salts_animal_farm.CONFIG;
        int reserve = config.comfortRainSearchReserve();
        if (!searches.allows(cover, config.comfortSearchesPerServer(), reserve)) return false;
        SearchCounts chunk = searchesByChunk.get(origin);
        int limit = config.comfortSearchesPerChunk();
        int chunkReserve = Math.min(reserve, Math.max(1, limit / 2));
        return chunk == null || chunk.allows(cover, limit, chunkReserve);
    }

    /** Check and enqueue together on the owning server thread. Escape navigation bypasses these limits. */
    public static boolean submitSearch(Animal animal, Work work, boolean cover) {
        if (!(animal.level() instanceof ServerLevel level)) return false;
        FarmWorkScheduler scheduler = SERVERS.computeIfAbsent(level.getServer(), ignored -> new FarmWorkScheduler());
        return scheduler.submitSearch(SearchOrigin.of(animal), work, cover);
    }

    private boolean submitSearch(SearchOrigin origin, Work work, boolean cover) {
        if (!canSearch(origin, cover)) return false;
        SearchCounts chunk = searchesByChunk.computeIfAbsent(origin, ignored -> new SearchCounts());
        (cover ? urgent : normal).addLast(new SearchWork(origin, work, cover));
        searches.adjust(cover, 1);
        chunk.adjust(cover, 1);
        peakSearches = Math.max(peakSearches, searches.active);
        peakCoverSearches = Math.max(peakCoverSearches, searches.cover);
        peakChunkSearches = Math.max(peakChunkSearches, chunk.active);
        return true;
    }

    private record SearchWork(SearchOrigin origin, Work work, boolean cover) implements Work {
        @Override
        public boolean advance(FarmWorkScheduler budget) {
            // Only a yielded search is requeued. Completion, cancellation and exceptions release its original slot.
            boolean complete = true;
            try {
                complete = work.advance(budget);
                return complete;
            } finally {
                if (complete) {
                    budget.searches.adjust(cover, -1);
                    SearchCounts chunk = budget.searchesByChunk.get(origin);
                    chunk.adjust(cover, -1);
                    if (chunk.active == 0) budget.searchesByChunk.remove(origin);
                }
            }
        }
    }

    /** Use spare capacity when only a few pens have work. Admission still checks every probe. */
    public int searchSliceSize() {
        return net.minecraft.util.Mth.clamp(MAX_CANDIDATES / Math.max(1, searches.active), 64, 256);
    }

    public boolean candidate() {
        if (candidates >= MAX_CANDIDATES || System.nanoTime() >= deadline) return false;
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
            if (System.nanoTime() >= scheduler.deadline || scheduler.candidates >= MAX_CANDIDATES) break;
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

        private static void emit(ServerLevel level, Animal animal, double forward) {
            float yaw = animal.getYHeadRot() * Mth.DEG_TO_RAD;
            level.sendParticles(FarmParticles.SAD,
                    animal.getX() - Mth.sin(yaw) * forward, animal.getY() + animal.getBbHeight() + 0.12,
                    animal.getZ() + Mth.cos(yaw) * forward, 2, 0.0, 0.035, 0.0, 0.0);
        }
    }

    // Escape goals tick less often than the server. Emit one pair at a time so stopping
    // the goal ends the spray immediately, without queuing overlapping comfort bursts.
    public static long tickFearSweat(Animal animal, long nextTick) {
        long now = animal.level().getGameTime();
        if (now < nextTick) return nextTick;
        if (animal.level() instanceof ServerLevel level && FarmFeedbackLimiter.allow(animal)) {
            SweatSpray.emit(level, animal, animal.getBbWidth() * 0.65);
        }
        return now + SweatSpray.INTERVAL;
    }

    public static void startSweat(Animal animal) {
        if (!(animal.level() instanceof ServerLevel level)) return;
        MinecraftServer server = level.getServer();
        FarmWorkScheduler scheduler = SERVERS.computeIfAbsent(server, ignored -> new FarmWorkScheduler());
        SweatSpray.emit(level, animal, 0.0);
        scheduler.sprays.addLast(new SweatSpray(animal, server.getTickCount()));
    }

    private void tickSprays() {
        while (!sprays.isEmpty() && tick - sprays.peekFirst().nextTick >= 0) {
            SweatSpray spray = sprays.removeFirst();
            Animal animal = spray.owner.get();
            if (animal == null || !animal.isAlive() || !(animal.level() instanceof ServerLevel level)
                    || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) continue;
            if (FarmFeedbackLimiter.allow(animal)) SweatSpray.emit(level, animal, 0.0);
            if (--spray.remaining > 0) {
                spray.nextTick = tick + SweatSpray.INTERVAL;
                sprays.addLast(spray);
            }
        }
    }

    public static String statistics(MinecraftServer server) {
        FarmWorkScheduler scheduler = SERVERS.get(server);
        if (scheduler == null) return "Farm work: idle";
        int busiest = 0;
        for (SearchCounts chunk : scheduler.searchesByChunk.values()) busiest = Math.max(busiest, chunk.active);
        return "Farm work: pending=" + (scheduler.normal.size() + scheduler.urgent.size())
                + " candidates=" + scheduler.candidates + " paths=" + scheduler.paths + " emergencyPaths=" + scheduler.urgentPaths
                + " peakCandidates=" + scheduler.peakCandidates + " peakOccupancy=" + scheduler.peakOccupancy + " peakPaths=" + scheduler.peakPaths
                + " peakEmergencyPaths=" + scheduler.peakUrgentPaths + " maxSliceMicros=" + scheduler.maxSliceNanos / 1000
                + " searches=" + scheduler.searches.active + " coverSearches=" + scheduler.searches.cover + " chunkSearches=" + busiest
                + " peakSearches=" + scheduler.peakSearches + " peakCoverSearches=" + scheduler.peakCoverSearches
                + " peakChunkSearches=" + scheduler.peakChunkSearches;
    }

    private void runOne(ArrayDeque<Work> queue) {
        Work work = queue.removeFirst();
        if (!work.advance(this)) queue.addLast(work);
    }

    public static Navigation requestEscape(Animal animal, Vec3 destination, double speed) {
        Navigation work = new Navigation(animal, destination, speed);
        submit(animal, work, true);
        return work;
    }

    public static final class Navigation implements Work {
        private final WeakReference<Animal> owner;
        private final WeakReference<net.minecraft.world.level.Level> level;
        private final Object configGeneration;
        private final Vec3 destination;
        private final double speed;
        private boolean complete;

        private Navigation(Animal animal, Vec3 destination, double speed) {
            owner = new WeakReference<>(animal);
            level = new WeakReference<>(animal.level());
            configGeneration = Salts_animal_farm.CONFIG;
            this.destination = destination;
            this.speed = speed;
        }

        public void cancel() { complete = true; }
        public boolean pending() { return !complete; }

        @Override
        public boolean advance(FarmWorkScheduler budget) {
            Animal animal = owner.get();
            if (complete || animal == null || animal.level() != level.get() || configGeneration != Salts_animal_farm.CONFIG || !animal.isAlive() || animal.isRemoved()
                    || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) return complete = true;
            if (!budget.path(true)) return false;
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
        FarmComfortMemory.clear();
        ConfigPersistence.flush();
    }
}
