package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import java.util.Map;
import java.util.WeakHashMap;

public final class AnimalWeatherComfort {
    public static final int RAIN_COVER_WEIGHT_LOSS_TICKS = 2400;
    private static final int BIOME_CACHE_TICKS = 10;
    private static final int CACHE_SIZE = 2048;
    private static final Map<Level, RainCache> LEVELS = new WeakHashMap<>();

    private AnimalWeatherComfort() { }

    public static void clearCaches() {
        LEVELS.clear();
    }

    private static RainCache activeRain(Level level) {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        if (!config.modEnabled() || !config.rainBehaviorEnabled() || !level.isRaining()) return null;

        RainCache cache = LEVELS.get(level);
        if (cache == null || cache.config != config) {
            cache = new RainCache(config);
            LEVELS.put(level, cache);
        }
        return cache;
    }

    public static boolean shouldAvoidRain(Animal animal) {
        Level level = animal.level();
        RainCache cache = activeRain(level);
        if (cache == null || animal.hurtTime > 0 || ((WeightedFarmAnimal) animal).salts_animal_farm$isFrantic()) return false;

        long tick = level.getGameTime();
        AABB bounds = animal.getBoundingBox();
        RainPolicy cached = cache.policies.get(animal);
        if (cached != null && cached.tick() == tick && cached.bounds().equals(bounds)) return cached.avoid();

        boolean avoid = false;
        if (SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            Sample center = cache.at(level, animal.blockPosition());
            avoid = center.rainBiome && isFullyCovered(animal, cache, center)
                    && !FarmAnimalThreatCache.hasVisibleScaryMob(animal);
        }
        cache.policies.put(animal, new RainPolicy(tick, bounds, avoid));
        return avoid;
    }

    public static boolean shouldSeekRainCover(Animal animal) {
        Level level = animal.level();
        RainCache cache = activeRain(level);
        if (cache == null) return false;
        Sample center = cache.at(level, animal.blockPosition());
        return center.rainBiome && !isFullyCovered(animal, cache, center);
    }

    public static boolean isRainingInRainBiome(Animal animal) {
        Level level = animal.level();
        RainCache cache = activeRain(level);
        return cache != null && cache.at(level, animal.blockPosition()).rainBiome;
    }

    public static boolean isRainFallingAt(Level level, BlockPos pos) {
        RainCache cache = activeRain(level);
        return cache != null && cache.at(level, pos).rainFalling(level);
    }

    public static boolean isCoveredAt(Level level, BlockPos pos) {
        return !isRainFallingAt(level, pos);
    }

    public static boolean isFullyCovered(Animal animal) {
        Level level = animal.level();
        RainCache cache = activeRain(level);
        return cache == null || isFullyCovered(animal, cache, cache.at(level, animal.blockPosition()));
    }

    private static boolean isFullyCovered(Animal animal, RainCache cache, Sample centerSample) {
        Level level = animal.level();
        if (centerSample.rainFalling(level)) return false;
        BlockPos center = animal.blockPosition();

        // Keep the inset footprint live as the animal moves within its block. Only
        // visit distinct corners, even when the center is in a different biome.
        AABB box = animal.getBoundingBox();
        double left = box.minX + 0.05D, right = box.maxX - 0.05D;
        double near = box.minZ + 0.05D, far = box.maxZ - 0.05D;
        if (left > right) left = right = animal.getX();
        if (near > far) near = far = animal.getZ();
        int minX = Mth.floor(left), maxX = Mth.floor(right);
        int minZ = Mth.floor(near), maxZ = Mth.floor(far);
        int y = Mth.floor(box.minY);
        for (int x = minX; ; x = maxX) {
            for (int z = minZ; ; z = maxZ) {
                if ((x != center.getX() || y != center.getY() || z != center.getZ())
                        && cache.at(level, x, y, z).rainFalling(level)) return false;
                if (z == maxZ) break;
            }
            if (x == maxX) break;
        }
        return true;
    }

    private record RainPolicy(long tick, AABB bounds, boolean avoid) { }

    // Server-thread cache shared by exposure, comfort goals and path nodes. Slots
    // are reused on collisions, with an exact XYZ check before using either result.
    private static final class RainCache {
        private final SaltsAnimalFarmConfig config;
        private final Map<Animal, RainPolicy> policies = new WeakHashMap<>();
        private final Sample[] samples = new Sample[CACHE_SIZE];

        private RainCache(SaltsAnimalFarmConfig config) {
            this.config = config;
        }

        private Sample at(Level level, BlockPos pos) {
            return at(level, pos.getX(), pos.getY(), pos.getZ());
        }

        private Sample at(Level level, int x, int y, int z) {
            long key = BlockPos.asLong(x, y, z);
            int index = Mth.murmurHash3Mixer(Long.hashCode(key)) & (CACHE_SIZE - 1);
            Sample sample = samples[index];
            if (sample == null) samples[index] = sample = new Sample();
            long tick = level.getGameTime();
            if (sample.key == key && sample.tick == tick) return sample;

            BlockPos pos = sample.probe.set(x, y, z);
            if (!level.isLoaded(pos)) return Sample.DRY;
            // Level.precipitationAt also tests the roof. A sheltered animal still
            // needs to know if its biome gets rain so it can avoid exposed paths.
            if (sample.key != key || sample.tick == Long.MIN_VALUE || tick < sample.tick
                    || tick - sample.biomeTick >= BIOME_CACHE_TICKS) {
                sample.rainBiome = level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel())
                        == Biome.Precipitation.RAIN;
                sample.biomeTick = tick;
                sample.key = key;
            }
            sample.tick = tick;
            sample.skyChecked = false;
            return sample;
        }
    }

    private static final class Sample {
        private static final Sample DRY = new Sample();
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        private long key;
        private long tick = Long.MIN_VALUE;
        private long biomeTick;
        private boolean rainBiome;
        private boolean skyChecked;
        private boolean falling;

        private boolean rainFalling(Level level) {
            if (!rainBiome) return false;
            if (!skyChecked) {
                int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
                falling = hasOpenSkyProbe(level, probe.set(x, y + 1, z))
                        || hasOpenSkyProbe(level, probe.set(x, y + 2, z));
                skyChecked = true;
            }
            return falling;
        }
    }

    private static boolean hasOpenSkyProbe(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.isAir() || state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty())
                && level.canSeeSky(pos);
    }
}
