package com.artillexstudios.jiujiuwarps.user;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class Users {
    private static final Map<UUID, WarpUser> players = new ConcurrentHashMap<>();
    public static Map<UUID, WarpUser> getPlayers() { return Map.copyOf(players); }
    public static WarpUser find(Player player) {
        WarpUser user = players.get(player.getUniqueId());
        return user != null && user.getPlayer() == player && user.isActive() ? user : null;
    }
    public static boolean isCurrent(Player player, WarpUser user) { return find(player) == user; }
    public static void remove(Player player) {
        players.computeIfPresent(player.getUniqueId(), (uuid, user) -> {
            if (user.getPlayer() != player) return user;
            user.dispose();
            return null;
        });
    }
    public static WarpUser get(Player player) {
        WarpUser user=find(player);
        if(user==null) throw new IllegalStateException("Player session is not active");
        return user;
    }
    public static WarpUser join(Player player) {
        return players.compute(player.getUniqueId(), (uuid, user) -> {
            if (user != null && user.getPlayer() == player && user.isActive()) return user;
            if (!player.isOnline()) throw new IllegalStateException("Cannot create an offline session");
            if (user != null) user.dispose();
            return new WarpUser(player);
        });
    }
    public static void clear() { players.values().forEach(WarpUser::dispose); players.clear(); }
}
