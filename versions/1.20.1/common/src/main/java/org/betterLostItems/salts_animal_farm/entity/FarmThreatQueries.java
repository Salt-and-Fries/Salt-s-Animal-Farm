package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-thread broad phase. Only the candidate scan is shared across animals. */
final class FarmThreatQueries {
    private static final int CELL_SIZE = 8;
    private static final int MAX_CELLS = 256;
    private static final int MAX_CANDIDATES = 64;
    private static final Map<Level, FarmThreatQueries> LEVELS = new WeakHashMap<>();

    private final LinkedHashMap<AABB, List<WeakReference<LivingEntity>>> cells = new LinkedHashMap<>();
    private long tick;
    private Object config;

    private FarmThreatQueries() { }

    static void clear() {
        LEVELS.clear();
    }

    static LivingEntity nearestVisible(Animal animal, int radius) {
        Level level = animal.level();
        AABB bounds = animal.getBoundingBox().inflate(radius);
        FarmThreatQueries queries = LEVELS.computeIfAbsent(level, ignored -> new FarmThreatQueries());
        var candidates = queries.candidates(level, region(animal, radius, bounds));
        if (candidates.size() > MAX_CANDIDATES) {
            // A partial region could omit the only visible threat. Keep just the nearest exact match.
            var nearest = FarmEntityQueries.nearest(level, LivingEntity.class, bounds,
                    entity -> entity != animal && entity.isAlive() && SaltsAnimalFarmConfigLists.isScaryMob(entity)
                            && animal.getSensing().hasLineOfSight(entity), animal.position(), 1);
            return nearest.isEmpty() ? null : nearest.get(0);
        }

        LivingEntity nearest = null;
        double distance = Double.MAX_VALUE;
        for (var reference : candidates) {
            LivingEntity entity = reference.get();
            if (entity == null || entity == animal || entity.level() != level || !entity.isAlive()
                    || !bounds.intersects(entity.getBoundingBox())) continue;
            double candidate = entity.distanceToSqr(animal);
            if (candidate < distance && animal.getSensing().hasLineOfSight(entity)) {
                nearest = entity;
                distance = candidate;
            }
        }
        return nearest;
    }

    private static AABB region(Animal animal, int radius, AABB bounds) {
        int x = Math.floorDiv(animal.getBlockX(), CELL_SIZE) * CELL_SIZE;
        int y = Math.floorDiv(animal.getBlockY(), CELL_SIZE) * CELL_SIZE;
        int z = Math.floorDiv(animal.getBlockZ(), CELL_SIZE) * CELL_SIZE;
        // Allow two blocks for typical animal dimensions and expand for oversized animals.
        return new AABB(x, y, z, x + CELL_SIZE, y + CELL_SIZE, z + CELL_SIZE)
                .inflate(radius + 2).minmax(bounds);
    }

    private List<WeakReference<LivingEntity>> candidates(Level level, AABB region) {
        if (tick != level.getGameTime() || config != Salts_animal_farm.CONFIG) {
            cells.clear();
            tick = level.getGameTime();
            config = Salts_animal_farm.CONFIG;
        }
        var cached = cells.get(region);
        if (cached != null) return cached;

        var mobs = FarmEntityQueries.collect(level, LivingEntity.class, region,
                entity -> entity.isAlive() && SaltsAnimalFarmConfigLists.isScaryMob(entity), MAX_CANDIDATES + 1);
        List<WeakReference<LivingEntity>> result = mobs.isEmpty() ? List.of() : new ArrayList<>(mobs.size());
        for (LivingEntity mob : mobs) result.add(new WeakReference<>(mob));
        cells.put(region, result);
        if (cells.size() > MAX_CELLS) cells.remove(cells.keySet().iterator().next());
        return result;
    }
}
