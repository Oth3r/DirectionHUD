package com.artillexstudios.jiujiuwarps.world;

import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import org.bukkit.World;


public class WorldManager {
    // World IDs are resolved during persistence. Never queue or retain live World keys.

    public static void onWorldLoad(World world) {
        for (Warp warp : WarpManager.getWarps()) {
            if (!world.getName().equals(warp.getWorldName())) continue;
            var updated=warp.getLocation();
            updated.setWorld(world);
            warp.setLocation(updated);
        }
    }

}
