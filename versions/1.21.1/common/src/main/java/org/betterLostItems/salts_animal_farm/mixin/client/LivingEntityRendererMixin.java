package org.betterLostItems.salts_animal_farm.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void salts_animal_farm$begin(LivingEntity animal, float yaw, float tick, PoseStack poses, MultiBufferSource buffers,
                                         int light, CallbackInfo ci) {
        FarmVisuals.begin(FarmVisuals.appearance(animal));
    }

    @ModifyVariable(method = "getRenderType", at = @At("STORE"), ordinal = 0)
    private ResourceLocation salts_animal_farm$skin(ResourceLocation texture, LivingEntity animal,
                                                    boolean visible, boolean translucent, boolean glowing) {
        return FarmVisuals.sick(texture, FarmVisuals.pass());
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void salts_animal_farm$end(CallbackInfo ci) { FarmVisuals.end(); }
}
