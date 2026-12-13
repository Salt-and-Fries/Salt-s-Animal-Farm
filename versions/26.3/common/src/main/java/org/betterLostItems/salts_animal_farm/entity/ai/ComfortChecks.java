package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.api.WeightedFarmAnimal;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalThreatCache;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;
import org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal.ComfortTask;

final class ComfortChecks {
    private ComfortChecks() { }

    static boolean danger(Animal animal) {
        return animal.hurtTime > 0 || ((WeightedFarmAnimal) animal).salts_animal_farm$isFrantic()
                || FarmAnimalThreatCache.hasVisibleScaryMob(animal);
    }

    // GroundPathNavigation rejects every path while airborne, including just after
    // teleporting. Wait for footing before spending a path credit or suppressing a hint.
    static boolean canPlanRoute(Animal animal) {
        return animal.onGround() || !(animal.getNavigation() instanceof GroundPathNavigation)
                || animal.isInLiquid() || animal.isPassenger();
    }

    static boolean standable(Animal animal, BlockPos pos) {
        Level level = animal.level();
        return level.isInWorldBounds(pos) && neighborhoodLoaded(level, pos)
                && passable(level, pos) && passable(level, pos.above())
                && level.getFluidState(pos.below()).isEmpty()
                && animal.getNavigation().isStableDestination(pos);
    }

    /** Completion always uses the animal's live position and surroundings. */
    static boolean satisfied(Animal animal, ComfortTask task) {
        Level level = animal.level();
        BlockPos pos = animal.blockPosition();
        return switch (task) {
            case FRIEND -> ComfortFriends.nearby(animal);
            case COVER -> {
                AABB box = animal.getBoundingBox();
                yield level.hasChunksAt((int) Math.floor(box.minX), (int) Math.floor(box.minZ),
                        (int) Math.floor(box.maxX), (int) Math.floor(box.maxZ))
                        && AnimalWeatherComfort.isFullyCovered(animal);
            }
            case NAP -> {
                // Carpets support the animal inside its feet block. Full blocks support it from below.
                BlockPos support = animal.getOnPos();
                yield animal.onGround() && support.getX() == pos.getX() && support.getZ() == pos.getZ()
                        && level.isLoaded(support)
                        && SaltsAnimalFarmConfigLists.isSoftBlock(level.getBlockState(support));
            }
            case WATER -> animal.isInWater() || matches(animal, task, pos);
            default -> matches(animal, task, pos);
        };
    }

    static boolean matches(Animal animal, ComfortTask task, BlockPos pos) {
        Level level = animal.level();
        if (!level.isLoaded(pos)) return false;
        return switch (task) {
            case SHADE -> !sky(level, pos);
            case SUNLIGHT, STARS -> sky(level, pos);
            case LIGHT -> level.getBrightness(LightLayer.BLOCK, pos.above()) >= 10;
            case NAP -> {
                BlockState feet = level.getBlockState(pos);
                yield SaltsAnimalFarmConfigLists.isSoftBlock(feet.getCollisionShape(level, pos).isEmpty()
                        ? level.getBlockState(pos.below()) : feet);
            }
            case WATER -> neighborhoodLoaded(level, pos) && waterNearby(level, pos);
            case SPACE -> neighborhoodLoaded(level, pos) && openSpace(animal, pos);
            case COVER -> coveredFootprint(animal, pos);
            case FRIEND -> false; // A friend target also needs a live entity.
        };
    }

    private static boolean neighborhoodLoaded(Level level, BlockPos pos) {
        int x = pos.getX(), z = pos.getZ();
        return level.hasChunksAt(x - 1, z - 1, x + 1, z + 1);
    }

    private static boolean passable(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return true;
        return state.getFluidState().isEmpty() && (state.canBeReplaced()
                || state.isPathfindable(PathComputationType.LAND) || state.getCollisionShape(level, pos).isEmpty());
    }

    private static boolean sky(Level level, BlockPos pos) {
        return openSky(level, pos.above()) || openSky(level, pos.above(2));
    }

    private static boolean openSky(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.isAir() || state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty())
                && level.canSeeSky(pos);
    }

    private static boolean coveredFootprint(Animal animal, BlockPos pos) {
        Level level = animal.level();
        if (!covered(level, pos)) return false;
        AABB box = animal.getBoundingBox();
        double halfX = Math.max(0.05D, (box.maxX - box.minX) * 0.5D - 0.05D);
        double halfZ = Math.max(0.05D, (box.maxZ - box.minZ) * 0.5D - 0.05D);
        if (halfX < 0.5D && halfZ < 0.5D) return true;
        double x = pos.getX() + 0.5D, z = pos.getZ() + 0.5D;
        int y = pos.getY();
        return covered(level, BlockPos.containing(x - halfX, y, z - halfZ))
                && covered(level, BlockPos.containing(x - halfX, y, z + halfZ))
                && covered(level, BlockPos.containing(x + halfX, y, z - halfZ))
                && covered(level, BlockPos.containing(x + halfX, y, z + halfZ));
    }

    private static boolean covered(Level level, BlockPos pos) {
        return level.isLoaded(pos) && !sky(level, pos) && AnimalWeatherComfort.isCoveredAt(level, pos)
                && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty()
                && level.getFluidState(pos.below()).isEmpty();
    }

    /** A swimmer can drink immediately, but other animals need a dry bank to walk to. */
    static BlockPos waterAccess(Animal animal) {
        BlockPos pos = animal.blockPosition();
        if (!animal.isInWater() || standable(animal, pos)) return pos;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction);
            if (standable(animal, side) && waterNearby(animal.level(), side)) return side;
            BlockPos bank = side.above();
            if (standable(animal, bank) && waterNearby(animal.level(), bank)) return bank;
        }
        return null;
    }

    private static boolean waterNearby(Level level, BlockPos pos) {
        if (exposedWater(level, pos)) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction);
            BlockState state = level.getBlockState(side);
            // A fence, slab or other obstruction can be waterlogged or sit above water.
            if (!state.getCollisionShape(level, side).isEmpty()) continue;
            if (state.getFluidState().typeHolder().is(FluidTags.WATER) || exposedWater(level, side.below())) return true;
        }
        return false;
    }

    private static boolean exposedWater(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().typeHolder().is(FluidTags.WATER) && state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean openSpace(Animal animal, BlockPos pos) {
        Level level = animal.level();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                cursor.set(pos.getX() + x, pos.getY(), pos.getZ() + z);
                if (!passable(level, cursor) || !passable(level, cursor.move(Direction.UP))) return false;
            }
        }

        // One early-exit query preserves the taller clearance for animals.
        AABB area = new AABB(pos).inflate(1.0D);
        AABB mobArea = area.deflate(0.0D, 0.5D, 0.0D);
        return !level.hasEntities(EntityTypeTest.forClass(Mob.class), area, mob ->
                mob != animal && mob.isAlive() && (mob instanceof Animal || mob.getBoundingBox().intersects(mobArea)));
    }
}
