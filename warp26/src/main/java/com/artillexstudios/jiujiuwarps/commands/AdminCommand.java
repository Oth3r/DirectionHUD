package com.artillexstudios.jiujiuwarps.commands;

import one.oth3r.directionhud.WarpMessages;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.commands.annotations.AllWarps;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Converter;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Reload;
import com.artillexstudios.jiujiuwarps.enums.AccessList;
import com.artillexstudios.jiujiuwarps.enums.Converters;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import revxrsal.commands.annotation.DefaultFor;
import revxrsal.commands.annotation.Subcommand;
import revxrsal.commands.bukkit.annotation.CommandPermission;
import revxrsal.commands.orphan.OrphanCommand;

import java.util.Map;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.LANG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class AdminCommand implements OrphanCommand {

    @DefaultFor({"~", "~ help"})
    @CommandPermission("jiujiuwarps.admin.help")
    public void help(@NotNull CommandSender sender) {
        WarpMessages.help(sender, LANG.getStringList("admin-help"));
    }

    @Subcommand("reload")
    @CommandPermission("jiujiuwarps.admin.reload")
    public void reload(@NotNull CommandSender sender) {
        Reload.INSTANCE.execute(sender);
    }

    @Subcommand("delete")
    @CommandPermission("jiujiuwarps.admin.delete")
    public void delete(@NotNull CommandSender sender, @AllWarps Warp warp) {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            JiuJiuWarps.getDatabase().deleteWarp(warp);
            MESSAGEUTILS.sendLang(sender, "admin.deleted", Map.of("%warp%", warp.getName()));
        });
    }

    @Subcommand("deleteid")
    @CommandPermission("jiujiuwarps.admin.delete")
    public void deleteId(@NotNull CommandSender sender, int id) {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            Warp warp = null;
            for (Warp w : WarpManager.getWarps()) {
                if (id != w.getId()) continue;
                warp = w;
                break;
            }
            if (warp == null) {
                MESSAGEUTILS.sendLang(sender, "errors.not-found", Map.of("%warp%", String.valueOf(id)));
                return;
            }
            JiuJiuWarps.getDatabase().deleteWarp(warp);
            MESSAGEUTILS.sendLang(sender, "admin.deleted", Map.of("%warp%", warp.getName()));
        });
    }

    @Subcommand("setowner")
    @CommandPermission("jiujiuwarps.admin.setowner")
    public void setOwner(@NotNull CommandSender sender, @AllWarps Warp warp, OfflinePlayer player) {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            warp.setOwner(player.getUniqueId());
            JiuJiuWarps.getDatabase().updateWarp(warp);
            JiuJiuWarps.getDatabase().removeFromList(warp, AccessList.WHITELIST, player);
            JiuJiuWarps.getDatabase().removeFromList(warp, AccessList.BLACKLIST, player);

            MESSAGEUTILS.sendLang(sender, "admin.setowner", Map.of("%warp%", warp.getName(), "%player%", player.getName() == null ? "---" : player.getName()));
        });
    }

    @Subcommand("converter")
    @CommandPermission("jiujiuwarps.admin.converter")
    public void converter(CommandSender sender, Converters converters) {
        Converter.INSTANCE.execute(sender, converters);
    }
}
