package org.betterLostItems.salts_animal_farm.entity;

import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

public final class AnimalWeatherComfort {
    public static final int RAIN_COVER_WEIGHT_LOSS_TICKS = 2400;
    private static final int MAX_RAIN_FALLING_CACHE_ENTRIES = 2048;
    private static final Map<Level, RainCache> RAIN_FALLING_CACHE = new WeakHashMap<>();
    private static final Map<Animal, FullCoverCache> FULL_COVER_CACHE = new WeakHashMap<>();
    private static final Map<Animal, RainPolicy> RAIN_POLICY = new WeakHashMap<>();
    private record RainPolicy(long tick, AABB bounds, Object dimension, Object config, int hurt, boolean frantic, boolean avoid) { }
    private static final class RainCache {
        private long tick = Long.MIN_VALUE;
        private final Map<Long, Boolean> positions = new HashMap<>();
    }
    public static void clearCaches() { RAIN_FALLING_CACHE.clear(); FULL_COVER_CACHE.clear(); RAIN_POLICY.clear(); }

    public static boolean shouldAvoidRain(Animal animal) {
        if (!Salts_animal_farm.CONFIG.rainBehaviorEnabled()) return false;
        var weighted = (WeightedFarmAnimal) animal;
        boolean frantic = weighted.salts_animal_farm$isFrantic();
        long tick = animal.level().getGameTime();
        RainPolicy cached = RAIN_POLICY.get(animal);
        if (cached != null && cached.tick() == tick && cached.dimension().equals(animal.level().dimension()) && cached.config() == Salts_animal_farm.CONFIG
                && cached.bounds().equals(animal.getBoundingBox()) && cached.hurt() == animal.hurtTime && cached.frantic() == frantic) return cached.avoid();
        boolean result = SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) && !frantic && animal.hurtTime <= 0
                && isRainingInRainBiome(animal) && isFullyCovered(animal) && !FarmAnimalThreatCache.hasVisibleScaryMob(animal);
        RAIN_POLICY.put(animal, new RainPolicy(tick, animal.getBoundingBox(), animal.level().dimension(), Salts_animal_farm.CONFIG, animal.hurtTime, frantic, result));
        return result;
    }

    private AnimalWeatherComfort() {
    }

    public static boolean shouldSeekRainCover(Animal animal) {
        if (!Salts_animal_farm.CONFIG.modEnabled() || !Salts_animal_farm.CONFIG.rainBehaviorEnabled()) {
            return false;
        }

        Level level = animal.level();
        return level.isRaining()
                && precipitationAt(level, animal.blockPosition()) == Biome.Precipitation.RAIN
                && !isFullyCovered(animal);
    }

    public static boolean isRainingInRainBiome(Animal animal) {
        return Salts_animal_farm.CONFIG.modEnabled()
                && Salts_animal_farm.CONFIG.rainBehaviorEnabled()
                && animal.level().isRaining()
                && precipitationAt(animal.level(), animal.blockPosition()) == Biome.Precipitation.RAIN;
    }

    public static boolean isRainFallingAt(Level level, BlockPos pos) {
        if (!Salts_animal_farm.CONFIG.modEnabled() || !Salts_animal_farm.CONFIG.rainBehaviorEnabled()) {
            return false;
        }

        return isRainFallingAt(level, pos, level.isRaining());
    }

    private static boolean isRainFallingAt(Level level, BlockPos pos, boolean raining) {
        if (!raining) {
            return false;
        }

        long tick = level.getGameTime();
        RainCache cache = RAIN_FALLING_CACHE.computeIfAbsent(level, ignored -> new RainCache());
        if (cache.tick != tick) { cache.positions.clear(); cache.tick = tick; }
        long key = pos.asLong();
        Boolean cached = cache.positions.get(key);
        if (cached != null) return cached;

        boolean result = precipitationAt(level, pos) == Biome.Precipitation.RAIN
                && (hasOpenSkyProbe(level, pos.above()) || hasOpenSkyProbe(level, pos.above(2)));
        if (cache.positions.size() < MAX_RAIN_FALLING_CACHE_ENTRIES) {
            cache.positions.put(key, result);
        }
        return result;
    }

    // Level.precipitationAt also tests the roof at the animal's position. Policy needs biome weather independently of cover.
    private static Biome.Precipitation precipitationAt(Level level, BlockPos pos) {
        return level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel());
    }

    private static boolean hasOpenSkyProbe(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.isAir() || state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty())
                && level.canSeeSky(pos);
    }

    public static boolean isCoveredAt(Level level, BlockPos pos) {
        return !isRainFallingAt(level, pos);
    }

    private static boolean isCoveredAt(Level level, BlockPos pos, boolean raining) {
        return !isRainFallingAt(level, pos, raining);
    }

    public static boolean isFullyCovered(Animal animal) {
        if (!Salts_animal_farm.CONFIG.modEnabled() || !Salts_animal_farm.CONFIG.rainBehaviorEnabled()) {
            return true;
        }

        AABB box = animal.getBoundingBox();
        FullCoverCache cached = FULL_COVER_CACHE.get(animal);
        Level level = animal.level();
        boolean raining = level.isRaining();
        long tick = level.getGameTime();
        if (cached != null && cached.tick == tick && cached.dimension.equals(level.dimension()) && cached.raining == raining && cached.bounds.equals(box)) return cached.result;
        double minX = box.minX + 0.05D;
        double maxX = box.maxX - 0.05D;
        double minZ = box.minZ + 0.05D;
        double maxZ = box.maxZ - 0.05D;
        double y = box.minY;

        if (minX > maxX) {
            minX = maxX = animal.getX();
        }
        if (minZ > maxZ) {
            minZ = maxZ = animal.getZ();
        }

        boolean result = isCoveredAt(level, BlockPos.containing(minX, y, minZ), raining)
                && isCoveredAt(level, BlockPos.containing(minX, y, maxZ), raining)
                && isCoveredAt(level, BlockPos.containing(maxX, y, minZ), raining)
                && isCoveredAt(level, BlockPos.containing(maxX, y, maxZ), raining)
                && isCoveredAt(level, animal.blockPosition(), raining);
        FULL_COVER_CACHE.put(animal, new FullCoverCache(tick, box, level.dimension(), raining, result));
        return result;
    }

    private record FullCoverCache(long tick, AABB bounds, Object dimension, boolean raining, boolean result) {
    }
}
