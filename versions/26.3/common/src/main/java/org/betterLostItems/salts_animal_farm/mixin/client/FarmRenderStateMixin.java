package org.betterLostItems.salts_animal_farm.mixin.client;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.betterLostItems.salts_animal_farm.client.FarmRenderData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import java.util.List;

@Mixin(EntityRenderState.class)
public abstract class FarmRenderStateMixin implements FarmRenderData {
    @Unique private int salts_animal_farm$flags;
    public int salts_animal_farm$appearance() { return salts_animal_farm$flags; }
    public void salts_animal_farm$setAppearance(int flags) { salts_animal_farm$flags = flags; }
    @Unique private volatile List<Component> salts_animal_farm$lines = List.of();
    public void salts_animal_farm$setLines(List<Component> lines) { salts_animal_farm$lines = lines; }
    public List<Component> salts_animal_farm$getLines() { return salts_animal_farm$lines; }
}
