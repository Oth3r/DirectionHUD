package com.artillexstudios.jiujiuwarps.utils;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/** All plugin-owned scheduling uses the public Paper/Folia API. */
public final class Tasks {
    private static final boolean FOLIA = detectFolia();
    private Tasks() {}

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

    public static void region(Location location, Runnable action) {
        if (FOLIA) Bukkit.getRegionScheduler().run(JiuJiuWarps.getInstance(), location, ignored -> action.run());
        else Bukkit.getScheduler().runTask(JiuJiuWarps.getInstance(), action);
    }

    public static void global(Runnable action) {
        if (FOLIA) Bukkit.getGlobalRegionScheduler().run(JiuJiuWarps.getInstance(), ignored -> action.run());
        else Bukkit.getScheduler().runTask(JiuJiuWarps.getInstance(), action);
    }

    public static Runnable repeat(Player player, Runnable action, long period) {
        return repeat(player,action,period,()->{});
    }

    public static Runnable repeat(Player player, Runnable action, long period,Runnable retired) {
        long ticks = Math.max(1, period);
        if (FOLIA) {
            ScheduledTask task = player.getScheduler().runAtFixedRate(JiuJiuWarps.getInstance(), ignored -> action.run(), retired, ticks, ticks);
            if(task==null)retired.run();
            return () -> { if (task != null) task.cancel(); };
        }
        var task = Bukkit.getScheduler().runTaskTimer(JiuJiuWarps.getInstance(), action, ticks, ticks);
        return task::cancel;
    }
}
