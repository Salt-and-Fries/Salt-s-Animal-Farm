package org.betterLostItems.salts_animal_farm.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.betterLostItems.salts_animal_farm.Salts_animal_farm;

import java.util.ArrayList;
import java.util.List;

public record FarmDebugDataPayload(List<Entry> entries) {
    private static final int MAX_ENTRIES = 128;
    private static final int MAX_LINES = 8;
    private static final int MAX_LINE_LENGTH = 256;
    public static final ResourceLocation ID = Salts_animal_farm.id("farm_debug_data_v2");

    public static void encode(FarmDebugDataPayload payload, FriendlyByteBuf buffer) {
        buffer.writeVarInt(Math.min(payload.entries().size(), MAX_ENTRIES));
        for (int i = 0; i < payload.entries().size() && i < MAX_ENTRIES; i++) {
            Entry entry = payload.entries().get(i);
            buffer.writeVarInt(entry.entityId());
            buffer.writeUtf(entry.type(), 128);
            buffer.writeVarInt(entry.weight());
            buffer.writeVarInt(entry.age());
            buffer.writeUtf(entry.task(), 128);
            buffer.writeUtf(entry.lastTask(), 128);
            buffer.writeUtf(entry.lastResult(), 128);
            buffer.writeVarInt(entry.successStreak());
            buffer.writeVarInt(entry.failStreak());
            buffer.writeVarInt(entry.successes());
            buffer.writeVarInt(entry.failures());
            buffer.writeVarInt(entry.frantic());
            buffer.writeVarInt(entry.scareCooldown());
            buffer.writeVarInt(entry.rainExposure());
        }
    }

    public static FarmDebugDataPayload decode(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) throw new IllegalArgumentException("Invalid farm debug size");
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) entries.add(new Entry(buffer.readVarInt(), buffer.readUtf(128), buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(128), buffer.readUtf(128), buffer.readUtf(128), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));
        return new FarmDebugDataPayload(entries);
    }

    public record Entry(int entityId, String type, int weight, int age, String task, String lastTask, String lastResult, int successStreak, int failStreak, int successes, int failures, int frantic, int scareCooldown, int rainExposure) {
        public List<String> lines() {
            return List.of("Farm Debug: " + type,
                    "Weight: " + weight + " | Age: " + age,
                    "Task: " + task + " | Last: " + lastTask + " " + lastResult,
                    "Streak: +" + successStreak + " / -" + failStreak + " | Success: " + successes + " | Fail: " + failures,
                    "Frantic: " + frantic + " | Scare CD: " + scareCooldown,
                    "Rain Exposure: " + rainExposure);
        }
    }
}
