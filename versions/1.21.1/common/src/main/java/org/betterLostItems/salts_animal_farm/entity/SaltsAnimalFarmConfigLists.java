package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SaltsAnimalFarmConfigLists {
    private static volatile Bundle cached;
    private record Bundle(SaltsAnimalFarmConfig config, EntityTypeMatcher farm, EntityTypeMatcher scary, BlockMatcher soft) { }

    private SaltsAnimalFarmConfigLists() {
    }

    public static boolean isFarmAnimal(Entity entity) {
        if (!Salts_animal_farm.CONFIG.modEnabled()) {
            return false;
        }

        return refreshIfNeeded().farm().matches(entity);
    }

    public static List<String> configuredTypes() {
        if (!Salts_animal_farm.CONFIG.modEnabled()) return List.of();
        EntityTypeMatcher matcher = refreshIfNeeded().farm();
        return BuiltInRegistries.ENTITY_TYPE.stream().filter(matcher::matchesType)
                .map(type -> EntityType.getKey(type).toString()).filter(id -> id.length() <= 256)
                .limit(org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload.MAX_TYPES).toList();
    }

    public static boolean isManagedFarmAnimal(Animal animal) {
        if (!isFarmAnimal(animal)) {
            return false;
        }

        if (!Salts_animal_farm.CONFIG.bredAnimalsOnlyUseWeightAndComfort()) {
            return true;
        }

        return animal instanceof WeightedFarmAnimal weightedAnimal && weightedAnimal.salts_animal_farm$wasBred();
    }

    public static boolean isScaryMob(Entity entity) {
        if (!Salts_animal_farm.CONFIG.modEnabled()) {
            return false;
        }

        return refreshIfNeeded().scary().matches(entity);
    }

    public static boolean isSoftBlock(BlockState state) {
        if (!Salts_animal_farm.CONFIG.modEnabled()) {
            return false;
        }

        return refreshIfNeeded().soft().matches(state.getBlock());
    }

    private static Bundle refreshIfNeeded() {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        Bundle previous = cached;
        if (previous != null && previous.config() == config) return previous;
        Bundle next = new Bundle(config,
                previous != null && previous.config().farmAnimals().equals(config.farmAnimals()) ? previous.farm() : new EntityTypeMatcher(config.farmAnimals()),
                previous != null && previous.config().scaryMobs().equals(config.scaryMobs()) ? previous.scary() : new EntityTypeMatcher(config.scaryMobs()),
                previous != null && previous.config().softBlocks().equals(config.softBlocks()) ? previous.soft() : new BlockMatcher(config.softBlocks()));
        cached = next;
        return next;
    }

    private abstract static class RegistryListMatcher<T> {
        protected final Set<ResourceLocation> ids = new HashSet<>();
        // The base constructor parses tags before subclass fields are initialized.
        protected final Set<TagKey<T>> tags = new HashSet<>();

        protected RegistryListMatcher(List<String> entries, ResourceKey<? extends net.minecraft.core.Registry<T>> registryKey) {
            for (String rawEntry : entries) {
                String entry = rawEntry.trim();

                try {
                    if (entry.startsWith("#")) {
                        tags.add(TagKey.create(registryKey, ResourceLocation.parse(entry.substring(1))));
                    } else {
                        ids.add(ResourceLocation.parse(entry));
                    }
                } catch (RuntimeException exception) {
                    Salts_animal_farm.LOGGER.warn("Ignoring invalid config list entry '{}'", rawEntry);
                }
            }
        }
    }

    private static final class EntityTypeMatcher extends RegistryListMatcher<EntityType<?>> {
        private final java.util.concurrent.ConcurrentMap<EntityType<?>, Boolean> direct = new java.util.concurrent.ConcurrentHashMap<>();
        private EntityTypeMatcher(List<String> entries) {
            super(entries, Registries.ENTITY_TYPE);
        }

        private boolean matches(Entity entity) {
            return matchesType(entity.getType());
        }

        private boolean matchesType(EntityType<?> candidate) {
            if (direct.computeIfAbsent(candidate, type -> ids.contains(EntityType.getKey(type)))) {
                return true;
            }

            for (TagKey<EntityType<?>> tag : tags) {
                if (candidate.builtInRegistryHolder().is(tag)) {
                    return true;
                }
            }

            return false;
        }
    }

    private static final class BlockMatcher extends RegistryListMatcher<Block> {
        private final java.util.concurrent.ConcurrentMap<Block, Boolean> direct = new java.util.concurrent.ConcurrentHashMap<>();
        private BlockMatcher(List<String> entries) {
            super(entries, Registries.BLOCK);
        }

        private boolean matches(Block block) {
            if (direct.computeIfAbsent(block, value -> ids.contains(BuiltInRegistries.BLOCK.getKey(value)))) {
                return true;
            }

            for (TagKey<Block> tag : tags) {
                if (block.builtInRegistryHolder().is(tag)) {
                    return true;
                }
            }

            return false;
        }
    }
}
