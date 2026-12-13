package org.betterLostItems.salts_animal_farm.entity.ai;

import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import java.util.EnumSet;

public class FarmAnimalFranticGoal extends Goal {
    private final Animal animal;
    private final WeightedFarmAnimal weightedAnimal;
    private int repathTicks;
    private boolean hasMoveTarget;
    private FarmWorkScheduler.Navigation movement;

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
        return SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) && weightedAnimal.salts_animal_farm$isFrantic();
    }

    @Override
    public void start() {
        repathTicks = 0;
        moveSomewhere();
    }

    @Override
    public void tick() {
        repathTicks--;

        if (repathTicks <= 0) {
            moveSomewhere();
        }
    }

    @Override
    public void stop() {
        if (movement != null) movement.cancel();
        movement = null;
        hasMoveTarget = false;
        animal.getNavigation().stop();
    }

    private void moveSomewhere() {
        if (movement != null && movement.pending()) { repathTicks = 5; return; }
        repathTicks = Salts_animal_farm.CONFIG.franticRepathTicks() + animal.getRandom().nextInt(Salts_animal_farm.CONFIG.franticRepathTicks() + 1);
        Vec3 target = LandRandomPos.getPos(animal, 10, 5);

        if (target != null) {
            hasMoveTarget = true;
            movement = FarmWorkScheduler.requestMove(animal, target, Salts_animal_farm.CONFIG.franticMoveSpeed(), true);
        } else {
            hasMoveTarget = false;
        }
    }
}
