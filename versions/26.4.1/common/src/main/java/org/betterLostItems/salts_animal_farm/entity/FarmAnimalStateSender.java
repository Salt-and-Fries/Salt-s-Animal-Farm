package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload.Entry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.platform.SaltsAnimalFarmPlatform;
import java.util.*;

/** Use the level's spatial index once per nearby player per update, including stationary animals. */
public final class FarmAnimalStateSender {
    private static final Map<ServerPlayer, Interest> INTERESTS = new WeakHashMap<>();
    private record Interest(Object dimension, Object config, Map<Integer, Entry> entities) { }
    private FarmAnimalStateSender() { }

    public static void onEndServerTick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        var config = Salts_animal_farm.CONFIG;
        List<String> types = null;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!SaltsAnimalFarmPlatform.canSendState(player)) continue;
            Interest previous = INTERESTS.get(player);
            boolean reset = previous == null || previous.config() != config
                    || !previous.dimension().equals(player.level().dimension());
            if (reset && types == null) types = SaltsAnimalFarmConfigLists.configuredTypes();
            Map<Integer, Entry> current = new HashMap<>();
            List<Entry> changes = new ArrayList<>();
            if (Salts_animal_farm.CONFIG.modEnabled()) {
                var area = player.getBoundingBox().inflate(64.0D);
                int maximum = Salts_animal_farm.CONFIG.effectiveValues(player.level()).maximumWeight();
                for (Animal animal : player.level().getEntities(EntityTypeTest.forClass(Animal.class), area,
                        a -> a.isAlive() && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(a))) {
                    int visual = Entry.visualFor(((WeightedFarmAnimal) animal).salts_animal_farm$getWeight(), maximum);
                    if (visual == 0) continue;
                    int id = animal.getId();
                    Entry entry = reset ? null : previous.entities().get(id);
                    if (entry == null || entry.visual() != visual) {
                        entry = new Entry(id, visual);
                        changes.add(entry);
                    }
                    current.put(id, entry);
                }
            }
            if (!reset) for (int id : previous.entities().keySet()) {
                if (!current.containsKey(id)) changes.add(new Entry(id, 0));
            }
            boolean delivered = true;
            if (changes.isEmpty() && reset) delivered = SaltsAnimalFarmPlatform.trySend(player, new FarmAnimalStatePayload(true, List.of(), types));
            for (int offset = 0; offset < changes.size(); offset += 256) {
                delivered &= SaltsAnimalFarmPlatform.trySend(player, new FarmAnimalStatePayload(reset && offset == 0,
                        List.copyOf(changes.subList(offset, Math.min(changes.size(), offset + 256))), reset && offset == 0 ? types : List.of()));
            }
            if (delivered) INTERESTS.put(player, new Interest(player.level().dimension(), config, current));
        }
    }

    public static void onPlayerDisconnect(ServerPlayer player) { INTERESTS.remove(player); }
    public static void clear() { INTERESTS.clear(); }
}
