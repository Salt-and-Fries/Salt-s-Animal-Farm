package org.betterLostItems.salts_animal_farm.client.config;

import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class SaltsAnimalFarmConfigScreen extends Screen {
    private static final int NORMAL_TEXT = 0xFFE8E8E8;
    private static final int MUTED_TEXT = 0xFFA9A9A9;
    private static final int ERROR_TEXT = 0xFFFF5555;
    private static final int SECTION_TEXT = 0xFFFFD966;
    private static final int ROW_BACKGROUND = 0x44101010;
    private static final int ROW_HOVER_BACKGROUND = 0x66303030;
    private static final int SELECTED_GREEN = 0xFF55DD77;
    private static final int DARK_OUTLINE = 0xFF4D4D4D;
    private static final int CARD_BACKGROUND = 0x77151515;
    private static final int CARD_HOVER_BACKGROUND = 0x99282828;
    private static final int SCROLLBAR_TRACK = 0x55303030;
    private static final int SCROLLBAR_THUMB = 0xFF9B9B9B;
    private static final int SCROLLBAR_THUMB_HOVER = 0xFFC8C8C8;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int MIN_SCROLLBAR_THUMB_HEIGHT = 24;

    private final Screen parent;
    private final MutableConfig values;
    private int mainScroll;
    private boolean mainScrollbarDragging;
    private int mainScrollbarDragOffset;
    private static final int LIST_TOP = 60;
    private static final int FOOTER_HEIGHT = 38;
    private List<SettingRow> settings;
    private final List<SettingRow> matches = new ArrayList<>();
    private String query = "";
    private EditBox search;
    private String status;
    private SettingRow tooltipRow;
    private long hoverStart;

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
        return new AlertScreen(() -> minecraft.setScreen(parent), Component.literal("Salt's Animal Farm"),
                Component.literal("You need operator level 2 or higher to edit settings while connected to this server."));
    }

    private SaltsAnimalFarmConfigScreen(Screen parent) {
        super(Component.literal("Salt's Animal Farm"));
        this.parent = parent;
        this.values = new MutableConfig(Salts_animal_farm.CONFIG);
    }

    @Override
    protected void init() {
        if (status == null) status = defaultStatus();
        rebuildMainScreen();
    }

    @Override
    public void tick() {
        super.tick();
        checkAccess();
    }

    private boolean checkAccess() {
        if (canEdit(minecraft)) return true;
        minecraft.setScreen(accessDenied(minecraft, parent));
        return false;
    }

    private String defaultStatus() {
        return minecraft.level != null && !minecraft.hasSingleplayerServer()
                ? "Local settings only. The server controls gameplay."
                : "Hover for details. Changes save locally.";
    }

    @Override
    public void setFocused(GuiEventListener next) {
        // A second click in the same field only repositions its cursor.
        if (getFocused() != next && (next == null || children().contains(next))) super.setFocused(next);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 6, 0xFFFFFFFF);
        graphics.drawCenteredString(font, trimToWidth(font, status, width - 20), width / 2, 18,
                status.startsWith("Invalid") ? ERROR_TEXT : MUTED_TEXT);
        renderMainRows(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() {
        setFocused(null);
        ConfigPersistence.flush();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_F && event.hasControlDown()) {
            setFocused(search);
            search.setCursorPosition(search.getValue().length());
            search.setHighlightPos(0);
            return true;
        }
        if (getFocused() instanceof NumberField field) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (field.commit()) setFocused(null);
                return true;
            }
            if (key == InputConstants.KEY_ESCAPE && field.changed()) {
                field.restore();
                status = "Edit canceled";
                setFocused(null);
                return true;
            }
        }
        if (key == InputConstants.KEY_ESCAPE && search.isFocused() && !query.isEmpty()) {
            search.setValue("");
            return true;
        }
        if (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN) {
            int step = Math.max(1, (height - LIST_TOP - FOOTER_HEIGHT) / 40);
            return setMainScroll(mainScroll + (key == InputConstants.KEY_PAGEUP ? -step : step));
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollMain(scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && beginMainScrollbarDrag(event.x(), event.y())) {
            return true;
        }
        if (getFocused() instanceof NumberField field && !field.isMouseOver(event.x(), event.y())) {
            setFocused(null);
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (event.button() == 0 && mainScrollbarDragging) {
            updateMainScrollbarDrag(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && mainScrollbarDragging) {
            mainScrollbarDragging = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void rebuildMainScreen() {
        setFocused(null);
        clearWidgets();
        int searchWidth = Math.min(280, width - 32);
        search = new EditBox(font, (width - searchWidth) / 2, 32, searchWidth, 20, Component.literal("Search settings"));
        search.setHint(Component.literal("Search settings"));
        search.setMaxLength(128);
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            status = defaultStatus();
            mainScroll = 0;
            filterRows();
        });
        addRenderableWidget(search);

        settings = buildSettingsRows();
        for (SettingRow row : settings) row.prepare();
        filterRows();

        addRenderableWidget(Button.builder(Component.literal("Reset All"), button -> confirmReset())
                .bounds(width / 2 - 104, height - 28, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 + 4, height - 28, 100, 20)
                .build());
    }

    private void filterRows() {
        matches.clear();
        SectionRow section = null;
        String filter = query.strip().toLowerCase(Locale.ROOT);
        boolean sectionMatches = false;
        for (SettingRow row : settings) {
            if (row instanceof SectionRow heading) {
                section = heading;
                sectionMatches = heading.searchable.contains(filter);
            } else if (sectionMatches || row.searchable.contains(filter)) {
                if (section != null) matches.add(section);
                section = null;
                matches.add(row);
            }
        }
        mainScroll = clamp(mainScroll, 0, maxMainScroll(matches));
        layoutRows();
    }

    private int mainWidth() {
        return Math.min(740, width - 40);
    }

    // Keep keyboard focus, hit boxes and drawing on the same set of complete rows.
    private void layoutRows() {
        for (SettingRow row : settings) {
            if (row.control != null) row.control.visible = false;
        }
        int y = LIST_TOP;
        for (int i = mainScroll; i < matches.size(); i++) {
            SettingRow row = matches.get(i);
            if (y + row.height() > height - FOOTER_HEIGHT) break;
            if (row.control != null) {
                row.control.setY(y + (row.height() - 20) / 2);
                row.control.visible = true;
            }
            y += row.height();
        }
    }

    private void renderMainRows(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int rowWidth = mainWidth();
        int rowX = (width - rowWidth) / 2;
        int y = LIST_TOP;
        SettingRow help = null;
        boolean keyboard = minecraft.getLastInputType().isKeyboard();
        if (matches.isEmpty()) {
            graphics.drawCenteredString(font, "No matching settings", width / 2, y + 14, MUTED_TEXT);
        }
        for (int i = mainScroll; i < matches.size(); i++) {
            SettingRow row = matches.get(i);
            if (y + row.height() > height - FOOTER_HEIGHT) break;
            boolean hovered = mouseX >= rowX && mouseX < rowX + rowWidth && mouseY >= y && mouseY < y + row.height() - 2;
            row.render(graphics, rowX, y, rowWidth, hovered);
            if (row.control != null) {
                row.control.render(graphics, mouseX, mouseY, partialTick);
                if (keyboard ? row.control.isFocused() : hovered) help = row;
            }
            y += row.height();
        }
        renderScrollbar(graphics, scrollbarX(rowX, rowWidth), LIST_TOP, height - LIST_TOP - FOOTER_HEIGHT,
                totalSettingRowsHeight(matches), maxMainScroll(matches), mainScroll, mouseX, mouseY, mainScrollbarDragging);
        if (help != tooltipRow) {
            tooltipRow = help;
            hoverStart = Util.getMillis();
        }
        if (help != null && !mainScrollbarDragging && (keyboard || Util.getMillis() - hoverStart >= 400)) {
            int x = keyboard ? help.control.getX() : mouseX;
            int anchorY = keyboard ? help.control.getY() : mouseY;
            graphics.setTooltipForNextFrame(font, help.tooltip, x, anchorY);
        }
    }

    private List<SettingRow> buildSettingsRows() {
        List<SettingRow> rows = new ArrayList<>();
        SaltsAnimalFarmConfig screenConfig = values.toConfig().sanitized();
        SaltsAnimalFarmConfig.Preset selectedPreset = screenConfig.selectedPreset();
        SaltsAnimalFarmConfig.EffectiveValues effectiveValues = screenConfig.effectiveValues(previewDifficulty());
        boolean customPreset = selectedPreset == SaltsAnimalFarmConfig.Preset.CUSTOM;

        section(rows, "General");
        bool(rows, "Enable Mod", "Toggle farm care and weight effects.", () -> values.enableMod, value -> values.enableMod = value);
        rows.add(new PresetRow("Difficulty Preset", presetHelp(selectedPreset), selectedPreset));
        bool(rows, "Rain Shelter", "Animals seek cover in rain. Two minutes in direct rain cost one weight point. Snow and dry biomes are exempt.", () -> values.enableRainBehavior, value -> values.enableRainBehavior = value);
        bool(rows, "Right-Click Weight", "Right-click with an empty main hand to see weight above the hotbar. Also include weight in the care report when sneaking.", () -> values.showWeightOnRightClick, value -> values.showWeightOnRightClick = value);
        bool(rows, "Shift-Right-Click Care", "Sneak and right-click with an empty main hand to see care details in chat. You can also use /animalfarm inspect.", () -> values.showCareOnShiftRightClick, value -> values.showCareOnShiftRightClick = value);
        bool(rows, "Bred Animals Only", "Apply farm care only to animals born from breeding.", () -> values.onlyBredAnimalsUseWeightAndComfort, value -> values.onlyBredAnimalsUseWeightAndComfort = value);

        section(rows, "Animals and blocks");
        rows.add(new ActionRow("Farm Animals", () -> selectionSummary(values.farmAnimals), "Choose which animals need care and gain weight.", () -> minecraft.setScreen(new MobPickerScreen(this, MobListKind.FARM_ANIMALS))));
        rows.add(new ActionRow("Scary Mobs", () -> selectionSummary(values.scaryMobs), "Choose which mobs frighten farm animals.", () -> minecraft.setScreen(new MobPickerScreen(this, MobListKind.SCARY_MOBS))));
        rows.add(new ActionRow("Soft Blocks", () -> selectionSummary(values.softBlocks), "Choose blocks and tags for comfortable naps.", () -> minecraft.setScreen(new BlockPickerScreen(this))));

        section(rows, "Weight and health");
        intRow(rows, "Minimum Weight", presetDescription("Set to 0 to allow sickness. Use 0 to 63, below the maximum.", customPreset), () -> customPreset ? values.minimumWeight : effectiveValues.minimumWeight(), value -> values.minimumWeight = value, () -> customPreset);
        intRow(rows, "Maximum Weight", presetDescription("Weight needed for the largest body size. Range 1 to 64, above the minimum.", customPreset), () -> customPreset ? values.maximumWeight : effectiveValues.maximumWeight(), value -> values.maximumWeight = value, () -> customPreset);
        intRow(rows, "Success Streak", presetDescription("Consecutive successes needed to gain weight. Minimum 1. Each further success also counts.", customPreset), () -> customPreset ? values.positiveTaskStreakThreshold : effectiveValues.positiveTaskStreakThreshold(), value -> values.positiveTaskStreakThreshold = value, () -> customPreset);
        intRow(rows, "Failure Streak", presetDescription("Consecutive failures needed to lose weight. Minimum 1. Each further failure also counts.", customPreset), () -> customPreset ? values.negativeTaskStreakThreshold : effectiveValues.negativeTaskStreakThreshold(), value -> values.negativeTaskStreakThreshold = value, () -> customPreset);
        bool(rows, "Wild Animal Sickness", "Allow unbred animals to reach weight 0. Includes spawned animals. Requires a minimum of 0 and Bred Animals Only off.", () -> values.allowNonBredAnimalsToBecomeSick, value -> values.allowNonBredAnimalsToBecomeSick = value);
        doubleRow(rows, "Sick Speed", "Speed multiplier at weight 0. Range 0.05 to 16. A value of 1 keeps normal speed.", () -> values.sickMovementSpeedMultiplier, value -> values.sickMovementSpeedMultiplier = value);

        section(rows, "Comfort timing");
        intRow(rows, "Task Delay", "Average ticks between attempts. Range 200 to 12,000,000. At normal game speed, 20 ticks take one second.", () -> values.comfortTaskAverageDelayTicks, value -> values.comfortTaskAverageDelayTicks = value);
        intRow(rows, "Delay Variation", "Random variation in ticks around the task delay. Range 0 to 6,000,000. Set to 0 for a fixed delay.", () -> values.comfortTaskDelayJitterTicks, value -> values.comfortTaskDelayJitterTicks = value);
        intRow(rows, "Travel Timeout", "Ticks to walk up to 16 steps. Longer routes get more time, up to the task limit. Range 20 to 12,000.", () -> values.comfortTaskReachTimeoutTicks, value -> values.comfortTaskReachTimeoutTicks = value);
        intRow(rows, "Task Time Limit", "Maximum ticks per comfort task. Range 20 to 24,000.", () -> values.comfortMaxTaskTicks, value -> values.comfortMaxTaskTicks = value);
        doubleRow(rows, "Comfort Walk Speed", "Speed multiplier while seeking comfort. Range 0.1 to 16.", () -> values.comfortMoveSpeed, value -> values.comfortMoveSpeed = value);

        section(rows, "Comfort search");
        intRow(rows, "Search Radius", "Blocks to search around each stop. Range 2 to 32. Animals can explore two more areas.", () -> values.comfortSearchRadius, value -> values.comfortSearchRadius = value);
        intRow(rows, "Vertical Search", "Blocks to check above and below the animal. Range 1 to 16.", () -> values.comfortVerticalSearch, value -> values.comfortVerticalSearch = value);
        intRow(rows, "Memory Radius", "Distance to remembered spots in blocks. Use 0 to 64. Set to 0 to disable memory.", () -> values.comfortMemoryRadius, value -> values.comfortMemoryRadius = value);
        intRow(rows, "Space Recheck", "Ticks before checking an open spot again. Animals pick a new spot only if blocked. Range 10 to 12,000.", () -> values.comfortSpaceRetargetIntervalTicks, value -> values.comfortSpaceRetargetIntervalTicks = value);

        section(rows, "Scary mobs");
        intRow(rows, "Scare Radius", presetDescription("Distance in blocks to check for scary mobs. Range 4 to 64.", customPreset), () -> customPreset ? values.hostileScareRadius : effectiveValues.hostileScareRadius(), value -> values.hostileScareRadius = value, () -> customPreset);
        intRow(rows, "Scan Interval", "Ticks between checks for scary mobs. Shorter intervals take more server time. Range 5 to 12,000,000.", () -> values.hostileScanIntervalTicks, value -> values.hostileScanIntervalTicks = value);
        intRow(rows, "Scan Variation", "Maximum extra ticks between scans. Range 0 to 6,000,000. Set to 0 for a fixed interval.", () -> values.hostileScanRandomOffsetTicks, value -> values.hostileScanRandomOffsetTicks = value);
        intRow(rows, "Scare Cooldown", "Ticks before a scare can cost weight again. Range 1 to 12,000,000.", () -> values.hostileScareCooldownTicks, value -> values.hostileScareCooldownTicks = value);
        doubleRow(rows, "Flee Speed", "Speed multiplier when fleeing scary mobs. Range 0.1 to 16.", () -> values.hostileFleeSpeed, value -> values.hostileFleeSpeed = value);

        section(rows, "Player actions and panic");
        rows.add(new BooleanRow("Panic When Hit", presetDescription("A player hit causes panic and costs two weight points.", customPreset), () -> customPreset ? values.loseWeightWhenHitByPlayer : effectiveValues.loseWeightWhenHitByPlayer(), value -> values.loseWeightWhenHitByPlayer = value, customPreset));
        rows.add(new BooleanRow("Panic After a Kill", presetDescription("Animals panic and lose two weight points if they see a player kill another farm animal.", customPreset), () -> customPreset ? values.loseWeightWhenWitnessingAnimalDeath : effectiveValues.loseWeightWhenWitnessingAnimalDeath(), value -> values.loseWeightWhenWitnessingAnimalDeath = value, customPreset));
        intRow(rows, "Witness Radius", "Blocks around a kill to check for witnesses. Range 4 to 64.", () -> values.killWitnessRadius, value -> values.killWitnessRadius = value);
        intRow(rows, "Witness Limit", "Animals checked for sight of each kill. Range 1 to 256.", () -> values.maxKillWitnesses, value -> values.maxKillWitnesses = value);
        intRow(rows, "Panic Duration", "Ticks of panic after a hit or witnessed kill. Range 20 to 12,000,000.", () -> values.franticDurationTicks, value -> values.franticDurationTicks = value);
        intRow(rows, "Panic Route Interval", "Ticks between route changes during panic. Range 5 to 12,000.", () -> values.franticRepathTicks, value -> values.franticRepathTicks = value);
        doubleRow(rows, "Panic Speed", "Speed multiplier during panic. Range 0.1 to 16.", () -> values.franticMoveSpeed, value -> values.franticMoveSpeed = value);
        bool(rows, "Scared Sounds", "Play calls while animals panic or flee. Turning this off keeps the sweat particles.", () -> values.enableScaredSounds, value -> values.enableScaredSounds = value);
        intRow(rows, "Scared Sound Limit", "Maximum scared animals you can hear at once. Range 1 to 16. The server sets this limit.", () -> values.maxSimultaneousScaredSounds, value -> values.maxSimultaneousScaredSounds = value);

        section(rows, "Performance");
        intRow(rows, "Routes per Search", "Routes to try per search area. Work can span several ticks. Range 1 to 64.", () -> values.comfortMaxPathChecksPerSearch, value -> values.comfortMaxPathChecksPerSearch = value);
        intRow(rows, "Routes per Tick", "Shared limit on comfort path checks per server tick. Range 8 to 256.", () -> values.comfortPathfindingBudgetPerTick, value -> values.comfortPathfindingBudgetPerTick = value);
        intRow(rows, "Searches per Chunk", "Active comfort searches started in one chunk. Range 1 to 64.", () -> values.comfortSearchesPerChunk, value -> values.comfortSearchesPerChunk = value);
        intRow(rows, "Searches per Server", "Active comfort searches across all dimensions. Range 1 to 512.", () -> values.comfortSearchesPerServer, value -> values.comfortSearchesPerServer = value);
        intRow(rows, "Shelter Searches", "Extra search slots reserved for rain shelter. Range 1 to 256.", () -> values.comfortRainSearchReserve, value -> values.comfortRainSearchReserve = value);
        intRow(rows, "Feedback per Tick", "Sound and particle bursts per 16 by 16 area per tick. Range 0 to 1,024. Set to 0 for unlimited feedback.", () -> values.comfortFeedbackBudgetPerAreaTick, value -> values.comfortFeedbackBudgetPerAreaTick = value);

        section(rows, "Diagnostics");
        bool(rows, "Detailed Logging", "Log comfort searches and outcomes on the server. Large farms can produce many messages.", () -> values.enableDetailedDebugInformation, value -> values.enableDetailedDebugInformation = value);
        return rows;
    }

    private void section(List<SettingRow> rows, String label) {
        rows.add(new SectionRow(label));
    }

    private void bool(List<SettingRow> rows, String label, String description, BooleanSupplier getter, Consumer<Boolean> setter) {
        rows.add(new BooleanRow(label, description, getter, setter, true));
    }

    private void intRow(List<SettingRow> rows, String label, String description, IntSupplier getter, IntConsumer setter) {
        intRow(rows, label, description, getter, setter, () -> true);
    }

    private void intRow(List<SettingRow> rows, String label, String description, IntSupplier getter, IntConsumer setter, BooleanSupplier active) {
        rows.add(new NumberRow(label, description, () -> Integer.toString(getter.getAsInt()),
                text -> setter.accept(Integer.parseInt(text)), active.getAsBoolean()));
    }

    private void doubleRow(List<SettingRow> rows, String label, String description, DoubleSupplier getter, DoubleConsumer setter) {
        rows.add(new NumberRow(label, description, () -> Double.toString(getter.getAsDouble()), text -> {
            double number = Double.parseDouble(text);
            if (!Double.isFinite(number)) throw new NumberFormatException();
            setter.accept(number);
        }, true));
    }

    private void confirmReset() {
        minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                values.copyFrom(SaltsAnimalFarmConfig.DEFAULT);
                query = "";
                mainScroll = 0;
                apply("Restored all defaults", false);
            }
            minecraft.setScreen(this);
        }, Component.literal("Reset all settings?"),
                Component.literal("This restores every default, including the animal, threat and soft block lists."),
                Component.literal("Reset All"), Component.literal("Cancel")));
    }

    private void resetList(MobListKind kind) {
        setEntries(kind, kind == MobListKind.FARM_ANIMALS ? SaltsAnimalFarmConfig.DEFAULT.farmAnimals() : SaltsAnimalFarmConfig.DEFAULT.scaryMobs());
    }

    private void resetSoftBlocks() {
        setSoftBlockEntries(SaltsAnimalFarmConfig.DEFAULT.softBlocks());
    }

    private void setPreset(SaltsAnimalFarmConfig.Preset preset) {
        values.setPreset(preset);
        apply("Updated preset", true);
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

    private void apply(String message, boolean rebuild) {
        // A player can lose operator access with a picker or an unfinished field open.
        if (!canEdit(minecraft)) {
            values.copyFrom(Salts_animal_farm.CONFIG);
            return;
        }
        Salts_animal_farm.updateConfig(values.toConfig());
        values.copyFrom(Salts_animal_farm.CONFIG);
        status = message;
        if (rebuild) {
            init();
        }
    }

    private List<String> currentEntries(MobListKind kind) {
        return kind == MobListKind.FARM_ANIMALS ? values.farmAnimals : values.scaryMobs;
    }

    private void setEntries(MobListKind kind, Collection<String> entries) {
        if (kind == MobListKind.FARM_ANIMALS) {
            values.farmAnimals = cleanEntries(entries);
        } else {
            values.scaryMobs = cleanEntries(entries);
        }
        apply("Updated " + kind.title.toLowerCase(Locale.ROOT), false);
    }

    private void setSoftBlockEntries(Collection<String> entries) {
        values.softBlocks = cleanEntries(entries);
        apply("Updated soft blocks", false);
    }

    private static List<String> cleanEntries(Collection<String> entries) {
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String entry : entries) {
            if (entry != null && !entry.isBlank()) {
                cleaned.add(entry.trim());
            }
        }
        return new ArrayList<>(cleaned);
    }

    private static String normalizeCustomEntry(String text, boolean allowTag) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        boolean tag = trimmed.startsWith("#");
        if (tag && !allowTag) {
            return null;
        }
        String idText = tag ? trimmed.substring(1) : trimmed;
        if (idText.isEmpty() || idText.startsWith(":") || idText.endsWith(":")) {
            return null;
        }
        Identifier id = Identifier.tryParse(idText);
        if (id == null) {
            return null;
        }
        return tag ? "#" + id : id.toString();
    }

    private static String selectionSummary(List<String> values) {
        int count = values == null ? 0 : values.size();
        return Integer.toString(count);
    }

    private static String trimToWidth(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String ellipsis = "...";
        int allowed = Math.max(0, width - font.width(ellipsis));
        return font.plainSubstrByWidth(text, allowed) + ellipsis;
    }

    private static String searchText(String... values) {
        return String.join(" ", values).toLowerCase(Locale.ROOT);
    }

    private static String idString(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static String idString(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    private static String shortIdentifier(Identifier id) {
        return "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
    }

    private static String displayIdentifier(Identifier id) {
        return id.toString();
    }

    private static String blockLabel(Block block) {
        String name = block.getName().getString();
        return idString(block).contains("_wall_") && !name.toLowerCase(Locale.ROOT).contains("wall")
                ? name + " (wall)" : name;
    }

    private static String titleFromPath(String path) {
        String[] words = path.split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                builder.append(word.substring(1));
            }
        }
        return builder.toString();
    }

    private static boolean isConfigurableMob(EntityType<?> type) {
        return type.canSummon() && type.getCategory() != MobCategory.MISC;
    }

    private static boolean isPassiveMob(EntityType<?> type) {
        MobCategory category = type.getCategory();
        return category.isFriendly() && category != MobCategory.MONSTER;
    }

    private static void drawOutline(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private int rowWidth(int max) {
        return Math.min(max, Math.max(260, width - 72));
    }

    private int scrollbarX(int rowX, int rowWidth) {
        return Math.min(width - SCROLLBAR_WIDTH - 8, rowX + rowWidth + 8);
    }

    private boolean scrollMain(double delta) {
        return delta != 0 && setMainScroll(mainScroll + scrollDirection(delta));
    }

    private boolean setMainScroll(int scroll) {
        int next = clamp(scroll, 0, maxMainScroll(matches));
        if (next == mainScroll) {
            return false;
        }
        if (getFocused() != search) setFocused(null);
        mainScroll = next;
        layoutRows();
        return true;
    }

    private int maxMainScroll(List<SettingRow> rows) {
        int viewportHeight = Math.max(0, height - FOOTER_HEIGHT - LIST_TOP);
        int trailingHeight = 0;
        for (int index = rows.size() - 1; index >= 0; index--) {
            trailingHeight += rows.get(index).height();
            if (trailingHeight > viewportHeight) {
                return Math.min(index + 1, rows.size() - 1);
            }
        }
        return 0;
    }

    private int totalSettingRowsHeight(List<SettingRow> rows) {
        int total = 0;
        for (SettingRow row : rows) {
            total += row.height();
        }
        return total;
    }

    private boolean beginMainScrollbarDrag(double mouseX, double mouseY) {
        List<SettingRow> rows = matches;
        int listTop = LIST_TOP;
        int viewportHeight = Math.max(0, height - FOOTER_HEIGHT - listTop);
        int rowWidth = mainWidth();
        int rowX = (width - rowWidth) / 2;
        int maxScroll = maxMainScroll(rows);
        int contentHeight = totalSettingRowsHeight(rows);
        int scrollbarX = scrollbarX(rowX, rowWidth);
        if (!isInScrollbar(mouseX, mouseY, scrollbarX, listTop, viewportHeight, contentHeight, maxScroll)) {
            return false;
        }
        int thumbHeight = scrollbarThumbHeight(viewportHeight, contentHeight);
        int thumbY = scrollbarThumbY(listTop, viewportHeight, thumbHeight, mainScroll, maxScroll);
        mainScrollbarDragOffset = mouseY >= thumbY && mouseY <= thumbY + thumbHeight ? (int) mouseY - thumbY : thumbHeight / 2;
        mainScrollbarDragging = true;
        updateMainScrollbarDrag(mouseY);
        return true;
    }

    private void updateMainScrollbarDrag(double mouseY) {
        List<SettingRow> rows = matches;
        int listTop = LIST_TOP;
        int viewportHeight = Math.max(0, height - FOOTER_HEIGHT - listTop);
        int maxScroll = maxMainScroll(rows);
        int thumbHeight = scrollbarThumbHeight(viewportHeight, totalSettingRowsHeight(rows));
        setMainScroll(scrollForScrollbarMouse(mouseY, listTop, viewportHeight, thumbHeight, mainScrollbarDragOffset, maxScroll));
    }

    private void renderScrollbar(GuiGraphics graphics, int x, int y, int viewportHeight, int contentHeight, int maxScroll, int scroll, int mouseX, int mouseY, boolean dragging) {
        if (!shouldShowScrollbar(viewportHeight, contentHeight, maxScroll)) {
            return;
        }
        int thumbHeight = scrollbarThumbHeight(viewportHeight, contentHeight);
        int thumbY = scrollbarThumbY(y, viewportHeight, thumbHeight, scroll, maxScroll);
        boolean hovered = dragging || (mouseX >= x - 2 && mouseX < x + SCROLLBAR_WIDTH + 2 && mouseY >= thumbY && mouseY < thumbY + thumbHeight);
        graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + viewportHeight, SCROLLBAR_TRACK);
        graphics.fill(x, thumbY, x + SCROLLBAR_WIDTH, thumbY + thumbHeight, hovered ? SCROLLBAR_THUMB_HOVER : SCROLLBAR_THUMB);
    }

    private static boolean isInScrollbar(double mouseX, double mouseY, int x, int y, int viewportHeight, int contentHeight, int maxScroll) {
        return shouldShowScrollbar(viewportHeight, contentHeight, maxScroll)
                && mouseX >= x - 3
                && mouseX < x + SCROLLBAR_WIDTH + 3
                && mouseY >= y
                && mouseY < y + viewportHeight;
    }

    private static boolean shouldShowScrollbar(int viewportHeight, int contentHeight, int maxScroll) {
        return viewportHeight > 0 && contentHeight > viewportHeight && maxScroll > 0;
    }

    private static int scrollbarThumbHeight(int viewportHeight, int contentHeight) {
        if (viewportHeight <= 0 || contentHeight <= 0) {
            return 0;
        }
        return clamp((int) Math.round((double) viewportHeight * viewportHeight / contentHeight), MIN_SCROLLBAR_THUMB_HEIGHT, viewportHeight);
    }

    private static int scrollbarThumbY(int y, int viewportHeight, int thumbHeight, int scroll, int maxScroll) {
        if (maxScroll <= 0 || viewportHeight <= thumbHeight) {
            return y;
        }
        return y + (int) Math.round((viewportHeight - thumbHeight) * (scroll / (double) maxScroll));
    }

    private static int scrollForScrollbarMouse(double mouseY, int y, int viewportHeight, int thumbHeight, int dragOffset, int maxScroll) {
        int travel = viewportHeight - thumbHeight;
        if (travel <= 0 || maxScroll <= 0) {
            return 0;
        }
        double ratio = (mouseY - dragOffset - y) / travel;
        return clamp((int) Math.round(ratio * maxScroll), 0, maxScroll);
    }

    private static int scrollDirection(double delta) {
        return delta > 0.0D ? -1 : 1;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private abstract class SettingRow {
        final String label;
        final String description;
        final String searchable;
        AbstractWidget control;
        private String visibleLabel;
        private String firstLine;
        private String secondLine;
        private List<FormattedCharSequence> tooltip;

        SettingRow(String label, String description) {
            this.label = label;
            this.description = description;
            this.searchable = searchText(label, description);
        }

        int height() {
            return 40;
        }

        void prepare() {
            int controlWidth = clamp(mainWidth() / 4, 82, 112);
            int right = (width + mainWidth()) / 2 - 6;
            control = addWidget(createControl(right - controlWidth, controlWidth));
            int available = mainWidth() - controlWidth - 22;
            visibleLabel = trimToWidth(font, label, available);
            String text = description;
            // Use a complete short explanation when the full help would be clipped.
            if (font.split(Component.literal(text), available).size() > 2) {
                int stop = description.indexOf(". ");
                if (stop > 0) text = description.substring(0, stop + 1);
            }
            firstLine = font.plainSubstrByWidth(text, available);
            if (firstLine.length() < text.length() && text.charAt(firstLine.length()) != ' ') {
                int space = firstLine.lastIndexOf(' ');
                if (space > 0) firstLine = firstLine.substring(0, space);
            }
            secondLine = trimToWidth(font, text.substring(firstLine.length()).stripLeading(), available);
            tooltip = font.split(Component.literal(label + "\n" + description), Math.min(width - 48, 250));
        }

        void render(GuiGraphics graphics, int x, int y, int width, boolean hovered) {
            graphics.fill(x, y + 1, x + width, y + height() - 2, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);
            graphics.drawString(font, visibleLabel, x + 8, y + 4, control.active ? NORMAL_TEXT : SECTION_TEXT);
            graphics.drawString(font, firstLine, x + 8, y + 16, MUTED_TEXT);
            graphics.drawString(font, secondLine, x + 8, y + 26, MUTED_TEXT);
        }

        abstract AbstractWidget createControl(int x, int width);

        Button button(String value, Button.OnPress action, int x, int width) {
            return Button.builder(Component.literal(value), action)
                    .createNarration(defaultText -> Component.literal(label + ", ").append(defaultText.get()))
                    .bounds(x, 0, width, 20).build();
        }
    }

    private final class SectionRow extends SettingRow {
        SectionRow(String label) {
            super(label, "");
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean hovered) {
            graphics.drawString(font, label, x + 8, y + 6, SECTION_TEXT);
        }

        @Override
        void prepare() {}

        @Override
        AbstractWidget createControl(int x, int width) {
            return null;
        }
    }

    private final class BooleanRow extends SettingRow {
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private final boolean active;

        BooleanRow(String label, String description, BooleanSupplier getter, Consumer<Boolean> setter, boolean active) {
            super(label, description);
            this.getter = getter;
            this.setter = setter;
            this.active = active;
        }

        @Override
        AbstractWidget createControl(int x, int width) {
            Button toggle = button(getter.getAsBoolean() ? "On" : "Off", button -> {
                setter.accept(!getter.getAsBoolean());
                apply("Updated " + label.toLowerCase(Locale.ROOT), false);
                button.setMessage(Component.literal(getter.getAsBoolean() ? "On" : "Off"));
            }, x, width);
            toggle.active = active;
            return toggle;
        }
    }

    private final class PresetRow extends SettingRow {
        private final SaltsAnimalFarmConfig.Preset preset;

        PresetRow(String label, String description, SaltsAnimalFarmConfig.Preset preset) {
            super(label, description);
            this.preset = preset;
        }

        @Override
        AbstractWidget createControl(int x, int width) {
            return button(preset.displayName(), button -> setPreset(preset.next()), x, width);
        }
    }

    private final class NumberRow extends SettingRow {
        private final Supplier<String> getter;
        private final Consumer<String> setter;
        private final boolean active;

        NumberRow(String label, String description, Supplier<String> getter, Consumer<String> setter, boolean active) {
            super(label, description);
            this.getter = getter;
            this.setter = setter;
            this.active = active;
        }

        @Override
        AbstractWidget createControl(int x, int width) {
            return new NumberField(this, x, width);
        }
    }

    // A partial edit must never update another setting, e.g. raise the maximum weight.
    private final class NumberField extends EditBox {
        private final NumberRow row;

        NumberField(NumberRow row, int x, int width) {
            super(SaltsAnimalFarmConfigScreen.this.font, x, 0, width, 20, Component.literal(row.label));
            this.row = row;
            setMaxLength(32);
            setEditable(row.active);
            active = row.active;
            setTextColorUneditable(MUTED_TEXT);
            restore();
            setResponder(text -> {
                setTextColor(NORMAL_TEXT);
                status = changed() ? "Enter to save. Esc to cancel." : defaultStatus();
            });
        }

        private boolean changed() {
            return !getValue().equals(row.getter.get());
        }

        private void restore() {
            setValue(row.getter.get());
            setTextColor(NORMAL_TEXT);
        }

        @Override
        public void setFocused(boolean focused) {
            if (!focused && isFocused() && !commit()) {
                restore();
                status = "Invalid " + row.label.toLowerCase(Locale.ROOT) + ". Kept " + row.getter.get();
            }
            super.setFocused(focused);
        }

        private boolean commit() {
            if (!changed()) return true;
            if (!values.trySetNumber(getValue(), row.setter)) {
                setTextColor(ERROR_TEXT);
                status = "Invalid value. Hover for limits or press Esc.";
                return false;
            }
            restore();
            apply("Updated " + row.label.toLowerCase(Locale.ROOT), false);
            return true;
        }
    }

    private final class ActionRow extends SettingRow {
        private final Supplier<String> summary;
        private final Runnable action;

        ActionRow(String label, Supplier<String> summary, String description, Runnable action) {
            super(label, description);
            this.summary = summary;
            this.action = action;
        }

        @Override
        AbstractWidget createControl(int x, int width) {
            return button("Edit (" + summary.get() + ")", button -> action.run(), x, width);
        }
    }

    private enum MobListKind {
        FARM_ANIMALS("Farm Animals", "Passive only"),
        SCARY_MOBS("Scary Mobs", "Monsters only");

        private final String title;
        private final String filterLabel;

        MobListKind(String title, String filterLabel) {
            this.title = title;
            this.filterLabel = filterLabel;
        }
    }

    /** The picker header stays mounted while search, scrolling and selection update only visible rows. */
    private abstract class PickerScreen extends Screen {
        private static final int TOP = 60;
        private static final int GAP = 6;
        private final List<PickerRow> rows = new ArrayList<>();
        private final List<Button> rowButtons = new ArrayList<>();
        private final List<Cell> cells = new ArrayList<>();
        private record Cell(boolean selected, ItemStack stack, Component tooltip) {}
        final UiMemo memo = new UiMemo();
        final SaltsAnimalFarmConfigScreen owner;
        final MobListKind kind;
        final PickerTags<?> tags;
        private boolean filterEnabled = true;
        private String query = "";
        private String needle = "";
        private String feedback = "";
        private EditBox searchBox;
        private int scroll;
        private int maxScroll;
        private int contentHeight;
        private int visibleRows;
        private boolean draggingBar;
        private int dragOffset;
        private Object catalogRevision;

        PickerScreen(SaltsAnimalFarmConfigScreen owner, MobListKind kind) {
            super(Component.literal(kind == null ? "Soft Blocks" : kind.title));
            this.owner = owner;
            this.kind = kind;
            this.tags = kind == null ? new PickerTags<>(memo, BuiltInRegistries.BLOCK)
                    : new PickerTags<>(memo, BuiltInRegistries.ENTITY_TYPE);
        }

        abstract List<String> entries();
        abstract void saveEntries(Collection<String> entries);
        abstract void resetEntries();
        abstract void buildRows();
        abstract ItemStack preview(Choice choice);

        final Set<String> selection() {
            List<String> configured = entries();
            return memo.get("selection", configured, () -> {
                Set<String> result = new LinkedHashSet<>();
                for (String entry : configured) {
                    String normalized = normalizeCustomEntry(entry, true);
                    result.add(normalized == null ? entry : normalized);
                }
                return result;
            });
        }

        private List<String> matchingTags(Choice choice) {
            return choice.entry.startsWith("#") ? List.of() : tags.matchingTags(selection(), choice.entry);
        }

        private void toggle(Choice choice) {
            if (choice.source == null) {
                confirmDelete(choice.entry);
                return;
            }
            LinkedHashSet<String> next = new LinkedHashSet<>(selection());
            List<String> matching = matchingTags(choice);
            if (!matching.isEmpty()) {
                minecraft.setScreen(new ConfirmScreen(confirmed -> {
                    if (confirmed) {
                        next.removeAll(matching);
                        for (String tag : matching) next.addAll(tags.members(tag));
                        next.remove(choice.entry);
                        saveEntries(next);
                        feedback = "Tag selection updated";
                    }
                    minecraft.setScreen(this);
                }, Component.literal("Remove one tag member?"),
                        Component.literal("This replaces the matching tags with their other members. Future tag changes will no longer apply."),
                        Component.literal("Remove"), Component.literal("Cancel")));
                return;
            }
            boolean removed = next.remove(choice.entry);
            if (!removed) next.add(choice.entry);
            saveEntries(next);
            feedback = removed ? "Entry removed" : "Entry added";
            refreshButtons();
        }

        final boolean matches(Choice choice) {
            return choice.searchable.contains(needle);
        }

        final boolean visibleMob(boolean passive) {
            return !filterEnabled || passive == (kind == MobListKind.FARM_ANIMALS);
        }

        private int listWidth() {
            return Math.min(kind == null ? 780 : 680, width - 40);
        }

        private int left() {
            return (width - listWidth()) / 2;
        }

        private int columns() {
            return kind == null ? Math.max(1, (listWidth() + GAP) / (88 + GAP)) : 1;
        }

        private int cellWidth() {
            return (listWidth() + GAP) / columns() - GAP;
        }

        private int itemHeight() {
            return kind == null ? 56 : 44;
        }

        private int viewport() {
            return height - TOP - 36;
        }

        @Override
        protected void init() {
            clearWidgets();
            rowButtons.clear();
            draggingBar = false;
            int headerWidth = Math.min(514, width - 24);
            int x = (width - headerWidth) / 2;
            int right = x + headerWidth;
            if (kind != null) {
                int filterWidth = Math.min(128, Math.max(106, font.width(filterLabel()) + 16));
                addRenderableWidget(Button.builder(Component.literal(filterLabel()), button -> {
                    filterEnabled = !filterEnabled;
                    feedback = "";
                    button.setMessage(Component.literal(filterLabel()));
                    scroll = 0;
                    refreshRows();
                }).bounds(x, 33, filterWidth, 20).build());
                x += filterWidth + GAP;
            }

            String hint = kind == null ? "Search blocks and tags" : "Search mobs";
            searchBox = new EditBox(font, x, 33, right - x - 84 - GAP, 20, Component.literal(hint));
            searchBox.setMaxLength(512);
            searchBox.setHint(Component.literal(hint));
            searchBox.setValue(query);
            searchBox.setResponder(value -> {
                query = value;
                feedback = "";
                scroll = 0;
                refreshRows();
            });
            addRenderableWidget(searchBox);
            addRenderableWidget(Button.builder(Component.literal("Add Custom"), button ->
                    minecraft.setScreen(new AddEntryScreen())).bounds(right - 84, 33, 84, 20).build());

            addRenderableOnly(this::renderRows);
            addRenderableWidget(Button.builder(Component.literal("Reset List"), button -> confirmReset())
                    .bounds(width / 2 - 104, height - 28, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                    .bounds(width / 2 + 4, height - 28, 100, 20).build());
            refreshRows();
        }

        private String filterLabel() {
            return kind.filterLabel + (filterEnabled ? ": On" : ": Off");
        }

        private void confirmReset() {
            minecraft.setScreen(new ConfirmScreen(confirmed -> {
                if (confirmed) {
                    resetEntries();
                    feedback = "Defaults restored";
                    scroll = 0;
                    query = "";
                }
                minecraft.setScreen(this);
            }, Component.literal("Reset " + title.getString() + "?"),
                    Component.literal("Replace this list with its defaults? Custom entries in this list will be removed."),
                    Component.literal("Reset List"), Component.literal("Cancel")));
        }

        final void confirmDelete(String entry) {
            minecraft.setScreen(new ConfirmScreen(confirmed -> {
                if (confirmed) {
                    LinkedHashSet<String> next = new LinkedHashSet<>(entries());
                    next.remove(entry);
                    saveEntries(next);
                    feedback = "Entry removed";
                }
                minecraft.setScreen(this);
            }, Component.literal("Remove from " + title.getString() + "?"),
                    Component.literal(entry), Component.literal("Remove"), Component.literal("Cancel")));
        }

        @Override
        public void onClose() {
            minecraft.setScreen(owner);
        }

        @Override
        public void tick() {
            if (!owner.checkAccess()) return;
            super.tick();
            // UiMemo discards this token together with the catalogs after a language or tag reload.
            if (catalogRevision != memo.get("revision", 0, Object::new)) refreshRows();
        }

        final void addChoices(String heading, List<Choice> choices) {
            if (choices.isEmpty()) return;
            if (heading != null) rows.add(new PickerRow(heading, List.of(), 16));
            int count = columns();
            for (int i = 0; i < choices.size(); i += count) {
                rows.add(new PickerRow(null, choices.subList(i, Math.min(i + count, choices.size())), itemHeight()));
            }
        }

        final void refreshRows() {
            catalogRevision = memo.get("revision", 0, Object::new);
            needle = query.strip().toLowerCase(Locale.ROOT);
            rows.clear();
            buildRows();
            contentHeight = 0;
            for (PickerRow row : rows) contentHeight += row.height;

            // Only complete rows can receive input. Start the final page at the earliest row that fits.
            int remaining = viewport();
            maxScroll = rows.size();
            while (maxScroll > 0 && rows.get(maxScroll - 1).height <= remaining) {
                remaining -= rows.get(--maxScroll).height;
            }
            scroll = clamp(scroll, 0, maxScroll);
            refreshButtons();
        }

        private void refreshButtons() {
            int focused = rowButtons.indexOf(getFocused());
            if (focused >= 0) setFocused(null);
            rowButtons.forEach(this::removeWidget);
            rowButtons.clear();
            cells.clear();
            visibleRows = 0;
            int y = TOP;
            for (int index = scroll; index < rows.size(); index++) {
                PickerRow row = rows.get(index);
                if (y + row.height > TOP + viewport()) break;
                if (row.heading != null && y + row.height + itemHeight() > TOP + viewport()) break;
                visibleRows++;
                for (int i = 0; i < row.choices.size(); i++) {
                    Choice choice = row.choices.get(i);
                    int x = left() + i * (cellWidth() + GAP);
                    List<String> tags = matchingTags(choice);
                    boolean active = choice.source == null || selection().contains(choice.entry) || !tags.isEmpty();
                    String state = active ? "Selected" : "Not selected";
                    if (!tags.isEmpty()) state = "Included by " + String.join(", ", tags);
                    if (minecraft.level == null && (choice.entry.startsWith("#") || !tags.isEmpty()))
                        state += "\nBundled tags shown. World data packs may differ.";
                    Component tooltip = Component.literal(choice.description(state));
                    ItemStack stack = memo.get("preview:" + choice.entry, 0, () -> {
                        try {
                            return preview(choice);
                        } catch (RuntimeException unavailable) {
                            return ItemStack.EMPTY;
                        }
                    });
                    cells.add(new Cell(active, stack, tooltip));
                    String action = active ? "Remove" : "Add";
                    int bx = kind == null ? x + (cellWidth() - 68) / 2 : x + cellWidth() - 76;
                    int by = y + (kind == null ? 32 : 11);
                    Button button = Button.builder(Component.literal(action), ignored -> toggle(choice))
                            .bounds(bx, by, 68, 18)
                            .createNarration(ignored -> Component.literal(action + " " + choice.label + " (" + choice.entry + ")"))
                            .tooltip(Tooltip.create(tooltip))
                            .build();
                    rowButtons.add(addRenderableWidget(button));
                }
                y += row.height;
            }
            if (focused >= 0 && !rowButtons.isEmpty()) setFocused(rowButtons.get(Math.min(focused, rowButtons.size() - 1)));
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {

            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(font, title, width / 2, 6, 0xFFFFFFFF);
            int count = selection().size();
            String detail = feedback.isEmpty() ? "Changes save locally" : feedback;
            String message = count + (count == 1 ? " entry" : " entries") + "  |  " + detail;
            graphics.drawCenteredString(font, trimToWidth(font, message, width - 16), width / 2, 19, MUTED_TEXT);
            if (rows.isEmpty()) {
                graphics.drawCenteredString(font, "No matches", width / 2, TOP + viewport() / 2 - 10, NORMAL_TEXT);
                String help = kind != null && filterEnabled ? "Try another search or turn off the filter." : "Try a different name or ID.";
                graphics.drawCenteredString(font, help, width / 2, TOP + viewport() / 2 + 4, MUTED_TEXT);
            }
        }

        private void renderRows(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int y = TOP;
            int cellIndex = 0;
            for (int index = scroll; index < scroll + visibleRows; index++) {
                PickerRow row = rows.get(index);
                if (row.heading != null) graphics.drawString(font, row.heading, left() + 4, y + 3, SECTION_TEXT);
                for (int i = 0; i < row.choices.size(); i++) {
                    Choice choice = row.choices.get(i);
                    int x = left() + i * (cellWidth() + GAP);
                    boolean hovered = mouseX >= x && mouseX < x + cellWidth() && mouseY >= y && mouseY < y + row.height - 3;
                    Cell cell = cells.get(cellIndex++);
                    boolean active = cell.selected;
                    ItemStack stack = cell.stack;
                    if (kind == null) {
                        graphics.fill(x, y, x + cellWidth(), y + row.height - 3, hovered ? CARD_HOVER_BACKGROUND : CARD_BACKGROUND);
                        drawOutline(graphics, x, y, cellWidth(), row.height - 3, active ? SELECTED_GREEN : DARK_OUTLINE);
                        int center = x + cellWidth() / 2;
                        int labelWidth = cellWidth() - 8;
                        if (!stack.isEmpty()) {
                            graphics.renderItem(stack, center - 8, y + 2);
                        } else {
                            String detail = choice.source == null ? choice.detail : "Tag";
                            graphics.drawCenteredString(font, trimToWidth(font, detail, labelWidth), center, y + 6, MUTED_TEXT);
                        }
                        graphics.drawCenteredString(font, trimToWidth(font, choice.label, labelWidth), center, y + 20,
                                active ? SELECTED_GREEN : NORMAL_TEXT);
                    } else {
                        graphics.fill(x, y, x + cellWidth(), y + row.height - 3, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);
                        if (active) graphics.fill(x, y, x + 3, y + row.height - 3, SELECTED_GREEN);
                        int textX = x + 10;
                        if (!stack.isEmpty()) {
                            graphics.renderItem(stack, x + 9, y + 12);
                            textX += 23;
                        }
                        int labelWidth = x + cellWidth() - textX - 84;
                        graphics.drawString(font, trimToWidth(font, choice.label, labelWidth), textX, y + 9, active ? SELECTED_GREEN : NORMAL_TEXT);
                        graphics.drawString(font, trimToWidth(font, choice.detail, labelWidth), textX, y + 22, MUTED_TEXT);
                    }
                    if (hovered && (kind == null ? mouseY < y + 32 : mouseX < x + cellWidth() - 76)) {
                        graphics.setTooltipForNextFrame(font, font.split(cell.tooltip, Math.min(220, width / 2 - 20)), mouseX, mouseY);
                    }
                }
                y += row.height;
            }
            renderScrollbar(graphics, scrollbarX(left(), listWidth()), TOP, viewport(), contentHeight,
                    maxScroll, scroll, mouseX, mouseY, draggingBar);
        }

        private void scrollTo(int next) {
            int adjusted = clamp(next, 0, maxScroll);
            if (scroll != adjusted) {
                scroll = adjusted;
                refreshButtons();
            }
        }

        @Override
        public void setFocused(GuiEventListener next) {
            // A click can replace its own button. Do not let a removed widget regain focus.
            if (getFocused() != next && (next == null || children().contains(next))) super.setFocused(next);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == InputConstants.KEY_ESCAPE && searchBox.isFocused() && !query.isEmpty()) {
                searchBox.setValue("");
                return true;
            }
            if (event.key() == InputConstants.KEY_F && event.hasControlDown()) {
                setFocused(searchBox);
                searchBox.setCursorPosition(query.length());
                searchBox.setHighlightPos(0);
                return true;
            }
            if (event.key() == InputConstants.KEY_PAGEDOWN || event.key() == InputConstants.KEY_PAGEUP) {
                scrollTo(scroll + Math.max(1, visibleRows) * (event.key() == InputConstants.KEY_PAGEDOWN ? 1 : -1));
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
            if (delta == 0 || maxScroll == 0) return false;
            scrollTo(scroll + scrollDirection(delta));
            return true;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double mouseX = event.x();
            double mouseY = event.y();
            if (event.button() == 0 && isInScrollbar(mouseX, mouseY, scrollbarX(left(), listWidth()), TOP, viewport(), contentHeight, maxScroll)) {
                int thumb = scrollbarThumbHeight(viewport(), contentHeight);
                int y = scrollbarThumbY(TOP, viewport(), thumb, scroll, maxScroll);
                dragOffset = mouseY >= y && mouseY < y + thumb ? (int) mouseY - y : thumb / 2;
                draggingBar = true;
                updateScrollbarDrag(mouseY);
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        private void updateScrollbarDrag(double mouseY) {
            scrollTo(scrollForScrollbarMouse(mouseY, TOP, viewport(), scrollbarThumbHeight(viewport(), contentHeight), dragOffset, maxScroll));
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
            if (event.button() == 0 && draggingBar) {
                updateScrollbarDrag(event.y());
                return true;
            }
            return super.mouseDragged(event, dragX, dragY);
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            if (event.button() == 0 && draggingBar) {
                draggingBar = false;
                return true;
            }
            return super.mouseReleased(event);
        }

        private final class AddEntryScreen extends Screen {
            private EditBox input;
            private String draft = "";
            private String error = "";

            AddEntryScreen() {
                super(Component.literal(kind == null ? "Add a block or tag" : "Add a mob or tag"));
            }

            @Override
            protected void init() {
                int fieldWidth = Math.min(340, width - 32);
                input = new EditBox(font, (width - fieldWidth) / 2, height / 2 - 16, fieldWidth, 20, title);
                input.setMaxLength(1024);
                input.setHint(Component.literal(kind == null ? "minecraft:clay" : "minecraft:cow"));
                input.setValue(draft);
                input.setResponder(text -> {
                    draft = text;
                    error = "";
                });
                addRenderableWidget(input);
                addRenderableWidget(Button.builder(Component.literal("Add"), button -> submit())
                        .bounds(width / 2 - 104, height / 2 + 28, 100, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                        .bounds(width / 2 + 4, height / 2 + 28, 100, 20).build());
            }

            @Override
            protected void setInitialFocus() {
                setInitialFocus(input);
            }

            @Override
            public void tick() {
                owner.checkAccess();
            }

            private void submit() {
                String id = normalizeCustomEntry(draft, true);
                if (id == null) {
                    error = "Use a lowercase ID or #namespace:tag.";
                } else if (id.length() > 256) {
                    error = "IDs can contain up to 256 characters.";
                } else if (selection().contains(id)) {
                    error = "This entry is already in the list.";
                } else {
                    LinkedHashSet<String> next = new LinkedHashSet<>(entries());
                    next.add(id);
                    saveEntries(next);
                    feedback = "Added " + id;
                    onClose();
                    return;
                }
                setFocused(input);
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (input.isFocused() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
                    submit();
                    return true;
                }
                return super.keyPressed(event);
            }

            @Override
            public void onClose() {
                minecraft.setScreen(PickerScreen.this);
            }

            @Override
            public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {

                super.render(graphics, mouseX, mouseY, partialTick);
                int y = height / 2;
                graphics.drawCenteredString(font, title, width / 2, y - 55, NORMAL_TEXT);
                String hint = kind == null ? "modid:block or #modid:tag" : "modid:mob or #modid:tag";
                graphics.drawCenteredString(font, hint, width / 2, y - 36, MUTED_TEXT);
                String message = error.isEmpty() ? "Use lowercase IDs. Unloaded mods are allowed." : error;
                graphics.drawCenteredString(font, message, width / 2, y + 10, error.isEmpty() ? MUTED_TEXT : ERROR_TEXT);
            }
        }
    }

    private record PickerRow(String heading, List<Choice> choices, int height) {}

    private record Choice(Object source, String entry, String label, String detail, String searchable) {
        Choice(Object source, String entry, String label, String detail) {
            this(source, entry, label, detail, searchText(entry, label, detail));
        }

        String description(String state) {
            String name = entry.equals(label) ? entry : label + "\n" + entry;
            return name + "\n" + state;
        }
    }

    private final class MobPickerScreen extends PickerScreen {
        MobPickerScreen(SaltsAnimalFarmConfigScreen owner, MobListKind kind) {
            super(owner, kind);
        }

        @Override List<String> entries() { return owner.currentEntries(kind); }
        @Override void saveEntries(Collection<String> entries) { owner.setEntries(kind, entries); }
        @Override void resetEntries() { owner.resetList(kind); }

        @Override
        void buildRows() {
            List<Choice> catalog = memo.get("mobs", 0, () -> BuiltInRegistries.ENTITY_TYPE.entrySet().stream()
                    .map(Map.Entry::getValue)
                    .filter(SaltsAnimalFarmConfigScreen::isConfigurableMob)
                    .map(type -> new Choice(type, idString(type), type.getDescription().getString(), idString(type)))
                    .sorted(Comparator.comparing(choice -> choice.label.toLowerCase(Locale.ROOT)))
                    .toList());
            List<Choice> custom = new ArrayList<>();
            for (String entry : entries()) {
                Identifier id = Identifier.tryParse(entry);
                if (id != null && BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                        .filter(SaltsAnimalFarmConfigScreen::isConfigurableMob).isPresent()) continue;
                Choice choice = new Choice(null, entry, entry, entry.startsWith("#") ? "Mob tag" : "Custom entry");
                if (matches(choice)) custom.add(choice);
            }
            addChoices(null, custom);
            addChoices(null, catalog.stream()
                    .filter(choice -> visibleMob(isPassiveMob((EntityType<?>) choice.source)))
                    .filter(this::matches)
                    .toList());
        }

        @Override
        ItemStack preview(Choice choice) {
            if (!(choice.source instanceof EntityType<?> type)) return ItemStack.EMPTY;
            var egg = net.minecraft.world.item.SpawnEggItem.byId(type);
            return egg == null ? ItemStack.EMPTY : new ItemStack(egg);
        }
    }

    private final class BlockPickerScreen extends PickerScreen {
        BlockPickerScreen(SaltsAnimalFarmConfigScreen owner) {
            super(owner, null);
        }

        @Override List<String> entries() { return owner.values.softBlocks; }
        @Override void saveEntries(Collection<String> entries) { owner.setSoftBlockEntries(entries); }
        @Override void resetEntries() { owner.resetSoftBlocks(); }

        @Override
        void buildRows() {
            List<Choice> tags = memo.get("tags", 0, this::allBlockTagChoices);
            List<Choice> blocks = memo.get("blocks", 0, this::allBlockChoices);
            Set<String> known = memo.get("known", 0, () -> {
                Set<String> result = new LinkedHashSet<>();
                tags.forEach(choice -> result.add(choice.entry));
                blocks.forEach(choice -> result.add(choice.entry));
                return result;
            });
            addChoices("Custom Entries", entries().stream()
                    .filter(entry -> !known.contains(normalizeCustomEntry(entry, true)))
                    .map(this::customBlockChoice)
                    .filter(this::matches).toList());
            addChoices("Block Tags", tags.stream().filter(this::matches).toList());
            addChoices("Blocks", blocks.stream().filter(this::matches).toList());
        }

        private Choice customBlockChoice(String entry) {
            Identifier id = Identifier.tryParse(entry.startsWith("#") ? entry.substring(1) : entry);
            if (id == null) return new Choice(null, entry, entry, "Custom entry");
            String label = (entry.startsWith("#") ? "#" : "") + titleFromPath(id.getPath());
            return new Choice(null, entry, label, id.getNamespace());
        }

        @SuppressWarnings("unchecked")
        private List<Choice> allBlockTagChoices() {
            Map<Identifier, TagKey<Block>> tags = new LinkedHashMap<>();
            // Built-in tags are available even when opening the picker from the title screen.
            for (Field field : BlockTags.class.getFields()) {
                if (!TagKey.class.isAssignableFrom(field.getType())) continue;
                try {
                    TagKey<Block> tag = (TagKey<Block>) field.get(null);
                    tags.put(tag.location(), tag);
                } catch (IllegalAccessException ignored) {
                }
            }
            BuiltInRegistries.BLOCK.getTags().forEach(tag -> tags.put(tag.key().location(), tag.key()));
            return tags.values().stream()
                    .sorted(Comparator.comparing(tag -> tag.location().toString()))
                    .map(tag -> new Choice(tag, "#" + displayIdentifier(tag.location()), "#" + shortIdentifier(tag.location()),
                            titleFromPath(tag.location().getPath())))
                    .toList();
        }

        private List<Choice> allBlockChoices() {
            return BuiltInRegistries.BLOCK.entrySet().stream()
                    .map(Map.Entry::getValue)
                    .filter(block -> block.asItem() != Items.AIR)
                    .map(block -> new Choice(block, idString(block), blockLabel(block), idString(block)))
                    .sorted(Comparator.comparing(choice -> choice.label.toLowerCase(Locale.ROOT)))
                    .toList();
        }

        @Override
        ItemStack preview(Choice choice) {
            if (choice.source instanceof Block block) return new ItemStack(block);
            if (choice.entry.startsWith("#")) {
                for (String id : tags.members(choice.entry)) {
                    var block = BuiltInRegistries.BLOCK.getOptional(Identifier.tryParse(id)).orElse(null);
                    if (block != null && block.asItem() != Items.AIR) return new ItemStack(block);
                }
            }
            return ItemStack.EMPTY;
        }
    }
}
