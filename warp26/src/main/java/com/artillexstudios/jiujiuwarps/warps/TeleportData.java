package com.artillexstudios.jiujiuwarps.warps;

import org.bukkit.Location;

public record TeleportData(Warp warp, long date, Location location, String currency, double teleportPrice) {
}
