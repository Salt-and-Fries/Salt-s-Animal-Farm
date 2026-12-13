package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import java.util.Map;
import java.util.WeakHashMap;

public final class AnimalWeatherComfort {
    public static final int RAIN_COVER_WEIGHT_LOSS_TICKS = 2400;
    private static final int BIOME_CACHE_TICKS = 10;
    private static final int CACHE_SIZE = 2048;
    public enum Rain { INACTIVE, EXPOSED, SHELTERED }
    private static final Map<Level, RainCache> LEVELS = new WeakHashMap<>();

    private AnimalWeatherComfort() { }

    public static void clearCaches() {
        LEVELS.clear();
        ShelterPlaces.clear();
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
            avoid = state(animal, cache) == Rain.SHELTERED
                    && !FarmAnimalThreatCache.hasVisibleScaryMob(animal);
        }
        cache.policies.put(animal, new RainPolicy(tick, bounds, avoid));
        return avoid;
    }

    public static Rain state(Animal animal) {
        RainCache cache = activeRain(animal.level());
        return cache == null ? Rain.INACTIVE : state(animal, cache);
    }

    private static Rain state(Animal animal, RainCache cache) {
        Level level = animal.level();
        if (!cache.rainBiome(level, animal.blockPosition())) return Rain.INACTIVE;
        AABB body = animal.getBoundingBox();
        return roof(level, body.minX, body.maxX, body.maxY, body.minZ, body.maxZ)
                ? Rain.SHELTERED : Rain.EXPOSED;
    }

    public static boolean shouldSeekRainCover(Animal animal) {
        return state(animal) == Rain.EXPOSED;
    }

    public static boolean isRainingInRainBiome(Animal animal) {
        Level level = animal.level();
        RainCache cache = activeRain(level);
        return cache != null && cache.rainBiome(level, animal.blockPosition());
    }

    // Path.getEntityPosAtNode offsets the center for mobs wider than a block.
    public static double nodeOffset(Animal animal) {
        return (int) (animal.getBbWidth() + 1.0F) * 0.5D;
    }

    public static boolean roofAtNode(Animal animal, int x, int y, int z) {
        float width = animal.getBbWidth();
        // The vanilla farm species fit inside a single column when centered on a node.
        if (width < 1.0F) {
            LevelChunk chunk = animal.level().getChunkSource().getChunkNow(x >> 4, z >> 4);
            return chunk != null && chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15)
                    >= y + Mth.ceil(animal.getBbHeight());
        }
        double half = width * 0.5D;
        double offset = nodeOffset(animal);
        return roof(animal.level(), x + offset - half, x + offset + half, y + animal.getBbHeight(),
                z + offset - half, z + offset + half);
    }

    // The motion-blocking height map is also used by vanilla precipitation.
    // Glass, leaves and low roofs count. An exact block boundary occupies only one side.
    private static boolean roof(Level level, double minX, double maxX, double top, double minZ, double maxZ) {
        int x0 = Mth.floor(minX), x1 = Mth.floor(Math.nextDown(maxX));
        int z0 = Mth.floor(minZ), z1 = Mth.floor(Math.nextDown(maxZ));
        // Unusual modded movement must not turn a single step into an unbounded area scan.
        if ((long) x1 - x0 > 31 || (long) z1 - z0 > 31) return false;
        int firstRoofY = Mth.ceil(top);
        // A chunk's height is the top block Y, whereas Level.getHeight returns Y + 1.
        // Reuse the loaded chunk for adjacent columns and never request a chunk load.
        LevelChunk chunk = level.getChunkSource().getChunkNow(x0 >> 4, z0 >> 4);
        int cx = x0 >> 4, cz = z0 >> 4;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if ((x >> 4) != cx || (z >> 4) != cz) {
                    cx = x >> 4;
                    cz = z >> 4;
                    chunk = level.getChunkSource().getChunkNow(cx, cz);
                }
                if (chunk == null || chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) < firstRoofY) return false;
            }
        }
        return true;
    }

    // Vanilla can cut corners and keep a route planned before the rain started.
    // Guard only steps crossing a column boundary. Leave escapes and riders alone.
    public static Vec3 restrictStep(Animal animal, Vec3 step) {
        if ((step.x == 0 && step.z == 0) || !animal.level().isRaining()
                || animal.isVehicle() || animal.isPassenger() || animal.isNoAi()) return step;
        AABB box = animal.getBoundingBox();
        double x0 = Math.min(box.minX, box.minX + step.x), x1 = Math.max(box.maxX, box.maxX + step.x);
        double z0 = Math.min(box.minZ, box.minZ + step.z), z1 = Math.max(box.maxZ, box.maxZ + step.z);
        boolean crossX = Mth.floor(x0) < Mth.floor(box.minX) || Math.ceil(x1) > Math.ceil(box.maxX);
        boolean crossZ = Mth.floor(z0) < Mth.floor(box.minZ) || Math.ceil(z1) > Math.ceil(box.maxZ);
        if ((!crossX && !crossZ) || !shouldAvoidRain(animal)) return step;
        Level level = animal.level();
        if (roof(level, x0, x1, box.maxY, z0, z1)) return step;
        // Slide along the eave instead of cutting diagonally across a wet corner.
        if (!crossX || (crossZ && roof(level, x0, x1, box.maxY, box.minZ, box.maxZ))) {
            return new Vec3(step.x, step.y, 0);
        }
        if (!crossZ || roof(level, box.minX, box.maxX, box.maxY, z0, z1)) {
            return new Vec3(0, step.y, step.z);
        }
        return new Vec3(0, step.y, 0);
    }

    private record RainPolicy(long tick, AABB bounds, boolean avoid) { }

    // Only biome precipitation is cached across ticks. Roofs are live height map lookups.
    private static final class RainCache {
        private final SaltsAnimalFarmConfig config;
        private final Map<Animal, RainPolicy> policies = new WeakHashMap<>();
        private final Sample[] samples = new Sample[CACHE_SIZE];

        private RainCache(SaltsAnimalFarmConfig config) {
            this.config = config;
        }

        private boolean rainBiome(Level level, BlockPos pos) {
            long key = pos.asLong();
            int index = Mth.murmurHash3Mixer(Long.hashCode(key)) & (CACHE_SIZE - 1);
            Sample sample = samples[index];
            long tick = level.getGameTime();
            if (sample != null && sample.key == key && tick >= sample.tick && tick - sample.tick < BIOME_CACHE_TICKS) {
                return sample.rainBiome;
            }

            if (!level.isLoaded(pos)) return false;
            if (sample == null) samples[index] = sample = new Sample();
            // Level.precipitationAt also tests the roof. A sheltered animal still
            // needs to know if its biome gets rain so it can avoid exposed paths.
            sample.rainBiome = level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel())
                    == Biome.Precipitation.RAIN;
            sample.key = key;
            sample.tick = tick;
            return sample.rainBiome;
        }
    }

    private static final class Sample {
        private long key;
        private long tick;
        private boolean rainBiome;
    }
}
