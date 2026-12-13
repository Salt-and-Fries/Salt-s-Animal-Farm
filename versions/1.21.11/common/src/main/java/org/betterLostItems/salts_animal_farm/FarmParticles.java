package org.betterLostItems.salts_animal_farm;

import net.minecraft.core.particles.SimpleParticleType;

/** Separate particle IDs let resource packs replace farm feedback without affecting villagers. */
public final class FarmParticles {
    public static final String HAPPY_ID = "animal_happy_particles";
    public static final String SAD_ID = "animal_sad_particles";
    public static final SimpleParticleType HAPPY = new SimpleParticleType(false) { };
    public static final SimpleParticleType SAD = new SimpleParticleType(false) { };
    private FarmParticles() { }
}
