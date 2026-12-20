package org.betterLostItems.salts_animal_farm.neoforge;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.client.FarmTeardropProvider;
import net.minecraft.client.particle.SuspendedTownParticle;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientDebug;
import org.betterLostItems.salts_animal_farm.client.FarmScaredSounds;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientScreens;
import org.betterLostItems.salts_animal_farm.client.config.SaltsAnimalFarmConfigScreen;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.network.FarmDebugDataPayload;
import org.betterLostItems.salts_animal_farm.network.OpenConfigScreenPayload;
import org.betterLostItems.salts_animal_farm.network.RenderDebugFarmDataPayload;
import org.betterLostItems.salts_animal_farm.network.ScaredSoundPayload;

public final class SaltsAnimalFarmNeoForgeClient {
    private SaltsAnimalFarmNeoForgeClient() {
    }

    public static void init(IEventBus modBus, ModContainer modContainer,
                            DeferredHolder<ParticleType<?>, SimpleParticleType> happy,
                            DeferredHolder<ParticleType<?>, SimpleParticleType> sad) {
        var providers = DependentDeferredRegister.createParticleProviders(Salts_animal_farm.MOD_ID);
        providers.registerSpriteRegistration(happy, SuspendedTownParticle.HappyVillagerProvider::new);
        providers.registerSpriteRegistration(sad, FarmTeardropProvider::new);
        providers.register(modBus);
        modBus.addListener(SaltsAnimalFarmNeoForgeClient::registerPayloadHandlers);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> SaltsAnimalFarmConfigScreen.create(parent));
    }

    private static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(OpenConfigScreenPayload.TYPE, (payload, context) ->
                context.enqueueWork(AnimalFarmClientScreens::openConfigScreen));
        event.register(RenderDebugFarmDataPayload.TYPE, (payload, context) ->
                context.enqueueWork(() -> AnimalFarmClientDebug.setRenderDebugFarmData(payload.visible())));
        event.register(FarmDebugDataPayload.TYPE, (payload, context) ->
                context.enqueueWork(() -> AnimalFarmClientDebug.setEntityDebugData(payload.entries())));
        event.register(FarmAnimalStatePayload.TYPE, (payload, context) ->
                context.enqueueWork(() -> AnimalFarmClientDebug.setEntitySickStates(payload)));
        event.register(ScaredSoundPayload.TYPE, (payload, context) ->
                context.enqueueWork(() -> FarmScaredSounds.play(payload)));
    }
}
