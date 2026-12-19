package org.betterLostItems.salts_animal_farm.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

/** A single call from a tracked animal. The client chooses its voice and counts active sounds. */
public record ScaredSoundPayload(int entityId, int limit) {
    public static final ResourceLocation ID = Salts_animal_farm.id("scared_sound");

    public ScaredSoundPayload {
        if (limit < 1 || limit > SaltsAnimalFarmConfig.MAX_SCARED_SOUNDS)
            throw new IllegalArgumentException("Invalid scared sound limit");
    }

    public static void encode(ScaredSoundPayload payload, FriendlyByteBuf buffer) {
        buffer.writeVarInt(payload.entityId());
        buffer.writeByte(payload.limit());
    }

    public static ScaredSoundPayload decode(FriendlyByteBuf buffer) {
        return new ScaredSoundPayload(buffer.readVarInt(), buffer.readUnsignedByte());
    }
}
