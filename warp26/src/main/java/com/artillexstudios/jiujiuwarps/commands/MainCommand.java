package com.artillexstudios.jiujiuwarps.commands;

import com.artillexstudios.jiujiuwarps.commands.annotations.AllWarps;
import com.artillexstudios.jiujiuwarps.commands.annotations.OwnWarps;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Create;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Delete;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Edit;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Help;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Info;
import com.artillexstudios.jiujiuwarps.commands.subcommands.Open;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import revxrsal.commands.annotation.DefaultFor;
import revxrsal.commands.annotation.Optional;
import revxrsal.commands.annotation.Subcommand;
import revxrsal.commands.bukkit.annotation.CommandPermission;
import revxrsal.commands.orphan.OrphanCommand;

public class MainCommand implements OrphanCommand {

    @DefaultFor({"~"})
    @CommandPermission("jiujiuwarps.open")
    public void open(@NotNull CommandSender sender, @Optional @CommandPermission("jiujiuwarps.use") Warp warp) {
        Open.INSTANCE.execute(sender, warp);
    }

    @Subcommand({"help"})
    @CommandPermission("jiujiuwarps.help")
    public void help(@NotNull CommandSender sender) {
        Help.INSTANCE.execute(sender);
    }

    @Subcommand({"open"})
    @CommandPermission("jiujiuwarps.open")
    public void open2(@NotNull CommandSender sender, @CommandPermission("jiujiuwarps.open.other") @Optional Player player) {
        Open.INSTANCE.execute(sender, player);
    }

    @Subcommand({"warp", "go"})
    @CommandPermission("jiujiuwarps.use")
    public void warp(@NotNull Player sender, @AllWarps Warp warp) {
        warp.teleportPlayer(sender);
    }

    @Subcommand({"create", "set"})
    @CommandPermission("jiujiuwarps.create")
    public void create(@NotNull Player sender, String warpName) {
        Create.INSTANCE.execute(sender, warpName);
    }

    @Subcommand({"delete"})
    @CommandPermission("jiujiuwarps.delete")
    public void delete(@NotNull Player sender, @OwnWarps Warp warp) {
        Delete.INSTANCE.execute(sender, warp);
    }

    @Subcommand({"edit", "settings"})
    @CommandPermission("jiujiuwarps.edit")
    public void edit(@NotNull Player sender, @OwnWarps Warp warp) {
        Edit.INSTANCE.execute(sender, warp);
    }

    @Subcommand({"info"})
    @CommandPermission("jiujiuwarps.info")
    public void info(@NotNull CommandSender sender, @AllWarps Warp warp) {
        Info.INSTANCE.execute(sender, warp);
    }
}
