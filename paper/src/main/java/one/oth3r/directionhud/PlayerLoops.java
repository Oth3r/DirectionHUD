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
import one.oth3r.directionhud.common.Events;
import one.oth3r.directionhud.common.files.playerdata.*;
import java.io.BufferedReader;
import java.io.StringReader;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Paper and Folia both provide the entity scheduler. No global player scans. */
public final class PlayerLoops {
    public record Position(Vec vector, String dimension) {}
    private static final ConcurrentHashMap<UUID, PlayerLoops> sessions = new ConcurrentHashMap<>();
    private static ScheduledTask rainbow;
    private static volatile boolean running;
    private final DPlayer owner;
    private final LoopManager.PlayerClock clock = new LoopManager.PlayerClock();
    private volatile Position position;
    private volatile boolean ready;
    private boolean failed;
    private java.nio.file.Path path;
    private CompletableFuture<String> loading;
    record Privacy(String key, boolean instant, boolean send) {}
    private volatile Privacy privacy;

    public static boolean ready(Player p) {
        PlayerLoops loop = sessions.get(p.getUniqueId());
        return loop != null && loop.owner.getPlayer() == p && loop.ready;
    }

    public static void reload(DPlayer player) {
        PlayerLoops loop = sessions.get(player.getPlayer().getUniqueId());
        if (loop == null || loop.owner.getPlayer() != player.getPlayer()) return;
        if (loop.ready) {
            loop.ready = false;
            Events.playerSoftLeave(player);
        }
        join(player);
    }

    private void begin() {
        path = new PData(owner).getFile().toPath().toAbsolutePath().normalize();
        try {
            loading = PlayerFiles.read(path);
        } catch (java.util.concurrent.RejectedExecutionException busy) {
            loading = CompletableFuture.failedFuture(busy);
        }
    }

    private void finish() {
        if (failed || loading == null || !loading.isDone()) return;
        try {
            String json = loading.getNow(null);
            PData data = new PData(owner);
            data.attach(path);
            if (json != null) data.updateFromReader(new BufferedReader(new StringReader(json)));
            else data.updateFileInstance();
            data.getInbox().removeIf(entry -> entry.get("type").startsWith("track_"));
            PlayerData.setPlayerData(owner, data);
            Events.playerJoin(owner);
            capture();
            privacy();
            ready = true;
            if (json == null) PlayerData.Queue.addSavePlayer(owner);
            owner.sendPDataPackets();
        } catch (Exception error) {
            failed = true;
            ready = false;
            PlayerData.discardSession(owner);
            cancel();
            DirectionHUD.getData().getBossBarManager().removePlayer(owner);
            DirectionHUD.LOGGER.severe("玩家数据暂不可用，已保留原文件：" + path + ": " + error);
        } finally {
            loading = null;
        }
    }

    public static void refresh(DPlayer owner) {
        PlayerLoops loop = sessions.get(owner.getPlayer().getUniqueId());
        if (loop != null && loop.owner.getPlayer() == owner.getPlayer() && loop.ready) loop.privacy();
    }

    private void privacy() {
        var features = owner.getPCache().getDEST().getDestSettings().getFeatures();
        boolean enabled = Boolean.TRUE.equals(features.getTrack());
        privacy = new Privacy(enabled ? owner.getUUID() + ":" + owner.getPCache().getDEST().revision() : null,
                enabled && "instant".equals(features.getTrackRequestMode()), Boolean.TRUE.equals(features.getSend()));
    }

    private static Privacy options(Player p) {
        PlayerLoops loop = sessions.get(p.getUniqueId());
        return loop == null || loop.owner.getPlayer() != p || !loop.ready ? null : loop.privacy;
    }

    public static String trackingKey(Player p) {
        Privacy options = options(p);
        return options == null ? null : options.key;
    }

    public static boolean allows(Player p, String feature) {
        Privacy options = options(p);
        if (options == null) return false;
        return switch (feature) {
            case "track" -> options.key != null;
            case "instant" -> options.instant;
            case "send" -> options.send;
            default -> false;
        };
    }
    private volatile ScheduledTask task;

    private PlayerLoops(DPlayer owner) { this.owner = owner; }

    static void start(Plugin plugin) {
        running = true;
        rainbow = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin,
                ignored -> LoopManager.tickRainbow(), 1L, 1L);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.getScheduler().run(plugin, ignored -> {
                if (p.isOnline() && !sessions.containsKey(p.getUniqueId())) join(new DPlayer(p));
            }, null);
        }
    }

    static synchronized void join(DPlayer player) {
        if (!running) return;
        Player p = player.getPlayer();
        UUID id = p.getUniqueId();
        PlayerLoops loop = new PlayerLoops(player);
        loop.begin();
        PlayerLoops old = sessions.put(id, loop);
        if (old != null) old.cancel();
        loop.schedule(1);
    }

    private void schedule(long delay) {
        Player p=owner.getPlayer();
        UUID id=p.getUniqueId();
        task=p.getScheduler().runAtFixedRate(DirectionHUD.getData().getPlugin(), ignored -> {
            synchronized(this){
                if(!running || sessions.get(id)!=this || failed){ignored.cancel();return;}
                if(!ready){finish();return;}
                boolean active=LoopManager.PlayerClock.active(owner);
                capture();
                if(active) clock.tick(owner);
                else clock.idle(owner);
                long next=active?1:20;
                if(delay!=next){ignored.cancel();schedule(next);}
            }
        },()->sessions.remove(id,this),delay,delay);
        if(task==null)sessions.remove(id,this);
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
        return loop == null || !loop.ready || loop.owner.getPlayer() != player ? null : loop.position;
    }

    private synchronized void cancel() {
        ScheduledTask current = task;
        if (current != null) current.cancel();
    }

    static void quit(Player player) {
        UUID id = player.getUniqueId();
        PlayerLoops loop = sessions.get(id);
        if (loop != null && loop.owner.getPlayer() == player && sessions.remove(id, loop)) loop.cancel();
    }

    static synchronized void stop() {
        running = false;
        if (rainbow != null) rainbow.cancel();
        rainbow = null;
        sessions.values().forEach(PlayerLoops::cancel);
        sessions.clear();
    }
}
