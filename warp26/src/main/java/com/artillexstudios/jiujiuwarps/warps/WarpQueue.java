package com.artillexstudios.jiujiuwarps.warps;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;
public final class WarpQueue {
    private static final Map<Player,TeleportData> queue=new ConcurrentHashMap<>();
    private static final Map<UUID,Runnable> timers=new ConcurrentHashMap<>();
    private static final Set<UUID> inFlight=ConcurrentHashMap.newKeySet();
    public static void start() {}
    public static boolean begin(Player player) { return inFlight.add(player.getUniqueId()); }
    public static void finish(Player player) { inFlight.remove(player.getUniqueId()); }
    public static void addToQueue(Player player,Warp warp) {
        remove(player);
        queue.put(player,new TeleportData(warp,System.currentTimeMillis(),warp.getLocation().clone(),warp.getCurrency(),warp.getTeleportPrice()));
        Runnable cancel=Tasks.repeat(player,()->{
            TeleportData data=queue.get(player);
            if(data==null || !player.isOnline()) { remove(player); return; }
            long spent=(System.currentTimeMillis()-data.date())/1000;
            long delay=Math.max(0,CONFIG.getLong("teleport-delay-seconds"));
            if(spent<delay) { MESSAGEUTILS.sendLang(player,"teleport.in",Map.of("%seconds%",String.valueOf(delay-spent))); return; }
            remove(player);
            if(!warp.getLocation().equals(data.location()) || warp.getTeleportPrice()!=data.teleportPrice() || !Objects.equals(warp.getCurrency(),data.currency())) MESSAGEUTILS.sendLang(player,"errors.warp-changed");
            else warp.completeTeleportPlayer(player);
        },20);
        timers.put(player.getUniqueId(),cancel);
    }
    public static Map<Player,TeleportData> getQueue() { return queue; }
    public static void remove(Player player) { queue.remove(player); Runnable cancel=timers.remove(player.getUniqueId()); if(cancel!=null) cancel.run(); }
    public static void stop() { timers.values().forEach(Runnable::run); timers.clear(); queue.clear(); inFlight.clear(); }
}
