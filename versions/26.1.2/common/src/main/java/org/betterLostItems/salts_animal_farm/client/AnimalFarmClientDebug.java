package org.betterLostItems.salts_animal_farm.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import org.betterLostItems.salts_animal_farm.network.FarmAnimalStatePayload;
import org.betterLostItems.salts_animal_farm.network.FarmDebugDataPayload;

import java.util.HashMap;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class AnimalFarmClientDebug {
    private static final Map<Integer, List<Component>> ENTITY_DEBUG_LINES = new HashMap<>();
    private static final Map<Integer, Boolean> ENTITY_SICK_STATES = new HashMap<>();
    private static final Map<Integer, FarmDebugDataPayload.Entry> DEBUG_REVISIONS = new HashMap<>();
    private static final Map<Integer, List<Component>> BRIEF_LINES = new HashMap<>();
    private static boolean renderDebugFarmData;

    private AnimalFarmClientDebug() {
    }

    public static void reset() {
        ENTITY_SICK_STATES.clear(); ENTITY_DEBUG_LINES.clear(); DEBUG_REVISIONS.clear(); BRIEF_LINES.clear();
    }

    public static void disconnect() { reset(); renderDebugFarmData = false; }

    public static boolean shouldRenderDebugFarmData() {
        return renderDebugFarmData;
    }

    public static void setRenderDebugFarmData(boolean visible) {
        renderDebugFarmData = visible;

        if (!visible) {
            ENTITY_DEBUG_LINES.clear();
            DEBUG_REVISIONS.clear();
            BRIEF_LINES.clear();

        }
    }

    public static void setSick(EntityRenderState state, boolean sick) { ((FarmRenderData) state).salts_animal_farm$setSick(sick); }
    public static boolean isSick(EntityRenderState state) { return ((FarmRenderData) state).salts_animal_farm$isSick(); }

    public static boolean isEntitySick(int entityId) {
        return ENTITY_SICK_STATES.getOrDefault(entityId, false);
    }

    public static void clearSick(EntityRenderState state) { setSick(state, false); }
    public static void setDebugLines(EntityRenderState state, List<Component> lines) { ((FarmRenderData) state).salts_animal_farm$setLines(lines); }
    public static List<Component> getDebugLines(EntityRenderState state) { return ((FarmRenderData) state).salts_animal_farm$getLines(); }
    public static void clearDebugLines(EntityRenderState state) { setDebugLines(state, List.of()); }

    public static void setEntityDebugData(List<FarmDebugDataPayload.Entry> entries) {
        java.util.Set<Integer> present = new java.util.HashSet<>();
        for (FarmDebugDataPayload.Entry entry : entries) {
            present.add(entry.entityId());
            if (!entry.equals(DEBUG_REVISIONS.put(entry.entityId(), entry))) {
                List<Component> lines = entry.lines().stream().<Component>map(Component::literal).toList();
                ENTITY_DEBUG_LINES.put(entry.entityId(), lines);
                BRIEF_LINES.put(entry.entityId(), List.copyOf(lines.subList(0, Math.min(2, lines.size()))));
            }
        }
        ENTITY_DEBUG_LINES.keySet().retainAll(present);
        DEBUG_REVISIONS.keySet().retainAll(present);
        BRIEF_LINES.keySet().retainAll(present);
    }

    public static List<Component> getEntityDebugLines(int entityId, double distanceSqr) {
        return distanceSqr > 24.0D * 24.0D ? BRIEF_LINES.getOrDefault(entityId, List.of()) : getEntityDebugLines(entityId);
    }

    public static List<Component> getEntityDebugLines(int entityId) {
        return ENTITY_DEBUG_LINES.getOrDefault(entityId, List.of());
    }

    public static void setEntitySickStates(List<FarmAnimalStatePayload.Entry> entries) {
        setEntitySickStates(new FarmAnimalStatePayload(true, entries));
    }

    public static void setEntitySickStates(FarmAnimalStatePayload payload) {
        if (payload.reset()) ENTITY_SICK_STATES.clear();
        for (FarmAnimalStatePayload.Entry entry : payload.entries()) {
            if (entry.sick()) ENTITY_SICK_STATES.put(entry.entityId(), true);
            else ENTITY_SICK_STATES.remove(entry.entityId());
        }
    }
}
