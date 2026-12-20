package org.betterLostItems.salts_animal_farm.neoforge;

import org.betterLostItems.salts_animal_farm.FarmParticles;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import org.betterLostItems.salts_animal_farm.client.FarmTeardropProvider;
import net.minecraft.client.particle.SuspendedTownParticle;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientScreens;
import org.betterLostItems.salts_animal_farm.client.config.SaltsAnimalFarmConfigScreen;

public final class SaltsAnimalFarmNeoForgeClient {
    private SaltsAnimalFarmNeoForgeClient() {
    }

    public static void init(IEventBus modBus, ModContainer modContainer) {
        modBus.addListener(SaltsAnimalFarmNeoForgeClient::registerFarmParticles);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> SaltsAnimalFarmConfigScreen.create(parent));
    }

    public static void openConfigScreen() {
        AnimalFarmClientScreens.openConfigScreen();
    }

    private static void registerFarmParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(FarmParticles.HAPPY, SuspendedTownParticle.HappyVillagerProvider::new);
        event.registerSpriteSet(FarmParticles.SAD, FarmTeardropProvider::new);
    }
}
