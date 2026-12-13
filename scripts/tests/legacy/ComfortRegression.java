import org.betterLostItems.salts_animal_farm.entity.FarmAnimalComfortResultCache;
import org.betterLostItems.salts_animal_farm.entity.ai.PerimeterCursor;
import org.betterLostItems.salts_animal_farm.entity.ai.RankedBatch;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import java.lang.reflect.*;
import java.util.*;

/** The earlier ports retain outcome copying, ranked open-space search and the occupancy index. */
final class ComfortRegression {
    private static void check(boolean condition, String message) {
        OptimizationRegression.check(condition, message);
    }

    static void run() throws Exception {
        check(OptimizationRegression.with(Map.of("comfortSearchSamples", Integer.MAX_VALUE)).comfortSearchSamples() == 256,
                "Random sample ceiling failed");
        perimeterOrder();
        exactRankedRefills();
        occupancyEquivalenceAndResume();
        for (boolean success : new boolean[]{true, false}) {
            var water = new FarmAnimalComfortResultCache.Entry(new UUID(0, 1), 1, "overworld", 42, "water", success);
            check(water.matches("water", 25, 5), "A matching result on the radius boundary was excluded");
            check(!water.matches("shade", 1, 5), "An unrelated task supplied the result");
            check(!water.matches("water", 32, 5), "A diagonal neighbor outside the radius supplied the result");
            check(!water.matches("water", 0, 0), "Disabled copying allowed an overlapping animal");
        }
    }

    private static void perimeterOrder() {
        for (int radius : new int[]{1, 2, 5, 12, 32}) for (int vertical : new int[]{0, 1, 4}) {
            PerimeterCursor cursor = new PerimeterCursor(radius, vertical);
            int count = 0;
            for (int ring = 1; ring <= radius; ring++) for (int z = -ring; z <= ring; z++)
                for (int y = -vertical; y <= vertical; y++) for (int x = -ring; x <= ring; x++) {
                    if (Math.abs(x) != ring && Math.abs(z) != ring) continue;
                    check(cursor.hasNext() && cursor.x() == x && cursor.y() == y && cursor.z() == z, "Perimeter order changed");
                    cursor.advance(); count++;
                }
            check(!cursor.hasNext(), "Duplicate corner or extra candidate");
            check(count == 4 * radius * (radius + 1) * (vertical * 2 + 1), "Ring count mismatch");
        }
    }

    private record Ranked(int id, double score) { }
    private static void exactRankedRefills() {
        Random random = new Random(60103);
        for (int size : new int[]{0, 1, 63, 64, 65, 128, 509}) {
            List<Ranked> input = new ArrayList<>();
            for (int i = 0; i < size; i++) input.add(new Ranked(i, random.nextInt(12)));
            Comparator<Ranked> order = Comparator.comparingDouble(Ranked::score).reversed().thenComparingInt(Ranked::id);
            List<Ranked> expected = new ArrayList<>(input); expected.sort(order);
            RankedBatch<Ranked> ranked = new RankedBatch<>(order, 64);
            List<Ranked> actual = new ArrayList<>();
            int scans = 0;
            do {
                for (Ranked item : input) ranked.offer(item);
                List<Ranked> batch = ranked.finish();
                check(batch.size() <= 64, "Frontier memory limit exceeded");
                actual.addAll(batch);
                check(++scans <= size / 64 + 2, "Refill failed to advance");
            } while (ranked.canRefill());
            check(actual.equals(expected), "Refills lost or reordered candidates, including targets below rank 64");
        }
    }

    private static void occupancyEquivalenceAndResume() throws Exception {
        Class<?> indexType = Class.forName("org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal$OccupancyIndex");
        Constructor<?> constructor = indexType.getDeclaredConstructor(); constructor.setAccessible(true);
        Object index = constructor.newInstance();
        Method add = indexType.getDeclaredMethod("add", net.minecraft.world.phys.AABB.class); add.setAccessible(true);
        Method probe = indexType.getDeclaredMethod("probe", net.minecraft.world.phys.AABB.class); probe.setAccessible(true);
        Random random = new Random(391003);
        List<net.minecraft.world.phys.AABB> boxes = new ArrayList<>();
        boxes.add(new net.minecraft.world.phys.AABB(-200, -1, -200, 200, 1, 200)); // oversized fallback
        boxes.add(new net.minecraft.world.phys.AABB(-4, 3, -4, 0, 5, 0)); // exact cell boundary
        for (int i = 0; i < 1000; i++) {
            double x = random.nextDouble() * 160 - 80, y = random.nextDouble() * 16, z = random.nextDouble() * 160 - 80;
            boxes.add(new net.minecraft.world.phys.AABB(x, y, z, x + 0.9D, y + 1.8D, z + 0.9D));
        }
        for (var box : boxes) add.invoke(index, box);
        Constructor<FarmWorkScheduler> budgetConstructor = FarmWorkScheduler.class.getDeclaredConstructor(); budgetConstructor.setAccessible(true);
        FarmWorkScheduler budget = budgetConstructor.newInstance();
        Field deadline = FarmWorkScheduler.class.getDeclaredField("deadline"); deadline.setAccessible(true); deadline.setLong(budget, Long.MAX_VALUE);
        Field credits = FarmWorkScheduler.class.getDeclaredField("occupancy"); credits.setAccessible(true);
        for (int i = 0; i < 200; i++) {
            double x = random.nextDouble() * 180 - 90, y = random.nextDouble() * 20, z = random.nextDouble() * 180 - 90;
            var area = new net.minecraft.world.phys.AABB(x, y, z, x + 4, y + 3, z + 4);
            boolean expected = boxes.stream().anyMatch(box -> box.intersects(area));
            Object cursor = probe.invoke(index, area);
            Method advance = cursor.getClass().getDeclaredMethod("advance", FarmWorkScheduler.class); advance.setAccessible(true);
            credits.setInt(budget, 8192);
            check((int) advance.invoke(cursor, budget) == -1, "Occupancy deferral did not retain the probe");
            credits.setInt(budget, 0);
            int result = (int) advance.invoke(cursor, budget);
            check(result == (expected ? 1 : 0), "Spatial index changed exact AABB occupancy");
        }
    }
}
