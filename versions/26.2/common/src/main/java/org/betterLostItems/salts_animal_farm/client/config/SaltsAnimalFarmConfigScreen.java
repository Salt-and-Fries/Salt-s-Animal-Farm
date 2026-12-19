package org.betterLostItems.salts_animal_farm.client.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.client.config.MobPickerScreen.MobListKind;
import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ERROR_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.MUTED_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.NORMAL_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ROW_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ROW_HOVER_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.SECTION_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.trimToWidth;

public class SaltsAnimalFarmConfigScreen extends Screen {
    private final Screen parent;
    private final MutableConfig values;
    String status = "Changes apply immediately";

    public SaltsAnimalFarmConfigScreen(Screen parent) {
        super(Component.literal("Salt's Animal Farm Config"));
        this.parent = parent;
        this.values = new MutableConfig(Salts_animal_farm.CONFIG);
    }

    @Override
    protected void init() {
        rebuildMainScreen();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        graphics.text(font, Component.literal(status), 20, height - 22, status.startsWith("Invalid") ? ERROR_TEXT : MUTED_TEXT);
    }

    @Override
    public void removed() {
        ConfigPersistence.flush();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private void rebuildMainScreen() {
        clearWidgets();

        int listTop = 32;
        int listHeight = Math.max(60, height - listTop - 38);
        SettingsList settingsList = new SettingsList(minecraft, width, listHeight, listTop);
        buildSettingsEntries(settingsList);
        addRenderableWidget(settingsList);

        addRenderableWidget(Button.builder(Component.literal("Reset All"), button -> resetAll())
                .bounds(width / 2 - 104, height - 28, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> minecraft.gui.setScreen(parent))
                .bounds(width / 2 + 4, height - 28, 100, 20)
                .build());
    }

    private void buildSettingsEntries(SettingsList list) {
        SaltsAnimalFarmConfig screenConfig = values.toConfig().sanitized();
        SaltsAnimalFarmConfig.Preset selectedPreset = screenConfig.selectedPreset();
        SaltsAnimalFarmConfig.EffectiveValues effectiveValues = screenConfig.effectiveValues(previewDifficulty());
        boolean customPreset = selectedPreset == SaltsAnimalFarmConfig.Preset.CUSTOM;

        list.addSection("General");
        list.addPreset("Preset", "Controls difficulty-tuned values. Dynamic follows the current world difficulty; Custom unlocks preset-controlled fields.", selectedPreset, this::setPreset);
        list.addBoolean(
                "Enable Mod",
                "Master switch for animal goals, weighted loot, fear, rain behavior, debug labels, and commands.",
                values.enableMod,
                value -> values.enableMod = value
        );
        list.addBoolean(
                "Enable Rain Behavior",
                "Animals share shelter and stay under cover. Two minutes in direct rain costs one weight point. Snow and dry biomes are exempt.",
                values.enableRainBehavior,
                value -> values.enableRainBehavior = value
        );
        list.addBoolean("Show Weight on Right-Click", "Show weight with an empty hand. Sneak for care details.", values.showWeightOnRightClick, value -> values.showWeightOnRightClick = value);
        list.addInt("Minimum Weight", presetDescription("Lowest clamped weight value an animal can have.", customPreset), customPreset ? values.minimumWeight : effectiveValues.minimumWeight(), value -> values.minimumWeight = value, customPreset);
        list.addInt("Maximum Weight", presetDescription("Highest clamped weight value an animal can reach.", customPreset), customPreset ? values.maximumWeight : effectiveValues.maximumWeight(), value -> values.maximumWeight = value, customPreset);
        list.addInt("Positive Streak Threshold", presetDescription("Comfort successes in a row needed before each successful task starts adding weight.", customPreset), customPreset ? values.positiveTaskStreakThreshold : effectiveValues.positiveTaskStreakThreshold(), value -> values.positiveTaskStreakThreshold = value, customPreset);
        list.addInt("Negative Streak Threshold", presetDescription("Comfort failures in a row needed before each failed task starts removing weight.", customPreset), customPreset ? values.negativeTaskStreakThreshold : effectiveValues.negativeTaskStreakThreshold(), value -> values.negativeTaskStreakThreshold = value, customPreset);
        list.addDouble("Sick Movement Speed", "Movement speed multiplier used while an animal is sick at weight 0.", values.sickMovementSpeedMultiplier, value -> values.sickMovementSpeedMultiplier = value);
        list.addBoolean(
                "Allow Non-Bred Sickness",
                "When enabled, spawn eggs, commands, natural spawns, and bred animals can all fall to weight 0.",
                values.allowNonBredAnimalsToBecomeSick,
                value -> values.allowNonBredAnimalsToBecomeSick = value
        );
        list.addBoolean(
                "Bred Animals Only",
                "When enabled, only animals born from breeding use weight, comfort, sickness, fear, and weighted loot behavior.",
                values.onlyBredAnimalsUseWeightAndComfort,
                value -> values.onlyBredAnimalsUseWeightAndComfort = value
        );

        list.addSection("Lists");
        list.addAction(
                "Farm Animals",
                () -> selectionSummary(values.farmAnimals, "entry", "entries"),
                "Choose which mobs receive farm-animal behavior and weight data.",
                () -> minecraft.gui.setScreen(new MobPickerScreen(this, MobListKind.FARM_ANIMALS))
        );
        list.addAction(
                "Scary Mobs",
                () -> selectionSummary(values.scaryMobs, "entry", "entries"),
                "Choose which mobs farm animals treat as scary threats.",
                () -> minecraft.gui.setScreen(new MobPickerScreen(this, MobListKind.SCARY_MOBS))
        );
        list.addAction(
                "Soft Blocks",
                () -> selectionSummary(values.softBlocks, "entry", "entries"),
                "Choose block tags and blocks that count as soft nap spots.",
                () -> minecraft.gui.setScreen(new BlockPickerScreen(this))
        );

        list.addInt("Feedback Budget Per Area", "Maximum comfort sound/particle bursts per 16x16 area per tick; 0 is unlimited.", values.comfortFeedbackBudgetPerAreaTick, value -> values.comfortFeedbackBudgetPerAreaTick = value);
        list.addSection("Comfort Timing");
        list.addInt("Average Task Delay Ticks", "Average delay between comfort task attempts. Twenty ticks is about one second.", values.comfortTaskAverageDelayTicks, value -> values.comfortTaskAverageDelayTicks = value);
        list.addInt("Delay Jitter Ticks", "Random timing spread so animals do not all act on the same tick.", values.comfortTaskDelayJitterTicks, value -> values.comfortTaskDelayJitterTicks = value);
        list.addInt("Linger Ticks", "Inactive. Comfort tasks finish as soon as the animal meets the requirement.", values.comfortLingerTicks, value -> values.comfortLingerTicks = value, false);
        list.addInt("Task Reach Timeout Ticks", "Time in ticks for a walk of up to 16 steps. Longer routes get proportionally more time, up to the task limit.", values.comfortTaskReachTimeoutTicks, value -> values.comfortTaskReachTimeoutTicks = value);
        list.addInt("Maximum Task Ticks", "Absolute safety cap for any comfort task attempt.", values.comfortMaxTaskTicks, value -> values.comfortMaxTaskTicks = value);
        list.addDouble("Comfort Move Speed", "Movement speed used while traveling toward comfort task targets.", values.comfortMoveSpeed, value -> values.comfortMoveSpeed = value);

        list.addSection("Comfort Search");
        list.addInt("Search Radius", "Local search radius around each stop. Animals can explore up to two new areas.", values.comfortSearchRadius, value -> values.comfortSearchRadius = value);
        list.addInt("Vertical Search", "Vertical block range above and below the animal used during target search.", values.comfortVerticalSearch, value -> values.comfortVerticalSearch = value);
        list.addInt("Space Retarget Ticks", "Recheck the chosen open spot after this many game ticks. Only replace it if blocked.", values.comfortSpaceRetargetIntervalTicks, value -> values.comfortSpaceRetargetIntervalTicks = value);
        list.addInt("Max Path Checks Per Search", "Maximum routes to try from one search area. Work is spread across ticks.", values.comfortMaxPathChecksPerSearch, value -> values.comfortMaxPathChecksPerSearch = value);
        list.addInt("Pathfinding Budget Per Tick", "Shared comfort pathfinding checks allowed each server tick.", values.comfortPathfindingBudgetPerTick, value -> values.comfortPathfindingBudgetPerTick = value);
        list.addInt("Searches Per Chunk", "Concurrent normal comfort searches starting in one chunk. Default 4, maximum 64.", values.comfortSearchesPerChunk, value -> values.comfortSearchesPerChunk = value);
        list.addInt("Searches Per Server", "Concurrent normal comfort searches across dimensions. Default 64, maximum 512.", values.comfortSearchesPerServer, value -> values.comfortSearchesPerServer = value);
        list.addInt("Rain Search Reserve", "Additional search capacity for rain shelter. Default 32, maximum 256.", values.comfortRainSearchReserve, value -> values.comfortRainSearchReserve = value);
        list.addInt("Comfort Memory Radius", "Use remembered spots up to 24 blocks away by default. 0 disables memory. Maximum 64.", values.comfortMemoryRadius, value -> values.comfortMemoryRadius = value);

        list.addSection("Hostile Fear");
        list.addInt("Hostile Scare Radius", presetDescription("Distance around a farm animal scanned for scary mobs.", customPreset), customPreset ? values.hostileScareRadius : effectiveValues.hostileScareRadius(), value -> values.hostileScareRadius = value, customPreset);
        list.addInt("Scan Interval Ticks", "How often animals scan for scary mobs. Lower values react faster but do more work.", values.hostileScanIntervalTicks, value -> values.hostileScanIntervalTicks = value);
        list.addInt("Scan Random Offset Ticks", "Random offset applied to scare scans so animals do not all scan together.", values.hostileScanRandomOffsetTicks, value -> values.hostileScanRandomOffsetTicks = value);
        list.addInt("Scare Cooldown Ticks", "Minimum time before the same animal can lose weight again from hostile scare behavior.", values.hostileScareCooldownTicks, value -> values.hostileScareCooldownTicks = value);
        list.addDouble("Hostile Flee Speed", "Movement speed used when farm animals flee scary mobs.", values.hostileFleeSpeed, value -> values.hostileFleeSpeed = value);

        list.addSection("Frantic Fear");
        list.addBoolean("Lose Weight When Hit", presetDescription("Animals lose weight and panic when damaged by a player.", customPreset), customPreset ? values.loseWeightWhenHitByPlayer : effectiveValues.loseWeightWhenHitByPlayer(), value -> values.loseWeightWhenHitByPlayer = value, customPreset);
        list.addBoolean("Lose Weight From Witnessing Death", presetDescription("Animals lose weight and panic when seeing a player kill another farm animal.", customPreset), customPreset ? values.loseWeightWhenWitnessingAnimalDeath : effectiveValues.loseWeightWhenWitnessingAnimalDeath(), value -> values.loseWeightWhenWitnessingAnimalDeath = value, customPreset);
        list.addInt("Kill Witness Radius", "Distance from a player-caused animal death where other farm animals can witness it.", values.killWitnessRadius, value -> values.killWitnessRadius = value);
        list.addInt("Maximum Kill Witnesses", "Maximum number of nearby farm animals processed as witnesses.", values.maxKillWitnesses, value -> values.maxKillWitnesses = value);
        list.addInt("Frantic Duration Ticks", "How long farm animals remain frantic after player damage or death witnessing.", values.franticDurationTicks, value -> values.franticDurationTicks = value);
        list.addInt("Frantic Repath Ticks", "How often frantic animals pick a new panic movement target.", values.franticRepathTicks, value -> values.franticRepathTicks = value);
        list.addDouble("Frantic Move Speed", "Movement speed used while animals are frantic.", values.franticMoveSpeed, value -> values.franticMoveSpeed = value);

        list.addSection("Debug");
        list.addBoolean(
                "Detailed Debug Information",
                "Verbose server logs for comfort target searching, task ticking, and completion decisions.",
                values.enableDetailedDebugInformation,
                value -> values.enableDetailedDebugInformation = value
        );
    }

    private void resetAll() {
        values.copyFrom(SaltsAnimalFarmConfig.DEFAULT);
        apply("Reset all settings");
        rebuildMainScreen();
    }

    void resetList(MobListKind kind) {
        switch (kind) {
            case FARM_ANIMALS -> values.farmAnimals = new ArrayList<>(SaltsAnimalFarmConfig.DEFAULT.farmAnimals());
            case SCARY_MOBS -> values.scaryMobs = new ArrayList<>(SaltsAnimalFarmConfig.DEFAULT.scaryMobs());
        }
        apply("Reset " + kind.title.toLowerCase(Locale.ROOT));
    }

    void resetSoftBlocks() {
        values.softBlocks = new ArrayList<>(SaltsAnimalFarmConfig.DEFAULT.softBlocks());
        apply("Reset soft blocks");
    }

    private void setPreset(SaltsAnimalFarmConfig.Preset preset) {
        values.setPreset(preset, previewDifficulty());
        apply("Updated preset");
        rebuildMainScreen();
    }

    private Difficulty previewDifficulty() {
        return minecraft == null || minecraft.level == null ? Difficulty.NORMAL : minecraft.level.getDifficulty();
    }

    private static String presetDescription(String description, boolean editable) {
        return editable ? description : description + " Locked by the selected preset.";
    }

    private void apply(String message) {
        Salts_animal_farm.updateConfig(values.toConfig());
        values.copyFrom(Salts_animal_farm.CONFIG);
        status = message;
    }

    List<String> currentEntries(MobListKind kind) {
        return switch (kind) {
            case FARM_ANIMALS -> values.farmAnimals;
            case SCARY_MOBS -> values.scaryMobs;
        };
    }

    void setEntries(MobListKind kind, Collection<String> entries) {
        List<String> next = cleanEntries(entries);
        switch (kind) {
            case FARM_ANIMALS -> values.farmAnimals = next;
            case SCARY_MOBS -> values.scaryMobs = next;
        }
        apply("Updated " + kind.title.toLowerCase(Locale.ROOT));
    }

    List<String> softBlockEntries() {
        return values.softBlocks;
    }

    void setSoftBlockEntries(Collection<String> entries) {
        values.softBlocks = cleanEntries(entries);
        apply("Updated soft blocks");
    }

    private static List<String> cleanEntries(Collection<String> entries) {
        return entries.stream()
                .map(String::trim)
                .filter(entry -> !entry.isEmpty())
                .distinct()
                .toList();
    }

    private static String selectionSummary(List<String> values, String singular, String plural) {
        int count = values == null ? 0 : values.size();
        return count + " " + (count == 1 ? singular : plural);
    }

    private final class SettingsList extends ContainerObjectSelectionList<SettingsEntry> {
        private SettingsList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, 34);
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(740, Math.max(260, getWidth() - 72));
        }

        private void addSection(String label) {
            addEntry(new SectionEntry(font, label), 24);
        }

        private void addBoolean(String label, String description, boolean value, Consumer<Boolean> setter) {
            addBoolean(label, description, value, setter, true);
        }

        private void addBoolean(String label, String description, boolean value, Consumer<Boolean> setter, boolean active) {
            CycleButton<Boolean> control = CycleButton.onOffBuilder(value)
                    .displayOnlyValue()
                    .create(0, 0, 124, 20, Component.empty(), (button, selected) -> {
                        setter.accept(selected);
                        apply("Updated " + label.toLowerCase(Locale.ROOT));
                    });
            control.active = active;
            addEntry(new WidgetEntry(font, label, description, control, 124), 38);
        }

        private void addInt(String label, String description, int value, IntConsumer setter) {
            addInt(label, description, value, setter, true);
        }

        private void addInt(String label, String description, int value, IntConsumer setter, boolean active) {
            EditBox control = new EditBox(font, 0, 0, 96, 20, Component.literal(label));
            control.setMaxLength(12);
            control.setTextColor(NORMAL_TEXT);
            control.setTextColorUneditable(NORMAL_TEXT);
            control.setValue(Integer.toString(value));
            control.setEditable(active);
            control.active = active;
            control.setResponder(text -> {
                if (!control.isActive()) {
                    return;
                }

                try {
                    setter.accept(Integer.parseInt(text.trim()));
                    control.setTextColor(NORMAL_TEXT);
                    apply("Updated " + label.toLowerCase(Locale.ROOT));
                } catch (NumberFormatException exception) {
                    control.setTextColor(ERROR_TEXT);
                    status = "Invalid number: " + label;
                }
            });
            addEntry(new WidgetEntry(font, label, description, control, 96), 38);
        }

        private void addDouble(String label, String description, double value, Consumer<Double> setter) {
            addDouble(label, description, value, setter, true);
        }

        private void addDouble(String label, String description, double value, Consumer<Double> setter, boolean active) {
            EditBox control = new EditBox(font, 0, 0, 96, 20, Component.literal(label));
            control.setMaxLength(12);
            control.setTextColor(NORMAL_TEXT);
            control.setTextColorUneditable(NORMAL_TEXT);
            control.setValue(Double.toString(value));
            control.setEditable(active);
            control.active = active;
            control.setResponder(text -> {
                if (!control.isActive()) {
                    return;
                }

                try {
                    setter.accept(Double.parseDouble(text.trim()));
                    control.setTextColor(NORMAL_TEXT);
                    apply("Updated " + label.toLowerCase(Locale.ROOT));
                } catch (NumberFormatException exception) {
                    control.setTextColor(ERROR_TEXT);
                    status = "Invalid number: " + label;
                }
            });
            addEntry(new WidgetEntry(font, label, description, control, 96), 38);
        }

        private void addPreset(String label, String description, SaltsAnimalFarmConfig.Preset value, Consumer<SaltsAnimalFarmConfig.Preset> setter) {
            Button control = Button.builder(Component.literal(value.displayName()), button -> setter.accept(value.next()))
                    .bounds(0, 0, 124, 20)
                    .build();
            addEntry(new WidgetEntry(font, label, description, control, 124), 38);
        }

        private void addAction(String label, SummarySupplier summarySupplier, String description, Runnable action) {
            Button control = Button.builder(Component.literal("Edit"), button -> action.run())
                    .bounds(0, 0, 124, 20)
                    .build();
            addEntry(new ActionEntry(font, label, summarySupplier, description, control, 124), 38);
        }
    }

    private abstract static class SettingsEntry extends ContainerObjectSelectionList.Entry<SettingsEntry> {
    }

    private static final class SectionEntry extends SettingsEntry {
        private final Font font;
        private final String label;

        private SectionEntry(Font font, String label) {
            this.font = font;
            this.label = label;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            graphics.text(font, Component.literal(label), getContentX(), getContentY() + 8, SECTION_TEXT);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    private static class WidgetEntry extends SettingsEntry {
        protected final Font font;
        protected final String label;
        protected final String description;
        protected final AbstractWidget control;
        protected final int controlWidth;
        private final List<AbstractWidget> widgets;

        private WidgetEntry(Font font, String label, String description, AbstractWidget control, int controlWidth) {
            this.font = font;
            this.label = label;
            this.description = description;
            this.control = control;
            this.controlWidth = controlWidth;
            this.widgets = List.of(control);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int x = getX();
            int y = getY();
            int width = getWidth();
            int height = getHeight() - 2;

            graphics.fill(x, y + 1, x + width, y + height, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);
            int controlX = getContentRight() - controlWidth;
            int controlY = getContentY() + 8;
            control.setX(controlX);
            control.setY(controlY);
            control.setWidth(controlWidth);

            int labelWidth = Math.max(70, controlX - getContentX() - 12);
            graphics.text(font, Component.literal(trimToWidth(font, label, labelWidth)), getContentX(), getContentY() + 5, NORMAL_TEXT);
            graphics.text(font, Component.literal(trimToWidth(font, description, labelWidth)), getContentX(), getContentY() + 18, MUTED_TEXT);
            control.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    private static final class ActionEntry extends WidgetEntry {
        private final SummarySupplier summarySupplier;

        private ActionEntry(Font font, String label, SummarySupplier summarySupplier, String description, Button control, int controlWidth) {
            super(font, label, description, control, controlWidth);
            this.summarySupplier = summarySupplier;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            control.setMessage(Component.literal("Edit (" + summarySupplier.summary() + ")"));
            super.extractContent(graphics, mouseX, mouseY, hovered, partialTick);
        }
    }

    @FunctionalInterface
    private interface SummarySupplier {
        String summary();
    }
}
