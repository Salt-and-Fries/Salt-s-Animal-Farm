package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.FarmParticles;
import org.betterLostItems.salts_animal_farm.entity.FarmFeedbackLimiter;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.mixin.LivingEntitySoundAccessor;

final class ComfortFeedback {
    private ComfortFeedback() {
    }

    static void success(Animal animal) {
        if (!FarmFeedbackLimiter.allow(animal)) return;
        if (animal.level() instanceof ServerLevel level) {
            level.sendParticles(
                    FarmParticles.HAPPY,
                    animal.getX(),
                    animal.getY() + animal.getBbHeight() + 0.25D,
                    animal.getZ(),
                    8,
                    0.35D,
                    0.25D,
                    0.35D,
                    0.02D
            );
        }

        animal.playAmbientSound();
    }

    static void failure(Animal animal) {
        if (!FarmFeedbackLimiter.allow(animal)) return;
        FarmWorkScheduler.startSweat(animal);
        animal.playSound(((LivingEntitySoundAccessor) animal).salts_animal_farm$getHurtSound(animal.damageSources().generic()));
    }
}
