package com.artillexstudios.jiujiuwarps.commands.subcommands;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.converters.PlayerWarpsConverter;
import com.artillexstudios.jiujiuwarps.enums.Converters;
import org.bukkit.command.CommandSender;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public enum Converter {
    INSTANCE;

    public void execute(CommandSender sender, Converters converters) {
        com.artillexstudios.jiujiuwarps.converters.Converter cv = switch (converters) {
            case PLAYER_WARPS -> new PlayerWarpsConverter();
        };
        MESSAGEUTILS.sendLang(sender, "converting");
        JiuJiuWarps.getThreadedQueue().submit(cv::run);
    }
}
