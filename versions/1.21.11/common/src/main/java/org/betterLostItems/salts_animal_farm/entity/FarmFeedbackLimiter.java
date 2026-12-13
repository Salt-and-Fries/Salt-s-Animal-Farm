package org.betterLostItems.salts_animal_farm.entity;

import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Caps only particles/sounds in a single 16x16 area; simulation outcomes are never capped. */
public final class FarmFeedbackLimiter {
    private static final Map<Level, Quota> LEVELS = new WeakHashMap<>();
    private static final class Quota {
        private long tick = Long.MIN_VALUE;
        private final Map<Long, Integer> counts = new HashMap<>();
    }
    private FarmFeedbackLimiter() { }
    public static boolean allow(Animal animal) {
        int limit = Salts_animal_farm.CONFIG.comfortFeedbackBudgetPerAreaTick();
        if (limit == 0) return true;
        Quota quota = LEVELS.computeIfAbsent(animal.level(), ignored -> new Quota());
        long tick = animal.level().getGameTime();
        if (quota.tick != tick) { quota.counts.clear(); quota.tick = tick; }
        long key = ((long) (animal.blockPosition().getX() >> 4) << 32) ^ ((animal.blockPosition().getZ() >> 4) & 0xffffffffL);
        int used = quota.counts.getOrDefault(key, 0);
        if (used >= limit || quota.counts.size() >= 2048 && !quota.counts.containsKey(key)) return false;
        quota.counts.put(key, used + 1);
        return true;
    }
    public static void clear() { LEVELS.clear(); }
}
