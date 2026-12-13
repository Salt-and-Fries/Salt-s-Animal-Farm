package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityModelSet.class)
public abstract class FarmLayersMixin {
    @Inject(method = "bakeLayer", at = @At("RETURN"))
    private void salts_animal_farm$track(ModelLayerLocation layer, CallbackInfoReturnable<ModelPart> cir) {
        FarmVisuals.track(layer.getModel(), cir.getReturnValue());
    }
}
