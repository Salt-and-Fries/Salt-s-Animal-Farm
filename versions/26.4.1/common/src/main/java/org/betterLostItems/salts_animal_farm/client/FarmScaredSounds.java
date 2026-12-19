package org.betterLostItems.salts_animal_farm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.mixin.LivingEntitySoundAccessor;
import org.betterLostItems.salts_animal_farm.network.ScaredSoundPayload;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Limit actual playback per listener, even across chunk borders and with longer resource-pack sounds. */
public final class FarmScaredSounds {
    private static final Map<Integer, EntityBoundSoundInstance> ACTIVE = new HashMap<>();

    private FarmScaredSounds() { }

    public static void play(ScaredSoundPayload call) {
        var client = Minecraft.getInstance();
        if (!Salts_animal_farm.CONFIG.enableScaredSounds() || client.level == null
                || !(client.level.getEntity(call.entityId()) instanceof Animal animal)
                || !animal.isAlive() || animal.isSilent()) return;

        var manager = client.getSoundManager();
        ACTIVE.values().removeIf(sound -> !manager.isActive(sound));
        if (ACTIVE.size() >= call.limit() || ACTIVE.containsKey(call.entityId())) return;

        Voice voice = Voice.forAnimal(animal);
        SoundEvent event = voice != null ? voice.event
                : ((LivingEntitySoundAccessor) animal).salts_animal_farm$getHurtSound(animal.damageSources().generic());
        if (event == null) return;
        var random = ThreadLocalRandom.current();
        float pitch = (voice == null ? 1.1F : voice.pitch) + random.nextFloat() * 0.2F;
        var sound = new EntityBoundSoundInstance(event, animal.getSoundSource(), 0.55F, pitch, animal, random.nextLong());
        manager.play(sound);
        ACTIVE.put(call.entityId(), sound);
    }

    public static void clear() {
        ACTIVE.clear();
    }

    private enum Voice {
        PIG("pig", 1.2F), COW("cow", 1.1F), SHEEP("sheep", 1.3F),
        CHICKEN("chicken", 1.2F), RABBIT("rabbit", 1.1F);

        final SoundEvent event;
        final float pitch;

        Voice(String species, float pitch) {
            event = SoundEvent.createVariableRangeEvent(Salts_animal_farm.id("scared." + species));
            this.pitch = pitch;
        }

        static Voice forAnimal(Animal animal) {
            var type = animal.getType();
            if (type == EntityTypes.PIG) return PIG;
            if (type == EntityTypes.COW || type == EntityTypes.MOOSHROOM) return COW;
            if (type == EntityTypes.SHEEP) return SHEEP;
            if (type == EntityTypes.CHICKEN) return CHICKEN;
            if (type == EntityTypes.RABBIT) return RABBIT;
            return null;
        }
    }
}
