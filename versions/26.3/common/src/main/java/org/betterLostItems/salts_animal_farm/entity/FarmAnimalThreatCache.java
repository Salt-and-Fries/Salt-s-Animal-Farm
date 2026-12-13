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
        if (!config.modEnabled() || config.scaryMobs().isEmpty()) return null;
        int radius = config.effectiveValues(animal.level()).hostileScareRadius();
        long tick = animal.level().getGameTime();
        AABB bounds = animal.getBoundingBox();
        Snapshot cached = CACHE.get(animal);
        if (cached != null && cached.tick() == tick && cached.radius() == radius && cached.config() == config
                && cached.dimension().equals(animal.level().dimension()) && cached.bounds().equals(bounds)) {
            if (cached.nearest() == null) return null;
            LivingEntity threat = cached.nearest().get();
            if (threat != null && threat.isAlive() && threat.level() == animal.level()
                    && bounds.inflate(radius).intersects(threat.getBoundingBox())) return threat;
            // A vanished threat does not rule out another one in the same tick.
        }
        LivingEntity nearest = null;
        double distance = Double.MAX_VALUE;
        for (LivingEntity entity : FarmEntityQueries.collect(animal.level(), LivingEntity.class, bounds.inflate(radius),
                entity -> entity != animal && entity.isAlive() && SaltsAnimalFarmConfigLists.isScaryMob(entity)
                        && animal.getSensing().hasLineOfSight(entity), 12)) {
            double candidate = entity.distanceToSqr(animal);
            if (candidate < distance) { nearest = entity; distance = candidate; }
        }
        CACHE.put(animal, new Snapshot(tick, radius, bounds, animal.level().dimension(), config,
                nearest == null ? null : new WeakReference<>(nearest)));
        return nearest;
    }
    public static void clear() { CACHE.clear(); }
}
