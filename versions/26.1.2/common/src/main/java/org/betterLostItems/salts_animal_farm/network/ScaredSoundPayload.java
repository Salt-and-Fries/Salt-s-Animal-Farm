package org.betterLostItems.salts_animal_farm.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;
import org.betterLostItems.salts_animal_farm.config.SaltsAnimalFarmConfig;

/** A single call from a tracked animal. The client chooses its voice and counts active sounds. */
public record ScaredSoundPayload(int entityId, int limit) implements CustomPacketPayload {
    public static final Type<ScaredSoundPayload> TYPE = new Type<>(Salts_animal_farm.id("scared_sound"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScaredSoundPayload> CODEC =
            StreamCodec.of(ScaredSoundPayload::encode, ScaredSoundPayload::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public ScaredSoundPayload {
        if (limit < 1 || limit > SaltsAnimalFarmConfig.MAX_SCARED_SOUNDS)
            throw new IllegalArgumentException("Invalid scared sound limit");
    }

    private static void encode(RegistryFriendlyByteBuf buffer, ScaredSoundPayload payload) {
        buffer.writeVarInt(payload.entityId());
        buffer.writeByte(payload.limit());
    }

    private static ScaredSoundPayload decode(RegistryFriendlyByteBuf buffer) {
        return new ScaredSoundPayload(buffer.readVarInt(), buffer.readUnsignedByte());
    }
}
