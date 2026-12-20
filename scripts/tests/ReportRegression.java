import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.client.config.ConfigMenuRegression;
import org.betterLostItems.salts_animal_farm.config.ConfigPersistence;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;
import org.betterLostItems.salts_animal_farm.debug.AnimalFarmDebugCommands;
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
        commandAccess();
        ConfigMenuRegression.run();
        configMigrationAndReload();
        System.out.println("SAF_REPORT_REGRESSION_PASS assertions=" + assertions);
    }

    private static void commandAccess() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        AnimalFarmDebugCommands.register(dispatcher);
        var root = dispatcher.getRoot().getChild("animalfarm");
        for (int level = 0; level <= 4; level++) {
            var source = commandSource(level);
            check(root.getChild("inspect").canUse(source), "Inspection unavailable at level " + level);
            for (var command : root.getChildren()) {
                if (!command.getName().equals("inspect")) {
                    check(command.canUse(source) == (level >= 2), command.getName() + " access at level " + level);
                }
            }
            for (String input : List.of("config", "reload", "weight add", "weight set 3", "weight subtract", "task")) {
                var result = dispatcher.parse("animalfarm " + input, source);
                check((result.getContext().getCommand() != null) == (level >= 2), input + " parsed at level " + level);
            }
        }
    }

    // The supported versions use either a numeric permission level or a PermissionSet.
    private static CommandSourceStack commandSource(int level) throws Exception {
        for (var constructor : CommandSourceStack.class.getConstructors()) {
            var types = constructor.getParameterTypes();
            if (types.length < 7 || (types[5] != Component.class && types[5] != String.class)) continue;
            var args = new Object[types.length];
            args[0] = CommandSource.NULL;
            args[1] = Vec3.ZERO;
            args[2] = Vec2.ZERO;
            args[4] = types[4] == int.class ? level
                    : Class.forName("net.minecraft.server.permissions.LevelBasedPermissionSet")
                            .getField(List.of("ALL", "MODERATOR", "GAMEMASTER", "ADMIN", "OWNER").get(level)).get(null);
            if (types[5] == String.class) args[5] = "Tester";
            args[types[5] == String.class ? 6 : 5] = Component.literal("Tester");
            return (CommandSourceStack) constructor.newInstance(args);
        }
        throw new AssertionError("No supported command source constructor");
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
