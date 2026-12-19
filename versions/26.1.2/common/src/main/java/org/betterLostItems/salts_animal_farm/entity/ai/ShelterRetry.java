package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

/** Per-animal rain exposure. Only a failed shelter attempt increases the delay. */
public final class ShelterRetry {
    private SaltsAnimalFarmConfig config;
    private ResourceKey<Level> dimension;
    private BlockPos origin;
    private Biome biome;
    private long nextAttempt;
    private int baseTicks;

    ShelterRetry() { }

    boolean ready(Animal animal, boolean exposed, long now) {
        if (!exposed) {
            if (config != null) clear();
            return false;
        }
        if (refreshContext(animal, false)) {
            nextAttempt = now + staggerTicks(animal.getId());
        }
        return now >= nextAttempt;
    }

    // Recheck at failure too, since the animal may have walked during the attempt.
    private boolean refreshContext(Animal animal, boolean failed) {
        Level level = animal.level();
        BlockPos pos = animal.blockPosition();
        Biome current = failed || origin != null ? level.getBiome(pos).value() : null;
        boolean changed = config != Salts_animal_farm.CONFIG || !level.dimension().equals(dimension)
                || (origin != null && (biome != current || movedEnough(origin.distSqr(pos), config.comfortSearchRadius())));
        if (changed) {
            clear();
            config = Salts_animal_farm.CONFIG;
            dimension = level.dimension();
        }
        if (failed) {
            origin = pos.immutable();
            biome = current;
        }
        return changed;
    }

    void failed(Animal animal, long now) {
        refreshContext(animal, true);
        baseTicks = nextDelayTicks(baseTicks);
        nextAttempt = now + baseTicks + animal.getRandom().nextInt(41);
    }

    void clear() {
        config = null;
        dimension = null;
        origin = null;
        biome = null;
        baseTicks = 0;
    }

    public static int staggerTicks(int entityId) {
        return Math.floorMod(entityId, 20);
    }

    public static int nextDelayTicks(int previousBaseTicks) {
        return previousBaseTicks == 0 ? 100 : Math.min(600, previousBaseTicks * 2);
    }

    public static boolean movedEnough(double distanceSquared, int radius) {
        return distanceSquared >= 0.25D * radius * radius;
    }
}
