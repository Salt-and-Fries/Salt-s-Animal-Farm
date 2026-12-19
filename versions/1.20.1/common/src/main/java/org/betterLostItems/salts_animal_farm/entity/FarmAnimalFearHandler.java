package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.network.ScaredSoundPayload;
import org.betterLostItems.salts_animal_farm.platform.SaltsAnimalFarmPlatform;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class FarmAnimalFearHandler {
    private FarmAnimalFearHandler() {
    }

    public static void afterDamage(LivingEntity entity, DamageSource source, float damageTaken) {
        if (!(entity instanceof Animal animal) || !entity.isAlive() || damageTaken <= 0.0F || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            return;
        }

        if (source.getEntity() instanceof Player && Salts_animal_farm.CONFIG.effectiveValues(animal.level()).loseWeightWhenHitByPlayer()) {
            frighten(animal, 2, Salts_animal_farm.CONFIG.franticDurationTicks());
        }
    }

    public static void afterDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level) || !(entity instanceof Animal killedAnimal) || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(killedAnimal)) {
            return;
        }

        if (source.getEntity() instanceof Player && Salts_animal_farm.CONFIG.effectiveValues(level).loseWeightWhenWitnessingAnimalDeath()) {
            panicWitnesses(level, killedAnimal);
        }
    }

    private static void panicWitnesses(ServerLevel level, Animal killedAnimal) {
        int radius = Salts_animal_farm.CONFIG.killWitnessRadius();
        AABB area = killedAnimal.getBoundingBox().inflate(radius);
        List<Animal> witnesses = new ArrayList<>();
        level.getEntities(
                EntityTypeTest.forClass(Animal.class),
                area,
                witness -> witness != killedAnimal && witness.isAlive() && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(witness),
                witnesses,
                Salts_animal_farm.CONFIG.maxKillWitnesses()
        );

        for (Animal witness : witnesses) {
            if (witness.getSensing().hasLineOfSight(killedAnimal)) {
                frighten(witness, 2, Salts_animal_farm.CONFIG.franticDurationTicks());
            }
        }
    }

    public static void frighten(Animal animal, int weightLoss, int franticTicks) {
        if (!(animal instanceof WeightedFarmAnimal weightedAnimal) || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            return;
        }

        weightedAnimal.salts_animal_farm$addWeight(-weightLoss);
        weightedAnimal.salts_animal_farm$resetComfortStreak();
        weightedAnimal.salts_animal_farm$startFrantic(franticTicks);
    }

    /** Stagger witnesses without consuming randomness from movement or loot. */
    public static long firstCallTick(Animal animal) {
        return animal.level().getGameTime() + ThreadLocalRandom.current().nextInt(13);
    }

    public static long tickScaredSound(Animal animal, long nextTick) {
        long now = animal.level().getGameTime();
        if (now < nextTick) return nextTick;
        var config = Salts_animal_farm.CONFIG;
        if (config.enableScaredSounds() && !animal.isSilent() && animal.level() instanceof ServerLevel level) {
            ScaredSoundPayload call = null;
            for (ServerPlayer listener : level.players()) {
                if (listener.distanceToSqr(animal) >= 16 * 16) continue;
                if (call == null) {
                    if (!FarmFeedbackLimiter.allow(animal)) break;
                    call = new ScaredSoundPayload(animal.getId(), config.maxSimultaneousScaredSounds());
                }
                SaltsAnimalFarmPlatform.trySend(listener, call);
            }
        }
        return now + ThreadLocalRandom.current().nextInt(30, 71);
    }

    public static boolean isPlayerCaused(DamageSource source) {
        Entity sourceEntity = source.getEntity();
        return sourceEntity instanceof Player;
    }
}
