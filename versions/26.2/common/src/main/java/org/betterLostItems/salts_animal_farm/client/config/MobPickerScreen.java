package org.betterLostItems.salts_animal_farm.client.config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.StreamSupport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.CowRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PigRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.chicken.ChickenVariant;
import net.minecraft.world.entity.animal.cow.CowVariant;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.entity.variant.ModelAndTexture;
import net.minecraft.world.entity.variant.SpawnPrioritySelectors;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.betterLostItems.salts_animal_farm.mixin.client.EntityRenderDispatcherAccessor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.DARK_OUTLINE;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.MUTED_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.NORMAL_TEXT;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ROW_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.ROW_HOVER_BACKGROUND;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.SELECTED_GREEN;
import static org.betterLostItems.salts_animal_farm.client.config.ConfigScreenStyle.trimToWidth;

final class MobPickerScreen extends PickerScreen {
    enum MobListKind {
        FARM_ANIMALS("Farm Animals", "Filter for passive mobs"),
        SCARY_MOBS("Scary Mobs", "Filter out passive mobs");

        final String title;
        private final String filterLabel;

        MobListKind(String title, String filterLabel) {
            this.title = title;
            this.filterLabel = filterLabel;
        }
    }

    private static final ClassValue<List<Field>> PREVIEW_FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> fields = new ArrayList<>();
            for (Class<?> cursor = type; cursor != null && EntityRenderState.class.isAssignableFrom(cursor); cursor = cursor.getSuperclass()) {
                for (Field field : cursor.getDeclaredFields()) {
                    if (!field.getType().isPrimitive() && field.trySetAccessible()) {
                        fields.add(field);
                    }
                }
            }
            return List.copyOf(fields);
        }
    };
    private static final ChickenVariant DEFAULT_CHICKEN_VARIANT = new ChickenVariant(
            new ModelAndTexture<>(ChickenVariant.ModelType.NORMAL, textureAsset("entity/chicken/chicken_temperate")),
            textureAsset("entity/chicken/chicken_temperate_baby"),
            SpawnPrioritySelectors.EMPTY
    );
    private static final CowVariant DEFAULT_COW_VARIANT = new CowVariant(
            new ModelAndTexture<>(CowVariant.ModelType.NORMAL, textureAsset("entity/cow/cow_temperate")),
            textureAsset("entity/cow/cow_temperate_baby"),
            SpawnPrioritySelectors.EMPTY
    );
    private static final PigVariant DEFAULT_PIG_VARIANT = new PigVariant(
            new ModelAndTexture<>(PigVariant.ModelType.NORMAL, textureAsset("entity/pig/pig_temperate")),
            textureAsset("entity/pig/pig_temperate_baby"),
            SpawnPrioritySelectors.EMPTY
    );

    private final MobListKind kind;
    private MobSelectionList mobList;
    private boolean filterEnabled = true;

    MobPickerScreen(SaltsAnimalFarmConfigScreen owner, MobListKind kind) {
        super(owner, kind.title, false);
        this.kind = kind;
    }

    @Override
    List<String> entries() {
        return owner.currentEntries(kind);
    }

    @Override
    void saveEntries(Collection<String> entries) {
        owner.setEntries(kind, entries);
    }

    @Override
    void resetEntries() {
        owner.resetList(kind);
    }

    @Override
    void addSearchControls() {
        int controlY = 34;
        int left = Math.max(20, width / 2 - Math.min(360, width - 40) / 2);
        int filterWidth = Math.min(190, Math.max(130, width / 2 - 34));
        int searchWidth = Math.min(190, Math.max(120, width - left - filterWidth - 32));

        addRenderableWidget(CycleButton.onOffBuilder(filterEnabled)
                .create(left, controlY, filterWidth, 20, Component.literal(kind.filterLabel), (button, selected) -> {
                    filterEnabled = selected;
                    rebuildList();
                }));

        EditBox searchBox = new EditBox(font, left + filterWidth + 8, controlY, searchWidth, 20, Component.literal("Search mobs"));
        searchBox.setHint(Component.literal("Search mobs"));
        searchBox.setValue(query);
        searchBox.setResponder(value -> {
            query = value;
            rebuildList();
        });
        addRenderableWidget(searchBox);
    }

    @Override
    void addSelectionList(int top, int height) {
        mobList = new MobSelectionList(minecraft, width, height, top, this);
        addRenderableWidget(mobList);
    }

    @Override
    void rebuildList() {
        if (mobList == null) {
            return;
        }

        List<String> customEntries = customMobEntries().stream()
                .filter(entry -> matchesQuery(searchText(entry, "custom"), query))
                .toList();
        List<MobOption> options = allMobOptions().stream()
                .filter(option -> switch (kind) {
                    case FARM_ANIMALS -> !filterEnabled || option.passive();
                    case SCARY_MOBS -> !filterEnabled || !option.passive();
                })
                .filter(option -> matchesQuery(option.searchable(), query))
                .toList();
        mobList.replaceOptions(customEntries, options);
    }

    private List<MobOption> allMobOptions() {
        return memo.get("allMobOptions", "catalog", this::uncachedAllMobOptions);
    }

    private List<MobOption> uncachedAllMobOptions() {
        return BuiltInRegistries.ENTITY_TYPE.entrySet()
                .stream()
                .map(entry -> entry.getValue())
                .filter(MobPickerScreen::isConfigurableMob)
                .map(type -> new MobOption(
                        type,
                        type.getDescription().getString(),
                        idString(type),
                        isPassiveMob(type),
                        searchText(type.getDescription().getString(), idString(type))
                ))
                .sorted(Comparator.comparing(option -> option.name().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private List<String> customMobEntries() {
        return entries().stream()
                .filter(entry -> explicitCustomEntries.contains(entry) || !isKnownMobEntry(entry))
                .toList();
    }

    private boolean isKnownMobEntry(String entry) {
        if (entry.startsWith("#")) {
            return false;
        }

        Identifier id = Identifier.tryParse(entry);
        if (id == null) {
            return false;
        }

        return BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                .filter(MobPickerScreen::isConfigurableMob)
                .isPresent();
    }

    private boolean isSelected(EntityType<?> type) {
        String id = idString(type);
        for (String entry : entries()) {
            if (entry.equals(id) || entityMatchesTag(type, entry)) {
                return true;
            }
        }
        return false;
    }

    private void toggle(EntityType<?> type) {
        LinkedHashSet<String> entries = new LinkedHashSet<>(entries());
        String id = idString(type);
        if (isSelected(type)) {
            entries.remove(id);
            List<String> matchingTags = entries.stream()
                    .filter(entry -> entityMatchesTag(type, entry))
                    .toList();
            matchingTags.forEach(entries::remove);
            for (String tag : matchingTags) {
                entries.addAll(expandEntityTag(tag, type));
            }
        } else {
            entries.add(id);
        }

        saveEntries(entries);
        rebuildList();
    }

    private static ClientAsset.ResourceTexture textureAsset(String path) {
        return new ClientAsset.ResourceTexture(Identifier.withDefaultNamespace(path));
    }

    private static String idString(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static boolean isConfigurableMob(EntityType<?> type) {
        return type.canSummon() && type.getCategory() != MobCategory.MISC;
    }

    private static boolean isPassiveMob(EntityType<?> type) {
        MobCategory category = type.getCategory();
        return category.isFriendly() && category != MobCategory.MONSTER;
    }

    private static boolean entityMatchesTag(EntityType<?> type, String entry) {
        TagKey<EntityType<?>> tag = entityTag(entry);
        return tag != null && BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type).is(tag);
    }

    private static TagKey<EntityType<?>> entityTag(String entry) {
        if (!entry.startsWith("#")) {
            return null;
        }

        Identifier id = Identifier.tryParse(entry.substring(1));
        return id == null ? null : TagKey.create(Registries.ENTITY_TYPE, id);
    }

    private static List<String> expandEntityTag(String entry, EntityType<?> excludedType) {
        TagKey<EntityType<?>> tag = entityTag(entry);
        if (tag == null) {
            return List.of();
        }

        return StreamSupport.stream(BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(tag).spliterator(), false)
                .map(Holder::value)
                .filter(MobPickerScreen::isConfigurableMob)
                .filter(type -> type != excludedType)
                .sorted(Comparator.comparing(type -> type.getDescription().getString()))
                .map(MobPickerScreen::idString)
                .toList();
    }

    private LivingEntity previewEntity(EntityType<?> type) {
        return memo.get("preview-entity:" + idString(type), "preview", () -> uncachedPreviewEntity(type));
    }

    private LivingEntity uncachedPreviewEntity(EntityType<?> type) {
        Level level = minecraft.player == null ? minecraft.level : minecraft.player.level();
        if (level == null) {
            return null;
        }

        try {
            Entity created = type.create(level, EntitySpawnReason.LOAD);
            if (created instanceof LivingEntity living) {
                living.setYRot(25.0F);
                living.setYHeadRot(25.0F);
                living.yBodyRot = 25.0F;
                living.yBodyRotO = 25.0F;
                living.yHeadRotO = 25.0F;
                living.setNoGravity(true);
                if (living instanceof Mob mob) {
                    mob.setNoAi(true);
                }
                return living;
            }
        } catch (RuntimeException ignored) {
            return null;
        }

        return null;
    }

    private EntityRenderState previewRenderState(EntityType<?> type) {
        EntityRenderer<?, ?> renderer = ((EntityRenderDispatcherAccessor) minecraft.getEntityRenderDispatcher())
                .salts_animal_farm$getRenderers()
                .get(type);
        if (renderer == null || memo.get("failed-render:" + idString(type), "failure", () -> false)) {
            return null;
        }

        try {
            EntityRenderState state = renderer.createRenderState();
            preparePreviewState(type, state);
            return state;
        } catch (RuntimeException exception) {
            memo.putFailure("failed-render:" + idString(type));
            return null;
        }
    }

    private void preparePreviewState(EntityType<?> type, EntityRenderState state) {
        state.entityType = type;
        state.boundingBoxWidth = type.getWidth();
        state.boundingBoxHeight = type.getHeight();
        state.eyeHeight = type.getHeight() * 0.85F;
        state.ageInTicks = minecraft.gui.hud.getGuiTicks();
        state.lightCoords = 0x00F000F0;
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        state.nameTag = null;
        state.scoreText = null;
        state.shadowPieces.clear();

        if (state instanceof LivingEntityRenderState living) {
            living.scale = 1.0F;
            living.ageScale = 1.0F;
            living.walkAnimationSpeed = 0.0F;
            living.walkAnimationPos = 0.0F;
        }
        if (state instanceof ChickenRenderState chicken) {
            chicken.variant = DEFAULT_CHICKEN_VARIANT;
        } else if (state instanceof CowRenderState cow) {
            cow.variant = DEFAULT_COW_VARIANT;
        } else if (state instanceof PigRenderState pig) {
            pig.variant = DEFAULT_PIG_VARIANT;
        }

        fillNullRenderStateDefaults(state);
    }

    private void fillNullRenderStateDefaults(EntityRenderState state) {
        for (Field field : PREVIEW_FIELDS.get(state.getClass())) {
            try {
                if (field.get(state) != null) {
                    continue;
                }
                String fieldName = field.getName().toLowerCase(Locale.ROOT);
                boolean previewIdentityField = fieldName.equals("variant") || fieldName.equals("pattern") || fieldName.equals("markings");
                if (field.getType().isEnum() && previewIdentityField) {
                    Object preferred = preferredEnumDefault(field.getType());
                    if (preferred != null) {
                        field.set(state, preferred);
                    }
                } else if (field.getType() == ItemStack.class) {
                    field.set(state, ItemStack.EMPTY);
                }
            } catch (IllegalAccessException ignored) {
            }
        }
    }

    private Object preferredEnumDefault(Class<?> enumType) {
        try {
            Field defaultField = enumType.getField("DEFAULT");
            return defaultField.get(null);
        } catch (ReflectiveOperationException ignored) {
        }

        Object[] constants = enumType.getEnumConstants();
        return constants == null || constants.length == 0 ? null : constants[0];
    }

    private void renderPreviewState(GuiGraphicsExtractor graphics, EntityRenderState state, int left, int top, int right, int bottom, int scale, float yOffset, float mouseX, float mouseY) {
        float centerX = (left + right) / 2.0F;
        float centerY = (top + bottom) / 2.0F;
        float yRot = (float) Math.atan((centerX - mouseX) / 40.0F);
        float xRot = (float) Math.atan((centerY - mouseY) / 40.0F);
        Quaternionf bodyRotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cameraRotation = new Quaternionf().rotateX(xRot * 20.0F * ((float) Math.PI / 180.0F));
        bodyRotation.mul(cameraRotation);

        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + yRot * 20.0F;
            living.yRot = yRot * 20.0F;
            living.xRot = -xRot * 20.0F;
            if (living.scale == 0.0F) {
                living.scale = 1.0F;
            }
            living.boundingBoxWidth = state.boundingBoxWidth / living.scale;
            living.boundingBoxHeight = state.boundingBoxHeight / living.scale;
            living.scale = 1.0F;
        }

        graphics.entity(
                state,
                scale,
                new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + yOffset, 0.0F),
                bodyRotation,
                cameraRotation,
                left,
                top,
                right,
                bottom
        );
    }

    private record MobOption(EntityType<?> type, String name, String id, boolean passive, String searchable) {
    }

    private abstract static class MobListEntry extends ObjectSelectionList.Entry<MobListEntry> {
    }

    private static final class MobSelectionList extends ObjectSelectionList<MobListEntry> {
        private final MobPickerScreen screen;

        private MobSelectionList(Minecraft minecraft, int width, int height, int y, MobPickerScreen screen) {
            super(minecraft, width, height, y, 48);
            this.screen = screen;
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return Math.min(680, Math.max(280, getWidth() - 64));
        }

        @Override
        protected boolean entriesCanBeSelected() {
            return false;
        }

        private void replaceOptions(List<String> customEntries, List<MobOption> options) {
            clearEntries();
            for (String entry : customEntries) {
                addEntry(new CustomMobEntry(screen, entry));
            }
            for (MobOption option : options) {
                addEntry(new MobEntry(screen, option));
            }
        }
    }

    private static final class CustomMobEntry extends MobListEntry {
        private final MobPickerScreen screen;
        private final String entry;

        private CustomMobEntry(MobPickerScreen screen, String entry) {
            this.screen = screen;
            this.entry = entry;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = screen.getFont();
            int x = getX();
            int y = getY();
            int width = getWidth();
            int height = getHeight() - 2;

            graphics.fill(x, y + 1, x + width, y + height, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);

            int boxX = getContentX();
            int boxY = getContentY() + 14;
            graphics.outline(boxX, boxY, 14, 14, SELECTED_GREEN);
            graphics.fill(boxX + 2, boxY + 2, boxX + 12, boxY + 12, 0x6633AA55);
            String checkmark = "\u2713";
            graphics.text(font, Component.literal(checkmark), boxX + 7 - font.width(checkmark) / 2, boxY + 3, SELECTED_GREEN);

            int deleteX = boxX + 20;
            graphics.outline(deleteX, boxY, 14, 14, 0xFFAA5555);
            graphics.centeredText(font, Component.literal("x"), deleteX + 7, boxY + 3, 0xFFFF7777);

            int labelX = boxX + 44;
            int labelWidth = Math.max(80, getContentRight() - labelX - 10);
            graphics.text(font, Component.literal(trimToWidth(font, entry, labelWidth)), labelX, getContentY() + 8, NORMAL_TEXT);
            graphics.text(font, Component.literal("Custom entry"), labelX, getContentY() + 22, MUTED_TEXT);

            if (hovered) {
                graphics.setComponentTooltipForNextFrame(
                        screen.getFont(),
                        List.of(Component.literal(entry), Component.literal("Custom entry")),
                        mouseX,
                        mouseY
                );
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            int deleteX = getContentX() + 20;
            int deleteY = getContentY() + 14;
            if (event.button() == 0
                    && event.x() >= deleteX
                    && event.x() < deleteX + 14
                    && event.y() >= deleteY
                    && event.y() < deleteY + 14) {
                screen.requestDeleteCustom(entry);
                return true;
            }
            return event.button() == 0 && isMouseOver(event.x(), event.y());
        }

        @Override
        public Component getNarration() {
            return Component.literal(entry);
        }
    }

    private static final class MobEntry extends MobListEntry {
        private final MobPickerScreen screen;
        private final MobOption option;

        private MobEntry(MobPickerScreen screen, MobOption option) {
            this.screen = screen;
            this.option = option;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = screen.getFont();
            int x = getX();
            int y = getY();
            int width = getWidth();
            int height = getHeight() - 2;
            boolean selected = screen.isSelected(option.type());

            graphics.fill(x, y + 1, x + width, y + height, hovered ? ROW_HOVER_BACKGROUND : ROW_BACKGROUND);

            int boxX = getContentX();
            int boxY = getContentY() + 14;
            graphics.outline(boxX, boxY, 14, 14, selected ? SELECTED_GREEN : DARK_OUTLINE);
            if (selected) {
                graphics.fill(boxX + 2, boxY + 2, boxX + 12, boxY + 12, 0x6633AA55);
                String checkmark = "\u2713";
                graphics.text(font, Component.literal(checkmark), boxX + 7 - font.width(checkmark) / 2, boxY + 3, SELECTED_GREEN);
            }

            int previewWidth = 58;
            int previewX = getContentRight() - previewWidth;
            int labelX = boxX + 24;
            int labelWidth = Math.max(80, previewX - labelX - 10);
            graphics.text(font, Component.literal(trimToWidth(font, option.name(), labelWidth)), labelX, getContentY() + 8, NORMAL_TEXT);
            graphics.text(font, Component.literal(trimToWidth(font, option.id(), labelWidth)), labelX, getContentY() + 22, MUTED_TEXT);

            int previewY = getContentY() + 3;
            graphics.outline(previewX, previewY, previewWidth, 38, 0x664D4D4D);
            LivingEntity entity = screen.previewEntity(option.type());
            if (entity != null) {
                int scale = Math.max(8, Math.min(24, (int) (26.0F / Math.max(option.type().getWidth(), option.type().getHeight()))));
                InventoryScreen.extractEntityInInventoryFollowsMouse(
                        graphics,
                        previewX + 2,
                        previewY + 2,
                        previewX + previewWidth - 2,
                        previewY + 36,
                        scale,
                        0.0F,
                        mouseX,
                        mouseY,
                        entity
                );
            } else {
                EntityRenderState state = screen.previewRenderState(option.type());
                if (state != null) {
                    int scale = Math.max(8, Math.min(24, (int) (26.0F / Math.max(option.type().getWidth(), option.type().getHeight()))));
                    screen.renderPreviewState(
                            graphics,
                            state,
                            previewX + 2,
                            previewY + 2,
                            previewX + previewWidth - 2,
                            previewY + 36,
                            scale,
                            0.0F,
                            mouseX,
                            mouseY
                    );
                } else {
                    graphics.centeredText(font, Component.literal("3D"), previewX + previewWidth / 2, previewY + 15, MUTED_TEXT);
                }
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == 0 && isMouseOver(event.x(), event.y())) {
                screen.toggle(option.type());
                return true;
            }
            return false;
        }

        @Override
        public Component getNarration() {
            return Component.literal(option.name());
        }
    }
}
