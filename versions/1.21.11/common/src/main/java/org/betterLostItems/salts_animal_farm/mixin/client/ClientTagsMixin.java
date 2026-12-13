package org.betterLostItems.salts_animal_farm.mixin.client;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.betterLostItems.salts_animal_farm.client.config.UiMemo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientTagsMixin {
    @Inject(method = "handleUpdateTags", at = @At("RETURN"))
    private void salts_animal_farm$invalidateTagCatalogs(CallbackInfo ci) { UiMemo.invalidate(); }
}
