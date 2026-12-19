package org.betterLostItems.salts_animal_farm.client.config;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.Difficulty;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

final class MutableConfig {
    boolean enableMod;
    List<String> farmAnimals;
    List<String> scaryMobs;
    List<String> softBlocks;
    String preset;
    int minimumWeight;
    int maximumWeight;
    int positiveTaskStreakThreshold;
    int negativeTaskStreakThreshold;
    boolean loseWeightWhenHitByPlayer;
    boolean loseWeightWhenWitnessingAnimalDeath;
    double sickMovementSpeedMultiplier;
    boolean allowNonBredAnimalsToBecomeSick;
    boolean onlyBredAnimalsUseWeightAndComfort;
    boolean enableRainBehavior;
    boolean showWeightOnRightClick;
    int comfortTaskAverageDelayTicks;
    int comfortTaskDelayJitterTicks;
    int comfortSearchRadius;
    int comfortVerticalSearch;
    int comfortSpaceRetargetIntervalTicks;
    int comfortMaxPathChecksPerSearch;
    int comfortPathfindingBudgetPerTick;
    int comfortSearchesPerChunk;
    int comfortSearchesPerServer;
    int comfortRainSearchReserve;
    int comfortMemoryRadius;
    int comfortLingerTicks;
    int comfortTaskReachTimeoutTicks;
    int comfortMaxTaskTicks;
    double comfortMoveSpeed;
    int hostileScareRadius;
    int hostileScanIntervalTicks;
    int hostileScanRandomOffsetTicks;
    int hostileScareCooldownTicks;
    double hostileFleeSpeed;
    int killWitnessRadius;
    int maxKillWitnesses;
    int franticDurationTicks;
    int franticRepathTicks;
    double franticMoveSpeed;
    boolean enableDetailedDebugInformation;
    int comfortFeedbackBudgetPerAreaTick;

    MutableConfig(SaltsAnimalFarmConfig config) {
        copyFrom(config);
    }

    void setPreset(SaltsAnimalFarmConfig.Preset next, Difficulty difficulty) {
        if (next == SaltsAnimalFarmConfig.Preset.CUSTOM && SaltsAnimalFarmConfig.Preset.bySerializedName(preset) != next) {
            copyEffectivePresetValues(toConfig().sanitized().effectiveValues(difficulty));
        }
        preset = next.serializedName();
    }

    private void copyEffectivePresetValues(SaltsAnimalFarmConfig.EffectiveValues effectiveValues) {
        minimumWeight = effectiveValues.minimumWeight();
        maximumWeight = effectiveValues.maximumWeight();
        positiveTaskStreakThreshold = effectiveValues.positiveTaskStreakThreshold();
        negativeTaskStreakThreshold = effectiveValues.negativeTaskStreakThreshold();
        hostileScareRadius = effectiveValues.hostileScareRadius();
        loseWeightWhenHitByPlayer = effectiveValues.loseWeightWhenHitByPlayer();
        loseWeightWhenWitnessingAnimalDeath = effectiveValues.loseWeightWhenWitnessingAnimalDeath();
    }

    void copyFrom(SaltsAnimalFarmConfig config) {
        enableMod = config.modEnabled();
        farmAnimals = new ArrayList<>(config.farmAnimals());
        scaryMobs = new ArrayList<>(config.scaryMobs());
        softBlocks = new ArrayList<>(config.softBlocks());
        preset = config.selectedPreset().serializedName();
        minimumWeight = config.minimumWeight();
        maximumWeight = config.maximumWeight();
        positiveTaskStreakThreshold = config.positiveTaskStreakThreshold();
        negativeTaskStreakThreshold = config.negativeTaskStreakThreshold();
        loseWeightWhenHitByPlayer = config.loseWeightWhenHitByPlayer();
        loseWeightWhenWitnessingAnimalDeath = config.loseWeightWhenWitnessingAnimalDeath();
        sickMovementSpeedMultiplier = config.sanitizedSickMovementSpeedMultiplier();
        allowNonBredAnimalsToBecomeSick = config.nonBredAnimalsCanBecomeSick();
        onlyBredAnimalsUseWeightAndComfort = config.bredAnimalsOnlyUseWeightAndComfort();
        enableRainBehavior = config.rainBehaviorEnabled();
        showWeightOnRightClick = config.showWeightOnRightClick();
        comfortTaskAverageDelayTicks = config.comfortTaskAverageDelayTicks();
        comfortTaskDelayJitterTicks = config.comfortTaskDelayJitterTicks();
        comfortSearchRadius = config.comfortSearchRadius();
        comfortVerticalSearch = config.comfortVerticalSearch();
        comfortSpaceRetargetIntervalTicks = config.comfortSpaceRetargetIntervalTicks();
        comfortMaxPathChecksPerSearch = config.comfortMaxPathChecksPerSearch();
        comfortPathfindingBudgetPerTick = config.comfortPathfindingBudgetPerTick();
        comfortSearchesPerChunk = config.comfortSearchesPerChunk();
        comfortSearchesPerServer = config.comfortSearchesPerServer();
        comfortRainSearchReserve = config.comfortRainSearchReserve();
        comfortMemoryRadius = config.comfortMemoryRadius();
        comfortLingerTicks = config.comfortLingerTicks();
        comfortTaskReachTimeoutTicks = config.comfortTaskReachTimeoutTicks();
        comfortMaxTaskTicks = config.comfortMaxTaskTicks();
        comfortMoveSpeed = config.comfortMoveSpeed();
        hostileScareRadius = config.hostileScareRadius();
        hostileScanIntervalTicks = config.hostileScanIntervalTicks();
        hostileScanRandomOffsetTicks = config.hostileScanRandomOffsetTicks();
        hostileScareCooldownTicks = config.hostileScareCooldownTicks();
        hostileFleeSpeed = config.hostileFleeSpeed();
        killWitnessRadius = config.killWitnessRadius();
        maxKillWitnesses = config.maxKillWitnesses();
        franticDurationTicks = config.franticDurationTicks();
        franticRepathTicks = config.franticRepathTicks();
        franticMoveSpeed = config.franticMoveSpeed();
        enableDetailedDebugInformation = config.enableDetailedDebugInformation();
        comfortFeedbackBudgetPerAreaTick = config.comfortFeedbackBudgetPerAreaTick();
    }

    SaltsAnimalFarmConfig toConfig() {
        return new SaltsAnimalFarmConfig(
                enableMod,
                farmAnimals,
                scaryMobs,
                softBlocks,
                preset,
                minimumWeight,
                maximumWeight,
                positiveTaskStreakThreshold,
                negativeTaskStreakThreshold,
                loseWeightWhenHitByPlayer,
                loseWeightWhenWitnessingAnimalDeath,
                sickMovementSpeedMultiplier,
                allowNonBredAnimalsToBecomeSick,
                onlyBredAnimalsUseWeightAndComfort,
                enableRainBehavior,
                showWeightOnRightClick,
                comfortTaskAverageDelayTicks,
                comfortTaskDelayJitterTicks,
                comfortSearchRadius,
                comfortVerticalSearch,
                comfortSpaceRetargetIntervalTicks,
                comfortMaxPathChecksPerSearch,
                comfortPathfindingBudgetPerTick,
                comfortSearchesPerChunk,
                comfortSearchesPerServer,
                comfortRainSearchReserve,
                comfortMemoryRadius,
                comfortLingerTicks,
                comfortTaskReachTimeoutTicks,
                comfortMaxTaskTicks,
                comfortMoveSpeed,
                hostileScareRadius,
                hostileScanIntervalTicks,
                hostileScanRandomOffsetTicks,
                hostileScareCooldownTicks,
                hostileFleeSpeed,
                killWitnessRadius,
                maxKillWitnesses,
                franticDurationTicks,
                franticRepathTicks,
                franticMoveSpeed,
                enableDetailedDebugInformation,
                comfortFeedbackBudgetPerAreaTick
        );
    }
}
