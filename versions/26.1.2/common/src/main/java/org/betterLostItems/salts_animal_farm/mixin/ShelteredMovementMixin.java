package org.betterLostItems.salts_animal_farm.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class ShelteredMovementMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 salts_animal_farm$keepDry(Vec3 step, MoverType type, Vec3 original) {
        if (type == MoverType.SELF && (Object) this instanceof Animal animal && animal.level() instanceof ServerLevel) {
            return AnimalWeatherComfort.restrictStep(animal, step);
        }
        return step;
    }
}
