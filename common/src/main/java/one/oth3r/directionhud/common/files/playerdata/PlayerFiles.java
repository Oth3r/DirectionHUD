package one.oth3r.directionhud.common.files.playerdata;

import one.oth3r.directionhud.DirectionHUD;
import one.oth3r.directionhud.common.files.JsonStorage;
import java.nio.file.*;
import java.util.concurrent.*;

/** Single FIFO lane: a reconnect read must follow the previous session's final write.
 * The worker receives only immutable paths and JSON strings, never game objects. */
public final class PlayerFiles {
    private static volatile ThreadPoolExecutor executor;
    // One scheduled writer per path, including when saves outpace the disk.
    private static final ConcurrentHashMap<Path, String> pending = new ConcurrentHashMap<>();
    private static final java.util.Map<Path, String> failed = new java.util.LinkedHashMap<>();
    private static final java.util.Set<Path> deferred = ConcurrentHashMap.newKeySet();
    private PlayerFiles() {}

    public static void start() {
        executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(2048), task -> {
                    Thread t = new Thread(task, "DirectionHUD-player-files");
                    t.setDaemon(true);
                    return t;
                }) {
            @Override protected void afterExecute(Runnable task, Throwable problem) {
                // A saturated queue always has a running worker to drain deferred saves.
                for (Path path : deferred) if (deferred.remove(path)) drain(path);
            }
        };
    }

    public static boolean active() { return executor != null; }

    public static CompletableFuture<String> read(Path path) {
        String latest = pending.get(path);
        if (latest != null) return CompletableFuture.completedFuture(latest);
        if (pending.size() >= 2048)
            return CompletableFuture.failedFuture(new RejectedExecutionException("Storage backlogged"));
        return CompletableFuture.supplyAsync(() -> {
            if (failed.containsKey(path)) return failed.get(path);
            try { return Files.readString(path); }
            catch (NoSuchFileException missing) { return null; }
            catch (Exception error) { throw new CompletionException(error); }
        }, executor);
    }

    public static void write(Path path, String json) {
        if (pending.put(path, json) != null) return;
        try {
            executor.execute(() -> drain(path));
        } catch (RejectedExecutionException full) {
            deferred.add(path);
            if (!executor.isShutdown() && executor.getQueue().remainingCapacity() > 0) {
                try { executor.execute(() -> { if (deferred.remove(path)) drain(path); }); }
                catch (RejectedExecutionException busy) { /* afterExecute drains it */ }
            }
        }
    }

    private static void drain(Path path) {
        String snapshot;
        do {
            snapshot = pending.get(path);
            if (snapshot == null) return;
            persist(path, snapshot);
        } while (!pending.remove(path, snapshot));
    }

    private static void persist(Path path, String json) {
        try {
            JsonStorage.replace(path, json);
            failed.remove(path);
        } catch (Exception error) {
            if (failed.size() < 256 || failed.containsKey(path)) failed.put(path, json);
            DirectionHUD.LOGGER.severe("Player save failed for " + path + ": " + error);
        }
    }

    public static void stop() {
        ThreadPoolExecutor lane = executor;
        if (lane == null) return;
        lane.shutdown();
        try {
            if (!lane.awaitTermination(15, TimeUnit.SECONDS)) {
                DirectionHUD.LOGGER.severe("Player file flush timed out; check storage before restarting");
                return;
            }
            pending.keySet().forEach(PlayerFiles::drain);
            deferred.clear();
            new java.util.HashMap<>(failed).forEach(PlayerFiles::persist);
            failed.clear();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            executor = null;
        }
    }
}
