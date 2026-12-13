package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.betterLostItems.salts_animal_farm.client.FarmRenderData;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @ModifyVariable(method = "getRenderType", at = @At("STORE"), ordinal = 0)
    private Identifier salts_animal_farm$skin(Identifier texture, LivingEntityRenderState state,
                                             boolean visible, boolean translucent, boolean glowing) {
        return FarmVisuals.sick(texture, ((FarmRenderData) state).salts_animal_farm$appearance());
    }
}
