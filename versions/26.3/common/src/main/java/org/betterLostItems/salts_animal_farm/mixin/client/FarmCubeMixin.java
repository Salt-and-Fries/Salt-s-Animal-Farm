package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.betterLostItems.salts_animal_farm.client.FarmBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(ModelPart.Cube.class)
public abstract class FarmCubeMixin implements FarmBox.Source {
    @Unique private FarmBox salts_animal_farm$box;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void salts_animal_farm$rememberUV(int u, int v, float x, float y, float z, float w, float h, float d,
            float dx, float dy, float dz, boolean mirror, float tw, float th, Set<Direction> faces, CallbackInfo ci) {
        if (faces.size() == 6 && w > 0 && h > 0 && d > 0)
            salts_animal_farm$box = new FarmBox(u, v, dx, dy, dz, mirror, tw, th);
    }

    @Override public FarmBox salts_animal_farm$box() { return salts_animal_farm$box; }
}
