import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Package Magex.ya's 26.x artwork on the two older Minecraft model layouts. */
public final class LegacyAnimalArt {
    private static final String ENTITY = "assets/salts_animal_farm/textures/entity/";

    public static void main(String[] args) throws IOException {
        boolean classic = args[0].equals("Classic");
        Path source = Path.of(args[1]), target = Path.of(args[2]);
        try (var files = Files.walk(source)) {
            for (Path input : files.filter(Files::isRegularFile).toList()) {
                String path = source.relativize(input).toString().replace('\\', '/');
                boolean skin = path.startsWith(ENTITY);
                String name = skin ? legacyName(path.substring(ENTITY.length()), classic) : path;
                if (name == null) continue;
                Path output = target.resolve(skin ? ENTITY + name : path);
                Files.createDirectories(output.getParent());
                if (skin && name.startsWith("rabbit/")) {
                    ImageIO.write(rabbit(ImageIO.read(input.toFile())), "png", output.toFile());
                } else if (classic && (name.equals("cow/cow_sick.png") || name.equals("pig/pig_sick.png"))) {
                    var original = ImageIO.read(input.toFile());
                    var skin32 = original.getSubimage(0, 0, 64, 32);
                    // The classic cow has a flat face instead of a separate muzzle.
                    if (name.startsWith("cow/")) {
                        skin32.setRGB(7, 11, 6, 3, original.getRGB(2, 34, 6, 3, null, 0, 6), 0, 6);
                    }
                    ImageIO.write(skin32, "png", output.toFile());
                } else {
                    Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static String legacyName(String path, boolean classic) {
        if (path.startsWith("rabbit/")) return path.replace("rabbit/rabbit_", "rabbit/");
        if (path.startsWith("sheep/")) {
            if (!classic) return path;
            if (path.contains("undercoat")) return null;
            return path.replace("sheep_wool", "sheep_fur");
        }
        if (!classic) return path.replaceFirst("/(cow|chicken|pig)_(cold|warm|temperate)_", "/$2_$1_");
        if (!path.contains("_temperate_")) return null;
        return path.replace("_temperate", "").replace("chicken/", "");
    }

    // Each model cube unfolds to six rectangles. Resize faces separately so
    // downsizing one part can never pull pixels from a different part.
    private record Cube(int u, int v, int w, int h, int d) {
        int[][] faces() {
            return new int[][]{
                {u+d, v, w, d}, {u+d+w, v, w, d},
                {u, v+d, d, h}, {u+d, v+d, w, h},
                {u+d+w, v+d, d, h}, {u+2*d+w, v+d, w, h}
            };
        }
    }

    private static void transfer(BufferedImage src, BufferedImage dst, Cube from, Cube to) {
        int[][] source = from.faces(), target = to.faces();
        for (int i = 0; i < source.length; i++) {
            int[] a = source[i], b = target[i];
            for (int y = 0; y < b[3]; y++) {
                for (int x = 0; x < b[2]; x++) {
                    int sx = a[0] + (2*x+1)*a[2] / (2*b[2]);
                    int sy = a[1] + (2*y+1)*a[3] / (2*b[3]);
                    dst.setRGB(b[0]+x, b[1]+y, src.getRGB(sx, sy));
                }
            }
        }
    }

    private static BufferedImage rabbit(BufferedImage src) {
        var dst = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        transfer(src, dst, new Cube(0, 0, 8, 6, 10), new Cube(0, 0, 6, 5, 10));
        transfer(src, dst, new Cube(20, 16, 4, 4, 4), new Cube(52, 6, 3, 3, 2));
        transfer(src, dst, new Cube(0, 16, 5, 5, 5), new Cube(32, 0, 5, 4, 5));
        // Retain both rows of the eyes. The nose has its own cube on older models.
        dst.setRGB(32, 5, 20, 4, src.getRGB(0, 22, 20, 4, null, 0, 20), 0, 20);
        for (int[] face : new Cube(32, 9, 1, 1, 1).faces()) dst.setRGB(face[0], face[1], src.getRGB(7, 24));
        for (int side = 0; side < 2; side++) {
            transfer(src, dst, new Cube(26+6*side, 0, 2, 5, 1), new Cube(52+6*side, 0, 2, 5, 1));
            transfer(src, dst, new Cube(36+8*side, 18, 2, 4, 2), new Cube(8*side, 15, 2, 7, 2));
            transfer(src, dst, new Cube(20+16*side, 24, 2, 1, 6), new Cube(8+18*side, 24, 2, 1, 7));
            // 26.x folds the thighs into the rump. Sample the rear face, so the
            // rib markings stay on the torso instead of repeating on the legs.
            for (int[] face : new Cube(16+14*side, 15, 2, 4, 5).faces()) {
                int[] fur = src.getRGB(28 + 3*side, 11, face[2], face[3], null, 0, face[2]);
                dst.setRGB(face[0], face[1], face[2], face[3], fur, 0, face[2]);
            }
        }
        return dst;
    }
}
