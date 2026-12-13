package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public final class FarmAnimalThreatCache {
    private static final Map<Animal, Snapshot> CACHE = new WeakHashMap<>();
    private record Snapshot(long tick, int radius, AABB bounds, Object dimension, SaltsAnimalFarmConfig config, WeakReference<LivingEntity> nearest) { }
    private FarmAnimalThreatCache() { }

    public static boolean hasVisibleScaryMob(Animal animal) { return nearestVisible(animal) != null; }

    public static LivingEntity nearestVisible(Animal animal) {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        int radius = config.effectiveValues(animal.level()).hostileScareRadius();
        long tick = animal.level().getGameTime();
        Snapshot cached = CACHE.get(animal);
        if (cached != null && cached.tick() == tick && cached.radius() == radius && cached.dimension().equals(animal.level().dimension()) && cached.config() == config
                && cached.bounds().equals(animal.getBoundingBox())) {
            LivingEntity threat = cached.nearest().get();
            return threat != null && threat.isAlive() ? threat : null;
        }
        LivingEntity nearest = null;
        double distance = Double.MAX_VALUE;
        for (LivingEntity entity : FarmEntityQueries.collect(animal.level(), LivingEntity.class, animal.getBoundingBox().inflate(radius),
                entity -> entity != animal && entity.isAlive() && SaltsAnimalFarmConfigLists.isScaryMob(entity)
                        && animal.getSensing().hasLineOfSight(entity), 12)) {
            double candidate = entity.distanceToSqr(animal);
            if (candidate < distance) { nearest = entity; distance = candidate; }
        }
        CACHE.put(animal, new Snapshot(tick, radius, animal.getBoundingBox(), animal.level().dimension(), config, new WeakReference<>(nearest)));
        return nearest;
    }
    public static void clear() { CACHE.clear(); }
}
