package org.betterLostItems.salts_animal_farm.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.entity.FarmEntityQueries;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.entity.FarmEntityQueries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

final class ComfortFriends {
    private static final int MAX_FRIENDS = 8;
    private static final double REACH = 2.25D;

    record Target(BlockPos pos, Animal friend) { }

    private ComfortFriends() { }

    static List<Target> candidates(Animal animal, int radius) {
        BlockPos origin = animal.blockPosition();
        int vertical = Salts_animal_farm.CONFIG.comfortVerticalSearch();
        AABB area = new AABB(origin).inflate(radius, vertical, radius);
        List<Animal> friends = FarmEntityQueries.nearest(animal.level(), Animal.class, area,
                friend -> eligible(animal, friend) && area.contains(friend.position()), animal.position(), MAX_FRIENDS);
        if (friends.isEmpty()) return List.of();
        // Prefer stationary neighbors, retaining distance order within each group.
        friends.sort(Comparator.comparing(friend -> !friend.getNavigation().isDone() || friend.isPassenger()));
        List<List<BlockPos>> approaches = new ArrayList<>(friends.size());
        for (Animal friend : friends) {
            BlockPos center = friend.blockPosition();
            List<BlockPos> positions = new ArrayList<>(5);
            for (Direction side : Direction.Plane.HORIZONTAL) positions.add(center.relative(side));
            positions.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(animal.position())));
            positions.add(center);
            approaches.add(positions);
        }

        List<Target> targets = new ArrayList<>();
        var seen = new HashSet<BlockPos>();
        // Try each neighbor's near side before spending more paths on the same animal.
        for (int round = 0; round < approaches.getFirst().size(); round++) {
            for (int i = 0; i < friends.size(); i++) {
                BlockPos pos = approaches.get(i).get(round);
                if (Math.abs(pos.getX() - origin.getX()) <= radius && Math.abs(pos.getZ() - origin.getZ()) <= radius
                        && seen.add(pos)) targets.add(new Target(pos, friends.get(i)));
            }
        }
        return targets;
    }

    static boolean nearby(Animal animal) {
        return FarmEntityQueries.any(animal.level(), Animal.class,
                animal.getBoundingBox().inflate(REACH, 1, REACH),
                friend -> accessible(animal, friend, animal.position()));
    }

    static boolean stillNear(Animal animal, Animal friend, BlockPos pos) {
        return accessible(animal, friend, Vec3.atBottomCenterOf(pos));
    }

    private static boolean eligible(Animal animal, Animal friend) {
        return friend != null && friend != animal && friend.isAlive() && !friend.isRemoved()
                && friend.level() == animal.level() && friend.getType() == animal.getType();
    }

    private static boolean accessible(Animal animal, Animal friend, Vec3 from) {
        if (!eligible(animal, friend) || Math.abs(friend.getY() - from.y) > 1
                || friend.distanceToSqr(from) > REACH * REACH) return false;

        // Sweep at body height so even small animals respect fences and closed gates.
        double width = Math.min(animal.getBbWidth(), friend.getBbWidth()) * 0.9D;
        double height = Math.min(0.8D, Math.min(animal.getBbHeight(), friend.getBbHeight()));
        AABB probe = AABB.ofSize(from.add(0, height / 2, 0), width, height * 0.5D, width);
        Vec3 delta = friend.position().subtract(from);
        AABB sweep = probe.expandTowards(delta);
        if (!animal.level().hasChunksAt((int) Math.floor(sweep.minX), (int) Math.floor(sweep.minZ),
                (int) Math.floor(sweep.maxX), (int) Math.floor(sweep.maxZ))) return false;
        // Equivalent to AABB.collidedAlongVector on newer versions.
        Vec3 start = probe.getCenter();
        Vec3 end = start.add(delta);
        double halfWidth = width * 0.5D - 1.0E-7D;
        double halfHeight = height * 0.25D - 1.0E-7D;
        for (var shape : animal.level().getBlockCollisions(animal, sweep)) {
            for (AABB box : shape.toAabbs()) {
                AABB obstacle = box.inflate(halfWidth, halfHeight, halfWidth);
                if (obstacle.contains(start) || obstacle.contains(end) || obstacle.clip(start, end).isPresent()) return false;
            }
        }
        return true;
    }
}
