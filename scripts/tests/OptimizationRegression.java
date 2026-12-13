import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalComfortResultCache;
import org.betterLostItems.salts_animal_farm.entity.FarmAnimalInspection;
import org.betterLostItems.salts_animal_farm.entity.FarmWorkScheduler;
import org.betterLostItems.salts_animal_farm.entity.ai.AnimalComfortGoal.ComfortTask;
import org.betterLostItems.salts_animal_farm.entity.ai.PerimeterCursor;
import org.betterLostItems.salts_animal_farm.entity.ai.RankedBatch;
import org.betterLostItems.salts_animal_farm.client.FarmBox;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.network.FarmDebugDataPayload;
import org.betterLostItems.salts_animal_farm.client.AnimalFarmClientDebug;

import java.lang.reflect.*;
import java.util.*;

/** Executes the real common classes on each pinned Minecraft classpath. No test framework or production hooks. */
public final class OptimizationRegression {
    private static int assertions;
    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        perimeterOrder();
        exactRankedRefills();
        configBoundsAndCache();
        comfortResultsAndInspection();
        boundedWorkAndRotation();
        occupancyEquivalenceAndResume();
        persistenceFlush();
        packetRoundTrips();
        weightVisuals();
        System.out.println("SAF_OPTIMIZATION_REGRESSION_PASS assertions=" + assertions);
    }

    private static void weightVisuals() throws Exception {
        check(!SaltsAnimalFarmConfig.DEFAULT.showWeightOnRightClick(), "Right-click weight should be opt-in");
        check(with(Map.of("showWeightOnRightClick", true)).showWeightOnRightClick(), "Right-click opt-in lost");
        for (int max = 1; max <= 64; max++) {
            for (int weight = 0; weight <= max; weight++) {
                int percent = 100 * weight / max;
                int expected = weight == 0 ? FarmAnimalStatePayload.Entry.SICK :
                        percent == 100 ? 3 : percent >= 70 ? 2 : percent >= 30 ? 1 : 0;
                check(FarmAnimalStatePayload.Entry.visualFor(weight, max) == expected, "Wrong server tier");
            }
        }
        var initial = new FarmAnimalStatePayload(true, List.of(), List.of("minecraft:cow", "example:alpaca"));
        check(initial.equals(roundTrip(FarmAnimalStatePayload.class, initial)), "Farm roster lost on reset");
        for (int visual : new int[]{4, 1, 2, 3, 0}) {
            var packet = new FarmAnimalStatePayload(false, List.of(new FarmAnimalStatePayload.Entry(42, visual)));
            var decoded = (FarmAnimalStatePayload) roundTrip(FarmAnimalStatePayload.class, packet);
            AnimalFarmClientDebug.setEntitySickStates(decoded);
            check(AnimalFarmClientDebug.visual(42) == visual, "Client lost visual delta");
            check(AnimalFarmClientDebug.isEntitySick(42) == (visual == 4), "Growth mistaken for sickness");
        }
        for (int tier = 0; tier <= 3; tier++) {
            int length = tier == 0 ? 0 : 1;
            check(FarmBox.growth(tier, true).equals(new FarmBox.Growth(tier, length, tier)), "Rotated body length");
            check(FarmBox.growth(tier, false).equals(new FarmBox.Growth(tier, tier, length)), "Upright body length");
        }
        for (int size = 1; size <= 18; size++) {
            for (int extra = 0; extra <= 3; extra++) {
                int next = 0;
                for (var run : FarmBox.runs(size, extra)) {
                    check(run.start() == next, "Gap in nearest-neighbor mapping");
                    for (; next < run.end(); next++) {
                        int source = (int) Math.floor((next + .5) * size / (size + extra));
                        check(run.source() + next - run.start() == source, "Wrong source texel");
                    }
                }
                check(next == size + extra, "Incomplete torso face");
            }
        }
    }

    private static void comfortResultsAndInspection() {
        for (boolean success : new boolean[]{true, false}) {
            var water = new FarmAnimalComfortResultCache.Entry(new UUID(0, 1), 1, "overworld", 42, "water", success);
            check(water.matches("water", 25, 5), "A matching result on the radius boundary was excluded");
            check(!water.matches("shade", 1, 5), "An unrelated task supplied the result");
            check(!water.matches("water", 32, 5), "A diagonal neighbor outside the radius supplied the result");
            check(!water.matches("water", 0, 0), "Disabled copying allowed an overlapping animal");
        }
        for (String empty : new String[]{null, "", " ", "Null"}) {
            check(FarmAnimalInspection.careHint("", empty).isEmpty(), "An animal with no history received a hint");
            check(FarmAnimalInspection.lastTaskSummary(empty, empty).equals("No previous comfort task recorded."),
                    "An empty task leaked a saved placeholder");
            check(FarmAnimalInspection.lastTaskSummary("water", empty).equals("Last task: water"),
                    "An empty result leaked a saved placeholder");
        }
        check(FarmAnimalInspection.lastTaskSummary("water", "Failed: timed out").contains("timed out"),
                "Inspection lost the reason for a failure");
        check(FarmAnimalInspection.careHint("nap", "water").contains("soft block"), "History overrode the active task");
        check(FarmAnimalInspection.careHint("", "water").startsWith("The last task needed "),
                "An idle animal's history looked like a current need");
        for (ComfortTask task : ComfortTask.values()) {
            check(!FarmAnimalInspection.careHint(task.taskName(), "").isBlank(), "Missing care hint for " + task);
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

    private static SaltsAnimalFarmConfig with(Map<String, Object> changes) throws Exception {
        RecordComponent[] components = SaltsAnimalFarmConfig.class.getRecordComponents();
        Object[] values = new Object[components.length];
        Class<?>[] types = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            values[i] = changes.containsKey(components[i].getName()) ? changes.get(components[i].getName())
                    : components[i].getAccessor().invoke(SaltsAnimalFarmConfig.DEFAULT);
        }
        return SaltsAnimalFarmConfig.class.getDeclaredConstructor(types).newInstance(values).sanitized();
    }

    private static void configBoundsAndCache() throws Exception {
        SaltsAnimalFarmConfig custom = with(Map.of("preset", "custom", "minimumWeight", 0, "maximumWeight", 8));
        check(custom.effectiveValues(net.minecraft.world.Difficulty.NORMAL) == custom.effectiveValues(net.minecraft.world.Difficulty.HARD), "Custom effective values were reallocated");
        SaltsAnimalFarmConfig next = with(Map.of("preset", "custom", "minimumWeight", 3, "maximumWeight", 7));
        check(next.effectiveValues(net.minecraft.world.Difficulty.NORMAL).minimumWeight() == 3, "Config swap retained stale bounds");
        check(custom.effectiveValues(net.minecraft.world.Difficulty.NORMAL).minimumWeight() == 0, "Old immutable config changed");
        SaltsAnimalFarmConfig huge = with(Map.of("minimumWeight", Integer.MAX_VALUE, "maximumWeight", Integer.MAX_VALUE,
                "comfortSearchRadius", Integer.MAX_VALUE, "comfortVerticalSearch", Integer.MAX_VALUE,
                "comfortSearchSamples", Integer.MAX_VALUE, "comfortTaskDelayJitterTicks", Integer.MAX_VALUE,
                "comfortPathfindingBudgetPerTick", Integer.MAX_VALUE, "maxKillWitnesses", Integer.MAX_VALUE));
        check(huge.minimumWeight() == 63 && huge.maximumWeight() == 64, "Loot roll ceiling failed");
        check(huge.comfortSearchRadius() == 32 && huge.comfortVerticalSearch() == 16 && huge.comfortSearchSamples() == 256, "Search ceiling failed");
        check(huge.comfortPathfindingBudgetPerTick() == 256 && huge.maxKillWitnesses() == 256, "Work ceiling failed");
        check(huge.comfortTaskDelayJitterTicks() * 2 + 1 > 0, "Random bound overflow");
        for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1}) {
            SaltsAnimalFarmConfig finite = with(Map.of("comfortMoveSpeed", bad, "sickMovementSpeedMultiplier", bad));
            check(Double.isFinite(finite.comfortMoveSpeed()) && finite.comfortMoveSpeed() >= 0.1D, "Non-finite speed published");
            check(Double.isFinite(finite.sanitizedSickMovementSpeedMultiplier()), "Non-finite sickness multiplier published");
        }
        check(with(Map.of("comfortFeedbackBudgetPerAreaTick", 0)).comfortFeedbackBudgetPerAreaTick() == 0, "Unlimited cosmetic opt-out lost");
    }

    @SuppressWarnings("unchecked")
    private static void boundedWorkAndRotation() throws Exception {
        Constructor<FarmWorkScheduler> constructor = FarmWorkScheduler.class.getDeclaredConstructor(); constructor.setAccessible(true);
        FarmWorkScheduler scheduler = constructor.newInstance();
        Field deadline = FarmWorkScheduler.class.getDeclaredField("deadline"); deadline.setAccessible(true); deadline.setLong(scheduler, Long.MAX_VALUE);
        for (int i = 0; i < 4096; i++) check(scheduler.candidate(), "Candidate admission ended early");
        check(!scheduler.candidate(), "Candidate budget exceeded");
        for (int i = 0; i < 8192; i++) check(scheduler.occupant(), "Occupancy admission ended early");
        check(!scheduler.occupant(), "Occupancy budget exceeded");
        for (int i = 0; i < 64; i++) check(scheduler.path(false), "Normal path admission ended early");
        check(!scheduler.path(false), "Normal path budget exceeded");
        for (int i = 0; i < 16; i++) check(scheduler.path(true), "Reserved emergency admission ended early");
        check(!scheduler.path(true), "Emergency path budget exceeded");
        deadline.setLong(scheduler, 0); check(!scheduler.candidate(), "Time guard ignored");
        Field normal = FarmWorkScheduler.class.getDeclaredField("normal"); normal.setAccessible(true);
        ArrayDeque<FarmWorkScheduler.Work> queue = (ArrayDeque<FarmWorkScheduler.Work>) normal.get(scheduler);
        int[] calls = new int[5];
        for (int i = 0; i < calls.length; i++) { final int index = i; queue.add(budget -> { calls[index]++; return false; }); }
        Method run = FarmWorkScheduler.class.getDeclaredMethod("runOne", ArrayDeque.class); run.setAccessible(true);
        for (int i = 0; i < 25; i++) run.invoke(scheduler, queue);
        for (int count : calls) check(count == 5, "Deferred job starved instead of rotating");
    }

    private static Object roundTrip(Class<?> type, Object payload) throws Exception {
        FriendlyByteBuf buffer;
        if (Arrays.stream(type.getDeclaredMethods()).anyMatch(method -> method.getName().equals("type"))) {
            Class<?> registryBuffer = Class.forName("net.minecraft.network.RegistryFriendlyByteBuf");
            Class<?> registryAccess = Class.forName("net.minecraft.core.RegistryAccess");
            buffer = (FriendlyByteBuf) registryBuffer.getConstructor(io.netty.buffer.ByteBuf.class, registryAccess)
                    .newInstance(Unpooled.buffer(), registryAccess.getField("EMPTY").get(null));
        } else buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Method encode = Arrays.stream(type.getDeclaredMethods()).filter(method -> method.getName().equals("encode")).findFirst().orElseThrow();
            Method decode = Arrays.stream(type.getDeclaredMethods()).filter(method -> method.getName().equals("decode")).findFirst().orElseThrow();
            encode.setAccessible(true); decode.setAccessible(true);
            if (encode.getParameterTypes()[0] == type) encode.invoke(null, payload, buffer); else encode.invoke(null, buffer, payload);
            Object decoded = decode.invoke(null, buffer);
            check(buffer.readableBytes() == 0, "Codec left trailing bytes");
            return decoded;
        } finally { buffer.release(); }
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

    private static void persistenceFlush() throws Exception {
        java.nio.file.Path directory = java.nio.file.Files.createTempDirectory("saf-03-config-test-");
        SaltsAnimalFarmConfig.configure(directory);
        var first = with(Map.of("maximumWeight", 6));
        var latest = with(Map.of("maximumWeight", 7));
        org.betterLostItems.salts_animal_farm.config.ConfigPersistence.schedule(first);
        org.betterLostItems.salts_animal_farm.config.ConfigPersistence.schedule(latest);
        org.betterLostItems.salts_animal_farm.config.ConfigPersistence.flush();
        java.nio.file.Path saved = directory.resolve("salts_animal_farm.json");
        String contents = java.nio.file.Files.readString(saved);
        check(new com.google.gson.Gson().fromJson(contents, SaltsAnimalFarmConfig.class).maximumWeight() == 7,
                "Closing immediately after an edit lost the last config");
        Thread.sleep(450);
        check(contents.equals(java.nio.file.Files.readString(saved)), "Cancelled pending save overwrote a newer config");
        SaltsAnimalFarmConfig.configure(java.nio.file.Path.of("config"));
    }

    private static void packetRoundTrips() throws Exception {
        AnimalFarmClientDebug.reset();
        for (int offset = 0; offset < 600; offset += 256) {
            List<FarmAnimalStatePayload.Entry> entries = new ArrayList<>();
            for (int i = offset; i < Math.min(600, offset + 256); i++) entries.add(new FarmAnimalStatePayload.Entry(i, true));
            FarmAnimalStatePayload packet = new FarmAnimalStatePayload(offset == 0, entries);
            FarmAnimalStatePayload decoded = (FarmAnimalStatePayload) roundTrip(FarmAnimalStatePayload.class, packet);
            check(packet.equals(decoded), "State reset/delta codec changed values");
            AnimalFarmClientDebug.setEntitySickStates(decoded);
        }
        for (int i = 0; i < 600; i++) check(AnimalFarmClientDebug.isEntitySick(i), "Dense herd state was truncated");
        AnimalFarmClientDebug.setEntitySickStates(new FarmAnimalStatePayload(false, List.of(new FarmAnimalStatePayload.Entry(4, false))));
        check(!AnimalFarmClientDebug.isEntitySick(4) && AnimalFarmClientDebug.isEntitySick(5), "Recovery cleared an unchanged neighbor");
        AnimalFarmClientDebug.setEntitySickStates(new FarmAnimalStatePayload(false, List.of()));
        check(AnimalFarmClientDebug.isEntitySick(5), "Empty delta cleared existing state");
        AnimalFarmClientDebug.setEntitySickStates(new FarmAnimalStatePayload(true, List.of()));
        check(!AnimalFarmClientDebug.isEntitySick(5), "Dimension/reconnect reset retained an entity ID");
        FarmDebugDataPayload.Entry entry = new FarmDebugDataPayload.Entry(9, "cow", 4, -24000, "space", "friend", "Success", 2, 1, 123, 17, 200, 190, 2399);
        FarmDebugDataPayload packet = new FarmDebugDataPayload(List.of(entry));
        check(packet.equals(roundTrip(FarmDebugDataPayload.class, packet)), "Compact debug codec changed values");
        AnimalFarmClientDebug.setEntityDebugData(packet.entries());
        Object first = AnimalFarmClientDebug.getEntityDebugLines(9);
        AnimalFarmClientDebug.setEntityDebugData(packet.entries());
        check(first == AnimalFarmClientDebug.getEntityDebugLines(9), "Unchanged debug entries rebuilt Components");
        check(entry.lines().size() == 6 && entry.lines().get(1).contains("-24000"), "Debug display lost fields");
        AnimalFarmClientDebug.disconnect();
        check(AnimalFarmClientDebug.getEntityDebugLines(9).isEmpty(), "Disconnect retained client data");
    }
}
