package org.betterLostItems.salts_animal_farm.client;

import net.minecraft.client.model.geom.ModelPart.Cube;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** UV information that the baked cube itself does not expose on older game versions. */
public record FarmBox(int u, int v, float dx, float dy, float dz, boolean mirror, float texWidth, float texHeight) {
    public interface Source { FarmBox salts_animal_farm$box(); }

    // A run maps consecutive output pixels to consecutive input pixels. Splitting only
    // where the nearest source texel repeats preserves a whole-pixel grid on all faces.
    public record Run(int start, int end, int source) {
        int length() { return end - start; }
    }

    public static List<Run> runs(int size, int extra) {
        List<Run> result = new ArrayList<>(extra + 1);
        int width = size + extra;
        int start = 0, source = 0;
        for (int i = 1; i < width; i++) {
            int index = (2 * i + 1) * size / (2 * width);
            if (index != source + i - start) {
                result.add(new Run(start, i, source));
                start = i;
                source = index;
            }
        }
        result.add(new Run(start, width, source));
        return result;
    }

    // Cold variants layer differently inflated boxes over the same torso.
    private static boolean sameBody(Cube body, Cube cube) {
        return body == cube || (cube.minX == body.minX && cube.minY == body.minY && cube.minZ == body.minZ
                && cube.maxX == body.maxX && cube.maxY == body.maxY && cube.maxZ == body.maxZ
                && ((Source) cube).salts_animal_farm$box() != null);
    }

    public static Cube[] torso(List<Cube> cubes, Cube body, int tier, boolean rotated) {
        if (cubes.size() == 1)
            return ((Source) body).salts_animal_farm$box().bake(body, tier, rotated);
        List<Cube> layers = new ArrayList<>();
        for (Cube cube : cubes) {
            FarmBox box = ((Source) cube).salts_animal_farm$box();
            if (sameBody(body, cube)) {
                java.util.Collections.addAll(layers, box.bake(cube, tier, rotated));
            } else if (box != null && rotated && cube.maxZ == body.minZ) {
                // Keep the udder on the underside instead of clipping through it at +2.
                layers.add(new Cube(box.u, box.v, cube.minX, cube.minY, cube.minZ - tier * .5F,
                        cube.maxX - cube.minX, cube.maxY - cube.minY, cube.maxZ - cube.minZ,
                        box.dx, box.dy, box.dz, box.mirror, box.texWidth, box.texHeight,
                        java.util.EnumSet.allOf(Direction.class)));
            } else {
                layers.add(cube);
            }
        }
        return layers.toArray(Cube[]::new);
    }

    // A quarter-turn places the model's Y axis along the animal's back.
    // Every larger tier gets the same half-pixel clearance at each end.
    public record Growth(int x, int y, int z) { }

    public static Growth growth(int tier, boolean rotated) {
        int length = tier == 0 ? 0 : 1;
        return rotated ? new Growth(tier, length, tier) : new Growth(tier, tier, length);
    }

    private Cube[] bake(Cube body, int tier, boolean rotated) {
        float w = body.maxX - body.minX, h = body.maxY - body.minY, d = body.maxZ - body.minZ;
        Growth added = growth(tier, rotated);
        int extra = added.x(), ey = added.y(), ez = added.z();
        int x = Math.round(w), y = Math.round(h), z = Math.round(d);
        if (mirror || x != w || y != h || z != d) {
            // Non-grid and mirrored modded boxes still grow without changing their UVs.
            return new Cube[] {new Cube(u, v, body.minX, body.minY, body.minZ, w, h, d,
                    dx + extra * .5F, dy + ey * .5F, dz + ez * .5F, mirror, texWidth, texHeight,
                    java.util.EnumSet.allOf(Direction.class))};
        }
        List<Cube> faces = new ArrayList<>();
        List<Run> xs = runs(x, extra), ys = runs(y, ey), zs = runs(z, ez);
        for (Run a : xs) for (Run b : ys) for (Run c : zs) {
            int i = a.source, j = b.source, k = c.source;
            int sw = a.length(), sh = b.length(), sd = c.length();
            float sx = 1 + 2 * dx / (x + extra), sy = 1 + 2 * dy / (y + ey), sz = 1 + 2 * dz / (z + ez);
            float gx = (sx - 1) * sw / 2, gy = (sy - 1) * sh / 2, gz = (sz - 1) * sd / 2;
            float px = body.minX - extra * .5F - dx + sx * a.start + gx;
            float py = body.minY - ey * .5F - dy + sy * b.start + gy;
            float pz = body.minZ - ez * .5F - dz + sz * c.start + gz;
            // The face origins of a box net depend on its width and depth.
            // Back and left wrap in reverse, and both caps run towards -Z.
            for (Direction side : Direction.values()) {
                int du, dv = z + j - sd;
                switch (side) {
                    case NORTH -> { if (c.start != 0) continue; du = z + i - sd; }
                    case SOUTH -> { if (c.end != z + ez) continue; du = 2 * (z + x - sd - sw) - i; }
                    case WEST -> { if (a.start != 0) continue; du = z - k - sd; }
                    case EAST -> { if (a.end != x + extra) continue; du = z + x + k - sd - sw; }
                    case DOWN -> { if (b.start != 0) continue; du = z + i - sd; dv = z - k - sd; }
                    case UP -> { if (b.end != y + ey) continue; du = z + x + i - sd - sw; dv = z - k - sd; }
                    default -> throw new IllegalStateException();
                }
                faces.add(new Cube(u + du, v + dv, px, py, pz, sw, sh, sd, gx, gy, gz, false, texWidth, texHeight, Set.of(side)));
            }
        }
        return faces.toArray(Cube[]::new);
    }
}
