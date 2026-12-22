package com.artillexstudios.jiujiuwarps.commands.subcommands;

import one.oth3r.directionhud.WarpMessages;
import org.bukkit.command.CommandSender;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.LANG;

public enum Help {
    INSTANCE;

    public void execute(CommandSender sender) {
        WarpMessages.help(sender, LANG.getStringList("help"));
    }
}
