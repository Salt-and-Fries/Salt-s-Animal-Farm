package org.betterLostItems.salts_animal_farm.entity;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/** One short-lived claim per reachable destination, shared across species on the server thread. */
public final class ShelterPlaces {
    private static final Map<Level, ShelterPlaces> PLACES = new WeakHashMap<>();
    private final Long2ObjectLinkedOpenHashMap<Claim> claims = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2LongLinkedOpenHashMap crowdedUntil = new Long2LongLinkedOpenHashMap();
    private static final EntityTypeTest<Entity, Animal> ANIMALS =
            EntityTypeTest.forClass(Animal.class);

    private record Claim(WeakReference<Animal> owner, long expiry) { }

    private ShelterPlaces() { }

    static void clear() {
        PLACES.clear();
    }

    // Rejections are ordered by time. Empty or stale maps cost no per-node probes.
    public static ShelterPlaces withCrowds(Level level, long tick) {
        var places = PLACES.get(level);
        return places == null || places.crowdedUntil.isEmpty()
                || places.crowdedUntil.get(places.crowdedUntil.lastLongKey()) <= tick ? null : places;
    }

    private static ShelterPlaces in(Level level) {
        return PLACES.computeIfAbsent(level, ignored -> new ShelterPlaces());
    }

    /** A route preference only. Candidates always get a live check before claiming. */
    public boolean crowded(int x, int y, int z, long tick) {
        return crowdedUntil.get(BlockPos.asLong(x, y, z)) > tick;
    }

    public static boolean available(Animal animal, BlockPos pos) {
        Level level = animal.level();
        ShelterPlaces places = in(level);
        Claim entry = places.claims.get(pos.asLong());
        if (entry != null && entry.expiry > level.getGameTime()) {
            Animal other = entry.owner.get();
            if (other != null && other != animal && other.isAlive() && other.level() == level) return false;
        }

        double offset = AnimalWeatherComfort.nodeOffset(animal);
        double x = pos.getX() + offset, z = pos.getZ() + offset, half = animal.getBbWidth() * 0.5;
        AABB body = new AABB(x - half, pos.getY(), z - half, x + half, pos.getY() + animal.getBbHeight(), z + half);
        boolean occupied = level.hasEntities(ANIMALS, body, other -> other != animal && other.isAlive());
        if (occupied) {
            // Reuse rejected destinations to steer around a stationary animal. No entity
            // queries inside the pathfinder, and a crowded doorway stays traversable.
            places.crowdedUntil.putAndMoveToLast(pos.asLong(), level.getGameTime() + 20);
            if (places.crowdedUntil.size() > 2048) places.crowdedUntil.removeFirstLong();
        } else {
            places.crowdedUntil.remove(pos.asLong());
        }
        return !occupied;
    }

    // Only the scheduler writes, immediately after verifying availability and finding a path.
    public static void claim(Animal animal, BlockPos pos) {
        Level level = animal.level();
        var places = in(level).claims;
        long now = level.getGameTime();
        // Expire abandoned destinations incrementally even if a mob was unloaded without Goal.stop().
        for (int i = 0; i < 4 && !places.isEmpty() && places.get(places.firstLongKey()).expiry <= now; i++) {
            places.removeFirst();
        }
        places.putAndMoveToLast(pos.asLong(), new Claim(new WeakReference<>(animal),
                now + Salts_animal_farm.CONFIG.comfortMaxTaskTicks()));
    }

    public static void release(Animal animal, Level level, BlockPos pos) {
        var places = PLACES.get(level);
        if (places == null) return;
        Claim entry = places.claims.get(pos.asLong());
        if (entry != null && entry.owner.get() == animal) places.claims.remove(pos.asLong());
    }
}
