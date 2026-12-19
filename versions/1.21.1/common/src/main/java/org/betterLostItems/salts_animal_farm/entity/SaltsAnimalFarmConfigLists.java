package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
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
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class SaltsAnimalFarmConfigLists {
    private static volatile Bundle cached;
    private record Bundle(SaltsAnimalFarmConfig config, Set<EntityType<?>> farm, Set<EntityType<?>> scary,
                          Set<Block> soft, List<String> configuredTypes) { }

    private SaltsAnimalFarmConfigLists() {
    }

    public static boolean isFarmAnimal(Entity entity) {
        if (!Salts_animal_farm.CONFIG.modEnabled()) {
            return false;
        }

        return refreshIfNeeded().farm().contains(entity.getType());
    }

    public static List<String> configuredTypes() {
        if (!Salts_animal_farm.CONFIG.modEnabled()) return List.of();
        return refreshIfNeeded().configuredTypes();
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

        return refreshIfNeeded().scary().contains(entity.getType());
    }

    public static boolean isSoftBlock(BlockState state) {
        if (!Salts_animal_farm.CONFIG.modEnabled()) {
            return false;
        }

        return refreshIfNeeded().soft().contains(state.getBlock());
    }

    // Both loaders fire this after initial tag binding as well as subsequent datapack reloads.
    public static synchronized void onTagsLoaded(boolean client) {
        cached = null;
        if (!client) {
            FarmAnimalThreatCache.clear();
            AnimalWeatherComfort.clearCaches();
            FarmAnimalStateSender.clear();
        }
    }

    private static Bundle refreshIfNeeded() {
        Bundle current = cached;
        return current != null && current.config() == Salts_animal_farm.CONFIG ? current : refresh();
    }

    private static synchronized Bundle refresh() {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        Bundle previous = cached;
        if (previous != null && previous.config() == config) return previous;

        boolean reuseFarm = previous != null && previous.config().farmAnimals().equals(config.farmAnimals());
        Set<EntityType<?>> farm = reuseFarm ? previous.farm() : resolve(config.farmAnimals(), BuiltInRegistries.ENTITY_TYPE);
        Set<EntityType<?>> scary = previous != null && previous.config().scaryMobs().equals(config.scaryMobs())
                ? previous.scary() : resolve(config.scaryMobs(), BuiltInRegistries.ENTITY_TYPE);
        Set<Block> soft = previous != null && previous.config().softBlocks().equals(config.softBlocks())
                ? previous.soft() : resolve(config.softBlocks(), BuiltInRegistries.BLOCK);
        List<String> types = reuseFarm ? previous.configuredTypes() : BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(farm::contains).map(type -> EntityType.getKey(type).toString())
                .filter(id -> id.length() <= 256).limit(FarmAnimalStatePayload.MAX_TYPES).toList();
        cached = new Bundle(config, farm, scary, soft, types);
        return cached;
    }

    // Expand tags once. Registry entries are singletons, so both hits and misses are identity lookups.
    private static <T> Set<T> resolve(List<String> entries, Registry<T> registry) {
        Set<T> matches = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String rawEntry : entries) {
            String entry = rawEntry.trim();
            boolean tag = entry.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1) : entry);
            if (id == null) {
                Salts_animal_farm.LOGGER.warn("Ignoring invalid config list entry '{}'", rawEntry);
            } else if (tag) {
                for (var holder : registry.getTagOrEmpty(TagKey.create(registry.key(), id))) {
                    matches.add(holder.value());
                }
            } else {
                registry.getOptional(id).ifPresent(matches::add);
            }
        }
        return matches;
    }
}
