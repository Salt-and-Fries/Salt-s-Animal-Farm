package org.betterLostItems.salts_animal_farm.client.config;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.CARD_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.CARD_HOVER_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.DARK_OUTLINE;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.NORMAL_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.SECTION_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.SELECTED_GREEN;

final class BlockPickerScreen extends PickerScreen {
    private static final Constructor<ItemStack> MENU_SAFE_ITEM_STACK_CONSTRUCTOR = menuSafeItemStackConstructor();
    private final PickerTags<Block> tags = new PickerTags<>(memo, BuiltInRegistries.BLOCK);
    private BlockGridList blockList;

    BlockPickerScreen(SaltsAnimalFarmConfigScreen owner) {
        super(owner, "Soft Blocks", true);
    }

    @Override
    List<String> entries() {
        return owner.softBlockEntries();
    }

    @Override
    void saveEntries(Collection<String> entries) {
        owner.setSoftBlockEntries(entries);
    }

    @Override
    void resetEntries() {
        owner.resetSoftBlocks();
    }

    @Override
    BlockGridList createSelectionList(int top, int height) {
        blockList = new BlockGridList(minecraft, width, height, top, this);
        return blockList;
    }

    @Override
    void populateList() {
        List<BlockChoice> allTagChoices = allBlockTagChoices();
        List<BlockChoice> allBlockChoices = allBlockChoices();
        Set<String> knownEntries = memo.get("knownBlocks", "catalog", () -> {
            Set<String> known = new LinkedHashSet<>();
            allTagChoices.forEach(choice -> known.add(choice.entry()));
            allBlockChoices.forEach(choice -> known.add(choice.entry()));
            return known;
        });
        List<BlockChoice> customChoices = customBlockChoices(knownEntries).stream()
                .filter(choice -> matchesQuery(choice.searchable(), query))
                .toList();
        List<BlockChoice> tagChoices = allTagChoices.stream()
                .filter(choice -> matchesQuery(choice.searchable(), query))
                .toList();
        List<BlockChoice> blockChoices = allBlockChoices.stream()
                .filter(choice -> matchesQuery(choice.searchable(), query))
                .toList();
        blockList.replaceChoices(customChoices, tagChoices, blockChoices);
    }

    private boolean isChoiceSelected(BlockChoice choice) {
        return choice.custom() || (choice.tag() ? selectedEntries().contains(choice.entry())
                : tags.includes(selectedEntries(), choice.entry()));
    }

    private void toggle(BlockChoice choice) {
        if (choice.custom()) {
            requestDeleteCustom(choice.entry());
            return;
        }
        toggleEntry(choice.entry(), choice.tag() ? List.of() : tags.matchingTags(selectedEntries(), choice.entry()), tags::members);
    }

    private static Constructor<ItemStack> menuSafeItemStackConstructor() {
        try {
            Constructor<ItemStack> constructor = ItemStack.class.getDeclaredConstructor(Holder.class, int.class, PatchedDataComponentMap.class);
            return constructor.trySetAccessible() ? constructor : null;
        } catch (ReflectiveOperationException exception) {
            return null;
        }
    }

    private static String idString(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    private static String shortIdentifier(Identifier id) {
        return "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
    }

    private static String titleFromPath(String path) {
        String[] words = path.split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                builder.append(word.substring(1));
            }
        }
        return builder.toString();
    }

    private List<BlockChoice> allBlockTagChoices() {
        return memo.get("allBlockTagChoices", "catalog", this::uncachedAllBlockTagChoices);
    }

    @SuppressWarnings("unchecked")
    private List<BlockChoice> uncachedAllBlockTagChoices() {
        Map<Identifier, TagKey<Block>> tags = new LinkedHashMap<>();
        for (Field field : BlockTags.class.getFields()) {
            if (!TagKey.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                TagKey<Block> tag = (TagKey<Block>) field.get(null);
                tags.put(tag.location(), tag);
            } catch (IllegalAccessException ignored) {
            }
        }

        if (minecraft.level != null) {
            BuiltInRegistries.BLOCK.getTags().forEach(set -> tags.put(set.key().location(), set.key()));
        }
        return tags.values()
                .stream()
                .sorted(Comparator.comparing(tag -> tag.location().toString()))
                .map(tag -> {
                    String entry = "#" + tag.location();
                    String shortName = "#" + shortIdentifier(tag.location());
                    String label = "#" + titleFromPath(tag.location().getPath());
                    return new BlockChoice(true, entry, label, searchText(entry, shortName, label),
                            ItemStack.EMPTY, false);
                })
                .toList();
    }

    private List<BlockChoice> customBlockChoices(Set<String> knownEntries) {
        return selectedEntries().stream()
                .filter(entry -> !knownEntries.contains(entry))
                .map(this::customBlockChoice)
                .toList();
    }

    private BlockChoice customBlockChoice(String entry) {
        return new BlockChoice(entry.startsWith("#"), entry, entry, searchText(entry, "custom"), ItemStack.EMPTY, true);
    }

    private List<BlockChoice> allBlockChoices() {
        return memo.get("allBlockChoices", "catalog", this::uncachedAllBlockChoices);
    }

    private List<BlockChoice> uncachedAllBlockChoices() {
        return BuiltInRegistries.BLOCK.entrySet()
                .stream()
                .map(entry -> entry.getValue())
                .filter(block -> block.asItem() != Items.AIR)
                .map(this::blockChoice)
                .sorted(Comparator.comparing(choice -> choice.label().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private BlockChoice blockChoice(Block block) {
        String name = block.getName().getString();
        String id = idString(block);
        if (id.contains("_wall_") && !name.toLowerCase(Locale.ROOT).contains("wall")) name += " (wall)";
        return new BlockChoice(false, id, name, searchText(name, id), safeBlockStack(block), false);
    }

    private ItemStack safeBlockStack(Block block) {
        try {
            return new ItemStack(block);
        } catch (RuntimeException exception) {
            return safeItemStack(block.asItem());
        }
    }

    private ItemStack safeItemStack(Item item) {
        if (MENU_SAFE_ITEM_STACK_CONSTRUCTOR == null || item == Items.AIR) {
            return ItemStack.EMPTY;
        }

        try {
            return MENU_SAFE_ITEM_STACK_CONSTRUCTOR.newInstance(
                    BuiltInRegistries.ITEM.wrapAsHolder(item),
                    1,
                    new PatchedDataComponentMap(menuSafeItemComponents(item))
            );
        } catch (ReflectiveOperationException exception) {
            return ItemStack.EMPTY;
        }
    }

    private DataComponentMap menuSafeItemComponents(Item item) {
        Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
        return DataComponentMap.builder()
                .addAll(DataComponents.COMMON_ITEM_COMPONENTS)
                .set(DataComponents.ITEM_NAME, Component.translatable(item.getDescriptionId()))
                .set(DataComponents.ITEM_MODEL, itemId)
                .build();
    }

    // Load bundled tag data only when a card first becomes visible.
    private ItemStack previewStack(BlockChoice choice) {
        if (!choice.tag()) return choice.stack();
        List<ItemStack> previews = memo.get("tag-preview:" + choice.entry(), "catalog", () ->
                tags.members(choice.entry()).stream()
                        .map(Identifier::tryParse)
                        .filter(java.util.Objects::nonNull)
                        .flatMap(id -> BuiltInRegistries.BLOCK.getOptional(id).stream())
                        .filter(block -> block.asItem() != Items.AIR)
                        .limit(16)
                        .map(this::safeBlockStack)
                        .filter(stack -> !stack.isEmpty())
                        .toList());
        return previews.isEmpty() ? ItemStack.EMPTY : previews.get(Math.floorMod(Minecraft.getInstance().gui.hud.getGuiTicks() / 40, previews.size()));
    }

    private List<FormattedCharSequence> labelLines(BlockChoice choice) {
        return memo.get("lines:" + choice.entry(), choice.label(), () ->
                font.split(Component.literal(choice.label()), BlockGridList.CARD_WIDTH - 8));
    }

    private record BlockChoice(boolean tag, String entry, String label, String searchable, ItemStack stack, boolean custom) {
    }

    private static final class BlockGridList extends ObjectSelectionList<BlockGridEntry> {
        private static final int CARD_WIDTH = 88;
        private static final int BLOCK_CARD_HEIGHT = 54;
        private static final int TAG_CARD_HEIGHT = 54;
        private static final int GAP = 6;

        private final BlockPickerScreen screen;
        private int focusColumn;

        private BlockGridList(Minecraft minecraft, int width, int height, int y, BlockPickerScreen screen) {
            super(minecraft, width, height, y, BLOCK_CARD_HEIGHT + GAP);
            this.screen = screen;
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(780, Math.max(240, getWidth() - 36));
        }

        @Override
        protected boolean entriesCanBeSelected() {
            return false;
        }

        @Override
        protected BlockGridEntry nextEntry(ScreenDirection direction) {
            return nextEntry(direction, entry -> entry instanceof BlockChoiceRowEntry);
        }

        private void replaceChoices(List<BlockChoice> customChoices, List<BlockChoice> tags, List<BlockChoice> blocks) {
            setFocused(null);
            setSelected(null);
            clearEntries();
            if (!customChoices.isEmpty()) {
                addEntry(new BlockGridSectionEntry(screen.getFont(), "Custom Entries"), 24);
                addRows(customChoices, BLOCK_CARD_HEIGHT);
            }
            if (!tags.isEmpty()) {
                addEntry(new BlockGridSectionEntry(screen.getFont(), "Block Tags"), 24);
                addRows(tags, TAG_CARD_HEIGHT);
            }
            if (!blocks.isEmpty()) {
                addEntry(new BlockGridSectionEntry(screen.getFont(), "Blocks"), 24);
                addRows(blocks, BLOCK_CARD_HEIGHT);
            }
        }

        private void addRows(List<BlockChoice> choices, int cardHeight) {
            int columns = columns();
            for (int i = 0; i < choices.size(); i += columns) {
                addEntry(
                        new BlockChoiceRowEntry(screen, choices.subList(i, Math.min(i + columns, choices.size())), cardHeight, columns),
                        cardHeight + GAP
                );
            }
        }

        private int columns() {
            return Math.max(1, (getRowWidth() - 8 + GAP) / (CARD_WIDTH + GAP));
        }
    }

    private abstract static class BlockGridEntry extends ObjectSelectionList.Entry<BlockGridEntry> {
    }

    private static final class BlockGridSectionEntry extends BlockGridEntry {
        private final Font font;
        private final String label;

        private BlockGridSectionEntry(Font font, String label) {
            this.font = font;
            this.label = label;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            graphics.text(font, Component.literal(label), getContentX(), getContentY() + 8, SECTION_TEXT);
        }

        @Override
        public Component getNarration() {
            return Component.literal(label);
        }
    }

    private static final class BlockChoiceRowEntry extends BlockGridEntry {
        private final BlockPickerScreen screen;
        private final List<BlockChoice> choices;
        private final int cardHeight;
        private final int columns;

        private BlockChoiceRowEntry(BlockPickerScreen screen, List<BlockChoice> choices, int cardHeight, int columns) {
            this.screen = screen;
            this.choices = List.copyOf(choices);
            this.cardHeight = cardHeight;
            this.columns = columns;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            for (int i = 0; i < choices.size(); i++) {
                BlockChoice choice = choices.get(i);
                int x = cardX(i);
                int y = getContentY();
                boolean cardHovered = hovered && mouseX >= x && mouseX < x + BlockGridList.CARD_WIDTH && mouseY >= y && mouseY < y + cardHeight;
                boolean selected = screen.isChoiceSelected(choice);
                Font font = screen.getFont();

                graphics.fill(x, y, x + BlockGridList.CARD_WIDTH, y + cardHeight, cardHovered ? CARD_HOVER_BACKGROUND : CARD_BACKGROUND);
                graphics.outline(x, y, BlockGridList.CARD_WIDTH, cardHeight, selected ? SELECTED_GREEN : DARK_OUTLINE);

                if (isFocused() && i == focusedIndex()) {
                    graphics.outline(x + 2, y + 2, BlockGridList.CARD_WIDTH - 4, cardHeight - 4, NORMAL_TEXT);
                }
                if (selected) {
                    graphics.text(font, Component.literal("\u2713"), x + 6, y + 5, SELECTED_GREEN);
                }
                if (choice.custom()) {
                    int deleteX = x + BlockGridList.CARD_WIDTH - 14;
                    int deleteY = y + 3;
                    graphics.outline(deleteX, deleteY, 10, 10, 0xFFAA5555);
                    graphics.centeredText(font, Component.literal("x"), deleteX + 5, deleteY - 1, 0xFFFF7777);
                }

                ItemStack stack = screen.previewStack(choice);
                int center = x + BlockGridList.CARD_WIDTH / 2;
                if (!stack.isEmpty()) {
                    graphics.item(stack, center - 8, y + 7);
                } else {
                    graphics.centeredText(font, Component.literal(choice.tag() ? "#" : "?"), center, y + 11, SECTION_TEXT);
                }

                List<FormattedCharSequence> lines = screen.labelLines(choice);
                int labelY = lines.size() > 1 ? y + 28 : y + 33;
                for (int line = 0; line < Math.min(2, lines.size()); line++) {
                    graphics.centeredText(font, lines.get(line), center, labelY + line * 11, selected ? SELECTED_GREEN : NORMAL_TEXT);
                }

                if (cardHovered && screen.tooltipReady(choice)) {
                    String detail = choice.custom() ? "Remove this entry" : selected ? "Selected" : "Not selected";
                    if (selected && !screen.selectedEntries().contains(choice.entry())) {
                        detail = "Selected via " + screen.tags.matchingTags(screen.selectedEntries(), choice.entry()).getFirst();
                    }
                    String name = choice.custom() ? "" : choice.label() + "\n";
                    screen.tooltip(graphics, name + choice.entry() + "\n" + detail, mouseX, mouseY);
                }
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != 0 || !isMouseOver(event.x(), event.y())) return false;
            int index = cardIndex(event.x(), event.y());
            if (index < 0) return false;
            screen.blockList.focusColumn = index;
            screen.toggle(choices.get(index));
            return true;
        }

        private int focusedIndex() {
            return Math.min(screen.blockList.focusColumn, choices.size() - 1);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            int index = focusedIndex();
            if (event.isSelection()) {
                screen.toggle(choices.get(index));
                return true;
            }
            if (event.isLeft() || event.isRight()) {
                screen.blockList.focusColumn = Math.floorMod(index + (event.isRight() ? 1 : -1), choices.size());
                return true;
            }
            return false;
        }

        @Override
        public Component getNarration() {
            BlockChoice choice = choices.get(focusedIndex());
            return Component.literal(choice.label() + (screen.isChoiceSelected(choice) ? ". Selected" : ". Not selected")
                    + ". Use left and right arrows to change columns.");
        }

        private int cardIndex(double mouseX, double mouseY) {
            if (mouseY < getContentY() || mouseY >= getContentY() + cardHeight) {
                return -1;
            }

            for (int i = 0; i < choices.size(); i++) {
                int x = cardX(i);
                if (mouseX >= x && mouseX < x + BlockGridList.CARD_WIDTH) {
                    return i;
                }
            }
            return -1;
        }

        private int cardX(int index) {
            int totalWidth = columns * BlockGridList.CARD_WIDTH + (columns - 1) * BlockGridList.GAP;
            int startX = getContentX() + Math.max(0, (getContentWidth() - totalWidth) / 2);
            return startX + index * (BlockGridList.CARD_WIDTH + BlockGridList.GAP);
        }
    }
}
