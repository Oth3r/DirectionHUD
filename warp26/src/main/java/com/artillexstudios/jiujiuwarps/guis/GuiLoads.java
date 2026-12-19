package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class GuiLoads {
    private static final Map<UUID, Load<?>> pending = new ConcurrentHashMap<>();
    private static ThreadPoolExecutor pool;

    private static final class Load<T> extends FutureTask<T> {
        private final CompletableFuture<T> result = new CompletableFuture<>();
        Load(Supplier<T> supplier) { super(supplier::get); }
        @Override protected void done() {
            try { result.complete(get()); }
            catch (CancellationException error) { result.cancel(false); }
            catch (Exception error) { result.completeExceptionally(error.getCause() == null ? error : error.getCause()); }
        }
    }

    public static void start(int threads, int capacity) {
        int count = Math.clamp(threads, 1, 8);
        pool = new ThreadPoolExecutor(count, count, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(Math.clamp(capacity, 16, 4096)), job -> {
                    Thread thread = new Thread(job, "JiuJiuWarps-gui");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public static <T> CompletableFuture<Void> load(Player player, Supplier<T> snapshotWork, Consumer<T> render) {
        WarpUser user = Users.get(player);
        long generation = user.nextLoad();
        Load<T> load = new Load<>(snapshotWork);
        Load<?> old = pending.put(player.getUniqueId(), load);
        if (old != null) { old.cancel(false); pool.remove(old); }
        CompletableFuture<Void> rendered = load.result.thenCompose(value -> Tasks.player(player, () -> {
            if (!Users.isCurrent(player, user) || !user.isLatest(generation)) throw new CancellationException("Superseded GUI");
            render.accept(value);
        }));
        rendered.whenComplete((ignored, error) -> {
            pending.remove(player.getUniqueId(), load);
            Throwable cause = error;
            while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
            if (cause != null && !(cause instanceof CancellationException))
                JiuJiuWarps.getInstance().getLogger().log(java.util.logging.Level.SEVERE,"GUI load failed",cause);
        });
        try { pool.execute(load); }
        catch (RejectedExecutionException error) {
            load.cancel(false);
            one.oth3r.directionhud.WarpMessages.chat(player,com.artillexstudios.axapi.utils.StringUtils.format(
                    JiuJiuWarps.CONFIG.getString("performance.busy-message", "&c界面正在加载，请稍后再试。")));
        }
        return rendered;
    }

    public static void cancel(UUID uuid) {
        Load<?> load = pending.remove(uuid);
        if (load != null) { load.cancel(false); if (pool != null) pool.remove(load); }
    }

    public static void stop() {
        pending.keySet().forEach(GuiLoads::cancel);
        if (pool != null) pool.shutdownNow();
    }
}
