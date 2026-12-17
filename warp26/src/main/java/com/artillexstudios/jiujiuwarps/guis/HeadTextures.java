package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.nms.wrapper.ServerPlayerWrapper;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HeadTextures {
    private static final Map<UUID, String> textures = new ConcurrentHashMap<>();
    public static void capture(Player player) {
        var texture = ServerPlayerWrapper.wrap(player).textures().texture();
        if (texture != null) textures.put(player.getUniqueId(), texture);
    }
    public static String get(UUID uuid) { return textures.get(uuid); }
    public static void remove(UUID uuid) { textures.remove(uuid); }
    public static void clear() { textures.clear(); }
}
