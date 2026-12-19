import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.client.config.ConfigMenuRegression;
import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Guards the reported crash using the pinned game's declared bytecode methods, without a graphics context. */
public final class ReportRegression {
    private static int assertions;
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        clientInjectionOwners();
        ConfigMenuRegression.run();
        configMigrationAndReload();
        System.out.println("SAF_REPORT_REGRESSION_PASS assertions=" + assertions);
    }

    private static ClassNode bytecode(String name) throws Exception {
        try (InputStream stream = ReportRegression.class.getClassLoader().getResourceAsStream(name + ".class")) {
            check(stream != null, "Missing class " + name);
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static Object value(AnnotationNode annotation, String key) {
        for (int i = 0; i < annotation.values.size(); i += 2)
            if (key.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void clientInjectionOwners() throws Exception {
        try (var stream = ReportRegression.class.getResourceAsStream("/salts_animal_farm.mixins.json")) {
            check(stream != null, "Missing mixin config");
            JsonObject config = new Gson().fromJson(new java.io.InputStreamReader(stream), JsonObject.class);
            for (var entry : config.getAsJsonArray("client")) {
                String name = config.get("package").getAsString() + "." + entry.getAsString();
                ClassNode mixin = bytecode(name.replace('.', '/'));
                AnnotationNode owner = mixin.invisibleAnnotations.stream()
                        .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")).findFirst().orElseThrow();
                List<Type> targets = (List<Type>) value(owner, "value");
                for (var method : mixin.methods) {
                    if (method.visibleAnnotations == null) continue;
                    for (AnnotationNode injection : method.visibleAnnotations) {
                        if (!injection.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) continue;
                        for (Type target : targets) {
                            ClassNode game = bytecode(target.getInternalName());
                            List<String> selectors = (List<String>) value(injection, "method");
                            boolean matched = selectors.stream().anyMatch(selector -> game.methods.stream().anyMatch(m ->
                                    selector.equals(m.name) || selector.equals(m.name + m.desc)));
                            check(matched, name + "#" + method.name + " has no declared target " + selectors + " in " + game.name
                                    + "; inherited methods cannot be injected here");
                        }
                    }
                }
            }
        }
    }

    private static void configMigrationAndReload() throws Exception {
        Gson gson = new Gson();
        JsonObject json = gson.toJsonTree(SaltsAnimalFarmConfig.DEFAULT).getAsJsonObject();
        json.add("Scary Mobs", gson.toJsonTree(List.of("#minecraft:skeletons", "#minecraft:arthropod", "#minecraft:illager",
                "minecraft:zombie", "minecraft:zombie_villager", "minecraft:husk", "minecraft:drowned", "minecraft:creeper",
                "minecraft:enderman", "minecraft:witch", "minecraft:ravager", "minecraft:warden")));
        check(gson.fromJson(json, SaltsAnimalFarmConfig.class).sanitized().scaryMobs().equals(SaltsAnimalFarmConfig.DEFAULT.scaryMobs()),
                "Unchanged legacy defaults still frighten animals around bees");
        List<String> custom = List.of("#minecraft:arthropod", "example:custom_mob");
        json.add("Scary Mobs", gson.toJsonTree(custom));
        check(gson.fromJson(json, SaltsAnimalFarmConfig.class).sanitized().scaryMobs().equals(custom), "Migration changed a custom list");
        check(!SaltsAnimalFarmConfig.DEFAULT.scaryMobs().contains("#minecraft:arthropod"), "Default fear includes bees");

        Path directory = Files.createTempDirectory("saf-report-config-");
        Path file = directory.resolve("salts_animal_farm.json");
        SaltsAnimalFarmConfig before = Salts_animal_farm.CONFIG;
        SaltsAnimalFarmConfig.configure(directory);
        try {
            ConfigPersistence.schedule(before);
            json.addProperty("enable_detailed_debug_information", true);
            Files.writeString(file, gson.toJson(json));
            SaltsAnimalFarmConfig loaded = ConfigPersistence.reload();
            check(loaded.enableDetailedDebugInformation(), "Reload did not read external edits");
            String contents = Files.readString(file);
            Thread.sleep(450);
            check(contents.equals(Files.readString(file)), "A stale pending UI save overwrote the reloaded file");
            json.addProperty("enable_detailed_debug_information", false);
            Files.writeString(file, gson.toJson(json));
            check(!ConfigPersistence.reload().enableDetailedDebugInformation(), "Reload did not turn detailed logging off");
            Files.writeString(file, "{broken json");
            try {
                ConfigPersistence.reload();
                throw new AssertionError("Malformed reload was accepted");
            } catch (java.io.IOException | com.google.gson.JsonParseException expected) { }
            check(Salts_animal_farm.CONFIG == before && Files.readString(file).equals("{broken json"),
                    "Failed reload changed live settings or overwrote the invalid file");
        } finally {
            ConfigPersistence.flush();
            SaltsAnimalFarmConfig.configure(Path.of("config"));
            Files.deleteIfExists(file);
            Files.delete(directory);
        }
    }

}
