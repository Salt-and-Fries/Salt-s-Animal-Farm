package org.betterLostItems.salts_animal_farm.client.config;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ERROR_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.MUTED_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.NORMAL_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.trimToWidth;

/** Shared input, custom entries and dialogs for the two searchable list pickers. */
abstract class PickerScreen extends Screen {
    final UiMemo memo = new UiMemo();
    final SaltsAnimalFarmConfigScreen owner;
    final LinkedHashSet<String> explicitCustomEntries = new LinkedHashSet<>();
    String query = "";

    private final boolean allowTags;
    private DialogBackdrop backdrop;
    private EditBox customInput;
    private Button customPrimaryButton;
    private Button customCancelButton;
    private boolean addingCustom;
    private String pendingCustomDelete;
    private String customDraft = "";

    PickerScreen(SaltsAnimalFarmConfigScreen owner, String title, boolean allowTags) {
        super(Component.literal(title));
        this.owner = owner;
        this.allowTags = allowTags;
    }

    abstract List<String> entries();

    abstract void saveEntries(Collection<String> entries);

    abstract void resetEntries();

    abstract void addSearchControls();

    abstract void addSelectionList(int top, int height);

    abstract void rebuildList();

    @Override
    protected final void init() {
        clearWidgets();
        addSearchControls();
        addRenderableWidget(Button.builder(Component.literal("Add Custom"), button -> openAddCustomDialog())
                .bounds(Math.max(20, width - 116), 34, 96, 20)
                .build());

        int listTop = 62;
        int listHeight = Math.max(60, height - listTop - 38);
        addSelectionList(listTop, listHeight);
        rebuildList();

        addRenderableWidget(Button.builder(Component.literal("Reset List"), button -> {
                    resetEntries();
                    rebuildList();
                })
                .bounds(width / 2 - 104, height - 28, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> minecraft.gui.setScreen(owner))
                .bounds(width / 2 + 4, height - 28, 100, 20)
                .build());

        addDialogWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal(owner.status), width / 2, 22, owner.status.startsWith("Invalid") ? ERROR_TEXT : MUTED_TEXT);
        // Modal controls participate in focus and input, and draw above the dimmed list.
        if (backdrop != null) {
            backdrop.extractRenderState(graphics);
            if (customInput != null) customInput.extractRenderState(graphics);
            customPrimaryButton.extractRenderState(graphics);
            customCancelButton.extractRenderState(graphics);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(owner);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (isDialogOpen()) {
            for (GuiEventListener widget : dialogWidgets()) {
                if (widget.mouseClicked(event, doubleClick)) {
                    setFocused(widget);
                    return true;
                }
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (isDialogOpen()) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                closeDialog();
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                activateDialogPrimary();
                return true;
            }
            return customInput != null && customInput.keyPressed(event);
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (isDialogOpen()) {
            return customInput != null && customInput.charTyped(event);
        }
        return super.charTyped(event);
    }

    private void openAddCustomDialog() {
        addingCustom = true;
        pendingCustomDelete = null;
        customDraft = "";
        init();
    }

    final void requestDeleteCustom(String entry) {
        pendingCustomDelete = entry;
        addingCustom = false;
        customDraft = "";
        init();
    }

    private void closeDialog() {
        addingCustom = false;
        pendingCustomDelete = null;
        customDraft = customInput == null ? "" : customInput.getValue();
        init();
    }

    private boolean isDialogOpen() {
        return addingCustom || pendingCustomDelete != null;
    }

    private List<GuiEventListener> dialogWidgets() {
        List<GuiEventListener> widgets = new ArrayList<>();
        if (customInput != null) {
            widgets.add(customInput);
        }
        if (customPrimaryButton != null) {
            widgets.add(customPrimaryButton);
        }
        if (customCancelButton != null) {
            widgets.add(customCancelButton);
        }
        return widgets;
    }

    private void addDialogWidgets() {
        backdrop = null;
        customInput = null;
        customPrimaryButton = null;
        customCancelButton = null;
        if (!isDialogOpen()) {
            return;
        }

        int dialogWidth = allowTags ? Math.min(340, Math.max(250, width - 48)) : Math.min(320, Math.max(240, width - 48));
        int dialogHeight = addingCustom ? 116 : 104;
        int dialogX = width / 2 - dialogWidth / 2;
        int dialogY = height / 2 - dialogHeight / 2;

        if (addingCustom) {
            backdrop = new DialogBackdrop(font, "Add Custom", allowTags ? "Use modname:block or #modname:tag" : "Enter an entity id, like modname:entity", width, height, dialogX, dialogY, dialogWidth, dialogHeight);
            customInput = new EditBox(font, dialogX + 16, dialogY + 44, dialogWidth - 32, 20, Component.literal(allowTags ? "Custom block or tag" : "Custom entity"));
            customInput.setHint(Component.literal(allowTags ? "modname:block or #modname:tag" : "modname:entity"));
            customInput.setValue(customDraft);
            customInput.setResponder(value -> customDraft = value);
            addWidget(customInput);
            customPrimaryButton = Button.builder(Component.literal("Add"), button -> submitCustomEntry())
                    .bounds(dialogX + dialogWidth / 2 - 104, dialogY + 80, 100, 20)
                    .build();
            customCancelButton = Button.builder(Component.literal("Cancel"), button -> closeDialog())
                    .bounds(dialogX + dialogWidth / 2 + 4, dialogY + 80, 100, 20)
                    .build();
            addWidget(customPrimaryButton);
            addWidget(customCancelButton);
            setInitialFocus(customInput);
        } else {
            backdrop = new DialogBackdrop(font, "Delete Custom Entry?", pendingCustomDelete, width, height, dialogX, dialogY, dialogWidth, dialogHeight);
            customPrimaryButton = Button.builder(Component.literal("Delete"), button -> confirmDeleteCustom())
                    .bounds(dialogX + dialogWidth / 2 - 104, dialogY + 68, 100, 20)
                    .build();
            customCancelButton = Button.builder(Component.literal("Cancel"), button -> closeDialog())
                    .bounds(dialogX + dialogWidth / 2 + 4, dialogY + 68, 100, 20)
                    .build();
            addWidget(customPrimaryButton);
            addWidget(customCancelButton);
        }
    }

    private void activateDialogPrimary() {
        if (addingCustom) {
            submitCustomEntry();
        } else if (pendingCustomDelete != null) {
            confirmDeleteCustom();
        }
    }

    private void submitCustomEntry() {
        String entry = normalizeCustomEntry(customInput == null ? customDraft : customInput.getValue(), allowTags);
        if (entry == null) {
            owner.status = allowTags ? "Invalid custom block or tag id" : "Invalid custom entity id";
            return;
        }

        LinkedHashSet<String> entries = new LinkedHashSet<>(entries());
        entries.add(entry);
        explicitCustomEntries.add(entry);
        saveEntries(entries);
        addingCustom = false;
        customDraft = "";
        init();
    }

    private void confirmDeleteCustom() {
        if (pendingCustomDelete == null) {
            return;
        }

        LinkedHashSet<String> entries = new LinkedHashSet<>(entries());
        entries.remove(pendingCustomDelete);
        explicitCustomEntries.remove(pendingCustomDelete);
        saveEntries(entries);
        pendingCustomDelete = null;
        init();
    }

    private static String normalizeCustomEntry(String text, boolean allowTag) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        boolean tag = trimmed.startsWith("#");
        if (tag && !allowTag) {
            return null;
        }

        String idText = tag ? trimmed.substring(1) : trimmed;
        Identifier id = Identifier.tryParse(idText);
        if (id == null) {
            return null;
        }

        return tag ? "#" + id : id.toString();
    }

    static String searchText(String... values) {
        return String.join(" ", values).toLowerCase(Locale.ROOT);
    }

    static boolean matchesQuery(String searchable, String query) {
        return query == null || query.isBlank() || searchable.contains(query.trim().toLowerCase(Locale.ROOT));
    }

    private static final class DialogBackdrop implements Renderable {
        private final Font font;
        private final String title;
        private final String message;
        private final int screenWidth;
        private final int screenHeight;
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private DialogBackdrop(Font font, String title, String message, int screenWidth, int screenHeight, int x, int y, int width, int height) {
            this.font = font;
            this.title = title;
            this.message = message;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics) {
            graphics.fill(0, 0, screenWidth, screenHeight, 0x99000000);
            graphics.fill(x, y, x + width, y + height, 0xEE101010);
            graphics.outline(x, y, width, height, 0xFF777777);
            graphics.centeredText(font, Component.literal(title), x + width / 2, y + 12, NORMAL_TEXT);
            if (!message.isEmpty()) {
                graphics.centeredText(font, Component.literal(trimToWidth(font, message, width - 24)), x + width / 2, y + 28, MUTED_TEXT);
            }
        }
    }
}
