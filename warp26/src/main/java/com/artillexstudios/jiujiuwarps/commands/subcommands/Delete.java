package com.artillexstudios.jiujiuwarps.commands.subcommands;

import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.bukkit.entity.Player;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public enum Delete {
    INSTANCE;

    public void execute(Player sender, Warp warp) {
        if (!warp.getOwner().equals(sender.getUniqueId())) {
            MESSAGEUTILS.sendLang(sender, "errors.not-your-warp");
            return;
        }
        warp.delete();
    }
}
