package org.betterLostItems.salts_animal_farm.entity.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Exact best-first refill batches: memory is bounded and no lower-ranked item is lost. */
public final class RankedBatch<T> {
    private final Comparator<T> order;
    private final int capacity;
    private final PriorityQueue<T> best;
    private T cutoff;
    private boolean refill;

    public RankedBatch(Comparator<T> order, int capacity) {
        this.order = order;
        this.capacity = capacity;
        best = new PriorityQueue<>(order.reversed());
    }
    public void offer(T value) {
        if (cutoff != null && order.compare(value, cutoff) <= 0) return;
        best.add(value);
        if (best.size() > capacity) best.poll();
    }
    public List<T> finish() {
        List<T> batch = new ArrayList<>(best);
        batch.sort(order);
        refill = batch.size() == capacity;
        if (!batch.isEmpty()) cutoff = batch.get(batch.size() - 1);
        best.clear();
        return List.copyOf(batch);
    }
    public boolean canRefill() { return refill; }
}
