package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalFearHandler;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import java.util.EnumSet;

public class FarmAnimalFranticGoal extends Goal {
    private final Animal animal;
    private final WeightedFarmAnimal weightedAnimal;
    private long nextRepathTick;
    private FarmWorkScheduler.Navigation movement;
    private long nextSweatTick;
    private long nextCallTick;

    public FarmAnimalFranticGoal(Animal animal) {
        this.animal = animal;
        this.weightedAnimal = (WeightedFarmAnimal) animal;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) && weightedAnimal.salts_animal_farm$isFrantic();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        nextCallTick = FarmAnimalFearHandler.firstCallTick(animal);
        moveSomewhere(animal.level().getGameTime());
    }

    @Override
    public void tick() {
        nextSweatTick = FarmWorkScheduler.tickFearSweat(animal, nextSweatTick);
        nextCallTick = FarmAnimalFearHandler.tickScaredSound(animal, nextCallTick);
        long now = animal.level().getGameTime();
        if (now >= nextRepathTick) {
            moveSomewhere(now);
        }
    }

    @Override
    public void stop() {
        if (movement != null) movement.cancel();
        movement = null;
        animal.getNavigation().stop();
    }

    private void moveSomewhere(long now) {
        if (movement != null && movement.pending()) {
            nextRepathTick = now + 5;
            return;
        }
        int interval = Salts_animal_farm.CONFIG.franticRepathTicks();
        nextRepathTick = now + interval + animal.getRandom().nextInt(interval + 1);
        Vec3 target = LandRandomPos.getPos(animal, 10, 5);

        movement = target == null ? null
                : FarmWorkScheduler.requestEscape(animal, target, Salts_animal_farm.CONFIG.franticMoveSpeed());
    }
}
