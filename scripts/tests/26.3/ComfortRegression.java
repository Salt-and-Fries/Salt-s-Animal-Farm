import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.ai.PerimeterCursor;

import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.ai.ShelterRetry;

import java.util.ArrayDeque;
import java.util.Map;

/** Test discovery order and the exact set of newly visible positions after a walk. */
final class ComfortRegression {
    static void run() throws Exception {
        admissionLimits();
        shelterBackoff();
        var defaults = SaltsAnimalFarmConfig.DEFAULT;
        check(defaults.rainBehaviorEnabled(), "Rain should be enabled for a new farm");
        check(!configMenuRoundTrip(OptimizationRegression.with(Map.of("enableRainBehavior", false)))
                .rainBehaviorEnabled(), "Explicitly disabled rain behavior was lost");
        check(defaults.comfortMemoryRadius() == 24 && defaults.comfortSearchRadius() == 8, "Unexpected discovery ranges");
        var gson = new com.google.gson.Gson();
        var old = gson.toJsonTree(defaults).getAsJsonObject();
        old.remove("comfortMemoryRadius");
        old.remove("comfortSearchesPerChunk");
        old.remove("comfortSearchesPerServer");
        old.remove("comfortRainSearchReserve");
        old.addProperty("comfortOutcomeCopyRadius", 0);
        old.addProperty("comfortSearchSamples", 28);
        old.addProperty("comfortSearchRadius", 12);
        var migrated = gson.fromJson(old, SaltsAnimalFarmConfig.class).sanitized();
        check(migrated.comfortMemoryRadius() == 24 && migrated.comfortSearchRadius() == 12, "Old radius migration");
        check(migrated.comfortSearchesPerChunk() == 4 && migrated.comfortSearchesPerServer() == 64
                && migrated.comfortRainSearchReserve() == 32, "Search capacity migration");
        var high = OptimizationRegression.with(Map.of("comfortSearchesPerChunk", 1000, "comfortSearchesPerServer", 1000,
                "comfortRainSearchReserve", 1000));
        check(high.comfortSearchesPerChunk() == 64 && high.comfortSearchesPerServer() == 512
                && high.comfortRainSearchReserve() == 256, "Search capacity ceiling");
        check(configMenuRoundTrip(high).equals(high), "Config screen dropped search limits");
        var low = OptimizationRegression.with(Map.of("comfortSearchesPerChunk", -1, "comfortSearchesPerServer", 0,
                "comfortRainSearchReserve", -1));
        check(low.comfortSearchesPerChunk() == 4 && low.comfortSearchesPerServer() == 64
                && low.comfortRainSearchReserve() == 32, "Invalid search capacity fallback");
        check(!gson.toJson(migrated).contains("comfortOutcomeCopyRadius"), "Obsolete setting persisted");
        check(configMenuRoundTrip(migrated).equals(migrated), "Config menu changed migrated values");
        for (int radius : new int[]{-1, 0, 1, 24, 64, 101}) {
            var config = OptimizationRegression.with(Map.of("comfortMemoryRadius", radius));
            check(configMenuRoundTrip(config).equals(config), "Config menu dropped a setting");
            check(config.comfortMemoryRadius() == Math.max(0, Math.min(64, radius)), "Memory radius clamp");
        }
        for (int size : new int[]{1, 2, 8, 12, 32}) {
            for (int vertical : new int[]{0, 1, 4}) {
                verify(size, vertical, 0, 2 * vertical + 1, 0);
                verify(size, vertical, -size, 0, 0);
                verify(size, vertical, 0, 0, 0);
                verify(size, vertical, size - 1, 1, -size / 2);
                verify(size, vertical, 3, -1, size + 1);
            }
        }
    }

    private static void shelterBackoff() {
        int ticks = 0;
        for (int expected : new int[]{100, 200, 400, 600, 600}) {
            ticks = ShelterRetry.nextDelayTicks(ticks);
            check(ticks == expected, "Unbounded or missing shelter backoff");
        }
        check(!ShelterRetry.movedEnough(15, 8) && ShelterRetry.movedEnough(16, 8), "Shelter movement reset");
        check(ShelterRetry.staggerTicks(-1) == 19 && ShelterRetry.staggerTicks(20) == 0, "Rain stagger");
    }

    @SuppressWarnings("unchecked")
    private static void admissionLimits() throws Exception {
        var type = FarmWorkScheduler.class;
        var init = type.getDeclaredConstructor();
        init.setAccessible(true);
        var scheduler = init.newInstance();
        var origin = Class.forName(type.getName() + "$SearchOrigin");
        var key = origin.getDeclaredConstructors()[0];
        key.setAccessible(true);
        var submit = type.getDeclaredMethod("submitSearch", origin, FarmWorkScheduler.Work.class, boolean.class);
        submit.setAccessible(true);
        var normal = type.getDeclaredField("normal");
        normal.setAccessible(true);
        var urgent = type.getDeclaredField("urgent");
        urgent.setAccessible(true);
        var jobs = (ArrayDeque<FarmWorkScheduler.Work>) normal.get(scheduler);
        var covers = (ArrayDeque<FarmWorkScheduler.Work>) urgent.get(scheduler);
        FarmWorkScheduler.Work finished = budget -> true;
        Object first = key.newInstance(null, 0, 0);
        int[] calls = {0};
        FarmWorkScheduler.Work yielding = budget -> ++calls[0] == 2;
        check((boolean) submit.invoke(scheduler, first, yielding, false), "First search was rejected");
        for (int i = 1; i < 64; i++) {
            check((boolean) submit.invoke(scheduler, key.newInstance(null, i / 4, 0), finished, false), "Early cap");
            if (i == 3) check(!(boolean) submit.invoke(scheduler, first, finished, false), "Exceeded chunk limit");
        }
        Object other = key.newInstance(null, 0, -1);
        check(!(boolean) submit.invoke(scheduler, other, finished, false), "Exceeded server limit");
        var job = jobs.removeFirst();
        check(!job.advance(scheduler) && !(boolean) submit.invoke(scheduler, other, finished, false),
                "A yielded job lost its slot");
        check(job.advance(scheduler) && (boolean) submit.invoke(scheduler, first, finished, false),
                "Completed job leaked a slot");
        for (int i = 0; i < 32; i++) {
            check((boolean) submit.invoke(scheduler, key.newInstance(null, i / 2, 0), finished, true),
                    "Ordinary searches consumed rain reserve");
        }
        check(!(boolean) submit.invoke(scheduler, other, finished, true), "Exceeded combined capacity");
        while (!jobs.isEmpty()) jobs.removeFirst().advance(scheduler);
        while (!covers.isEmpty()) covers.removeFirst().advance(scheduler);
        for (int i = 0; i < 64; i++) {
            check((boolean) submit.invoke(scheduler, key.newInstance(null, i / 4, 0), finished, true),
                    "Rain could not borrow spare capacity");
        }
        check(!(boolean) submit.invoke(scheduler, other, finished, true)
                && (boolean) submit.invoke(scheduler, first, finished, false), "Rain starved ordinary work");
    }

    private static SaltsAnimalFarmConfig configMenuRoundTrip(SaltsAnimalFarmConfig settings) throws Exception {
        var edit = Class.forName("org.betterLostItems.salts_animal_farm.client.config.MutableConfig");
        var constructor = edit.getDeclaredConstructor(SaltsAnimalFarmConfig.class);
        var save = edit.getDeclaredMethod("toConfig");
        constructor.setAccessible(true);
        save.setAccessible(true);
        return (SaltsAnimalFarmConfig) save.invoke(constructor.newInstance(settings));
    }

    private static void verify(int size, int vertical, int oldX, int oldY, int oldZ) {
        boolean fresh = oldY > vertical * 2;
        var cursor = fresh ? new PerimeterCursor(size, vertical)
                : new PerimeterCursor(size, vertical, oldX, oldY, oldZ);
        for (int ring = 1; ring <= size; ring++) {
            for (int i = 0; i <= vertical * 2; i++) {
                int y = (i % 2 == 0 ? -i : i + 1) / 2;
                for (int z = -ring; z <= ring; z++) {
                    for (int x = -ring; x <= ring; x++) {
                        if (Math.abs(x) != ring && Math.abs(z) != ring) continue;
                        if (Math.abs(x - oldX) <= size && Math.abs(z - oldZ) <= size
                                && Math.abs(y - oldY) <= vertical) continue;
                        check(cursor.hasNext() && cursor.x() == x && cursor.y() == y && cursor.z() == z,
                                "Missing candidate or incorrect order after exploring");
                        cursor.advance();
                    }
                }
            }
        }
        check(!cursor.hasNext(), "Redundant candidate");
    }

    private static void check(boolean condition, String message) {
        OptimizationRegression.check(condition, message);
    }
}
