package org.betterLostItems.salts_animal_farm.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A drop of sweat that turns with its arc, rounded end first. */
public final class FarmTeardropProvider implements ParticleProvider<SimpleParticleType> {
    private final SpriteSet sprites;

    public FarmTeardropProvider(SpriteSet sprites) {
        this.sprites = sprites;
    }

    @Override
    public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                   double dx, double dy, double dz) {
        double angle = level.getRandom().nextDouble() * Math.PI * 2;
        double outwardX = Math.cos(angle);
        double outwardZ = Math.sin(angle);
        double radius = 0.10 + level.getRandom().nextDouble() * 0.08;
        return new Drop(level, x + radius * outwardX, y, z + radius * outwardZ, outwardX, outwardZ, sprites);
    }

    private static final class Drop extends TextureSheetParticle {
        private final Vector3f viewVelocity = new Vector3f();
        private final Vector3f viewPosition = new Vector3f();
        private double previousXd, previousYd, previousZd;

        private Drop(ClientLevel level, double x, double y, double z, double outwardX, double outwardZ, SpriteSet sprites) {
            super(level, x, y, z);
            pickSprite(sprites);
            // Set the half-width directly so the base particle's random size cannot amplify it.
            quadSize = 0.05F + random.nextFloat() * 0.05F;
            setSize(0.02F, 0.02F);
            double speed = 0.063 + random.nextDouble() * 0.035;
            previousXd = xd = outwardX * speed;
            previousYd = yd = 0.125 + random.nextDouble() * 0.065;
            previousZd = zd = outwardZ * speed;
            gravity = 0.65F;
            friction = 0.975F;
            lifetime = 16 + random.nextInt(4);
        }

        @Override
        public void tick() {
            previousXd = xd;
            previousYd = yd;
            previousZd = zd;
            super.tick();
            if (onGround) remove();
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partialTick) {
            // Interpolate velocity before computing the angle so crossing +/- pi never spins the sprite.
            viewVelocity.set((float) (previousXd + partialTick * (xd - previousXd)),
                    (float) (previousYd + partialTick * (yd - previousYd)),
                    (float) (previousZd + partialTick * (zd - previousZd)));
            camera.rotation().transformInverse(viewVelocity);

            // A drop moving toward the camera also moves away from the center of the screen.
            Vec3 eye = camera.getPosition();
            viewPosition.set((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z));
            camera.rotation().transformInverse(viewPosition);
            if (Math.abs(viewPosition.z) > 1.0e-5F) {
                viewVelocity.fma(-viewVelocity.z / viewPosition.z, viewPosition);
            }
            if (viewVelocity.x * viewVelocity.x + viewVelocity.y * viewVelocity.y > 1.0e-9F) {
                // The bottom of an unrotated particle points along local -Y.
                oRoll = roll = (float) Math.atan2(viewVelocity.x, -viewVelocity.y);
            }
            super.render(buffer, camera, partialTick);
        }

        @Override
        public float getQuadSize(float partialTick) {
            float remaining = lifetime - age - partialTick;
            return quadSize * Math.max(0, Math.min(1, remaining / 3));
        }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_OPAQUE; }
    }
}
