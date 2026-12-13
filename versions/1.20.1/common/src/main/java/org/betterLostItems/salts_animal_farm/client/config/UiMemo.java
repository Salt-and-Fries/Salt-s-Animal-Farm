package org.betterLostItems.salts_animal_farm.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Screen-owned catalogs, invalidated by language, resources, tags and world identity. */
public final class UiMemo {
    private static final java.util.concurrent.atomic.AtomicLong GENERATION = new java.util.concurrent.atomic.AtomicLong();
    private static final Map<UiMemo, Boolean> OWNERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    public UiMemo() { OWNERS.put(this, true); }
    public static void clearWorld() {
        invalidate();
        synchronized (OWNERS) {
            for (UiMemo memo : OWNERS.keySet()) { memo.values.clear(); memo.level = null; memo.language = null; memo.seenGeneration = -1; }
        }
    }
    private long seenGeneration = -1;
    private Object level;
    private Object language;
    private final Map<String, Entry> values = new HashMap<>();
    private record Entry(Object revision, Object value) { }

    public void putFailure(String key) { values.put(key, new Entry("failure", true)); }

    public static void invalidate() { GENERATION.incrementAndGet(); }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, Object revision, Supplier<T> factory) {
        Object currentLevel = Minecraft.getInstance().level;
        Object currentLanguage = Language.getInstance();
        long generation = GENERATION.get();
        if (seenGeneration != generation || level != currentLevel || language != currentLanguage) {
            values.clear(); seenGeneration = generation; level = currentLevel; language = currentLanguage;
        }
        Entry cached = values.get(key);
        if (cached != null && java.util.Objects.equals(cached.revision(), revision)) return (T) cached.value();
        T result = factory.get();
        values.put(key, new Entry(revision, result));
        return result;
    }
}
