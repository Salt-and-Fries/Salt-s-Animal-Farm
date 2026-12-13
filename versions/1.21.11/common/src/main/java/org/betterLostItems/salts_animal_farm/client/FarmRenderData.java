package org.betterLostItems.salts_animal_farm.client;
import net.minecraft.network.chat.Component;
import java.util.List;

public interface FarmRenderData {
    int salts_animal_farm$appearance();
    void salts_animal_farm$setAppearance(int flags);
    void salts_animal_farm$setLines(List<Component> lines);
    List<Component> salts_animal_farm$getLines();
}
