package org.betterLostItems.salts_animal_farm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public final class FarmVisuals {
    public static final int VANILLA = 8;
    public interface Body { void salts_animal_farm$prepare(); }
    // Model layers are shared by entities. A pack reload replaces the parts and their maps.
    private static final Map<Body, String> LAYERS = new WeakHashMap<>();
    private static Set<String> configured = Set.of();
    private static final ThreadLocal<Integer> PASS = ThreadLocal.withInitial(() -> 0);
    private static final Map<ResourceLocation, ResourceLocation> TEXTURES = new ConcurrentHashMap<>();

    private FarmVisuals() { }
    public static void begin(int flags) { PASS.set(flags); }
    public static int pass() { return PASS.get(); }
    public static void end() { PASS.set(0); }
    public static void clear() { TEXTURES.clear(); }

    public static synchronized void configure(List<String> types) {
        Set<String> next = Set.copyOf(types);
        if (configured.equals(next)) return;
        configured = next;
        LAYERS.forEach((part, name) -> {
            if (configured.contains(name)) part.salts_animal_farm$prepare();
        });
    }

    public static synchronized void track(ResourceLocation layer, ModelPart root) {
        String name = root.hasChild("body") ? "body" : root.hasChild("torso") ? "torso" : null;
        if (name == null) return;
        ModelPart part = root.getChild(name);
        if (part.isEmpty() && part.hasChild("body_r1")) part = part.getChild("body_r1");
        String type = layer.toString();
        if (layer.getNamespace().equals("minecraft")) {
            String path = layer.getPath();
            if (path.endsWith("_baby")) path = path.substring(0, path.length() - 5);
            if (path.startsWith("cold_") || path.startsWith("warm_")) path = path.substring(5);
            type = "minecraft:" + path;
        }
        Body body = (Body) (Object) part;
        LAYERS.put(body, type);
        if (configured.contains(type)) body.salts_animal_farm$prepare();
    }

    public static int appearance(Entity animal) {
        if (!(animal instanceof Animal) || !Salts_animal_farm.CONFIG.modEnabled()) return 0;
        int visual = AnimalFarmClientDebug.visual(animal.getId());
        if (visual != FarmAnimalStatePayload.Entry.SICK) return visual;
        var id = EntityType.getKey(animal.getType());
        boolean defaults = "minecraft".equals(id.getNamespace()) && switch (id.getPath()) {
            case "cow", "mooshroom", "sheep", "chicken", "pig", "rabbit" -> true;
            default -> false;
        };
        return defaults ? visual | VANILLA : visual;
    }

    public static ResourceLocation sick(ResourceLocation texture, int flags) {
        if (flags != (VANILLA | FarmAnimalStatePayload.Entry.SICK)) return texture;
        return TEXTURES.computeIfAbsent(texture, FarmVisuals::resolve);
    }

    private static ResourceLocation resolve(ResourceLocation texture) {
        String path = texture.getPath();
        if (!path.endsWith(".png")) return texture;
        ResourceLocation id = Salts_animal_farm.id(path.substring(0, path.length() - 4) + "_sick.png");
        return Minecraft.getInstance().getResourceManager().getResource(id).isPresent() ? id : texture;
    }
}
