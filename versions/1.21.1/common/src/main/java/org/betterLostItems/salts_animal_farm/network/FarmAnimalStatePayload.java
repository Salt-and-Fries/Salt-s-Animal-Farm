package org.betterLostItems.salts_animal_farm.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.util.ArrayList;
import java.util.List;

public record FarmAnimalStatePayload(boolean reset, List<Entry> entries, List<String> farmTypes) implements CustomPacketPayload {
    public FarmAnimalStatePayload(boolean reset, List<Entry> entries) { this(reset, entries, List.of()); }
    public FarmAnimalStatePayload(List<Entry> entries) { this(true, entries); }
    // Only a hint for warming render caches. Unlisted models still work at first draw.
    public static final int MAX_TYPES = 1024;
    private static final int MAX_ENTRIES = 256;
    public static final Type<FarmAnimalStatePayload> TYPE = new Type<>(Salts_animal_farm.id("farm_animal_state_v3"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FarmAnimalStatePayload> CODEC = StreamCodec.of(
            FarmAnimalStatePayload::encode,
            FarmAnimalStatePayload::decode
    );

    private static void encode(RegistryFriendlyByteBuf buffer, FarmAnimalStatePayload payload) {
        buffer.writeBoolean(payload.reset());
        if (payload.reset()) {
            int count = Math.min(MAX_TYPES, payload.farmTypes().size());
            buffer.writeVarInt(count);
            for (int i = 0; i < count; i++) buffer.writeUtf(payload.farmTypes().get(i), 256);
        }
        ByteBufCodecs.VAR_INT.encode(buffer, Math.min(payload.entries.size(), MAX_ENTRIES));

        for (int i = 0; i < payload.entries.size() && i < MAX_ENTRIES; i++) {
            Entry entry = payload.entries.get(i);
            ByteBufCodecs.VAR_INT.encode(buffer, entry.entityId());
            buffer.writeByte(entry.visual());
        }
    }

    private static FarmAnimalStatePayload decode(RegistryFriendlyByteBuf buffer) {
        boolean reset = buffer.readBoolean();
        int typeCount = reset ? buffer.readVarInt() : 0;
        if (typeCount < 0 || typeCount > MAX_TYPES) throw new IllegalArgumentException("Invalid farm type count");
        List<String> types = new ArrayList<>(typeCount);
        for (int i = 0; i < typeCount; i++) types.add(buffer.readUtf(256));
        int entryCount = ByteBufCodecs.VAR_INT.decode(buffer);
        if (entryCount < 0 || entryCount > MAX_ENTRIES) throw new IllegalArgumentException("Invalid farm state size");
        List<Entry> entries = new ArrayList<>(entryCount);

        for (int i = 0; i < entryCount; i++) {
            entries.add(new Entry(ByteBufCodecs.VAR_INT.decode(buffer), buffer.readUnsignedByte()));
        }

        return new FarmAnimalStatePayload(reset, entries, types);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // The server sends a display tier, never a raw weight or a client-dependent ratio.
    public record Entry(int entityId, int visual) {
        public static final int SICK = 4;
        public Entry {
            if (visual < 0 || visual > SICK) throw new IllegalArgumentException("Invalid animal visual");
        }

        public Entry(int entityId, boolean sick) { this(entityId, sick ? SICK : 0); }
        public boolean sick() { return visual == SICK; }

        public static int visualFor(int weight, int maximum) {
            if (weight <= 0) return SICK;
            if (weight >= maximum) return 3;
            if (10 * weight >= 7 * maximum) return 2;
            return 10 * weight >= 3 * maximum ? 1 : 0;
        }
    }
}
