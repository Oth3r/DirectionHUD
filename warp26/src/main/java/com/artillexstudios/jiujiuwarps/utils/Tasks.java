package com.artillexstudios.jiujiuwarps.utils;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** All plugin-owned scheduling uses the public Paper/Folia API. */
public final class Tasks {
    private static final boolean FOLIA = detectFolia();
    private Tasks() {}

    /** A scheduler-neutral, cancellable handle used by every plugin-owned loop. */
    public static final class Handle {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final AtomicReference<Runnable> cancelAction = new AtomicReference<>();

        public boolean cancelled() {
            return cancelled.get();
        }

        public void cancel() {
            if (!cancelled.compareAndSet(false, true)) return;
            Runnable action = cancelAction.get();
            if (action != null) action.run();
        }

        private void bind(Runnable action) {
            if (cancelled.get()) {
                action.run();
                return;
            }
            cancelAction.set(action);
            if (cancelled.get() && cancelAction.compareAndSet(action, null)) action.run();
        }
    }

    private static boolean detectFolia() {
        try { Class.forName("io.papermc.paper.threadedregions.RegionizedServer"); return true; }
        catch (ClassNotFoundException ignored) { return false; }
    }

    public static boolean owns(Player player) {
        return FOLIA ? Bukkit.isOwnedByCurrentRegion(player) : Bukkit.isPrimaryThread();
    }

    public static CompletableFuture<Void> player(Player player, Runnable action) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        if (!JiuJiuWarps.getInstance().isEnabled()) {
            future.completeExceptionally(new CancellationException("Plugin stopped"));
            return future;
        }
        Runnable execute = () -> {
            try {
                if (!JiuJiuWarps.getInstance().isEnabled()) throw new CancellationException("Plugin stopped");
                if (!player.isOnline()) throw new CancellationException("Player left");
                action.run();
                future.complete(null);
            } catch (Throwable error) { future.completeExceptionally(error); }
        };
        if (owns(player)) execute.run();
        else if (FOLIA) {
            var task = player.getScheduler().run(JiuJiuWarps.getInstance(), ignored -> execute.run(),
                    () -> future.completeExceptionally(new CancellationException("Player retired")));
            if (task == null) future.completeExceptionally(new CancellationException("Player retired"));
        } else Bukkit.getScheduler().runTask(JiuJiuWarps.getInstance(), execute);
        return future;
    }

    public static void playerDelayed(Player player, long delay, Runnable action) {
        long ticks = Math.max(1, delay);
        var plugin = JiuJiuWarps.getInstance();
        if (!plugin.isEnabled()) return;
        if (FOLIA) {
            var task = player.getScheduler().runDelayed(plugin, ignored -> {
                if (plugin.isEnabled() && player.isOnline()) action.run();
            }, null, ticks);
            if (task == null) return;
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (plugin.isEnabled() && player.isOnline()) action.run();
            }, ticks);
        }
    }

    public static void region(Location location, Runnable action) {
        if (FOLIA) Bukkit.getRegionScheduler().run(JiuJiuWarps.getInstance(), location, ignored -> action.run());
        else Bukkit.getScheduler().runTask(JiuJiuWarps.getInstance(), action);
    }

    public static void global(Runnable action) {
        if (FOLIA) Bukkit.getGlobalRegionScheduler().run(JiuJiuWarps.getInstance(), ignored -> action.run());
        else Bukkit.getScheduler().runTask(JiuJiuWarps.getInstance(), action);
    }

    public static void globalDelayed(Runnable action, long delay) {
        long ticks = Math.max(1, delay);
        var plugin = JiuJiuWarps.getInstance();
        if (FOLIA) Bukkit.getGlobalRegionScheduler().runDelayed(plugin, ignored -> action.run(), ticks);
        else Bukkit.getScheduler().runTaskLater(plugin, action, ticks);
    }

    public static Handle globalRepeating(org.bukkit.plugin.Plugin plugin, Runnable action, long initialDelay, long period) {
        long initial = Math.max(1, initialDelay);
        long repeat = Math.max(1, period);
        Handle handle = new Handle();
        if (FOLIA) {
            var task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, ignored -> {
                if (!handle.cancelled()) action.run();
            }, initial, repeat);
            handle.bind(task::cancel);
        } else {
            var task = Bukkit.getScheduler().runTaskTimer(plugin, action, initial, repeat);
            handle.bind(task::cancel);
        }
        return handle;
    }

    public static Handle asyncRepeating(org.bukkit.plugin.Plugin plugin, Runnable action,
                                        long initialDelay, long period, TimeUnit unit) {
        long initial = Math.max(1, initialDelay);
        long repeat = Math.max(1, period);
        Handle handle = new Handle();
        if (FOLIA) {
            var task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, ignored -> {
                if (!handle.cancelled()) action.run();
            }, initial, repeat, unit);
            handle.bind(task::cancel);
        } else {
            var task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, action,
                    toTicks(initial, unit), toTicks(repeat, unit));
            handle.bind(task::cancel);
        }
        return handle;
    }

    private static long toTicks(long amount, TimeUnit unit) {
        long millis = Math.max(50L, unit.toMillis(Math.max(1L, amount)));
        return Math.max(1L, (millis + 49L) / 50L);
    }

    public static Handle playerRepeating(Player player, Consumer<Handle> action, long period, Runnable retired) {
        long ticks = Math.max(1, period);
        Handle handle = new Handle();
        if (FOLIA) {
            var task = player.getScheduler().runAtFixedRate(JiuJiuWarps.getInstance(),
                    ignored -> action.accept(handle), retired, ticks, ticks);
            if (task == null) {
                handle.cancel();
                retired.run();
            } else handle.bind(task::cancel);
        } else {
            var task = Bukkit.getScheduler().runTaskTimer(JiuJiuWarps.getInstance(),
                    () -> action.accept(handle), ticks, ticks);
            handle.bind(task::cancel);
        }
        return handle;
    }

    public static Runnable repeat(Player player, Runnable action, long period) {
        return repeat(player,action,period,()->{});
    }

    public static Runnable repeat(Player player, Runnable action, long period,Runnable retired) {
        return playerRepeating(player, ignored -> action.run(), period, retired)::cancel;
    }
}
