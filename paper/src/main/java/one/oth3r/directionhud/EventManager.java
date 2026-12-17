package one.oth3r.directionhud;

import one.oth3r.directionhud.common.Events;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.Utl;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class EventManager implements Listener {
    @EventHandler
    public static void playerJoin(PlayerJoinEvent event) {
        DPlayer player = new DPlayer(event.getPlayer());
        PlayerLoops.join(player);
    }

    @EventHandler
    public static void playerQuit(PlayerQuitEvent event) {
        DPlayer player = new DPlayer(event.getPlayer());
        boolean ready = PlayerLoops.ready(event.getPlayer());
        PlayerLoops.quit(event.getPlayer());
        if (ready) Events.playerLeave(player);
        else DirectionHUD.getData().getClientPlayers().remove(player);
    }

    @EventHandler
    public static void switchWorld(PlayerChangedWorldEvent event) {
        if (!PlayerLoops.ready(event.getPlayer())) return;
        DPlayer player = new DPlayer(event.getPlayer());
        Events.playerChangeWorld(player,Utl.dim.format(event.getFrom()),player.getDimension());
    }

    @EventHandler
    public static void playerDeath(PlayerDeathEvent event) {
        if (!PlayerLoops.ready(event.getEntity())) return;
        DPlayer player = new DPlayer(event.getEntity());
        Events.playerDeath(player,player.getLoc());
    }
}
