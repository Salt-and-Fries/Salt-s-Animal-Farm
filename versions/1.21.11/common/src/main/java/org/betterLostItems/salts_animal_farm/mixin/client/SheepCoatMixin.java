package org.betterLostItems.salts_animal_farm.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.resources.Identifier;
import org.betterLostItems.salts_animal_farm.client.FarmRenderData;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(RenderLayer.class)
public abstract class SheepCoatMixin {
    // Wool and undercoat bypass the base skin renderer. Keep vanilla dye colors and shearing.
    @ModifyVariable(method = "coloredCutoutModelCopyLayerRender", at = @At("HEAD"), argsOnly = true)
    private static Identifier salts_animal_farm$coat(Identifier texture, Model<?> model, Identifier original,
            PoseStack pose, SubmitNodeCollector collector, int light, LivingEntityRenderState state, int color, int order) {
        if (!(state instanceof SheepRenderState)) return texture;
        return FarmVisuals.sick(texture, ((FarmRenderData) state).salts_animal_farm$appearance());
    }
}
