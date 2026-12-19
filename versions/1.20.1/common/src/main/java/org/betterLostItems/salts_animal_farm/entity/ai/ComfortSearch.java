package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.AnimalWeatherComfort;
import org.betterLostItems.salts_animal_farm.entity.FarmComfortMemory;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.SaltsAnimalFarmConfigLists;
import org.betterLostItems.salts_animal_farm.entity.ShelterPlaces;
import org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal.ComfortTask;

import java.util.List;

/** A single search. Only the scheduler advances the cursor or runs pathfinding. */
final class ComfortSearch implements FarmWorkScheduler.Work {
    private static final int PATHS_PER_SLICE = 2;
    private final Animal animal;
    private final Level level;
    private final ComfortTask task;
    private final SaltsAnimalFarmConfig config = Salts_animal_farm.CONFIG;
    private final BlockPos origin;
    private final int radius;
    private final PerimeterCursor cursor;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final List<BlockPos> hints;
    private final List<BlockPos> suppressed;
    private List<ComfortFriends.Target> friends;
    private int index;
    private int pathsLeft = config.comfortMaxPathChecksPerSearch();
    private boolean fromMemory;
    private boolean checkOrigin;
    private PerimeterCursor shelterRing;
    private BlockPos pending;
    private Animal pendingFriend;
    private BlockPos result;
    private Path path;
    private boolean done;
    private boolean cancelled;

    /** Pass a previous origin only after exhausting a search of the same size. */
    ComfortSearch(Animal animal, ComfortTask task, int radius, boolean useMemory, BlockPos previousOrigin) {
        this.animal = animal;
        this.level = animal.level();
        this.task = task;
        this.origin = animal.blockPosition().immutable();
        this.radius = radius;
        int vertical = config.comfortVerticalSearch();
        cursor = previousOrigin == null ? new PerimeterCursor(radius, vertical)
                : new PerimeterCursor(radius, vertical, previousOrigin.getX() - origin.getX(),
                        previousOrigin.getY() - origin.getY(), previousOrigin.getZ() - origin.getZ());
        checkOrigin = task == ComfortTask.COVER;
        suppressed = FarmComfortMemory.suppressed(animal, task);
        hints = useMemory ? FarmComfortMemory.candidates(animal, task, suppressed) : List.of();
    }

    BlockPos origin() { return origin; }
    boolean exhaustedArea() { return pathsLeft > 0 && task != ComfortTask.FRIEND; }
    boolean done() { return done; }
    BlockPos result() { return result; }
    Path path() { return path; }
    Animal friend() { return result == null ? null : pendingFriend; }

    void cancel() {
        if (task == ComfortTask.COVER && result != null) ShelterPlaces.release(animal, level, result);
        cancelled = done = true;
        result = null;
        path = null;
    }

    boolean valid() {
        return !cancelled && level == animal.level() && config == Salts_animal_farm.CONFIG
                && animal.isAlive() && !animal.isRemoved() && origin.distSqr(animal.blockPosition()) <= 16.0D
                && SaltsAnimalFarmConfigLists.isManagedFarmAnimal(animal);
    }

    @Override
    public boolean advance(FarmWorkScheduler budget) {
        if (done) return true;
        if (!valid()) {
            cancel();
            return true;
        }
        if (task == ComfortTask.FRIEND && friends == null) {
            if (!budget.occupant()) return false;
            friends = ComfortFriends.candidates(animal, radius);
        }
        // Give the next animal a turn even when this one has many unreachable targets.
        int slice = Math.min(pathsLeft, PATHS_PER_SLICE);
        int probes = budget.searchSliceSize();
        boolean needRoof = task == ComfortTask.COVER || AnimalWeatherComfort.shouldAvoidRain(animal);
        for (int i = 0; i < probes && slice > 0; i++) {
            if (!budget.candidate()) return false;
            if (pending == null) {
                if (!nextCandidate()) return done = true;
                if (!fromMemory && (suppressed.contains(pending) || (task != ComfortTask.COVER && hints.contains(pending)))) {
                    pending = null;
                    continue;
                }
            }
            // Open sky rules out most candidates in an uncovered pasture. Reject them
            // before looking up block states, fluids, support, or occupants.
            if (needRoof && !AnimalWeatherComfort.roofAtNode(animal, pending.getX(), pending.getY(), pending.getZ())) {
                if (fromMemory && task == ComfortTask.COVER && level.isLoaded(pending)) {
                    FarmComfortMemory.forget(animal, task, pending);
                }
                pending = null;
                continue;
            }
            // A deferred probe stays pending and is checked against the live world on resume.
            if (!ComfortChecks.standableGround(animal, pending)) {
                if (fromMemory && level.hasChunksAt(pending.offset(-1, -1, -1), pending.offset(1, 2, 1))) {
                    FarmComfortMemory.suppress(animal, task, pending);
                }
                pending = null;
                continue;
            }
            if (task == ComfortTask.SPACE && !budget.occupant()) return false;
            // A roof and standable ground already verify cover and dry feet, head and floor.
            if (task != ComfortTask.COVER && !suitable()) {
                if (fromMemory) FarmComfortMemory.forget(animal, task, pending);
                pending = null;
                continue;
            }
            if (task == ComfortTask.COVER) {
                if (!budget.occupant()) return false;
                if (!ShelterPlaces.available(animal, pending)) {
                    pending = null;
                    continue; // A neighbor can move away. Keep the memory.
                }
            }
            if (!ComfortChecks.canPlanRoute(animal) || !budget.path(false)) return false;
            pathsLeft--;
            slice--;
            BlockPos destination = pending.immutable();
            pending = null;
            // The usual animal follow range is 16. Allow a longer remembered route without
            // modifying the animal's attributes or the pathfinder's visited-node budget.
            int range = fromMemory || shelterRing != null ? (int) Math.ceil(Math.sqrt(origin.distSqr(destination))) + 8 : 0;
            Path route = range > 16 ? animal.getNavigation().createPath(destination, 0, range)
                    : animal.getNavigation().createPath(destination, 0);
            if (route == null || !route.canReach() || route.getEndNode() == null
                    || !route.getEndNode().asBlockPos().equals(destination)) {
                if (fromMemory) FarmComfortMemory.suppress(animal, task, destination);
                continue;
            }
            if (task == ComfortTask.COVER) ShelterPlaces.claim(animal, destination);
            result = destination;
            path = route;
            return done = true;
        }
        done = pathsLeft == 0;
        return done;
    }

    private boolean nextCandidate() {
        if (task == ComfortTask.FRIEND) {
            if (index >= friends.size()) return false;
            ComfortFriends.Target target = friends.get(index++);
            pendingFriend = target.friend();
            pending = target.pos();
        } else if (checkOrigin) {
            // The animal may already be under an eave with part of its body sticking out.
            checkOrigin = false;
            pending = origin;
            fromMemory = hints.contains(origin);
        } else if (task == ComfortTask.COVER && !cursor.hasNext()) {
            return nextRememberedShelter();
        } else if (task != ComfortTask.COVER && index < hints.size()) {
            fromMemory = true;
            pending = hints.get(index++);
        } else {
            fromMemory = false;
            if (!cursor.hasNext()) return false;
            pending = probe.set(origin.getX() + cursor.x(), origin.getY() + cursor.y(), origin.getZ() + cursor.z());
            cursor.advance();
            if (task == ComfortTask.COVER) fromMemory = hints.contains(pending);
        }
        return true;
    }

    // A shared location is often occupied by the animal that remembered it. Try
    // two flat rings around it, skipping overlap with the local scan and earlier hints.
    private boolean nextRememberedShelter() {
        int limit = config.comfortMemoryRadius();
        while (index < hints.size()) {
            BlockPos hint = hints.get(index);
            if (shelterRing == null) {
                shelterRing = new PerimeterCursor(2, 0);
                pending = hint;
            } else if (shelterRing.hasNext()) {
                pending = probe.set(hint.getX() + shelterRing.x(), hint.getY(), hint.getZ() + shelterRing.z());
                shelterRing.advance();
            } else {
                shelterRing = null;
                index++;
                continue;
            }
            if (origin.distSqr(pending) > limit * limit || previouslyScanned(pending)) continue;
            fromMemory = hints.contains(pending);
            return true;
        }
        return false;
    }

    private boolean previouslyScanned(BlockPos pos) {
        int horizontal = Math.max(Math.abs(pos.getX() - origin.getX()), Math.abs(pos.getZ() - origin.getZ()));
        int vertical = Math.abs(pos.getY() - origin.getY());
        if (horizontal == 0 ? vertical == 0 : horizontal <= radius && vertical <= config.comfortVerticalSearch()) return true;
        for (int i = 0; i < index; i++) {
            BlockPos previous = hints.get(i);
            if (previous.getY() == pos.getY() && Math.abs(previous.getX() - pos.getX()) <= 2
                    && Math.abs(previous.getZ() - pos.getZ()) <= 2) return true;
        }
        return false;
    }

    private boolean suitable() {
        if (task != ComfortTask.FRIEND) return ComfortChecks.matches(animal, task, pending);
        return ComfortFriends.stillNear(animal, pendingFriend, pending);
    }
}
