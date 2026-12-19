package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Find one short exploration walk after a local comfort search runs out of targets. */
final class ComfortWander implements FarmWorkScheduler.Work {
    private static final int[][] DIRECTIONS = {
            {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}
    };
    private static final int[] HEIGHTS = {0, 1, -1};
    private final Animal animal;
    private final Level level;
    private final SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
    private final BlockPos origin;
    private final BlockPos previousOrigin;
    private final int distance;
    private final int firstDirection;
    private final List<BlockPos> options = new ArrayList<>(DIRECTIONS.length);
    private BlockPos tip;
    private int direction;
    private int height;
    private int next;
    private int pathsLeft = Math.min(3, config.comfortMaxPathChecksPerSearch());
    private boolean done;
    private boolean cancelled;
    private Path path;
    private BlockPos result;

    ComfortWander(Animal animal, BlockPos previousOrigin, int radius, int attempt) {
        this.animal = animal;
        level = animal.level();
        origin = tip = animal.blockPosition().immutable();
        this.previousOrigin = previousOrigin;
        distance = net.minecraft.util.Mth.clamp(radius + attempt - 1, 6, 10);
        firstDirection = animal.getRandom().nextInt(DIRECTIONS.length);
    }

    boolean done() { return done; }
    boolean cancelled() { return cancelled; }
    Path path() { return path; }
    BlockPos result() { return result; }
    BlockPos origin() { return origin; }

    void cancel() {
        cancelled = done = true;
        result = null;
        path = null;
    }

    @Override
    public boolean advance(FarmWorkScheduler budget) {
        if (done) return true;
        BlockPos current = animal.blockPosition();
        if (level != animal.level() || config != Salts_animal_farm.CONFIG || !animal.isAlive() || animal.isRemoved()
                || origin.distSqr(current) > 4.0D || !SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal)) {
            cancel();
            return true;
        }
        for (int i = 0; i < 32 && direction < DIRECTIONS.length; i++) {
            if (!budget.candidate()) return false;
            probe();
        }
        if (direction < DIRECTIONS.length) return false;
        while (next < options.size() && pathsLeft > 0) {
            if (!budget.candidate()) return false;
            BlockPos destination = options.get(next);
            if (!makesProgress(current, destination) || !animal.isWithinRestriction(destination)
                    || !ComfortChecks.standable(animal, destination)) {
                next++;
                continue;
            }
            if (!ComfortChecks.canPlanRoute(animal) || !budget.path(false)) return false;
            next++;
            pathsLeft--;
            Path route = animal.getNavigation().createPath(destination, 0);
            if (safeRoute(route, destination)) {
                path = route;
                result = destination;
                return done = true;
            }
            break; // Yield after one path check, even if the server has budget left.
        }
        return done = pathsLeft == 0 || next == options.size();
    }

    /** Advance one height probe. Keep the last dry step before a fence or drop in a small pen. */
    private void probe() {
        int[] step = DIRECTIONS[(firstDirection + direction) % DIRECTIONS.length];
        BlockPos pos = tip.offset(step[0], HEIGHTS[height], step[1]);
        if (animal.isWithinRestriction(pos) && ComfortChecks.standable(animal, pos)) {
            tip = pos;
            height = 0;
            int steps = step[0] == 0 || step[1] == 0 ? distance : (int) Math.round(distance / Math.sqrt(2));
            if (Math.abs(tip.getX() - origin.getX()) < steps && Math.abs(tip.getZ() - origin.getZ()) < steps
                    && Math.abs(tip.getY() - origin.getY()) < steps) return;
        } else if (++height < HEIGHTS.length) {
            return;
        }
        if (makesProgress(origin, tip)) options.add(tip);
        tip = origin;
        height = 0;
        if (++direction == DIRECTIONS.length) {
            options.sort(Comparator.comparingInt(this::score).reversed());
        }
    }

    private boolean makesProgress(BlockPos from, BlockPos to) {
        return horizontalSqr(from, to) >= 4 && (previousOrigin == null
                || horizontalSqr(previousOrigin, to) > horizontalSqr(previousOrigin, from));
    }

    private int score(BlockPos pos) {
        int distanceSqr = horizontalSqr(origin, pos);
        return previousOrigin == null ? distanceSqr : distanceSqr + horizontalSqr(previousOrigin, pos);
    }

    private static int horizontalSqr(BlockPos a, BlockPos b) {
        int dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private static boolean safeRoute(Path route, BlockPos destination) {
        if (route == null || !route.canReach() || route.getEndNode() == null
                || !route.getEndNode().asBlockPos().equals(destination) || route.getNodeCount() > 16) return false;
        // Vanilla can find a detour through water even when the sampled line was dry.
        for (int i = 1; i < route.getNodeCount(); i++) {
            BlockPathTypes type = route.getNode(i).type;
            if (type != BlockPathTypes.WALKABLE && type != BlockPathTypes.WALKABLE_DOOR && type != BlockPathTypes.WATER_BORDER) return false;
        }
        return true;
    }
}
