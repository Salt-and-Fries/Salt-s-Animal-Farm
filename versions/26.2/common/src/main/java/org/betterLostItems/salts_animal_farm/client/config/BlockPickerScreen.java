package org.betterLostItems.salts_animal_farm.client.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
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
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.trimToWidth;

final class BlockPickerScreen extends PickerScreen {
    private static final Constructor<ItemStack> MENU_SAFE_ITEM_STACK_CONSTRUCTOR = menuSafeItemStackConstructor();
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
    void addSearchControls() {
        int searchWidth = Math.min(320, Math.max(120, width - 80));
        int searchX = Math.max(20, width / 2 - searchWidth / 2);
        EditBox searchBox = new EditBox(font, searchX, 34, searchWidth, 20, Component.literal("Search blocks"));
        searchBox.setHint(Component.literal("Search blocks and tags"));
        searchBox.setValue(query);
        searchBox.setResponder(value -> {
            query = value;
            rebuildList();
        });
        addRenderableWidget(searchBox);
    }

    @Override
    void addSelectionList(int top, int height) {
        blockList = new BlockGridList(minecraft, width, height, top, this);
        addRenderableWidget(blockList);
    }

    @Override
    void rebuildList() {
        if (blockList == null) {
            return;
        }

        List<BlockChoice> allTagChoices = allBlockTagChoices();
        List<BlockChoice> allBlockChoices = allBlockChoices();
        LinkedHashSet<String> knownEntries = new LinkedHashSet<>();
        allTagChoices.forEach(choice -> knownEntries.add(choice.entry()));
        allBlockChoices.forEach(choice -> knownEntries.add(choice.entry()));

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
        if (choice.custom() || choice.tag()) {
            return entries().contains(choice.entry());
        }
        return isBlockSelected(choice.block());
    }

    private boolean isBlockSelected(Block block) {
        String id = idString(block);
        for (String entry : entries()) {
            if (entry.equals(id) || blockMatchesTag(block, entry)) {
                return true;
            }
        }
        return false;
    }

    private void toggle(BlockChoice choice) {
        if (choice.custom()) {
            return;
        }

        LinkedHashSet<String> entries = new LinkedHashSet<>(entries());
        if (choice.tag()) {
            if (!entries.remove(choice.entry())) {
                entries.add(choice.entry());
            }
        } else if (isBlockSelected(choice.block())) {
            entries.remove(choice.entry());
            List<String> matchingTags = entries.stream()
                    .filter(entry -> blockMatchesTag(choice.block(), entry))
                    .toList();
            matchingTags.forEach(entries::remove);
            for (String tag : matchingTags) {
                entries.addAll(expandBlockTag(tag, choice.block()));
            }
        } else {
            entries.add(choice.entry());
        }

        saveEntries(entries);
        rebuildList();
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

    private static boolean blockMatchesTag(Block block, String entry) {
        TagKey<Block> tag = blockTag(entry);
        return tag != null && BuiltInRegistries.BLOCK.wrapAsHolder(block).is(tag);
    }

    private static TagKey<Block> blockTag(String entry) {
        if (!entry.startsWith("#")) {
            return null;
        }

        Identifier id = Identifier.tryParse(entry.substring(1));
        return id == null ? null : TagKey.create(Registries.BLOCK, id);
    }

    private static List<String> expandBlockTag(String entry, Block excludedBlock) {
        TagKey<Block> tag = blockTag(entry);
        if (tag == null) {
            return List.of();
        }

        return StreamSupport.stream(BuiltInRegistries.BLOCK.getTagOrEmpty(tag).spliterator(), false)
                .map(Holder::value)
                .filter(block -> block != excludedBlock)
                .filter(block -> block.asItem() != Items.AIR)
                .sorted(Comparator.comparing(block -> new ItemStack(block).getHoverName().getString()))
                .map(BlockPickerScreen::idString)
                .toList();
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

        return tags.values()
                .stream()
                .sorted(Comparator.comparing(tag -> tag.location().toString()))
                .map(tag -> {
                    String entry = "#" + tag.location();
                    String shortName = "#" + shortIdentifier(tag.location());
                    String label = titleFromPath(tag.location().getPath());
                    return new BlockChoice(
                            true,
                            entry,
                            shortName,
                            label,
                            searchText(entry, shortName, label),
                            tagPreviewStacks(tag),
                            null,
                            false
                    );
                })
                .toList();
    }

    private List<BlockChoice> customBlockChoices(Set<String> knownEntries) {
        return entries().stream()
                .filter(entry -> explicitCustomEntries.contains(entry) || !knownEntries.contains(entry))
                .map(this::customBlockChoice)
                .toList();
    }

    private BlockChoice customBlockChoice(String entry) {
        List<ItemStack> previewStacks = List.of();
        if (entry.startsWith("#")) {
            TagKey<Block> tag = blockTag(entry);
            if (tag != null) {
                previewStacks = tagPreviewStacks(tag);
            }
        } else {
            Identifier id = Identifier.tryParse(entry);
            if (id != null) {
                Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
                if (block != null && block.asItem() != Items.AIR) {
                    previewStacks = List.of(safeBlockStack(block));
                }
            }
        }

        return new BlockChoice(
                entry.startsWith("#"),
                entry,
                entry,
                "Custom entry",
                searchText(entry, "custom"),
                previewStacks,
                null,
                true
        );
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
        return new BlockChoice(
                false,
                id,
                name,
                id,
                searchText(name, id),
                List.of(safeBlockStack(block)),
                block,
                false
        );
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
                    item.builtInRegistryHolder(),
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

    private List<ItemStack> tagPreviewStacks(TagKey<Block> tag) {
        return memo.get("tag-preview:" + tag.location(), "catalog", () -> uncachedTagPreviewStacks(tag));
    }

    private List<ItemStack> uncachedTagPreviewStacks(TagKey<Block> tag) {
        LinkedHashSet<Block> blocks = new LinkedHashSet<>();
        StreamSupport.stream(BuiltInRegistries.BLOCK.getTagOrEmpty(tag).spliterator(), false)
                .map(Holder::value)
                .forEach(blocks::add);

        if (blocks.isEmpty()) {
            collectBlocksFromTagResources(tag.location(), blocks, new LinkedHashSet<>());
        }

        return blocks.stream()
                .filter(block -> block.asItem() != Items.AIR)
                .sorted(Comparator.comparing(block -> block.getName().getString().toLowerCase(Locale.ROOT)))
                .limit(16)
                .map(this::safeBlockStack)
                .filter(stack -> !stack.isEmpty())
                .toList();
    }

    private boolean collectBlocksFromTagResources(Identifier tagId, LinkedHashSet<Block> blocks, Set<Identifier> visiting) {
        if (!visiting.add(tagId)) return false;
        List<JsonObject> resources = memo.get("tag-json:" + tagId, "catalog", () -> loadTagJson(tagId));
        for (JsonObject tag : resources) collectBlocksFromParsedTag(tag, blocks, visiting);
        visiting.remove(tagId);
        return !resources.isEmpty();
    }

    private List<JsonObject> loadTagJson(Identifier tagId) {
        List<JsonObject> parsed = new ArrayList<>();
        Identifier id = Identifier.fromNamespaceAndPath(tagId.getNamespace(), "tags/block/" + tagId.getPath() + ".json");
        List<Resource> resources = minecraft.getResourceManager().getResourceStack(id);
        for (Resource resource : resources) {
            try (BufferedReader reader = resource.openAsReader()) { parsed.add(JsonParser.parseReader(reader).getAsJsonObject()); }
            catch (IOException | RuntimeException ignored) { }
        }
        if (!resources.isEmpty()) return List.copyOf(parsed);
        Set<String> seen = new LinkedHashSet<>();
        Set<ClassLoader> loaders = new LinkedHashSet<>();
        loaders.add(BlockPickerScreen.class.getClassLoader());
        loaders.add(BlockTags.class.getClassLoader());
        loaders.add(Thread.currentThread().getContextClassLoader());
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try {
                Enumeration<URL> urls = loader.getResources("data/" + tagId.getNamespace() + "/tags/block/" + tagId.getPath() + ".json");
                while (urls.hasMoreElements()) {
                    URL url = urls.nextElement();
                    if (!seen.add(url.toExternalForm())) continue;
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream()))) { parsed.add(JsonParser.parseReader(reader).getAsJsonObject()); }
                    catch (IOException | RuntimeException ignored) { }
                }
            } catch (IOException ignored) { }
        }
        return List.copyOf(parsed);
    }

    private void collectBlocksFromParsedTag(JsonObject tagJson, LinkedHashSet<Block> blocks, Set<Identifier> visiting) {
        if (tagJson.has("replace") && tagJson.get("replace").getAsBoolean()) {
            blocks.clear();
        }

        JsonArray values = tagJson.getAsJsonArray("values");
        if (values == null) {
            return;
        }

        for (JsonElement value : values) {
            collectBlockTagValue(value, blocks, visiting);
        }
    }

    private void collectBlockTagValue(JsonElement value, LinkedHashSet<Block> blocks, Set<Identifier> visiting) {
        String id = null;
        boolean required = true;
        if (value.isJsonPrimitive()) {
            id = value.getAsString();
        } else if (value.isJsonObject()) {
            JsonObject valueObject = value.getAsJsonObject();
            JsonElement idElement = valueObject.get("id");
            if (idElement != null) {
                id = idElement.getAsString();
            }
            JsonElement requiredElement = valueObject.get("required");
            if (requiredElement != null) {
                required = requiredElement.getAsBoolean();
            }
        }

        if (id == null || id.isBlank()) {
            return;
        }

        if (id.startsWith("#")) {
            Identifier nestedTag = Identifier.tryParse(id.substring(1));
            if (nestedTag != null) {
                collectBlocksFromTagResources(nestedTag, blocks, visiting);
            }
            return;
        }

        Identifier blockId = Identifier.tryParse(id);
        if (blockId == null) {
            return;
        }

        Block block = BuiltInRegistries.BLOCK.getOptional(blockId).orElse(null);
        if (block != null) {
            blocks.add(block);
        } else if (required) {
            // Vanilla and datapack tags can reference optional content. Required misses are ignored here
            // so a broken external tag cannot blank the config picker.
        }
    }

    private record BlockChoice(
            boolean tag,
            String entry,
            String label,
            String detail,
            String searchable,
            List<ItemStack> previewStacks,
            Block block,
            boolean custom
    ) {
        private ItemStack previewStack(int guiTicks) {
            if (previewStacks.isEmpty()) {
                return ItemStack.EMPTY;
            }

            return previewStacks.get(Math.floorMod(guiTicks / 40, previewStacks.size()));
        }
    }

    private static final class BlockGridList extends ObjectSelectionList<BlockGridEntry> {
        private static final int CARD_WIDTH = 76;
        private static final int BLOCK_CARD_HEIGHT = 54;
        private static final int TAG_CARD_HEIGHT = 54;
        private static final int GAP = 6;

        private final BlockPickerScreen screen;

        private BlockGridList(Minecraft minecraft, int width, int height, int y, BlockPickerScreen screen) {
            super(minecraft, width, height, y, BLOCK_CARD_HEIGHT + GAP);
            this.screen = screen;
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(780, Math.max(240, getWidth() - 64));
        }

        @Override
        protected boolean entriesCanBeSelected() {
            return false;
        }

        private void replaceChoices(List<BlockChoice> customChoices, List<BlockChoice> tags, List<BlockChoice> blocks) {
            clearEntries();
            if (!customChoices.isEmpty()) {
                addEntry(new BlockGridSectionEntry(screen.getFont(), "Custom Entries"), 24);
                addRows(customChoices, BLOCK_CARD_HEIGHT);
            }
            addEntry(new BlockGridSectionEntry(screen.getFont(), "Block Tags"), 24);
            addRows(tags, TAG_CARD_HEIGHT);
            addEntry(new BlockGridSectionEntry(screen.getFont(), "Blocks"), 24);
            addRows(blocks, BLOCK_CARD_HEIGHT);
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
            return Math.max(2, (getRowWidth() + GAP) / (CARD_WIDTH + GAP));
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
                boolean cardHovered = mouseX >= x && mouseX < x + BlockGridList.CARD_WIDTH && mouseY >= y && mouseY < y + cardHeight;
                boolean selected = screen.isChoiceSelected(choice);
                Font font = screen.getFont();

                graphics.fill(x, y, x + BlockGridList.CARD_WIDTH, y + cardHeight, cardHovered ? CARD_HOVER_BACKGROUND : CARD_BACKGROUND);
                graphics.outline(x, y, BlockGridList.CARD_WIDTH, cardHeight, selected ? SELECTED_GREEN : DARK_OUTLINE);

                if (choice.custom()) {
                    int deleteX = x + BlockGridList.CARD_WIDTH - 14;
                    int deleteY = y + 3;
                    graphics.outline(deleteX, deleteY, 10, 10, 0xFFAA5555);
                    graphics.centeredText(font, Component.literal("x"), deleteX + 5, deleteY - 1, 0xFFFF7777);
                }

                ItemStack previewStack = choice.previewStack(Minecraft.getInstance().gui.hud.getGuiTicks());
                if (!previewStack.isEmpty()) {
                    graphics.item(previewStack, x + BlockGridList.CARD_WIDTH / 2 - 8, y + 7);
                }

                if (choice.tag()) {
                    graphics.centeredText(font, Component.literal(trimToWidth(font, choice.label(), BlockGridList.CARD_WIDTH - 8)), x + BlockGridList.CARD_WIDTH / 2, y + 31, selected ? SELECTED_GREEN : NORMAL_TEXT);
                } else {
                    graphics.centeredText(font, Component.literal(trimToWidth(font, choice.label(), BlockGridList.CARD_WIDTH - 8)), x + BlockGridList.CARD_WIDTH / 2, y + 31, NORMAL_TEXT);
                }

                if (cardHovered) {
                    graphics.setComponentTooltipForNextFrame(
                            screen.getFont(),
                            List.of(Component.literal(choice.entry()), Component.literal(selected ? "Selected" : "Not selected")),
                            mouseX,
                            mouseY
                    );
                }
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != 0 || !isMouseOver(event.x(), event.y())) {
                return false;
            }

            int index = cardIndex(event.x(), event.y());
            if (index >= 0 && index < choices.size()) {
                BlockChoice choice = choices.get(index);
                if (choice.custom()) {
                    int x = cardX(index);
                    int y = getContentY();
                    int deleteX = x + BlockGridList.CARD_WIDTH - 14;
                    int deleteY = y + 3;
                    if (event.x() >= deleteX && event.x() < deleteX + 10 && event.y() >= deleteY && event.y() < deleteY + 10) {
                        screen.requestDeleteCustom(choice.entry());
                    }
                } else {
                    screen.toggle(choice);
                }
                return true;
            }
            return false;
        }

        @Override
        public Component getNarration() {
            return Component.literal("Soft block choices");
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
