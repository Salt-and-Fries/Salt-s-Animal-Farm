import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.ai.PerimeterCursor;

import java.util.Map;

/** Test discovery order and the exact set of newly visible positions after a walk. */
final class ComfortRegression {
    static void run() throws Exception {
        var defaults = SaltsAnimalFarmConfig.DEFAULT;
        check(defaults.comfortMemoryRadius() == 24 && defaults.comfortSearchRadius() == 8, "Unexpected discovery ranges");
        var gson = new com.google.gson.Gson();
        var old = gson.toJsonTree(defaults).getAsJsonObject();
        old.remove("comfortMemoryRadius");
        old.addProperty("comfortOutcomeCopyRadius", 0);
        old.addProperty("comfortSearchSamples", 28);
        old.addProperty("comfortSearchRadius", 12);
        var migrated = gson.fromJson(old, SaltsAnimalFarmConfig.class).sanitized();
        check(migrated.comfortMemoryRadius() == 24 && migrated.comfortSearchRadius() == 12, "Old radius migration");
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
