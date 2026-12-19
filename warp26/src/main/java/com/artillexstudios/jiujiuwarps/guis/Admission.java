package com.artillexstudios.jiujiuwarps.guis;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.axapi.utils.StringUtils;
import org.bukkit.entity.Player;
public final class Admission {
    public static void run(Player player,Runnable action) {
        if (!JiuJiuWarps.getThreadedQueue().withAdmission(action)) busy(player);
    }
    public static void busy(Player player) {
        one.oth3r.directionhud.WarpMessages.chat(player,StringUtils.format(JiuJiuWarps.CONFIG.getString("performance.busy-message","&c操作繁忙，请稍后再试。")));
    }
}
