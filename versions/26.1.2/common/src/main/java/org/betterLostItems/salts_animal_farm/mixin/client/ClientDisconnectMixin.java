package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientDebug;
import org.betterLostItems.salts_animal_farm.client.config.UiMemo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientDisconnectMixin {
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void salts_animal_farm$clearDisconnectedState(CallbackInfo ci) {
        AnimalFarmClientDebug.disconnect();
        UiMemo.clearWorld();
    }
}
