package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;

/** Read-only care information from saved task outcomes, without scanning the world. */
public final class FarmAnimalInspection {
    private FarmAnimalInspection() { }

    private static boolean recorded(String value) {
        return value != null && !value.isBlank() && !"null".equalsIgnoreCase(value);
    }

    public static String lastTaskSummary(String task, String result) {
        if (!recorded(task)) return "No previous comfort task recorded.";
        return "Last task: " + task + (recorded(result) ? " | " + result : "");
    }

    public static String careHint(String current, String last) {
        boolean active = recorded(current);
        String task = active ? current : last;
        if (!recorded(task)) return "";
        String requirement = switch (task) {
            case "shade" -> "a dry spot under cover";
            case "sunlight", "stars" -> "a dry spot with open sky";
            case "water" -> "a dry standing spot beside water";
            case "space" -> "a clear 3x3 area away from other mobs";
            case "friend" -> "another animal of the same species nearby";
            case "light" -> "block light of at least 10 above a standing spot";
            case "nap" -> "a soft block the animal can stand on";
            case "cover" -> "shelter that keeps the animal's whole body dry";
            default -> "";
        };
        if (requirement.isEmpty()) return "";
        return (active ? "This task needs " : "The last task needed ") + requirement + ".";
    }

    public static void show(ServerPlayer player, Animal animal) {
        show(player, animal, true);
    }

    public static void show(ServerPlayer player, Animal animal, boolean includeWeight) {
        WeightedFarmAnimal data = (WeightedFarmAnimal) animal;
        String current = data.salts_animal_farm$getCurrentComfortTask();
        String last = data.salts_animal_farm$getLastComfortTask();
        player.sendSystemMessage(Component.empty().append(animal.getDisplayName())
                .append((includeWeight ? " | Weight: " + data.salts_animal_farm$getWeight() : "")
                        + " | Current task: " + (recorded(current) ? current : "none")));
        player.sendSystemMessage(Component.literal(lastTaskSummary(last, data.salts_animal_farm$getLastComfortTaskResult())));
        String hint = careHint(current, last);
        if (!hint.isEmpty()) player.sendSystemMessage(Component.literal(hint));
        if (data.salts_animal_farm$getFranticTicks() > 0 || data.salts_animal_farm$getScareCooldownTicks() > 0)
            player.sendSystemMessage(Component.literal("Recently frightened or hurt. Check for scary mobs and player damage."));
        if (data.salts_animal_farm$getRainExposureTicks() > 0)
            player.sendSystemMessage(Component.literal("Rain exposure: " + data.salts_animal_farm$getRainExposureTicks() + " ticks. Check shelter."));
    }
}
