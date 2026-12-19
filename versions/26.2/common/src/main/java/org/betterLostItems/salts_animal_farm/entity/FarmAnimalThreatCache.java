package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public final class FarmAnimalThreatCache {
    private static final int MIN_RECHECK_TICKS = 10;
    private static final int MAX_RECHECK_TICKS = 20;
    private static final double RESCAN_DISTANCE_SQUARED = 2.0D * 2.0D;
    private static final Map<Animal, Snapshot> CACHE = new WeakHashMap<>();

    private record Snapshot(long tick, int radius, AABB bounds, Vec3 position, Object dimension,
                            SaltsAnimalFarmConfig config, WeakReference<LivingEntity> nearest) {
        boolean recentMiss(Animal animal, long now) {
            long age = now - tick;
            int interval = MIN_RECHECK_TICKS + Math.floorMod(animal.getId(), MAX_RECHECK_TICKS - MIN_RECHECK_TICKS + 1);
            return age >= 0 && age < interval && animal.distanceToSqr(position) < RESCAN_DISTANCE_SQUARED;
        }
    }

    private FarmAnimalThreatCache() { }

    // Comfort and rain callers check hurt and frantic state independently on every evaluation.
    public static boolean hasVisibleScaryMob(Animal animal) {
        return nearestVisible(animal, true) != null;
    }

    // Scheduled flee scans must never use a previous tick's result.
    public static LivingEntity nearestVisible(Animal animal) {
        return nearestVisible(animal, false);
    }

    private static LivingEntity nearestVisible(Animal animal, boolean allowRecentMiss) {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        if (!animal.isAlive() || animal.isRemoved() || !config.modEnabled() || config.scaryMobs().isEmpty()) {
            CACHE.remove(animal);
            return null;
        }
        int radius = config.effectiveValues(animal.level()).hostileScareRadius();
        long tick = animal.level().getGameTime();
        AABB bounds = animal.getBoundingBox();
        Snapshot cached = CACHE.get(animal);
        if (cached != null && cached.radius() == radius && cached.config() == config
                && cached.dimension().equals(animal.level().dimension())) {
            boolean exact = cached.tick() == tick && cached.bounds().equals(bounds);
            if (cached.nearest() == null) {
                if (exact || (allowRecentMiss && cached.recentMiss(animal, tick))) return null;
            } else if (exact) {
                LivingEntity threat = cached.nearest().get();
                if (threat != null && threat.isAlive() && !threat.isRemoved() && threat.level() == animal.level()
                        && bounds.inflate(radius).intersects(threat.getBoundingBox())
                        && SaltsAnimalFarmConfigLists.isScaryMob(threat)
                        && animal.getSensing().hasLineOfSight(threat)) return threat;
                // A vanished threat does not rule out another one in the same tick.
            }
        }

        LivingEntity nearest = FarmThreatQueries.nearestVisible(animal, radius);
        CACHE.put(animal, new Snapshot(tick, radius, bounds, animal.position(), animal.level().dimension(), config,
                nearest == null ? null : new WeakReference<>(nearest)));
        return nearest;
    }

    public static void clear() {
        CACHE.clear();
        FarmThreatQueries.clear();
    }
}
