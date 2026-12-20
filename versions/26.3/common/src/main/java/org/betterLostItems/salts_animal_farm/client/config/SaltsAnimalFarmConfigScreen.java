package org.betterLostItems.salts_animal_farm.client.config;

import com.mojang.blaze3d.platform.InputConstants;
import java.time.Duration;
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
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.commands.Commands;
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
    private SettingsList settings;
    private EditBox search;
    private NumberField pending;
    String status = "";

    public static Screen create(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        return canEdit(minecraft) ? new SaltsAnimalFarmConfigScreen(parent) : accessDenied(minecraft, parent);
    }

    private static boolean canEdit(Minecraft minecraft) {
        if (minecraft.hasSingleplayerServer()) return true;
        if (minecraft.level == null && minecraft.getConnection() == null) return true;
        return minecraft.player != null && Commands.LEVEL_GAMEMASTERS.check(minecraft.player.permissions());
    }

    private static Screen accessDenied(Minecraft minecraft, Screen parent) {
        return new AlertScreen(() -> minecraft.gui.setScreen(parent), Component.literal("Salt's Animal Farm"),
                Component.literal("You need operator level 2 or higher to edit settings while connected to this server."));
    }

    private SaltsAnimalFarmConfigScreen(Screen parent) {
        super(Component.literal("Salt's Animal Farm"));
        this.parent = parent;
        this.values = new MutableConfig(Salts_animal_farm.CONFIG);
    }

    @Override
    protected void init() {
        if (status.isEmpty()) status = defaultStatus();
        rebuildMainScreen();
    }

    @Override
    public void tick() {
        super.tick();
        checkAccess();
    }

    boolean checkAccess() {
        if (canEdit(minecraft)) return true;
        minecraft.gui.setScreen(accessDenied(minecraft, parent));
        return false;
    }

    private String defaultStatus() {
        return minecraft.level != null && !minecraft.hasSingleplayerServer()
                ? "Local settings only. The server controls gameplay."
                : "Hover for details. Changes save locally.";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 6, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal(trimToWidth(font, status, width - 20)),
                width / 2, 18, status.startsWith("Invalid") ? ERROR_TEXT : MUTED_TEXT);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (pending != null && !pending.isMouseOver(event.x(), event.y())) finishEdit();
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_F && event.hasControlDown()) {
            finishEdit();
            setFocused(search);
            search.setCursorPosition(search.getValue().length());
            search.setHighlightPos(0);
            return true;
        }
        if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
            int page = settings.getHeight() - 20;
            settings.setScrollAmount(settings.scrollAmount() + (event.key() == InputConstants.KEY_PAGEUP ? -page : page));
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && search.isFocused() && !search.getValue().isEmpty()) {
            search.setValue("");
            return true;
        }
        return super.keyPressed(event);
    }

    private void finishEdit() {
        if (pending != null) pending.commit(true);
    }

    @Override
    public void removed() {
        finishEdit();
        ConfigPersistence.flush();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private void rebuildMainScreen() {
        finishEdit();
        String query = search == null ? "" : search.getValue();
        double scroll = settings == null ? 0 : settings.scrollAmount();
        clearWidgets();
        int searchWidth = Math.min(280, width - 32);
        Component hint = Component.literal("Search settings");
        search = new EditBox(font, (width - searchWidth) / 2, 32, searchWidth, 20, hint);
        search.setHint(hint);
        search.setMaxLength(128);
        search.setValue(query);
        addRenderableWidget(search);

        settings = new SettingsList(minecraft, width, Math.max(60, height - 98), 60);
        buildSettingsEntries(settings);
        settings.filter(query);
        settings.setScrollAmount(scroll);
        addRenderableWidget(settings);
        search.setResponder(text -> {
            status = defaultStatus();
            settings.filter(text);
        });

        addRenderableWidget(Button.builder(Component.literal("Reset All"), button -> confirmReset())
                .bounds(width / 2 - 104, height - 28, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 + 4, height - 28, 100, 20)
                .build());
    }

    private void confirmReset() {
        minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                values.copyFrom(SaltsAnimalFarmConfig.DEFAULT);
                apply("Restored all defaults");
                settings = null;
                search = null;
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Reset all settings?"),
                Component.literal("This restores every local setting, including the animal, threat and soft block lists."),
                Component.literal("Reset All"), Component.literal("Cancel")));
    }

    private void buildSettingsEntries(SettingsList list) {
        SaltsAnimalFarmConfig screenConfig = values.toConfig().sanitized();
        SaltsAnimalFarmConfig.Preset selectedPreset = screenConfig.selectedPreset();
        SaltsAnimalFarmConfig.EffectiveValues effectiveValues = screenConfig.effectiveValues(previewDifficulty());
        boolean customPreset = selectedPreset == SaltsAnimalFarmConfig.Preset.CUSTOM;

        list.addSection("General");
        list.addBoolean(
                "Enable Mod",
                "Toggle farm care and weight effects.",
                values.enableMod,
                value -> values.enableMod = value
        );
        list.addPreset("Difficulty Preset", presetHelp(selectedPreset), selectedPreset, this::setPreset);
        list.addBoolean(
                "Rain Shelter",
                "Animals seek cover in rain. Two minutes in direct rain cost one weight point. Snow and dry biomes are exempt.",
                values.enableRainBehavior,
                value -> values.enableRainBehavior = value
        );
        list.addBoolean("Right-Click Weight", "Right-click with an empty main hand to see weight above the hotbar. Also include weight in the care report when sneaking.", values.showWeightOnRightClick, value -> values.showWeightOnRightClick = value);
        list.addBoolean("Shift-Right-Click Care", "Sneak and right-click with an empty main hand to see care details in chat. You can also use /animalfarm inspect.", values.showCareOnShiftRightClick, value -> values.showCareOnShiftRightClick = value);
        list.addBoolean(
                "Bred Animals Only",
                "Apply farm care only to animals born from breeding.",
                values.onlyBredAnimalsUseWeightAndComfort,
                value -> values.onlyBredAnimalsUseWeightAndComfort = value
        );

        list.addSection("Animals and blocks");
        list.addAction(
                "Farm Animals",
                values.farmAnimals.size(),
                "Choose which animals need care and gain weight.",
                () -> minecraft.gui.setScreen(new MobPickerScreen(this, MobListKind.FARM_ANIMALS))
        );
        list.addAction(
                "Scary Mobs",
                values.scaryMobs.size(),
                "Choose which mobs frighten farm animals.",
                () -> minecraft.gui.setScreen(new MobPickerScreen(this, MobListKind.SCARY_MOBS))
        );
        list.addAction(
                "Soft Blocks",
                values.softBlocks.size(),
                "Choose blocks and tags for comfortable naps.",
                () -> minecraft.gui.setScreen(new BlockPickerScreen(this))
        );

        list.addSection("Weight and health");
        list.addInt("Minimum Weight", presetDescription("Set to 0 to allow sickness. Use 0 to 63, below the maximum.", customPreset), customPreset ? values.minimumWeight : effectiveValues.minimumWeight(), value -> values.minimumWeight = value, customPreset);
        list.addInt("Maximum Weight", presetDescription("Weight needed for the largest body size. Range 1 to 64, above the minimum.", customPreset), customPreset ? values.maximumWeight : effectiveValues.maximumWeight(), value -> values.maximumWeight = value, customPreset);
        list.addInt("Success Streak", presetDescription("Consecutive successes needed to gain weight. Minimum 1. Each further success also counts.", customPreset), customPreset ? values.positiveTaskStreakThreshold : effectiveValues.positiveTaskStreakThreshold(), value -> values.positiveTaskStreakThreshold = value, customPreset);
        list.addInt("Failure Streak", presetDescription("Consecutive failures needed to lose weight. Minimum 1. Each further failure also counts.", customPreset), customPreset ? values.negativeTaskStreakThreshold : effectiveValues.negativeTaskStreakThreshold(), value -> values.negativeTaskStreakThreshold = value, customPreset);
        list.addBoolean(
                "Wild Animal Sickness",
                "Allow unbred animals to reach weight 0. Includes spawned animals. Requires a minimum of 0 and Bred Animals Only off.",
                values.allowNonBredAnimalsToBecomeSick,
                value -> values.allowNonBredAnimalsToBecomeSick = value
        );
        list.addDouble("Sick Speed", "Speed multiplier at weight 0. Range 0.05 to 16. A value of 1 keeps normal speed.", values.sickMovementSpeedMultiplier, value -> values.sickMovementSpeedMultiplier = value);

        list.addSection("Comfort timing");
        list.addInt("Task Delay", "Average ticks between attempts. Range 200 to 12,000,000. At normal game speed, 20 ticks take one second.", values.comfortTaskAverageDelayTicks, value -> values.comfortTaskAverageDelayTicks = value);
        list.addInt("Delay Variation", "Random variation in ticks around the task delay. Range 0 to 6,000,000. Set to 0 for a fixed delay.", values.comfortTaskDelayJitterTicks, value -> values.comfortTaskDelayJitterTicks = value);
        list.addInt("Travel Timeout", "Ticks to walk up to 16 steps. Longer routes get more time, up to the task limit. Range 20 to 12,000.", values.comfortTaskReachTimeoutTicks, value -> values.comfortTaskReachTimeoutTicks = value);
        list.addInt("Task Time Limit", "Maximum ticks per comfort task. Range 20 to 24,000.", values.comfortMaxTaskTicks, value -> values.comfortMaxTaskTicks = value);
        list.addDouble("Comfort Walk Speed", "Speed multiplier while seeking comfort. Range 0.1 to 16.", values.comfortMoveSpeed, value -> values.comfortMoveSpeed = value);

        list.addSection("Comfort search");
        list.addInt("Search Radius", "Blocks to search around each stop. Range 2 to 32. Animals can explore two more areas.", values.comfortSearchRadius, value -> values.comfortSearchRadius = value);
        list.addInt("Vertical Search", "Blocks to check above and below the animal. Range 1 to 16.", values.comfortVerticalSearch, value -> values.comfortVerticalSearch = value);
        list.addInt("Memory Radius", "Distance to remembered spots in blocks. Use 0 to 64. Set to 0 to disable memory.", values.comfortMemoryRadius, value -> values.comfortMemoryRadius = value);
        list.addInt("Space Recheck", "Ticks before checking an open spot again. Animals pick a new spot only if blocked. Range 10 to 12,000.", values.comfortSpaceRetargetIntervalTicks, value -> values.comfortSpaceRetargetIntervalTicks = value);

        list.addSection("Scary mobs");
        list.addInt("Scare Radius", presetDescription("Distance in blocks to check for scary mobs. Range 4 to 64.", customPreset), customPreset ? values.hostileScareRadius : effectiveValues.hostileScareRadius(), value -> values.hostileScareRadius = value, customPreset);
        list.addInt("Scan Interval", "Ticks between checks for scary mobs. Shorter intervals take more server time. Range 5 to 12,000,000.", values.hostileScanIntervalTicks, value -> values.hostileScanIntervalTicks = value);
        list.addInt("Scan Variation", "Maximum extra ticks between scans. Range 0 to 6,000,000. Set to 0 for a fixed interval.", values.hostileScanRandomOffsetTicks, value -> values.hostileScanRandomOffsetTicks = value);
        list.addInt("Scare Cooldown", "Ticks before a scare can cost weight again. Range 1 to 12,000,000.", values.hostileScareCooldownTicks, value -> values.hostileScareCooldownTicks = value);
        list.addDouble("Flee Speed", "Speed multiplier when fleeing scary mobs. Range 0.1 to 16.", values.hostileFleeSpeed, value -> values.hostileFleeSpeed = value);

        list.addSection("Player actions and panic");
        list.addBoolean("Panic When Hit", presetDescription("A player hit causes panic and costs two weight points.", customPreset), customPreset ? values.loseWeightWhenHitByPlayer : effectiveValues.loseWeightWhenHitByPlayer(), value -> values.loseWeightWhenHitByPlayer = value, customPreset);
        list.addBoolean("Panic After a Kill", presetDescription("Animals panic and lose two weight points if they see a player kill another farm animal.", customPreset), customPreset ? values.loseWeightWhenWitnessingAnimalDeath : effectiveValues.loseWeightWhenWitnessingAnimalDeath(), value -> values.loseWeightWhenWitnessingAnimalDeath = value, customPreset);
        list.addInt("Witness Radius", "Blocks around a kill to check for witnesses. Range 4 to 64.", values.killWitnessRadius, value -> values.killWitnessRadius = value);
        list.addInt("Witness Limit", "Animals checked for sight of each kill. Range 1 to 256.", values.maxKillWitnesses, value -> values.maxKillWitnesses = value);
        list.addInt("Panic Duration", "Ticks of panic after a hit or witnessed kill. Range 20 to 12,000,000.", values.franticDurationTicks, value -> values.franticDurationTicks = value);
        list.addInt("Panic Route Interval", "Ticks between route changes during panic. Range 5 to 12,000.", values.franticRepathTicks, value -> values.franticRepathTicks = value);
        list.addDouble("Panic Speed", "Speed multiplier during panic. Range 0.1 to 16.", values.franticMoveSpeed, value -> values.franticMoveSpeed = value);
        list.addBoolean("Scared Sounds", "Play calls while animals panic or flee. Turning this off keeps the sweat particles.", values.enableScaredSounds, value -> values.enableScaredSounds = value);
        list.addInt("Scared Sound Limit", "Maximum scared animals you can hear at once. Range 1 to 16. The server sets this limit.", values.maxSimultaneousScaredSounds, value -> values.maxSimultaneousScaredSounds = value);

        list.addSection("Performance");
        list.addInt("Routes per Search", "Routes to try per search area. Work can span several ticks. Range 1 to 64.", values.comfortMaxPathChecksPerSearch, value -> values.comfortMaxPathChecksPerSearch = value);
        list.addInt("Routes per Tick", "Shared limit on comfort path checks per server tick. Range 8 to 256.", values.comfortPathfindingBudgetPerTick, value -> values.comfortPathfindingBudgetPerTick = value);
        list.addInt("Searches per Chunk", "Active comfort searches started in one chunk. Range 1 to 64.", values.comfortSearchesPerChunk, value -> values.comfortSearchesPerChunk = value);
        list.addInt("Searches per Server", "Active comfort searches across all dimensions. Range 1 to 512.", values.comfortSearchesPerServer, value -> values.comfortSearchesPerServer = value);
        list.addInt("Shelter Searches", "Extra search slots reserved for rain shelter. Range 1 to 256.", values.comfortRainSearchReserve, value -> values.comfortRainSearchReserve = value);
        list.addInt("Feedback per Tick", "Sound and particle bursts per 16 by 16 area per tick. Range 0 to 1,024. Set to 0 for unlimited feedback.", values.comfortFeedbackBudgetPerAreaTick, value -> values.comfortFeedbackBudgetPerAreaTick = value);

        list.addSection("Diagnostics");
        list.addBoolean(
                "Detailed Logging",
                "Log comfort searches and outcomes on the server. Large farms can produce many messages.",
                values.enableDetailedDebugInformation,
                value -> values.enableDetailedDebugInformation = value
        );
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
        values.setPreset(preset);
        apply("Updated preset");
        rebuildMainScreen();
    }

    private Difficulty previewDifficulty() {
        return minecraft == null || minecraft.level == null ? Difficulty.NORMAL : minecraft.level.getDifficulty();
    }

    private String presetHelp(SaltsAnimalFarmConfig.Preset preset) {
        return switch (preset) {
            case DYNAMIC -> (minecraft.level == null ? "Follows world difficulty. The title screen previews Normal."
                    : "Follows the current world difficulty.") + " Choose Custom to edit locked settings.";
            case CUSTOM -> "Edit weight limits, streaks and fear responses. Other presets preserve these values.";
            default -> "Uses " + preset.displayName() + " rules on every difficulty. Choose Custom to edit locked settings.";
        };
    }

    private static String presetDescription(String description, boolean editable) {
        return editable ? description : "Choose Custom to edit. " + description;
    }

    private void apply(String message) {
        // A player can lose operator access with a picker or an unfinished field open.
        if (!canEdit(minecraft)) {
            values.copyFrom(Salts_animal_farm.CONFIG);
            return;
        }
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

    /** Keep unfinished text out of the live config, including dependent weight bounds. */
    private final class NumberField extends EditBox {
        private final String label;
        private final Consumer<String> setter;
        private String saved;
        private final boolean decimal;

        private NumberField(Font font, String label, Number value, Consumer<String> setter, boolean active) {
            super(font, 0, 0, 96, 20, Component.literal(label));
            this.label = label;
            this.setter = setter;
            decimal = value instanceof Double;
            saved = value.toString();
            setMaxLength(32);
            setValue(saved);
            setEditable(active);
            this.active = active;
            setTextColor(NORMAL_TEXT);
            setTextColorUneditable(MUTED_TEXT);
            setResponder(text -> {
                pending = this;
                setTextColor(NORMAL_TEXT);
                status = "Enter to save. Esc to cancel.";
            });
        }

        @Override
        public void setFocused(boolean focused) {
            if (!focused && pending == this) commit(true);
            super.setFocused(focused);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (pending == this && event.key() == InputConstants.KEY_ESCAPE) {
                setValue(saved);
                pending = null;
                status = "Edit canceled";
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                commit(false);
                return true;
            }
            return super.keyPressed(event);
        }

        private void commit(boolean leaving) {
            if (pending != this) return;
            if (values.trySetNumber(getValue(), setter)) {
                String entered = getValue().trim();
                saved = decimal ? Double.toString(Double.parseDouble(entered)) : Integer.toString(Integer.parseInt(entered));
                if (!saved.equals(getValue())) setValue(saved);
                apply("Updated " + label.toLowerCase(Locale.ROOT));
            } else {
                if (leaving) setValue(saved);
                status = "Invalid " + label.toLowerCase(Locale.ROOT) + (leaving ? ". Kept " + saved : ". Check the range.");
                if (!leaving) {
                    setTextColor(ERROR_TEXT);
                    return;
                }
            }
            pending = null;
            setTextColor(NORMAL_TEXT);
        }
    }

    private final class SettingsList extends ContainerObjectSelectionList<SettingsEntry> {
        private final List<SettingsEntry> catalog = new ArrayList<>();
        private final int controlWidth;

        private SettingsList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, 44);
            centerListVertically = false;
            controlWidth = Math.clamp(getRowWidth() / 4, 82, 118);
        }

        @Override
        public int getRowWidth() {
            return Math.min(700, Math.max(240, getWidth() - 44));
        }

        private void filter(String text) {
            String query = text.trim().toLowerCase(Locale.ROOT);
            clearEntries();
            SectionEntry heading = null;
            boolean sectionMatch = false;
            for (SettingsEntry entry : catalog) {
                if (entry instanceof SectionEntry section) {
                    heading = section;
                    sectionMatch = section.searchText.contains(query);
                } else if (sectionMatch || entry.searchText.contains(query)) {
                    if (heading != null) addEntry(heading, 24);
                    heading = null;
                    addEntry(entry, entry.rowHeight);
                }
            }
            if (children().isEmpty()) addEntry(new SectionEntry(font, "No matching settings"), 24);
            setScrollAmount(0);
        }

        private void addSection(String label) {
            catalog.add(new SectionEntry(font, label));
        }

        private void addBoolean(String label, String description, boolean value, Consumer<Boolean> setter) {
            addBoolean(label, description, value, setter, true);
        }

        private void addBoolean(String label, String description, boolean value, Consumer<Boolean> setter, boolean active) {
            CycleButton<Boolean> control = CycleButton.onOffBuilder(value)
                    .displayOnlyValue()
                    .create(0, 0, controlWidth, 20, Component.literal(label), (button, selected) -> {
                        setter.accept(selected);
                        apply("Updated " + label.toLowerCase(Locale.ROOT));
                    });
            control.active = active;
            addSetting(label, description, control);
        }

        private void addInt(String label, String description, int value, IntConsumer setter) {
            addInt(label, description, value, setter, true);
        }

        private void addInt(String label, String description, int value, IntConsumer setter, boolean active) {
            addSetting(label, description, new NumberField(font, label, value,
                    text -> setter.accept(Integer.parseInt(text)), active));
        }

        private void addDouble(String label, String description, double value, Consumer<Double> setter) {
            addSetting(label, description, new NumberField(font, label, value,
                    text -> setter.accept(Double.parseDouble(text)), true));
        }

        private void addPreset(String label, String description, SaltsAnimalFarmConfig.Preset value, Consumer<SaltsAnimalFarmConfig.Preset> setter) {
            addSetting(label, description, Button.builder(Component.literal(value.displayName()), button -> setter.accept(value.next()))
                    .createNarration(text -> Component.literal(label + ", ").append(text.get()))
                    .bounds(0, 0, controlWidth, 20).build());
        }

        private void addAction(String label, int count, String description, Runnable action) {
            addSetting(label, description, Button.builder(Component.literal("Edit (" + count + ")"), button -> action.run())
                    .createNarration(text -> Component.literal(label + ", ").append(text.get()))
                    .bounds(0, 0, controlWidth, 20).build());
        }

        private void addSetting(String label, String description, AbstractWidget control) {
            control.setWidth(controlWidth);
            catalog.add(new WidgetEntry(font, label, description, control, getRowWidth() - controlWidth - 24));
        }
    }

    private abstract static class SettingsEntry extends ContainerObjectSelectionList.Entry<SettingsEntry> {
        final String searchText;
        final int rowHeight;

        SettingsEntry(String text, int height) {
            searchText = text.toLowerCase(Locale.ROOT);
            rowHeight = height;
        }
    }

    private static final class SectionEntry extends SettingsEntry {
        private final Font font;
        private final String label;

        private SectionEntry(Font font, String label) {
            super(label, 24);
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

    private static final class WidgetEntry extends SettingsEntry {
        private final Font font;
        private final AbstractWidget control;
        private final List<AbstractWidget> widgets;
        private final List<FormattedCharSequence> labelLines;
        private final List<FormattedCharSequence> helpLines;
        private final List<FormattedCharSequence> tooltip;
        private long hoverStart;

        private static List<FormattedCharSequence> visibleHelp(Font font, String description, int width) {
            List<FormattedCharSequence> lines = font.split(Component.literal(description), width);
            int stop = description.indexOf(". ");
            if (lines.size() <= 2 || stop < 0) return lines;
            return font.split(Component.literal(description.substring(0, stop + 1)), width);
        }

        private WidgetEntry(Font font, String label, String description, AbstractWidget control, int textWidth) {
            this(font, label, description, control,
                    font.split(Component.literal(label), textWidth),
                    visibleHelp(font, description, textWidth));
        }

        private WidgetEntry(Font font, String label, String description, AbstractWidget control,
                            List<FormattedCharSequence> labels, List<FormattedCharSequence> lines) {
            super(label + " " + description, Math.max(36, 13 + (labels.size() + lines.size()) * (font.lineHeight + 1)));
            this.font = font;
            this.control = control;
            widgets = List.of(control);
            labelLines = labels;
            helpLines = lines;
            Component help = Component.literal(label + "\n" + description);
            tooltip = font.split(help, 240);
            control.setTooltip(Tooltip.create(help));
            control.setTooltipDelay(Duration.ofMillis(550));
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int x = getX();
            int y = getY();
            int right = x + getWidth();
            graphics.fill(x, y + 1, right, y + getHeight() - 2, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);
            int controlX = getContentRight() - control.getWidth();
            control.setX(controlX);
            control.setY(y + (getHeight() - control.getHeight()) / 2);
            int lineY = y + 6;
            for (FormattedCharSequence label : labelLines) {
                graphics.text(font, label, getContentX() + 4, lineY, control.active ? NORMAL_TEXT : SECTION_TEXT);
                lineY += font.lineHeight + 1;
            }
            lineY += 2;
            for (FormattedCharSequence line : helpLines) {
                graphics.text(font, line, getContentX() + 4, lineY, MUTED_TEXT);
                lineY += font.lineHeight + 1;
            }
            control.extractRenderState(graphics, mouseX, mouseY, partialTick);
            if (hovered && mouseX < controlX) {
                long now = System.nanoTime();
                if (hoverStart == 0) hoverStart = now;
                if (now - hoverStart > 550_000_000L) {
                    graphics.setTooltipForNextFrame(tooltip, mouseX, mouseY);
                }
            } else {
                hoverStart = 0;
            }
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
}
