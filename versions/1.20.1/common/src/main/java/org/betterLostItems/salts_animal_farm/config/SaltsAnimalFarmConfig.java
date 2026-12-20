package org.betterLostItems.salts_animal_farm.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LevelAccessor;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public record SaltsAnimalFarmConfig(
        Boolean enableMod,
        @SerializedName("Farm Animals")
        List<String> farmAnimals,
        @SerializedName("Scary Mobs")
        List<String> scaryMobs,
        @SerializedName("Soft Blocks")
        List<String> softBlocks,
        String preset,
        int minimumWeight,
        int maximumWeight,
        Integer positiveTaskStreakThreshold,
        Integer negativeTaskStreakThreshold,
        Boolean loseWeightWhenHitByPlayer,
        Boolean loseWeightWhenWitnessingAnimalDeath,
        Double sickMovementSpeedMultiplier,
        Boolean allowNonBredAnimalsToBecomeSick,
        Boolean onlyBredAnimalsUseWeightAndComfort,
        Boolean enableRainBehavior,
        boolean showWeightOnRightClick,
        boolean showCareOnShiftRightClick,
        int comfortTaskAverageDelayTicks,
        int comfortTaskDelayJitterTicks,
        int comfortSearchRadius,
        int comfortVerticalSearch,
        Integer comfortSpaceRetargetIntervalTicks,
        Integer comfortMaxPathChecksPerSearch,
        Integer comfortPathfindingBudgetPerTick,
        Integer comfortSearchesPerChunk,
        Integer comfortSearchesPerServer,
        Integer comfortRainSearchReserve,
        Integer comfortMemoryRadius,
        int comfortLingerTicks,
        int comfortTaskReachTimeoutTicks,
        int comfortMaxTaskTicks,
        double comfortMoveSpeed,
        int hostileScareRadius,
        int hostileScanIntervalTicks,
        int hostileScanRandomOffsetTicks,
        int hostileScareCooldownTicks,
        double hostileFleeSpeed,
        int killWitnessRadius,
        int maxKillWitnesses,
        int franticDurationTicks,
        int franticRepathTicks,
        double franticMoveSpeed,
        @SerializedName("enable_detailed_debug_information")
        boolean enableDetailedDebugInformation,
        Integer comfortFeedbackBudgetPerAreaTick,
        Boolean enableScaredSounds,
        Integer maxSimultaneousScaredSounds
) {
    public static final int MAX_SCARED_SOUNDS = 16;
    public static final SaltsAnimalFarmConfig DEFAULT = new SaltsAnimalFarmConfig(
            true,
            List.of(
                    "minecraft:cow",
                    "minecraft:mooshroom",
                    "minecraft:pig",
                    "minecraft:sheep",
                    "minecraft:chicken",
                    "minecraft:rabbit"
            ),
            List.of(
                    "#minecraft:skeletons",
                    "minecraft:zombie",
                    "minecraft:zombie_villager",
                    "minecraft:husk",
                    "minecraft:drowned",
                    "minecraft:zombified_piglin",
                    "minecraft:zombie_horse",
                    "minecraft:wither",
                    "minecraft:phantom",
                    "#minecraft:raiders",
                    "minecraft:creeper",
                    "minecraft:enderman",
                    "minecraft:warden",
                    "minecraft:creaking",
                    "minecraft:spider",
                    "minecraft:cave_spider",
                    "minecraft:silverfish",
                    "minecraft:endermite"
            ),
            List.of(
                    "#minecraft:wool",
                    "#minecraft:wool_carpets",
                    "minecraft:hay_block",
                    "minecraft:clay",
                    "minecraft:moss_block",
                    "minecraft:moss_carpet",
                    "minecraft:pale_moss_block",
                    "minecraft:pale_moss_carpet"
            ),
            Preset.DYNAMIC.serializedName(),
            1,
            8,
            2,
            1,
            true,
            false,
            0.7D,
            false,
            false,
            true,
            false,
            false,
            4000,
            2000,
            8,
            4,
            40,
            12,
            64,
            4,
            64,
            32,
            24,
            20,
            200,
            600,
            1.0,
            16,
            40,
            20,
            200,
            1.3,
            32,
            64,
            200,
            20,
            1.35,
            false,
            64,
            true,
            3
    );

    // Migrate only the unchanged shipped list; custom lists remain user-controlled.
    private static final List<String> LEGACY_SCARY_MOBS = List.of(
            "#minecraft:skeletons",
            "#minecraft:arthropod",
            "#minecraft:illager",
            "minecraft:zombie",
            "minecraft:zombie_villager",
            "minecraft:husk",
            "minecraft:drowned",
            "minecraft:creeper",
            "minecraft:enderman",
            "minecraft:witch",
            "minecraft:ravager",
            "minecraft:warden"
    );

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path configDirectory = Path.of("config");

    public static void configure(Path configDir) {
        configDirectory = configDir;
    }

    public static SaltsAnimalFarmConfig load() {
        Path path = configPath();

        if (Files.notExists(path)) {
            writeDefault(path);
            return DEFAULT;
        }

        try (Reader reader = Files.newBufferedReader(path)) {
            SaltsAnimalFarmConfig config = GSON.fromJson(reader, SaltsAnimalFarmConfig.class);
            SaltsAnimalFarmConfig sanitized = config == null ? DEFAULT : config.sanitized();
            if (config != null && !config.equals(sanitized))
                Salts_animal_farm.LOGGER.warn("Normalized Salt's Animal Farm config; missing defaults were filled and values outside safety ranges were clamped. See README for limits.");
            writeConfig(path, sanitized);
            return sanitized;
        } catch (IOException | RuntimeException exception) {
            Salts_animal_farm.LOGGER.warn("Failed to load Salt's Animal Farm config, using defaults", exception);
            return DEFAULT;
        }
    }

    /** Explicit reload is strict: a malformed file must not replace the live configuration. */
    public static SaltsAnimalFarmConfig loadForReload() throws IOException {
        try (Reader reader = Files.newBufferedReader(configPath())) {
            SaltsAnimalFarmConfig config = GSON.fromJson(reader, SaltsAnimalFarmConfig.class);
            if (config == null) throw new IOException("Config file is empty");
            return config.sanitized();
        }
    }

    private static void writeDefault(Path path) {
        writeConfig(path, DEFAULT);
    }

    public static void save(SaltsAnimalFarmConfig config) {
        writeConfig(configPath(), config);
    }

    private static Path configPath() {
        return configDirectory.resolve("salts_animal_farm.json");
    }

    private static void writeConfig(Path path, SaltsAnimalFarmConfig config) {
        try {
            Files.createDirectories(path.getParent());

            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(config, writer);
            }
        } catch (IOException exception) {
            Salts_animal_farm.LOGGER.warn("Failed to write default Salt's Animal Farm config", exception);
        }
    }

    public SaltsAnimalFarmConfig sanitized() {
        Preset sanitizedPreset = Preset.bySerializedName(preset);
        int sanitizedMinimumWeight = Math.min(63, Math.max(minimumWeight, 0));
        int sanitizedMaximumWeight = maximumWeight <= sanitizedMinimumWeight
                ? Math.max(DEFAULT.maximumWeight, sanitizedMinimumWeight + 1)
                : Math.min(64, maximumWeight);

        return new SaltsAnimalFarmConfig(
                enableMod == null ? DEFAULT.modEnabled() : enableMod,
                sanitizedList(farmAnimals, DEFAULT.farmAnimals),
                scaryMobs != null && scaryMobs.equals(LEGACY_SCARY_MOBS)
                        ? DEFAULT.scaryMobs : sanitizedList(scaryMobs, DEFAULT.scaryMobs),
                sanitizedList(softBlocks, DEFAULT.softBlocks),
                sanitizedPreset.serializedName(),
                sanitizedMinimumWeight,
                sanitizedMaximumWeight,
                positiveTaskStreakThreshold == null ? DEFAULT.positiveTaskStreakThreshold : atLeast(positiveTaskStreakThreshold, 1),
                negativeTaskStreakThreshold == null ? DEFAULT.negativeTaskStreakThreshold : atLeast(negativeTaskStreakThreshold, 1),
                loseWeightWhenHitByPlayer == null ? DEFAULT.loseWeightWhenHitByPlayer : loseWeightWhenHitByPlayer,
                loseWeightWhenWitnessingAnimalDeath == null ? DEFAULT.loseWeightWhenWitnessingAnimalDeath : loseWeightWhenWitnessingAnimalDeath,
                sickMovementSpeedMultiplier == null ? DEFAULT.sickMovementSpeedMultiplier : atLeast(sickMovementSpeedMultiplier, 0.05D),
                allowNonBredAnimalsToBecomeSick == null ? DEFAULT.allowNonBredAnimalsToBecomeSick : allowNonBredAnimalsToBecomeSick,
                onlyBredAnimalsUseWeightAndComfort == null ? DEFAULT.onlyBredAnimalsUseWeightAndComfort : onlyBredAnimalsUseWeightAndComfort,
                enableRainBehavior == null ? DEFAULT.rainBehaviorEnabled() : enableRainBehavior,
                showWeightOnRightClick,
                showCareOnShiftRightClick,
                Math.min(12000000, atLeast(comfortTaskAverageDelayTicks, 200)),
                Math.min(6000000, Math.max(comfortTaskDelayJitterTicks, 0)),
                Math.min(32, atLeast(comfortSearchRadius, 2)),
                Math.min(16, atLeast(comfortVerticalSearch, 1)),
                Math.min(12000, atLeastOrDefault(comfortSpaceRetargetIntervalTicks, DEFAULT.comfortSpaceRetargetIntervalTicks, 10)),
                Math.min(64, atLeastOrDefault(comfortMaxPathChecksPerSearch, DEFAULT.comfortMaxPathChecksPerSearch, 1)),
                Math.min(256, atLeastOrDefault(comfortPathfindingBudgetPerTick, DEFAULT.comfortPathfindingBudgetPerTick, 8)),
                Math.min(64, atLeastOrDefault(comfortSearchesPerChunk, DEFAULT.comfortSearchesPerChunk, 1)),
                Math.min(512, atLeastOrDefault(comfortSearchesPerServer, DEFAULT.comfortSearchesPerServer, 1)),
                Math.min(256, atLeastOrDefault(comfortRainSearchReserve, DEFAULT.comfortRainSearchReserve, 1)),
                Math.min(64, Math.max(comfortMemoryRadius == null ? DEFAULT.comfortMemoryRadius : comfortMemoryRadius, 0)),
                Math.min(12000, atLeast(comfortLingerTicks, 1)),
                Math.min(12000, atLeast(comfortTaskReachTimeoutTicks, 20)),
                Math.min(24000, atLeast(comfortMaxTaskTicks, 20)),
                atLeast(comfortMoveSpeed, 0.1),
                Math.min(64, atLeast(hostileScareRadius, 4)),
                Math.min(12000000, atLeast(hostileScanIntervalTicks, 5)),
                Math.min(6000000, Math.max(hostileScanRandomOffsetTicks, 0)),
                Math.min(12000000, atLeast(hostileScareCooldownTicks, 1)),
                atLeast(hostileFleeSpeed, 0.1),
                Math.min(64, atLeast(killWitnessRadius, 4)),
                Math.min(256, atLeast(maxKillWitnesses, 1)),
                Math.min(12000000, atLeast(franticDurationTicks, 20)),
                Math.min(12000, atLeast(franticRepathTicks, 5)),
                atLeast(franticMoveSpeed, 0.1),
                enableDetailedDebugInformation,
                comfortFeedbackBudgetPerAreaTick == null ? 64 : Math.min(1024, Math.max(0, comfortFeedbackBudgetPerAreaTick)),
                enableScaredSounds == null ? DEFAULT.enableScaredSounds : enableScaredSounds,
                maxSimultaneousScaredSounds == null ? DEFAULT.maxSimultaneousScaredSounds
                        : Math.max(1, Math.min(MAX_SCARED_SOUNDS, maxSimultaneousScaredSounds))
        );
    }

    public boolean rainBehaviorEnabled() {
        return Boolean.TRUE.equals(enableRainBehavior);
    }

    public boolean modEnabled() {
        return Boolean.TRUE.equals(enableMod);
    }

    public Preset selectedPreset() {
        return compiled().preset();
    }

    public EffectiveValues effectiveValues(LevelAccessor level) {
        Difficulty difficulty = level == null ? Difficulty.NORMAL : level.getDifficulty();
        return effectiveValues(difficulty);
    }

    public EffectiveValues effectiveValues(Difficulty difficulty) {
        Compiled values = compiled();
        Preset effectivePreset = values.preset() == Preset.DYNAMIC ? Preset.forDifficulty(difficulty) : values.preset();
        return effectivePreset == Preset.CUSTOM ? values.custom() : effectivePreset.difficultyValues();
    }

    public boolean nonBredAnimalsCanBecomeSick() {
        return Boolean.TRUE.equals(allowNonBredAnimalsToBecomeSick);
    }

    public boolean bredAnimalsOnlyUseWeightAndComfort() {
        return Boolean.TRUE.equals(onlyBredAnimalsUseWeightAndComfort);
    }

    public double sanitizedSickMovementSpeedMultiplier() {
        return sickMovementSpeedMultiplier == null ? DEFAULT.sickMovementSpeedMultiplier : atLeast(sickMovementSpeedMultiplier, 0.05D);
    }

    private static volatile Compiled compiledConfig;

    private Compiled compiled() {
        Compiled cached = compiledConfig;
        if (cached != null && cached.source() == this) return cached;
        Compiled result = new Compiled(this, Preset.bySerializedName(preset), customValues());
        compiledConfig = result;
        return result;
    }

    private record Compiled(SaltsAnimalFarmConfig source, Preset preset, EffectiveValues custom) { }

    private EffectiveValues customValues() {
        return new EffectiveValues(
                minimumWeight,
                maximumWeight,
                positiveTaskStreakThreshold == null ? DEFAULT.positiveTaskStreakThreshold : positiveTaskStreakThreshold,
                negativeTaskStreakThreshold == null ? DEFAULT.negativeTaskStreakThreshold : negativeTaskStreakThreshold,
                hostileScareRadius,
                Boolean.TRUE.equals(loseWeightWhenHitByPlayer),
                Boolean.TRUE.equals(loseWeightWhenWitnessingAnimalDeath)
        );
    }

    private static int atLeast(int value, int minimum) {
        return Math.max(value, minimum);
    }

    private static int atLeastOrDefault(Integer value, int fallback, int minimum) {
        return value == null || value <= 0 ? fallback : Math.max(value, minimum);
    }

    private static double atLeast(double value, double minimum) {
        return Double.isFinite(value) ? Math.min(16.0D, Math.max(value, minimum)) : minimum;
    }

    private static List<String> sanitizedList(List<String> values, List<String> fallback) {
        if (values == null) {
            return fallback;
        }

        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .toList();
    }

    public enum Preset {
        DYNAMIC("dynamic", "Dynamic", null),
        EASY("easy", "Easy", new EffectiveValues(1, 10, 1, 2, 6, false, false)),
        NORMAL("normal", "Normal", new EffectiveValues(1, 8, 2, 1, 12, true, false)),
        HARD("hard", "Hard", new EffectiveValues(0, 8, 2, 1, 16, true, true)),
        CUSTOM("custom", "Custom", null);

        private static final Preset[] CACHED_VALUES = values();
        private final String serializedName;
        private final String displayName;
        private final EffectiveValues values;

        Preset(String serializedName, String displayName, EffectiveValues values) {
            this.serializedName = serializedName;
            this.displayName = displayName;
            this.values = values;
        }

        public String serializedName() {
            return serializedName;
        }

        public String displayName() {
            return displayName;
        }

        public EffectiveValues difficultyValues() {
            return values;
        }

        public Preset next() {
            Preset[] presets = values();
            return presets[(ordinal() + 1) % presets.length];
        }

        public static Preset bySerializedName(String name) {
            if (name != null) {
                for (Preset preset : CACHED_VALUES) {
                    if (preset.serializedName.equalsIgnoreCase(name) || preset.displayName.equalsIgnoreCase(name)) {
                        return preset;
                    }
                }
            }

            return DYNAMIC;
        }

        private static Preset forDifficulty(Difficulty difficulty) {
            return switch (difficulty == null ? Difficulty.NORMAL : difficulty) {
                case PEACEFUL, EASY -> EASY;
                case NORMAL -> NORMAL;
                case HARD -> HARD;
            };
        }
    }

    public record EffectiveValues(
            int minimumWeight,
            int maximumWeight,
            int positiveTaskStreakThreshold,
            int negativeTaskStreakThreshold,
            int hostileScareRadius,
            boolean loseWeightWhenHitByPlayer,
            boolean loseWeightWhenWitnessingAnimalDeath
    ) {
    }
}
