package org.betterLostItems.salts_animal_farm.entity;

import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class FarmAnimalComfortResultCache {
    public static final int RECENT_RESULT_TICKS = 6000;
    private static final Map<Animal, Entry> RECENT_DIRECT_RESULTS = new WeakHashMap<>();

    private FarmAnimalComfortResultCache() {
    }

    private static Object configGeneration;
    private static void refreshGeneration() {
        Object current = Salts_animal_farm.CONFIG;
        if (configGeneration != current) { RECENT_DIRECT_RESULTS.clear(); configGeneration = current; }
    }
    public static void clear() { RECENT_DIRECT_RESULTS.clear(); }

    public static void recordDirectResult(Animal animal, String taskName, boolean success) {
        refreshGeneration();
        if (Salts_animal_farm.CONFIG.comfortOutcomeCopyRadius() <= 0) return;
        RECENT_DIRECT_RESULTS.put(animal, new Entry(
                animal.getUUID(),
                animal.getId(),
                animal.level().dimension(),
                animal.level().getGameTime(),
                cleanTaskName(taskName),
                success
        ));
    }

    public static void clearDirectResult(Animal animal) {
        RECENT_DIRECT_RESULTS.remove(animal);
    }

    public static Entry findRecentDirectResultToCopy(Animal animal, String requestedTask, int radius) {
        refreshGeneration();
        if (radius <= 0 || RECENT_DIRECT_RESULTS.isEmpty()) {
            return null;
        }

        long currentTick = animal.level().getGameTime();
        AABB area = animal.getBoundingBox().inflate(radius);
        List<Animal> nearbyAnimals = animal.level().getEntities(
                EntityTypeTest.forClass(Animal.class),
                area,
                nearbyAnimal -> nearbyAnimal != animal
                        && nearbyAnimal.isAlive()
                        && nearbyAnimal.getType() == animal.getType()
                        && RECENT_DIRECT_RESULTS.containsKey(nearbyAnimal)
                        && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(nearbyAnimal)
        );
        Entry best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Animal nearbyAnimal : nearbyAnimals) {
            Entry entry = RECENT_DIRECT_RESULTS.get(nearbyAnimal);

            if (entry == null) {
                continue;
            }

            if (!entry.sourceDimension().equals(animal.level().dimension()) || !entry.isFresh(currentTick)) {
                RECENT_DIRECT_RESULTS.remove(nearbyAnimal);
                continue;
            }

            double distance = nearbyAnimal.distanceToSqr(animal);
            if (distance < bestDistance && entry.matches(requestedTask, distance, radius)) {
                best = entry;
                bestDistance = distance;
            }
        }

        return best;
    }

    private static String cleanTaskName(String taskName) {
        return taskName == null || taskName.isBlank() ? "Null" : taskName;
    }

    public record Entry(UUID sourceUuid, int sourceEntityId, Object sourceDimension, long completedTick, String taskName, boolean success) {
        public boolean matches(String requestedTask, double distanceSquared, int radius) {
            return radius > 0 && distanceSquared <= (double) radius * radius && taskName.equals(requestedTask);
        }

        private boolean isFresh(long currentTick) {
            long age = currentTick - completedTick;
            return age >= 0L && age <= RECENT_RESULT_TICKS;
        }
    }
}
