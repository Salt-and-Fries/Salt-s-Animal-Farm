package org.betterLostItems.salts_animal_farm.mixin.client;

import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientDebug;

import net.minecraft.client.Minecraft;
import org.betterLostItems.salts_animal_farm.client.config.UiMemo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public abstract class MinecraftReloadMixin {
    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("RETURN"))
    private void salts_animal_farm$invalidateCatalogs(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        cir.getReturnValue().thenRun(() -> {
            UiMemo.invalidate();
            org.betterLostItems.salts_animal_farm.client.FarmVisuals.clear();
        });
    }
    @Inject(method = "setLevel", at = @At("HEAD"))
    private void salts_animal_farm$resetClientState(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        AnimalFarmClientDebug.reset();
        UiMemo.clearWorld();
    }
}
