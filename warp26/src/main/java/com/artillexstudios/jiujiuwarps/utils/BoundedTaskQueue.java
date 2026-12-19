package com.artillexstudios.jiujiuwarps.utils;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/** A single writer with bounded admission; accepted jobs drain before database closure. */
public final class BoundedTaskQueue {
    private final ThreadPoolExecutor executor;
    private final AtomicReference<Thread> worker = new AtomicReference<>();
    private final Logger logger;
    private final Semaphore slots;
    private final int capacity;
    private volatile boolean accepting = true;
    private boolean closing;

    /**
     * Atomically stops new database reservations after an idle check.
     * PlugManX calls this only after the board has quiesced. It closes the
     * race between the check and the plugin's onDisable callback.
     */
    public synchronized boolean freezeIfIdle() {
        if (!accepting || slots.availablePermits() != capacity || !executor.getQueue().isEmpty()) return false;
        accepting = false;
        return true;
    }

    /** A later veto or cancelled command must not leave an enabled plugin frozen. */
    public synchronized void resumeIfFrozen() {
        if (!closing) accepting = true;
    }
    private final ThreadLocal<Reservation> admission = new ThreadLocal<>();

    public BoundedTaskQueue(String name, int capacity, Logger logger) {
        this.logger = logger;
        this.capacity = Math.clamp(capacity, 64, 65536);
        this.slots = new Semaphore(this.capacity);
        executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(Math.clamp(capacity, 64, 65536)), runnable -> {
                    Thread thread = new Thread(runnable, name);
                    thread.setDaemon(true);
                    worker.set(thread);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public CompletableFuture<Void> submit(Runnable job) {
        if (Thread.currentThread() == worker.get()) return executeInline(job);
        Reservation reservation = admission.get();
        if (reservation != null) admission.remove();
        else reservation = reserve();
        if (reservation == null) throw new RejectedExecutionException("Database queue full or stopping");
        return reservation.submit(job);
    }

    private CompletableFuture<Void> executeInline(Runnable job) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        try { job.run(); result.complete(null); }
        catch (Throwable error) {
            result.completeExceptionally(error);
            logger.log(Level.SEVERE, "Database operation failed", error);
        }
        return result;
    }

    public synchronized Reservation reserve() {
        return accepting && slots.tryAcquire() ? new Reservation() : null;
    }

    public boolean withAdmission(Runnable operation) {
        if (admission.get() != null) { operation.run(); return true; }
        Reservation reserved = reserve();
        if (reserved == null) return false;
        admission.set(reserved);
        try { operation.run(); }
        finally { admission.remove(); reserved.close(); }
        return true;
    }

    public final class Reservation implements AutoCloseable {
        private final AtomicBoolean consumed = new AtomicBoolean();
        public CompletableFuture<Void> submit(Runnable job) {
            if (!consumed.compareAndSet(false, true)) throw new IllegalStateException("Reservation already used");
            CompletableFuture<Void> result = new CompletableFuture<>();
            try {
                executor.execute(() -> {
                    executeInline(job).whenComplete((ignored, error) -> {
                        releaseSlot();
                        if (error == null) result.complete(null); else result.completeExceptionally(error);
                    });
                });
            } catch (RuntimeException error) { releaseSlot(); result.completeExceptionally(error); }
            return result;
        }
        @Override public void close() { if (consumed.compareAndSet(false, true)) releaseSlot(); }
    }

    private synchronized void releaseSlot() {
        slots.release();
        if (closing && slots.availablePermits() == capacity) executor.shutdown();
    }

    public boolean hasCapacity() {
        return accepting && slots.availablePermits() > 16;
    }

    public int pending() { return executor.getQueue().size(); }

    public void closeAfterDrain(Runnable closeDatabase) {
        boolean idle;
        synchronized (this) {
            if (closing) return;
            closing = true;
            accepting = false;
            idle = slots.availablePermits() == capacity;
        }
        if (idle) { executor.shutdown(); closeDatabase.run(); return; }
        Thread closer = new Thread(() -> {
            try {
                if (!executor.awaitTermination(Duration.ofSeconds(30).toMillis(), TimeUnit.MILLISECONDS)) {
                    logger.warning("Database queue is still draining; keeping the database open until accepted writes finish.");
                    executor.shutdown();
                    if (!executor.awaitTermination(30, TimeUnit.SECONDS)) { logger.severe("Database still busy; check pending operations."); return; }
                }
                closeDatabase.run();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                logger.log(Level.SEVERE, "Database drain interrupted; database was not closed under a running writer", error);
            }
        }, "JiuJiuWarps-database-close");
        closer.setDaemon(true);
        closer.start();
    }
}
