package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(RenderLayer.class)
public abstract class SheepCoatMixin {
    // The wool layer uses a separate texture, but the same animal render pass.
    @ModifyVariable(method = "coloredCutoutModelCopyLayerRender", at = @At("HEAD"), argsOnly = true)
    private static ResourceLocation salts_animal_farm$coat(ResourceLocation texture) {
        return FarmVisuals.sick(texture, FarmVisuals.pass());
    }
}
