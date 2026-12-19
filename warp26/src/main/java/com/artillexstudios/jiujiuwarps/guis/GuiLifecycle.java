package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Replaces dependency callbacks via their public setters; never starts its global updater. */
public final class GuiLifecycle {
    private record Session(GuiFrame<?> frame, Runnable cancel) {}
    private static final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public static void bind(GuiFrame<?> frame, Player player) {
        frame.getGui().setOpenGuiAction(event -> {
            if (event.isCancelled()) return;
            remove(player.getUniqueId());
            Runnable cancel = frame.getUpdateTicks() > 0 ? Tasks.repeat(player, () -> {
                if (!player.isOnline() || player.getOpenInventory().getTopInventory() != frame.getGui().getInventory()) {
                    remove(player.getUniqueId());
                    return;
                }
                frame.update();
            }, frame.getUpdateTicks()) : () -> {};
            sessions.put(player.getUniqueId(), new Session(frame, cancel));
        });
        frame.getGui().setCloseGuiAction(event -> {
            Session session = sessions.get(player.getUniqueId());
            if (session != null && session.frame() == frame) {
                if (sessions.remove(player.getUniqueId(), session)) {
                    session.cancel().run();
                    GuiLoads.cancel(player.getUniqueId());
                    var user=com.artillexstudios.jiujiuwarps.user.Users.find(player);
                    if(user!=null) user.nextLoad();
                }
            }
        });
    }

    public static void remove(UUID uuid) {
        Session old = sessions.remove(uuid);
        if (old != null) old.cancel().run();
    }

    public static void stop() {
        sessions.values().forEach(session -> session.cancel().run());
        sessions.clear();
    }
}
