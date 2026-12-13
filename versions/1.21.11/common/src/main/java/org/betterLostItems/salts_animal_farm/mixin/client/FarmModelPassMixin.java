package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.betterLostItems.salts_animal_farm.client.FarmRenderData;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelFeatureRenderer.class)
public abstract class FarmModelPassMixin {
    @Inject(method = "renderModel", at = @At("HEAD"))
    private void salts_animal_farm$begin(SubmitNodeStorage.ModelSubmit<?> submit, RenderType type, VertexConsumer buffer, OutlineBufferSource outlines, MultiBufferSource.BufferSource crumbling, CallbackInfo ci) {
        FarmVisuals.begin(submit.state() instanceof FarmRenderData data ? data.salts_animal_farm$appearance() : 0);
    }

    @Inject(method = "renderModel", at = @At("RETURN"))
    private void salts_animal_farm$end(CallbackInfo ci) { FarmVisuals.end(); }
}
