package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal.ComfortTask;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Successful destinations are hints. Each animal checks the destination and finds its own path. */
public final class FarmComfortMemory {
    private static final int DAY = 24_000;
    private static final int RETRY_TICKS = 1_200;
    private static final int MAX_CELLS = 1_024;
    private static final int HINTS_PER_CELL = 4;
    private static final int CELL_SIZE = 64;
    private static final String MEMORY = "ComfortMemory";
    private static final List<ComfortTask> SLOTS = List.of(ComfortTask.WATER, ComfortTask.SHADE,
            ComfortTask.SUNLIGHT, ComfortTask.COVER, ComfortTask.LIGHT, ComfortTask.NAP);

    private record Visit(BlockPos pos, long tick) {
        boolean fresh(long now, int lifetime) {
            return tick >= 0 && tick <= now && now - tick < lifetime;
        }
    }

    private record Cell(EntityType<?> species, ComfortTask task, int x, int z) {
        static Cell at(Animal animal, ComfortTask task, BlockPos pos) {
            return new Cell(animal.getType(), task, cell(pos.getX()), cell(pos.getZ()));
        }
    }

    // Server-thread only. No animal or level references are retained by the index values.
    private static final Map<ServerLevel, LinkedHashMap<Cell, List<Visit>>> SHARED = new WeakHashMap<>();
    private static Object configGeneration;

    private final ResourceKey<Level> dimension;
    private final EnumMap<ComfortTask, Visit> personal = new EnumMap<>(ComfortTask.class);
    private EnumMap<ComfortTask, List<Visit>> cooldowns;

    public FarmComfortMemory(Level level) {
        dimension = level.dimension();
    }

    public boolean belongsTo(Level level) {
        return dimension.equals(level.dimension());
    }

    private static FarmComfortMemory memory(Animal animal, boolean create) {
        return ((WeightedFarmAnimal) animal).salts_animal_farm$comfortMemory(create);
    }

    private static int cell(int coordinate) {
        return Math.floorDiv(coordinate, CELL_SIZE);
    }

    private static ComfortTask slot(ComfortTask task) {
        return task == ComfortTask.STARS ? ComfortTask.SUNLIGHT : task;
    }

    private static int radius() {
        var config = Salts_animal_farm.CONFIG;
        if (config != configGeneration) {
            SHARED.clear();
            configGeneration = config;
        }
        return config.comfortMemoryRadius();
    }

    public static void clear() {
        SHARED.clear();
        configGeneration = null;
    }

    public static void remember(Animal animal, ComfortTask task, BlockPos pos) {
        task = slot(task);
        int radius = radius();
        if (radius <= 0 || pos == null || !SLOTS.contains(task) || !(animal.level() instanceof ServerLevel level)
                || !level.isInWorldBounds(pos) || animal.blockPosition().distSqr(pos) > radius * radius
                || !level.isLoaded(pos)) return;

        FarmComfortMemory memory = memory(animal, true);
        Visit visit = new Visit(pos.immutable(), level.getGameTime());
        memory.personal.put(task, visit);
        if (memory.cooldowns != null) {
            List<Visit> blocked = memory.cooldowns.get(task);
            if (blocked != null) blocked.removeIf(v -> v.pos.equals(pos));
        }

        var index = SHARED.computeIfAbsent(level, ignored -> new LinkedHashMap<>(16, 0.75f, true));
        var visits = index.computeIfAbsent(Cell.at(animal, task, pos), ignored -> new ArrayList<>(HINTS_PER_CELL));
        visits.removeIf(v -> v.pos.equals(pos));
        if (visits.size() == HINTS_PER_CELL) visits.remove(0);
        visits.add(visit);
        if (index.size() > MAX_CELLS) index.remove(index.keySet().iterator().next());
    }

    /** Personal first, followed by the two nearest distinct discoveries from the same species. */
    public static List<BlockPos> candidates(Animal animal, ComfortTask task, List<BlockPos> blocked) {
        task = slot(task);
        int radius = radius();
        if (radius <= 0 || !SLOTS.contains(task) || !(animal.level() instanceof ServerLevel level)) return List.of();

        long now = level.getGameTime();
        BlockPos origin = animal.blockPosition();
        FarmComfortMemory memory = memory(animal, false);
        Visit own = memory == null ? null : memory.personal.get(task);
        List<BlockPos> result = new ArrayList<>(3);
        if (own != null) {
            if (!own.fresh(now, 7 * DAY)) memory.personal.remove(task);
            else if (available(level, origin, own.pos, radius, blocked)) result.add(own.pos);
        }

        var index = SHARED.get(level);
        if (index == null) return List.copyOf(result);
        int personalCount = result.size();
        // The maximum memory radius spans at most 3 x 3 cells, independent of herd size.
        for (int x = cell(origin.getX() - radius); x <= cell(origin.getX() + radius); x++) {
            for (int z = cell(origin.getZ() - radius); z <= cell(origin.getZ() + radius); z++) {
                var visits = index.get(new Cell(animal.getType(), task, x, z));
                if (visits == null) continue;
                for (Visit visit : visits) {
                    BlockPos pos = visit.pos;
                    if (!visit.fresh(now, DAY) || result.contains(pos) || !available(level, origin, pos, radius, blocked)) continue;
                    int i = personalCount;
                    while (i < result.size() && origin.distSqr(result.get(i)) <= origin.distSqr(pos)) i++;
                    if (i >= personalCount + 2) continue;
                    if (result.size() == personalCount + 2) result.remove(result.size() - 1);
                    result.add(i, pos);
                }
            }
        }
        return List.copyOf(result);
    }

    private static boolean available(ServerLevel level, BlockPos origin, BlockPos pos, int radius, List<BlockPos> blocked) {
        return origin.distSqr(pos) <= radius * radius && !blocked.contains(pos)
                && level.isInWorldBounds(pos) && level.isLoaded(pos);
    }

    /** Use for a destination that no longer satisfies the task, e.g. a removed water source. */
    public static void forget(Animal animal, ComfortTask task, BlockPos pos) {
        task = slot(task);
        if (!SLOTS.contains(task)) return;
        FarmComfortMemory memory = memory(animal, false);
        if (memory != null) {
            Visit own = memory.personal.get(task);
            if (own != null && own.pos.equals(pos)) memory.personal.remove(task);
        }
        var index = SHARED.get(animal.level());
        if (index == null) return;
        var visits = index.get(Cell.at(animal, task, pos));
        if (visits != null) visits.removeIf(v -> v.pos.equals(pos));
    }

    /** A blocked route is specific to this animal. Cooldowns also apply to local search. */
    public static void suppress(Animal animal, ComfortTask task, BlockPos pos) {
        if (pos == null || !(animal.level() instanceof ServerLevel level)) return;
        FarmComfortMemory memory = memory(animal, true);
        if (memory.cooldowns == null) memory.cooldowns = new EnumMap<>(ComfortTask.class);
        var visits = memory.cooldowns.computeIfAbsent(slot(task), ignored -> new ArrayList<>(3));
        visits.removeIf(v -> v.pos.equals(pos));
        if (visits.size() == 3) visits.remove(0);
        visits.add(new Visit(pos.immutable(), level.getGameTime()));
    }

    public static List<BlockPos> suppressed(Animal animal, ComfortTask task) {
        FarmComfortMemory memory = memory(animal, false);
        if (memory == null || memory.cooldowns == null) return List.of();
        var visits = memory.cooldowns.get(slot(task));
        if (visits == null) return List.of();
        long now = animal.level().getGameTime();
        visits.removeIf(v -> !v.fresh(now, RETRY_TICKS));
        return visits.stream().map(Visit::pos).toList();
    }

    public void save(CompoundTag data, Level level) {
        if (personal.isEmpty() || !belongsTo(level)) return;
        long now = level.getGameTime();
        CompoundTag output = null;
        for (var entry : personal.entrySet()) {
            Visit visit = entry.getValue();
            if (!visit.fresh(now, 7 * DAY)) continue;
            if (output == null) {
                output = new CompoundTag();
                data.put(MEMORY, output);
                output.putString("Dimension", dimension.location().toString());
            }
            String key = entry.getKey().taskName();
            output.putLong(key, visit.pos.asLong());
            output.putLong(key + "Tick", visit.tick);
        }
    }

    public static FarmComfortMemory load(CompoundTag data, Level level) {
        if (!data.contains(MEMORY, 10)) return null;
        CompoundTag input = data.getCompound(MEMORY);
        if (!level.dimension().location().toString().equals(input.getString("Dimension"))) return null;
        FarmComfortMemory memory = null;
        for (ComfortTask task : SLOTS) {
            String key = task.taskName();
            if (!input.contains(key, 4) || !input.contains(key + "Tick", 4)) continue;
            long packed = input.getLong(key);
            Visit visit = new Visit(BlockPos.of(packed), input.getLong(key + "Tick"));
            if (!visit.fresh(level.getGameTime(), 7 * DAY) || !level.isInWorldBounds(visit.pos)) continue;
            if (memory == null) memory = new FarmComfortMemory(level);
            memory.personal.put(task, visit);
        }
        return memory;
    }
}
