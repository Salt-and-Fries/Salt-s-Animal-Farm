package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;

/** Read-only care information from saved task outcomes, without scanning the world. */
public final class FarmAnimalInspection {
    private FarmAnimalInspection() { }

    public static String requirement(String task) {
        return switch (task) {
            case "shade" -> "Needs a reachable dry spot under cover.";
            case "sunlight", "stars" -> "Needs a reachable dry spot with open sky.";
            case "water" -> "Needs a reachable dry standing spot beside water.";
            case "space" -> "Needs a clear 3x3 area with room away from other mobs.";
            case "friend" -> "Needs another animal of the same entity type nearby.";
            case "light" -> "Needs block light of at least 10 above a reachable standing spot.";
            case "nap" -> "Needs a reachable standing spot on a configured soft block.";
            case "cover" -> "Needs reachable shelter that covers its whole body from rain.";
            default -> "No comfort task recorded yet. Animals try different needs over time.";
        };
    }

    public static void show(ServerPlayer player, Animal animal) {
        WeightedFarmAnimal data = (WeightedFarmAnimal) animal;
        String current = data.salts_animal_farm$getCurrentComfortTask();
        String last = data.salts_animal_farm$getLastComfortTask();
        boolean active = current != null && !current.isBlank();
        player.sendSystemMessage(Component.literal(animal.getType().toShortString() + " | Weight: " + data.salts_animal_farm$getWeight()
                + " | Current task: " + (active ? current : "none")));
        player.sendSystemMessage(Component.literal("Last task: " + last + " | " + data.salts_animal_farm$getLastComfortTaskResult()));
        player.sendSystemMessage(Component.literal(requirement(active ? current : last)));
        if (data.salts_animal_farm$getFranticTicks() > 0 || data.salts_animal_farm$getScareCooldownTicks() > 0)
            player.sendSystemMessage(Component.literal("Recently frightened or hurt. Check for scary mobs and player damage."));
        if (data.salts_animal_farm$getRainExposureTicks() > 0)
            player.sendSystemMessage(Component.literal("Rain exposure: " + data.salts_animal_farm$getRainExposureTicks() + " ticks. Check shelter."));
    }
}
