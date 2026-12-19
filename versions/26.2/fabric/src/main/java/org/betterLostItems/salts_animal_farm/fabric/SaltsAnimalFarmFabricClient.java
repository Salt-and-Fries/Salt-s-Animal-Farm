package org.betterLostItems.salts_animal_farm.fabric;

import org.betterLostItems.salts_animal_farm.FarmParticles;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import org.betterLostItems.salts_animal_farm.client.FarmTeardropProvider;
import net.minecraft.client.particle.SuspendedTownParticle;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientScreens;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientDebug;
import org.betterLostItems.salts_animal_farm.client.FarmScaredSounds;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.network.FarmDebugDataPayload;
import org.betterLostItems.salts_animal_farm.network.OpenConfigScreenPayload;
import org.betterLostItems.salts_animal_farm.network.RenderDebugFarmDataPayload;
import org.betterLostItems.salts_animal_farm.network.ScaredSoundPayload;

public final class SaltsAnimalFarmFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ParticleProviderRegistry.getInstance().register(FarmParticles.HAPPY, SuspendedTownParticle.HappyVillagerProvider::new);
        ParticleProviderRegistry.getInstance().register(FarmParticles.SAD, FarmTeardropProvider::new);
        ClientPlayNetworking.registerGlobalReceiver(OpenConfigScreenPayload.TYPE, (payload, context) ->
                context.client().execute(AnimalFarmClientScreens::openConfigScreen));
        ClientPlayNetworking.registerGlobalReceiver(RenderDebugFarmDataPayload.TYPE, (payload, context) ->
                context.client().execute(() -> AnimalFarmClientDebug.setRenderDebugFarmData(payload.visible())));
        ClientPlayNetworking.registerGlobalReceiver(FarmDebugDataPayload.TYPE, (payload, context) ->
                context.client().execute(() -> AnimalFarmClientDebug.setEntityDebugData(payload.entries())));
        ClientPlayNetworking.registerGlobalReceiver(FarmAnimalStatePayload.TYPE, (payload, context) ->
                context.client().execute(() -> AnimalFarmClientDebug.setEntitySickStates(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScaredSoundPayload.TYPE, (payload, context) ->
                context.client().execute(() -> FarmScaredSounds.play(payload)));
    }
}
