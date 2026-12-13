package org.betterLostItems.salts_animal_farm.debug;

import org.betterLostItems.salts_animal_farm.entity.FarmEntityQueries;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;
import org.betterLostItems.salts_animal_farm.network.FarmDebugDataPayload;
import org.betterLostItems.salts_animal_farm.platform.SaltsAnimalFarmPlatform;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AnimalFarmDebugDataSender {
    private static final int SEND_INTERVAL_TICKS = 5;
    private static final double DEBUG_RADIUS = 48.0D;
    private static final int MAX_DEBUG_ENTRIES = 64;
    private static final Set<UUID> ENABLED_PLAYERS = new HashSet<>();
    private static int tickCounter;

    private AnimalFarmDebugDataSender() {
    }

    public static void onEndServerTick(MinecraftServer server) {
        tickCounter = server.getTickCount();

        if (tickCounter % SEND_INTERVAL_TICKS != 0 || ENABLED_PLAYERS.isEmpty()) {
            return;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (ENABLED_PLAYERS.contains(player.getUUID()) && SaltsAnimalFarmPlatform.canSendDebug(player)) {
                SaltsAnimalFarmPlatform.trySend(player, buildPayload(player));
            }
        }
    }

    public static void onPlayerDisconnect(ServerPlayer player) {
        ENABLED_PLAYERS.remove(player.getUUID());
    }

    public static void setEnabled(ServerPlayer player, boolean enabled) {
        if (enabled && SaltsAnimalFarmPlatform.canSendDebug(player)) {
            ENABLED_PLAYERS.add(player.getUUID());
            SaltsAnimalFarmPlatform.trySend(player, buildPayload(player));
        } else {
            ENABLED_PLAYERS.remove(player.getUUID());
            SaltsAnimalFarmPlatform.trySend(player, new FarmDebugDataPayload(List.of()));
        }
    }

    private static FarmDebugDataPayload buildPayload(ServerPlayer player) {
        AABB area = player.getBoundingBox().inflate(DEBUG_RADIUS);
        List<Animal> animals = FarmEntityQueries.nearest(
                player.level(), Animal.class, area,
                animal -> animal.isAlive() && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal), player.position(), MAX_DEBUG_ENTRIES);
        List<FarmDebugDataPayload.Entry> entries = new ArrayList<>(animals.size());

        for (Animal animal : animals) {
            WeightedFarmAnimal weightedAnimal = (WeightedFarmAnimal) animal;
            entries.add(new FarmDebugDataPayload.Entry(animal.getId(), cleanDebugValue(animal.getType().toShortString()),
                    weightedAnimal.salts_animal_farm$getWeight(), animal.getAge(),
                    cleanDebugValue(weightedAnimal.salts_animal_farm$getCurrentComfortTask()),
                    cleanDebugValue(weightedAnimal.salts_animal_farm$getLastComfortTask()),
                    cleanDebugValue(weightedAnimal.salts_animal_farm$getLastComfortTaskResult()),
                    weightedAnimal.salts_animal_farm$getSuccessfulTaskStreak(), weightedAnimal.salts_animal_farm$getFailedTaskStreak(),
                    weightedAnimal.salts_animal_farm$getTotalSuccessfulTasks(), weightedAnimal.salts_animal_farm$getTotalFailedTasks(),
                    weightedAnimal.salts_animal_farm$getFranticTicks(), weightedAnimal.salts_animal_farm$getScareCooldownTicks(),
                    weightedAnimal.salts_animal_farm$getRainExposureTicks()));
        }

        return new FarmDebugDataPayload(entries);
    }

    public static void clear() { ENABLED_PLAYERS.clear(); tickCounter = 0; }

    private static String cleanDebugValue(String value) {
        return value == null || value.isBlank() ? "Null" : value.substring(0, Math.min(value.length(), 128));
    }
}
