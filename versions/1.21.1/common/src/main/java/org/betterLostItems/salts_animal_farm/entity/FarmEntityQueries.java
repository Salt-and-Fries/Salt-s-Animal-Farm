package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class FarmEntityQueries {
    private FarmEntityQueries() { }
    public static <T extends Entity> List<T> collect(Level level, Class<T> type, AABB area, Predicate<? super T> filter, int limit) {
        List<T> result = new ArrayList<>(Math.min(limit, 256));
        if (limit > 0) level.getEntities(EntityTypeTest.forClass(type), area, filter, result, limit);
        return result;
    }
    public static <T extends Entity> List<T> nearest(Level level, Class<T> type, AABB area, Predicate<? super T> filter, net.minecraft.world.phys.Vec3 origin, int limit) {
        java.util.Comparator<T> order = java.util.Comparator.<T>comparingDouble(entity -> entity.distanceToSqr(origin)).thenComparingInt(Entity::getId);
        java.util.PriorityQueue<T> best = new java.util.PriorityQueue<>(order.reversed());
        List<T> collector = new java.util.AbstractList<>() {
            public T get(int index) { throw new UnsupportedOperationException(); }
            public int size() { return 0; }
            public boolean add(T entity) {
                if (best.size() < limit) best.add(entity);
                else if (order.compare(entity, best.peek()) < 0) { best.poll(); best.add(entity); }
                return true;
            }
        };
        if (limit > 0) level.getEntities(EntityTypeTest.forClass(type), area, filter, collector, Integer.MAX_VALUE);
        List<T> result = new ArrayList<>(best); result.sort(order); return result;
    }

    public static <T extends Entity> boolean any(Level level, Class<T> type, AABB area, Predicate<? super T> filter) {
        return !collect(level, type, area, filter, 1).isEmpty();
    }
}
