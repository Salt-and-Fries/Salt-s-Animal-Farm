package org.betterLostItems.salts_animal_farm.mixin;

import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalGoals;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobMixin {
    @Shadow
    @Final
    protected GoalSelector goalSelector;

    @org.spongepowered.asm.mixin.Unique
    private boolean salts_animal_farm$goalsAdded;

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void salts_animal_farm$addFarmAnimalGoals(CallbackInfo ci) {
        if (!salts_animal_farm$goalsAdded && (Object) this instanceof Animal animal
                && animal.level() instanceof ServerLevel
                && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            salts_animal_farm$goalsAdded = true;
            FarmAnimalGoals.addGoals(animal, goalSelector);
        }
    }
}
