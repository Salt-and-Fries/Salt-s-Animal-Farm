package org.betterLostItems.salts_animal_farm.client;
import net.minecraft.network.chat.Component;
import java.util.List;

public interface FarmRenderData {
    void salts_animal_farm$setSick(boolean sick);
    boolean salts_animal_farm$isSick();
    void salts_animal_farm$setLines(List<Component> lines);
    List<Component> salts_animal_farm$getLines();
}
