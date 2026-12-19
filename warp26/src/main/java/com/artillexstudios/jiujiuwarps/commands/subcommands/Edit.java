package com.artillexstudios.jiujiuwarps.commands.subcommands;

import com.artillexstudios.jiujiuwarps.guis.EditWarpGui;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.bukkit.entity.Player;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public enum Edit {
    INSTANCE;

    public void execute(Player sender, Warp warp) {
        if (!warp.getOwner().equals(sender.getUniqueId())) {
            MESSAGEUTILS.sendLang(sender, "errors.not-your-warp");
            return;
        }
        new EditWarpGui(sender, warp).open();
    }
}
