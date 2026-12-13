package org.betterLostItems.salts_animal_farm.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Cube;
import org.betterLostItems.salts_animal_farm.client.FarmBox;
import org.betterLostItems.salts_animal_farm.client.FarmVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

@Mixin(ModelPart.class)
public abstract class FarmPartMixin implements FarmVisuals.Body {
    @Shadow @Final private List<Cube> cubes;
    @Shadow public float xRot;
    @Unique private Cube salts_animal_farm$body;
    @Unique private boolean salts_animal_farm$rotated;
    @Unique private volatile Cube[][] salts_animal_farm$meshes;
    @Unique private int salts_animal_farm$wing;
    @Unique private float salts_animal_farm$legClearance;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void salts_animal_farm$identify(List<Cube> parts, Map<String, ModelPart> children, CallbackInfo ci) {
        ModelPart body = children.get("body");
        if (body == null) body = children.get("torso");
        if (body == null) return;
        if (body.isEmpty() && body.hasChild("body_r1")) body = body.getChild("body_r1");
        ((FarmPartMixin) (Object) body).salts_animal_farm$mark();
        // On the older rabbit model the +2 body and leg sides both land at x = +/-4.
        // Separate the leg surfaces by 1/64 of a model pixel without changing the body.
        if (children.containsKey("left_haunch") && children.containsKey("right_haunch")) {
            for (String name : List.of("left_haunch", "right_haunch", "left_front_leg", "right_front_leg",
                    "left_hind_foot", "right_hind_foot")) {
                ModelPart leg = children.get(name);
                if (leg != null) ((FarmPartMixin) (Object) leg).salts_animal_farm$legClearance = Math.signum(leg.x) / 1024F;
            }
        }
        if (children.containsKey("left_wing") && children.containsKey("right_wing")) {
            for (String name : List.of("left_wing", "right_wing")) {
                ModelPart wing = children.get(name);
                ((FarmPartMixin) (Object) wing).salts_animal_farm$wing = (int) Math.signum(wing.x);
            }
        }
    }

    @Unique
    private void salts_animal_farm$mark() {
        // Read the rest pose once, before walking or jumping changes the rotation.
        salts_animal_farm$rotated = Math.abs(Math.sin(xRot)) > .7071;
        float largest = 0;
        for (Cube cube : cubes) {
            float volume = (cube.maxX - cube.minX) * (cube.maxY - cube.minY) * (cube.maxZ - cube.minZ);
            FarmBox box = ((FarmBox.Source) cube).salts_animal_farm$box();
            if (box == null) continue;
            if (volume > largest || (volume == largest && salts_animal_farm$body != null
                    && box.dx() > ((FarmBox.Source) salts_animal_farm$body).salts_animal_farm$box().dx())) {
                salts_animal_farm$body = cube;
                largest = volume;
            }
        }
    }

    @Inject(method = "translateAndRotate", at = @At("HEAD"))
    private void salts_animal_farm$positionLimbs(PoseStack stack, CallbackInfo ci) {
        if (salts_animal_farm$legClearance != 0 && (FarmVisuals.pass() & 3) == 2)
            stack.translate(salts_animal_farm$legClearance, 0, 0);
        if (salts_animal_farm$wing == 0) return;
        int flags = FarmVisuals.pass();
        if ((flags & 3) != 0)
            stack.translate(salts_animal_farm$wing * (flags & 3) / 32.0F, 0, 0);
    }

    @Override
    public void salts_animal_farm$prepare() {
        if (salts_animal_farm$meshes != null || salts_animal_farm$body == null) return;
        // Cache the three texture-coordinate maps on the baked part, shared by the herd.
        Cube[][] meshes = new Cube[3][];
        for (int i = 0; i < meshes.length; i++) {
            meshes[i] = FarmBox.torso(cubes, salts_animal_farm$body, i + 1, salts_animal_farm$rotated);
        }
        salts_animal_farm$meshes = meshes;
    }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void salts_animal_farm$draw(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha, CallbackInfo ci) {
        Cube body = salts_animal_farm$body;
        if (body == null) return;
        int tier = FarmVisuals.pass() & 3;
        if (tier == 0) return;
        ci.cancel();
        // Unconventional layer IDs can only be matched at first draw.
        if (salts_animal_farm$meshes == null) salts_animal_farm$prepare();
        for (Cube piece : salts_animal_farm$meshes[tier - 1]) piece.compile(pose, buffer, light, overlay, red, green, blue, alpha);
    }
}
