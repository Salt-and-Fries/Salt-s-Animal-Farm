package org.betterLostItems.salts_animal_farm.client.config;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ERROR_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.MUTED_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.NORMAL_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.trimToWidth;

/** Shared search, list editing and confirmation screens for mobs and blocks. */
abstract class PickerScreen extends Screen {
    final UiMemo memo = new UiMemo();
    final SaltsAnimalFarmConfigScreen owner;
    private final boolean blocks;
    private AbstractSelectionList<?> list;
    private EditBox searchBox;
    String query = "";
    private String feedback = "";
    private Object hoverTarget;
    private double hoverScroll;
    private long hoverStart;
    private boolean hovering;

    PickerScreen(SaltsAnimalFarmConfigScreen owner, String title, boolean blocks) {
        super(Component.literal(title));
        this.owner = owner;
        this.blocks = blocks;
    }

    abstract List<String> entries();

    abstract void saveEntries(Collection<String> entries);

    abstract void resetEntries();

    final Set<String> selectedEntries() {
        List<String> configured = entries();
        return memo.get("selection", configured, () -> {
            Set<String> selected = new LinkedHashSet<>();
            for (String entry : configured) {
                String normalized = normalizeCustomEntry(entry);
                selected.add(normalized == null ? entry : normalized);
            }
            return selected;
        });
    }

    abstract AbstractSelectionList<?> createSelectionList(int top, int height);

    abstract void populateList();

    int addFilter(int x, int y) {
        return x;
    }

    String emptyMessage() {
        return "No matches. Try another name or ID.";
    }

    @Override
    public void tick() {
        owner.checkAccess();
    }

    @Override
    protected final void init() {
        String search = searchBox == null ? "" : searchBox.getValue();
        double scroll = list == null ? 0 : list.scrollAmount();
        hoverTarget = null;
        clearWidgets();
        int barWidth = Math.min(540, width - 24);
        int left = (width - barWidth) / 2;
        int searchX = addFilter(left, 32);
        int addX = left + barWidth - 82;
        Component hint = Component.literal(blocks ? "Search blocks and tags" : "Search mobs");
        searchBox = new EditBox(font, searchX, 32, addX - 8 - searchX, 20, hint);
        searchBox.setMaxLength(257);
        searchBox.setHint(hint);
        searchBox.setValue(search);
        searchBox.setResponder(value -> {
            query = value.trim().toLowerCase(Locale.ROOT);
            filterChanged();
        });
        addRenderableWidget(searchBox);
        addRenderableWidget(Button.builder(Component.literal("Add Custom"), button -> openAddCustomDialog())
                .bounds(addX, 32, 82, 20).build());

        list = createSelectionList(60, Math.max(40, height - 98));
        addRenderableWidget(list);
        populateList();
        list.setScrollAmount(scroll);

        addRenderableWidget(Button.builder(Component.literal("Reset List"), button ->
                confirm("Reset " + title.getString() + "?", "Restore the default entries for this list only.", "Reset", () -> {
                    resetEntries();
                    feedback = "Defaults restored";
                })).bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 + 4, height - 28, 100, 20).build());
    }

    final void filterChanged() {
        feedback = "";
        hoverTarget = null;
        populateList();
        list.setScrollAmount(0);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_F && event.hasControlDown()) {
            setFocused(searchBox);
            searchBox.setCursorPosition(searchBox.getValue().length());
            searchBox.setHighlightPos(0);
            return true;
        }
        if (event.isEscape() && searchBox.isFocused() && !searchBox.getValue().isEmpty()) {
            searchBox.setValue("");
            return true;
        }
        if (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN) {
            int page = list.getHeight() - 20;
            list.setScrollAmount(list.scrollAmount() + (event.key() == InputConstants.KEY_PAGEUP ? -page : page));
            hoverTarget = null;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        hovering = false;
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (!hovering) hoverTarget = null;
        graphics.centeredText(font, title, width / 2, 6, 0xFFFFFFFF);
        int count = selectedEntries().size();
        String detail = feedback.isEmpty() ? "Changes save locally" : feedback;
        String status = count + (count == 1 ? " entry" : " entries") + "  |  " + detail;
        graphics.centeredText(font, Component.literal(trimToWidth(font, status, width - 18)), width / 2, 18, MUTED_TEXT);
        if (list.children().isEmpty()) {
            graphics.centeredText(font, Component.literal(emptyMessage()), width / 2, list.getY() + list.getHeight() / 2 - 4, NORMAL_TEXT);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(owner);
    }

    private void openAddCustomDialog() {
        minecraft.gui.setScreen(new AddCustomScreen());
    }

    private void confirm(String heading, String detail, String action, Runnable change) {
        minecraft.gui.setScreen(new ConfirmScreen(accepted -> {
            if (accepted) change.run();
            minecraft.gui.setScreen(this);
        }, Component.literal(heading), Component.literal(detail), Component.literal(action), Component.literal("Cancel")));
    }

    final void requestDeleteCustom(String entry) {
        confirm("Remove this entry?", entry, "Remove", () -> {
            LinkedHashSet<String> next = new LinkedHashSet<>(selectedEntries());
            next.remove(entry);
            saveEntries(next);
            feedback = "Entry removed";
        });
    }

    // Changing a dynamic tag into a fixed list affects future data packs. Make that
    // explicit, and preserve every other member (including IDs without previews).
    final void toggleEntry(String id, List<String> matchingTags, Function<String, Set<String>> members) {
        LinkedHashSet<String> next = new LinkedHashSet<>(selectedEntries());
        if (!matchingTags.isEmpty()) {
            String source = minecraft.level == null ? "the bundled" : "this world's";
            confirm("Remove one tag member?",
                    "Matching tags will be replaced with " + source + " remaining members. Future tag changes will no longer apply.",
                    "Remove", () -> {
                        next.removeAll(matchingTags);
                        for (String tag : matchingTags) next.addAll(members.apply(tag));
                        next.remove(id);
                        saveEntries(next);
                        feedback = "Tag selection updated";
                    });
        } else {
            boolean removed = next.remove(id);
            if (!removed) next.add(id);
            saveEntries(next);
            // Selection marks read the current configuration. Keep the existing rows
            // and keyboard focus when only a check mark has changed.
            feedback = removed ? "Entry removed" : "Entry added";
        }
    }

    // Restart the delay even if a small scroll leaves the same choice under the pointer.
    final boolean tooltipReady(Object target) {
        hovering = true;
        long now = System.nanoTime();
        if (hoverTarget != target || hoverScroll != list.scrollAmount()) {
            hoverTarget = target;
            hoverScroll = list.scrollAmount();
            hoverStart = now;
        }
        return now - hoverStart >= 550_000_000L;
    }

    final void tooltip(GuiGraphicsExtractor graphics, String text, int x, int y) {
        graphics.setTooltipForNextFrame(font.split(Component.literal(text), Math.min(260, width - 36)), x, y);
    }

    static String searchText(String... values) {
        return String.join(" ", values).toLowerCase(Locale.ROOT);
    }

    static boolean matchesQuery(String searchable, String query) {
        return query.isEmpty() || searchable.contains(query);
    }

    private static String normalizeCustomEntry(String text) {
        String value = text.trim();
        boolean tag = value.startsWith("#");
        String key = tag ? value.substring(1) : value;
        Identifier id = Identifier.tryParse(key);
        if (id == null || id.getPath().isEmpty() || key.startsWith(":")) return null;
        return tag ? "#" + id : id.toString();
    }

    // A separate screen gives the input and buttons vanilla tab order and keeps
    // scroll, mouse and tooltip events away from the list behind it.
    private final class AddCustomScreen extends Screen {
        private EditBox input;
        private String draft = "";
        private String error = "";

        AddCustomScreen() {
            super(Component.literal(blocks ? "Add a Block or Tag" : "Add a Mob or Tag"));
        }

        @Override
        public void tick() {
            owner.checkAccess();
        }

        @Override
        protected void init() {
            int fieldWidth = Math.min(320, width - 40);
            int top = height / 2 - 56;
            input = new EditBox(font, (width - fieldWidth) / 2, top + 38, fieldWidth, 20, Component.literal("Resource ID or tag"));
            input.setMaxLength(1024);
            input.setHint(Component.literal(blocks ? "minecraft:hay_block" : "minecraft:cow"));
            input.setValue(draft);
            input.setResponder(value -> {
                draft = value;
                error = "";
            });
            addRenderableWidget(input);
            addRenderableWidget(Button.builder(Component.literal("Add"), button -> submit())
                    .bounds(width / 2 - 104, top + 86, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                    .bounds(width / 2 + 4, top + 86, 100, 20).build());
        }

        @Override
        protected void setInitialFocus() {
            setInitialFocus(input);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            int top = height / 2 - 56;
            graphics.centeredText(font, title, width / 2, top, 0xFFFFFFFF);
            String example = blocks ? "minecraft:clay or #minecraft:wool" : "minecraft:cow or #minecraft:undead";
            graphics.centeredText(font, Component.literal(example), width / 2, top + 18, NORMAL_TEXT);
            String message = error.isEmpty() ? "Use lowercase IDs, even for missing mods." : error;
            graphics.centeredText(font, Component.literal(message), width / 2, top + 66, error.isEmpty() ? MUTED_TEXT : ERROR_TEXT);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (input.isFocused() && event.isConfirmation()) {
                submit();
                return true;
            }
            return super.keyPressed(event);
        }

        private void submit() {
            String entry = normalizeCustomEntry(input.getValue());
            if (entry == null) {
                error = "Enter a valid lowercase ID or tag.";
            } else if (entry.length() > 256) {
                error = "IDs can contain up to 256 characters.";
            } else if (selectedEntries().contains(entry)) {
                error = "This entry is already in the list.";
            } else {
                LinkedHashSet<String> next = new LinkedHashSet<>(selectedEntries());
                next.add(entry);
                saveEntries(next);
                feedback = "Added " + entry;
                onClose();
                return;
            }
            setFocused(input);
        }

        @Override
        public void onClose() {
            minecraft.gui.setScreen(PickerScreen.this);
        }
    }
}
