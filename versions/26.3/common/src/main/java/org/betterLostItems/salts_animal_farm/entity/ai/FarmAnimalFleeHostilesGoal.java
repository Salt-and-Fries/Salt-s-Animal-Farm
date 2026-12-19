package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalThreatCache;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalFearHandler;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import java.util.EnumSet;

public class FarmAnimalFleeHostilesGoal extends Goal {
    private final Animal animal;
    private final WeightedFarmAnimal weightedAnimal;
    private LivingEntity hostile;
    private Vec3 fleePos;
    private FarmWorkScheduler.Navigation movement;
    private long nextSweatTick;
    private long nextCallTick;
    private long nextScanTick;

    public FarmAnimalFleeHostilesGoal(Animal animal) {
        this.animal = animal;
        this.weightedAnimal = (WeightedFarmAnimal) animal;
        setFlags(EnumSet.of(Flag.MOVE));
        scheduleNextScan();
    }

    @Override
    public boolean canUse() {
        if (animal.level().getGameTime() < nextScanTick || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            return false;
        }

        scheduleNextScan();
        hostile = FarmAnimalThreatCache.nearestVisible(animal);

        if (hostile == null) {
            return false;
        }

        fleePos = LandRandomPos.getPosAway(animal, 16, 7, hostile.position());

        if (fleePos == null) {
            return false;
        }

        weightedAnimal.salts_animal_farm$tryHostileScare(Salts_animal_farm.CONFIG.hostileScareCooldownTicks());
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal) && hostile != null && hostile.isAlive() && (movement != null && movement.pending() || !animal.getNavigation().isDone());
    }

    @Override
    public void start() {
        nextCallTick = FarmAnimalFearHandler.firstCallTick(animal);
        movement = FarmWorkScheduler.requestEscape(animal, fleePos, Salts_animal_farm.CONFIG.hostileFleeSpeed());
    }

    @Override
    public void tick() {
        nextSweatTick = FarmWorkScheduler.tickFearSweat(animal, nextSweatTick);
        nextCallTick = FarmAnimalFearHandler.tickScaredSound(animal, nextCallTick);
    }

    @Override
    public void stop() {
        if (movement != null) movement.cancel();
        movement = null;
        hostile = null;
        fleePos = null;
    }

    private void scheduleNextScan() {
        SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
        int randomOffset = config.hostileScanRandomOffsetTicks() <= 0 ? 0 : animal.getRandom().nextInt(config.hostileScanRandomOffsetTicks() + 1);
        nextScanTick = animal.level().getGameTime() + config.hostileScanIntervalTicks() + randomOffset;
    }
}
