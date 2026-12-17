package com.artillexstudios.jiujiuwarps.listeners;

import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.warps.WarpQueue;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerListeners implements Listener {
    public PlayerListeners() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            com.artillexstudios.jiujiuwarps.utils.Tasks.player(player, () -> { Users.join(player); com.artillexstudios.jiujiuwarps.guis.HeadTextures.capture(player); });
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Users.join(event.getPlayer());
        com.artillexstudios.jiujiuwarps.guis.HeadTextures.capture(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Users.remove(event.getPlayer());
        com.artillexstudios.jiujiuwarps.guis.GuiLoads.cancel(event.getPlayer().getUniqueId());
        com.artillexstudios.jiujiuwarps.guis.GuiLifecycle.remove(event.getPlayer().getUniqueId());
        com.artillexstudios.jiujiuwarps.guis.HeadTextures.remove(event.getPlayer().getUniqueId());
        for (var warp : com.artillexstudios.jiujiuwarps.warps.WarpManager.getWarps()) warp.clearPlayer(event.getPlayer());
        WarpQueue.remove(event.getPlayer());
        WarpQueue.finish(event.getPlayer());
    }
}
