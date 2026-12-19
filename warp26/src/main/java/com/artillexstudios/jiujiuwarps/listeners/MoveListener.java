package com.artillexstudios.jiujiuwarps.listeners;

import com.artillexstudios.jiujiuwarps.warps.WarpQueue;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class MoveListener implements Listener {

    @EventHandler(ignoreCancelled=true,priority=org.bukkit.event.EventPriority.MONITOR)
    public void onMove(PlayerMoveEvent event) {
        if(event.getTo()==null || !WarpQueue.moved(event.getPlayer(),event.getTo()))return;
        MESSAGEUTILS.sendLang(event.getPlayer(), "errors.moved");
    }
}
