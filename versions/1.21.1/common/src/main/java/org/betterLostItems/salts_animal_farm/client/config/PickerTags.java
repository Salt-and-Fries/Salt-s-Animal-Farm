package org.betterLostItems.salts_animal_farm.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;

/** Use the active world's tags, or preview bundled data when opened on the title screen. */
final class PickerTags<T> {
    private final UiMemo memo;
    private final Registry<T> registry;

    PickerTags(UiMemo memo, Registry<T> registry) {
        this.memo = memo;
        this.registry = registry;
    }

    boolean includes(Set<String> selected, String id) {
        Set<String> expanded = memo.get("expanded", selected, () -> {
            Set<String> ids = new LinkedHashSet<>();
            for (String entry : selected) {
                if (entry.startsWith("#")) ids.addAll(members(entry));
                else ids.add(entry);
            }
            return ids;
        });
        return expanded.contains(id);
    }

    List<String> matchingTags(Set<String> selected, String id) {
        return selected.stream().filter(tag -> tag.startsWith("#") && members(tag).contains(id)).toList();
    }

    Set<String> members(String entry) {
        return memo.get("members:" + entry, "catalog", () -> {
            ResourceLocation id = ResourceLocation.tryParse(entry.substring(1));
            if (id == null) return Set.of();
            if (Minecraft.getInstance().level == null) return readBundled(id, new LinkedHashSet<>());
            Set<String> ids = new LinkedHashSet<>();
            for (var holder : registry.getTagOrEmpty(TagKey.create(registry.key(), id))) {
                ids.add(registry.getKey(holder.value()).toString());
            }
            return Collections.unmodifiableSet(ids);
        });
    }

    private Set<String> readBundled(ResourceLocation id, Set<ResourceLocation> visiting) {
        if (visiting.size() >= 64 || !visiting.add(id)) return Set.of();
        Set<String> ids = new LinkedHashSet<>();
        List<JsonObject> sources = memo.get("tag-json:" + id, "catalog", () -> loadTagJson(id));
        for (JsonObject source : sources) {
            if (source.has("replace") && source.get("replace").isJsonPrimitive() && source.get("replace").getAsBoolean()) {
                ids.clear();
            }
            if (!source.has("values") || !source.get("values").isJsonArray()) continue;
            for (JsonElement value : source.getAsJsonArray("values")) {
                JsonElement element = value.isJsonObject() ? value.getAsJsonObject().get("id") : value;
                if (element == null || !element.isJsonPrimitive()) continue;
                String member = element.getAsString();
                boolean nested = member.startsWith("#");
                ResourceLocation key = ResourceLocation.tryParse(nested ? member.substring(1) : member);
                if (key == null) continue;
                if (nested) ids.addAll(readBundled(key, visiting));
                else if (registry.getOptional(key).isPresent()) ids.add(key.toString());
            }
        }
        visiting.remove(id);
        return Collections.unmodifiableSet(ids);
    }

    private List<JsonObject> loadTagJson(ResourceLocation tag) {
        List<JsonObject> parsed = new ArrayList<>();
        if (tag.getPath().contains("..") || tag.getNamespace().contains("..")) return List.of();
        ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(tag.getNamespace(),
                "tags/" + registry.key().location().getPath() + "/" + tag.getPath() + ".json");
        List<Resource> resources = Minecraft.getInstance().getResourceManager().getResourceStack(resourceId);
        for (Resource resource : resources) {
            try (BufferedReader reader = resource.openAsReader()) {
                parsed.add(JsonParser.parseReader(reader).getAsJsonObject());
            } catch (IOException | RuntimeException ignored) { }
        }
        if (!resources.isEmpty()) return List.copyOf(parsed);

        // Data pack files normally live outside the client's asset manager.
        Set<String> seen = new LinkedHashSet<>();
        Set<ClassLoader> loaders = new LinkedHashSet<>();
        loaders.add(PickerTags.class.getClassLoader());
        loaders.add(TagKey.class.getClassLoader());
        loaders.add(Thread.currentThread().getContextClassLoader());
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try {
                Enumeration<URL> files = loader.getResources("data/" + resourceId.getNamespace() + "/" + resourceId.getPath());
                while (files.hasMoreElements()) {
                    URL file = files.nextElement();
                    if (!seen.add(file.toExternalForm())) continue;
                    try (var reader = new InputStreamReader(file.openStream(), StandardCharsets.UTF_8)) {
                        parsed.add(JsonParser.parseReader(reader).getAsJsonObject());
                    } catch (IOException | RuntimeException ignored) { }
                }
            } catch (IOException ignored) { }
        }
        return List.copyOf(parsed);
    }
}
