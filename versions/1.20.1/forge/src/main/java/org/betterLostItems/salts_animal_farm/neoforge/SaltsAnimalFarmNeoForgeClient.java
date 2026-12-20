package org.betterLostItems.salts_animal_farm.neoforge;

import org.betterLostItems.salts_animal_farm.FarmParticles;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import org.betterLostItems.salts_animal_farm.client.FarmTeardropProvider;
import net.minecraft.client.particle.SuspendedTownParticle;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import org.betterLostItems.salts_animal_farm.client.config.SaltsAnimalFarmConfigScreen;

public final class SaltsAnimalFarmNeoForgeClient {
    private SaltsAnimalFarmNeoForgeClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(SaltsAnimalFarmNeoForgeClient::registerFarmParticles);
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> SaltsAnimalFarmConfigScreen.create(parent))
        );
    }

    private static void registerFarmParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(FarmParticles.HAPPY, SuspendedTownParticle.HappyVillagerProvider::new);
        event.registerSpriteSet(FarmParticles.SAD, FarmTeardropProvider::new);
    }
}
