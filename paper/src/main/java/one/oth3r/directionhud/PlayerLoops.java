package one.oth3r.directionhud;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import one.oth3r.directionhud.common.LoopManager;
import one.oth3r.directionhud.common.utils.Vec;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.Utl;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Paper and Folia both provide the entity scheduler. No global player scans. */
public final class PlayerLoops {
    public record Position(Vec vector, String dimension) {}
    private static final ConcurrentHashMap<UUID, PlayerLoops> sessions = new ConcurrentHashMap<>();
    private static ScheduledTask rainbow;
    private final DPlayer owner;
    private final LoopManager.PlayerClock clock = new LoopManager.PlayerClock();
    private volatile Position position;
    private volatile ScheduledTask task;

    private PlayerLoops(DPlayer owner) { this.owner = owner; }

    static void start(Plugin plugin) {
        rainbow = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin,
                ignored -> LoopManager.tickRainbow(), 1L, 1L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getScheduler().run(plugin, ignored -> {
                if (p.isOnline() && !sessions.containsKey(p.getUniqueId())) join(new DPlayer(p));
            }, null);
        }
    }

    static void join(DPlayer player) {
        Player p = player.getPlayer();
        UUID id = p.getUniqueId();
        PlayerLoops loop = new PlayerLoops(player);
        loop.capture();
        PlayerLoops old = sessions.put(id, loop);
        if (old != null) old.cancel();
        loop.task = p.getScheduler().runAtFixedRate(DirectionHUD.getData().getPlugin(), scheduled -> {
            if (sessions.get(id) != loop) {
                scheduled.cancel();
                return;
            }
            loop.capture();
            loop.clock.tick(player);
        }, () -> sessions.remove(id, loop), 1L, 1L);
        if (loop.task == null) sessions.remove(id, loop);
    }

    private void capture() {
        Location loc = owner.getPlayer().getLocation();
        Position last = position;
        if (last != null && last.vector.getX() == loc.getX() && last.vector.getY() == loc.getY()
                && last.vector.getZ() == loc.getZ()
                && last.dimension.equals(Utl.dim.format(loc.getWorld()))) return;
        position = new Position(new Vec(loc.getX(), loc.getY(), loc.getZ()), Utl.dim.format(loc.getWorld()));
    }

    public static Position snapshot(Player player) {
        PlayerLoops loop = sessions.get(player.getUniqueId());
        return loop == null || loop.owner.getPlayer() != player ? null : loop.position;
    }

    private void cancel() {
        ScheduledTask current = task;
        if (current != null) current.cancel();
    }

    static void quit(Player player) {
        UUID id = player.getUniqueId();
        PlayerLoops loop = sessions.get(id);
        if (loop != null && loop.owner.getPlayer() == player && sessions.remove(id, loop)) loop.cancel();
    }

    static void stop() {
        if (rainbow != null) rainbow.cancel();
        rainbow = null;
        sessions.values().forEach(PlayerLoops::cancel);
        sessions.clear();
    }
}
