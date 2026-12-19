import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Exports editable particle sprites and blank sick skins without replacing existing artwork. */
public final class AnimalArtTemplates {
    private static final String ROOT = "assets/salts_animal_farm/textures/";
    private static final List<String> RABBITS = List.of("black", "brown", "caerbannog", "gold", "salt", "toast", "white", "white_splotched");

    public static void main(String[] args) throws IOException {
        Path output = Path.of("output/animal-art");
        Files.createDirectories(output);
        writeOnce(output.resolve("README.txt"), """
                Salt's Animal Farm  /  Painting templates

                Open the folder for your Minecraft version. The paint folder holds both 8x8
                particle sprites and blank canvases for every supported base skin. Paint the complete
                skin on the matching canvas. A sick skin replaces the full base texture.
                Sheep have separate wool layers. The bundled malnutrition textures are by Magex.ya.

                Copy only finished PNGs from paint to pack, preserving their paths under assets.
                Put pack in your resourcepacks folder, enable it and reload with F3 + T.
                Missing files keep the active artwork. Installing a transparent canvas would
                hide the corresponding skin or particle. Weight variants need no files.
                """);
        for (String version : List.of("1.20.1", "1.21.1", "1.21.11", "26.1.2", "26.2", "26.3", "26.4.1")) {
            boolean modern = version.startsWith("26.");
            boolean early = version.equals("1.20.1") || version.equals("1.21.1");
            String label = version.equals("26.4.1") ? "26.4.x" : version;
            Path folder = output.resolve(label);
            Path pack = folder.resolve("pack");
            Files.createDirectories(pack.resolve(ROOT));
            String meta = Files.readString(Path.of("versions", version, "common/src/main/resources/pack.mcmeta"));
            writeOnce(pack.resolve("pack.mcmeta"), meta.replace("Salt's Animal Farm resources", "Farm artwork " + label));
            Path dest = folder.resolve("paint").resolve(ROOT);
            for (String mood : List.of("happy", "sad")) {
                String sprite = "particle/salts_animal_farm/animal_" + mood + "_particles.png";
                Path target = dest.resolve(sprite);
                Files.createDirectories(target.getParent());
                if (!Files.exists(target)) Files.copy(Path.of("shared", ROOT, sprite), target);
            }
            Path entity = dest.resolve("entity");
            if (early) {
                for (String name : List.of("cow/cow", "pig/pig", "chicken")) skin(entity, name, 64, 32);
            } else {
                for (String animal : List.of("cow", "chicken", "pig")) {
                    for (String climate : List.of("cold", "temperate", "warm")) {
                        String name = animal + "/" + (modern ? animal + "_" + climate : climate + "_" + animal);
                        skin(entity, name, 64, animal.equals("chicken") ? 32 : 64);
                        if (modern) {
                            int size = switch (animal) { case "pig" -> 32; case "cow" -> 64; default -> 16; };
                            skin(entity, name + "_baby", size, size);
                        }
                    }
                }
            }
            for (String color : List.of("red", "brown")) {
                String name = "cow/" + (modern ? "mooshroom_" + color : color + "_mooshroom");
                skin(entity, name, 64, early ? 32 : 64);
                if (modern) skin(entity, name + "_baby", 64, 64);
            }
            skin(entity, "sheep/sheep", 64, 32);
            if (modern) skin(entity, "sheep/sheep_baby", 64, 32);
            if (early) {
                skin(entity, "sheep/sheep_fur", 64, 32);
            } else {
                skin(entity, "sheep/sheep_wool", 64, 32);
                skin(entity, "sheep/sheep_wool_undercoat", 64, 32);
                if (modern) skin(entity, "sheep/sheep_wool_baby", 64, 32);
            }
            for (String color : RABBITS) {
                String name = (modern ? "rabbit/rabbit_" : "rabbit/") + color;
                skin(entity, name, 64, modern ? 64 : 32);
                if (modern) skin(entity, name + "_baby", 32, 32);
            }
        }
    }

    private static void writeOnce(Path path, String text) throws IOException {
        if (!Files.exists(path)) Files.writeString(path, text);
    }

    private static void skin(Path path, String name, int w, int h) throws IOException {
        blank(path.resolve(name + "_sick.png"), w, h);
    }

    private static void blank(Path path, int w, int h) throws IOException {
        Files.createDirectories(path.getParent());
        if (!Files.exists(path)) ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB), "png", path.toFile());
    }
}
