package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.platform.SaltsAnimalFarmPlatform;
import java.util.*;

/** Sick-only interest sets; healthy herds perform no per-player entity queries. */
public final class FarmAnimalStateSender {
    private static final Map<Animal, Boolean> SICK = new WeakHashMap<>();
    private static final Map<ServerPlayer, Interest> INTERESTS = new WeakHashMap<>();
    private record Interest(Object dimension, Map<Integer, UUID> entities) { }
    private FarmAnimalStateSender() { }

    public static void track(Animal animal, boolean sick) {
        if (!(animal.level() instanceof ServerLevel)) return;
        if (sick) SICK.put(animal, Boolean.TRUE);
        else SICK.remove(animal);
    }

    public static void onEndServerTick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        SICK.keySet().removeIf(animal -> animal.isRemoved() || !animal.isAlive());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!SaltsAnimalFarmPlatform.canSendState(player)) continue;
            Interest previous = INTERESTS.get(player);
            boolean reset = previous == null || !previous.dimension().equals(player.level().dimension());
            Map<Integer, UUID> current = new HashMap<>();
            if (Salts_animal_farm.CONFIG.modEnabled()) {
                var area = player.getBoundingBox().inflate(64.0D);
                for (Animal animal : SICK.keySet()) {
                    if (animal.level() == player.level() && animal.isAlive() && !animal.isRemoved()
                            && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) && animal.getBoundingBox().intersects(area)) {
                        current.put(animal.getId(), animal.getUUID());
                    }
                }
            }
            List<FarmAnimalStatePayload.Entry> changes = new ArrayList<>();
            if (!reset) for (int id : previous.entities().keySet()) {
                if (!current.containsKey(id)) changes.add(new FarmAnimalStatePayload.Entry(id, false));
            }
            for (var entry : current.entrySet()) {
                if (reset || !entry.getValue().equals(previous.entities().get(entry.getKey())))
                    changes.add(new FarmAnimalStatePayload.Entry(entry.getKey(), true));
            }
            boolean delivered = true;
            if (changes.isEmpty() && reset) delivered = SaltsAnimalFarmPlatform.trySend(player, new FarmAnimalStatePayload(true, List.of()));
            for (int offset = 0; offset < changes.size(); offset += 256) {
                delivered &= SaltsAnimalFarmPlatform.trySend(player, new FarmAnimalStatePayload(reset && offset == 0,
                        List.copyOf(changes.subList(offset, Math.min(changes.size(), offset + 256)))));
            }
            if (delivered) INTERESTS.put(player, new Interest(player.level().dimension(), current));
        }
    }

    public static void onPlayerDisconnect(ServerPlayer player) { INTERESTS.remove(player); }
    public static void clear() { SICK.clear(); INTERESTS.clear(); }
}
