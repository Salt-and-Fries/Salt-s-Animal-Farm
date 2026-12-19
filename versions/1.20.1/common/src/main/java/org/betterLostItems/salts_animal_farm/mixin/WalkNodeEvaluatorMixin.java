package org.betterLostItems.salts_animal_farm.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.betterLostItems.salts_animal_farm.entity.ShelterPlaces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WalkNodeEvaluator.class)
public abstract class WalkNodeEvaluatorMixin {
    @Unique
    private boolean salts_animal_farm$dryPath;
    @Unique
    private ShelterPlaces salts_animal_farm$places;
    @Unique
    private long salts_animal_farm$pathTick;

    // One synchronous path search has one owner. Resolve its weather and danger
    // policy once, then check only the candidate footprint for each new node.
    @Inject(method = "prepare", at = @At("TAIL"))
    private void salts_animal_farm$beginPath(PathNavigationRegion region, Mob mob, CallbackInfo ci) {
        salts_animal_farm$dryPath = mob instanceof Animal animal && animal.level() instanceof ServerLevel
                && AnimalWeatherComfort.shouldAvoidRain(animal);
        if (!salts_animal_farm$dryPath && mob.level() instanceof ServerLevel level
                && mob instanceof WeightedFarmAnimal farm && "cover".equals(farm.salts_animal_farm$getCurrentComfortTask())) {
            salts_animal_farm$pathTick = level.getGameTime();
            salts_animal_farm$places = ShelterPlaces.withCrowds(level, salts_animal_farm$pathTick);
        } else {
            salts_animal_farm$places = null;
        }
    }

    @Inject(method = "done", at = @At("HEAD"))
    private void salts_animal_farm$endPath(CallbackInfo ci) {
        salts_animal_farm$dryPath = false;
        salts_animal_farm$places = null;
    }

    @Inject(method = "getNeighbors", at = @At("RETURN"))
    private void salts_animal_farm$avoidCrowds(Node[] neighbors, Node current, CallbackInfoReturnable<Integer> cir) {
        if (salts_animal_farm$places == null) return;
        for (int i = 0; i < cir.getReturnValueI(); i++) {
            Node node = neighbors[i];
            if (node.costMalus >= 0.0F && node.costMalus < 8.0F
                    && salts_animal_farm$places.crowded(node.x, node.y, node.z, salts_animal_farm$pathTick)) {
                node.costMalus = 8.0F;
            }
        }
    }

    @Inject(method = "getBlockPathType(Lnet/minecraft/world/level/BlockGetter;IIILnet/minecraft/world/entity/Mob;)Lnet/minecraft/world/level/pathfinder/BlockPathTypes;", at = @At("HEAD"), cancellable = true)
    private void salts_animal_farm$keepShelteredAnimalsOnDryPaths(
            BlockGetter level,
            int x,
            int y,
            int z,
            Mob mob,
            CallbackInfoReturnable<BlockPathTypes> cir
    ) {
        if (salts_animal_farm$dryPath && mob instanceof Animal animal
                && !AnimalWeatherComfort.roofAtNode(animal, x, y, z)) {
            cir.setReturnValue(BlockPathTypes.BLOCKED);
        }
    }
}
