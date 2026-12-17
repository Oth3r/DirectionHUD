package com.artillexstudios.jiujiuwarps.world;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.concurrent.ConcurrentHashMap;

public class WorldManager {
    private static final ConcurrentHashMap<World, Integer> worlds = new ConcurrentHashMap<>();

    public static void reload() {
        worlds.clear();

        JiuJiuWarps.getThreadedQueue().submit(() -> {
            for (World world : Bukkit.getWorlds()) {
                worlds.put(world, JiuJiuWarps.getDatabase().getWorldId(world));
            }
        });
    }

    public static ConcurrentHashMap<World, Integer> getWorlds() {
        return worlds;
    }

    public static void onWorldLoad(World world) {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            WorldManager.getWorlds().put(world, JiuJiuWarps.getDatabase().getWorldId(world));
        });

        for (Warp warp : WarpManager.getWarps()) {
            if (!world.getName().equals(warp.getWorldName())) continue;
            var updated=warp.getLocation();
            updated.setWorld(world);
            warp.setLocation(updated);
        }
    }

    public static void onWorldUnload(World world) {
        WorldManager.getWorlds().remove(world);
    }
}
