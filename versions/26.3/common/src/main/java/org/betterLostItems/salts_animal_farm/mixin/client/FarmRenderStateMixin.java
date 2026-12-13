package org.betterLostItems.salts_animal_farm.mixin.client;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.betterLostItems.salts_animal_farm.client.FarmRenderData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import java.util.List;

@Mixin(EntityRenderState.class)
public abstract class FarmRenderStateMixin implements FarmRenderData {
    @Unique private volatile boolean salts_animal_farm$sick;
    @Unique private volatile List<Component> salts_animal_farm$lines = List.of();
    public void salts_animal_farm$setSick(boolean sick) { salts_animal_farm$sick = sick; }
    public boolean salts_animal_farm$isSick() { return salts_animal_farm$sick; }
    public void salts_animal_farm$setLines(List<Component> lines) { salts_animal_farm$lines = lines; }
    public List<Component> salts_animal_farm$getLines() { return salts_animal_farm$lines; }
}
