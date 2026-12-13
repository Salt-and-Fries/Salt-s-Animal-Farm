package org.betterLostItems.salts_animal_farm.config;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Writes immutable snapshots, away from the client/server tick threads. */
public final class ConfigPersistence {
    private static final ScheduledExecutorService WRITER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "animal-farm-config");
        thread.setDaemon(true);
        return thread;
    });
    private static ScheduledFuture<?> scheduled;
    private static SaltsAnimalFarmConfig pending;

    private ConfigPersistence() { }

    public static synchronized void schedule(SaltsAnimalFarmConfig config) {
        pending = config;
        if (scheduled != null) scheduled.cancel(false);
        scheduled = WRITER.schedule(ConfigPersistence::flush, 400, TimeUnit.MILLISECONDS);
    }

    public static synchronized SaltsAnimalFarmConfig reload() throws java.io.IOException {
        SaltsAnimalFarmConfig config = SaltsAnimalFarmConfig.loadForReload();
        if (scheduled != null) scheduled.cancel(false);
        scheduled = null;
        pending = null;
        return config;
    }

    public static synchronized void flush() {
        if (pending == null) return;
        SaltsAnimalFarmConfig.save(pending);
        pending = null;
        scheduled = null;
    }
}
