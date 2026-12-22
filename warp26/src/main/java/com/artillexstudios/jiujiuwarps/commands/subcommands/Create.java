package com.artillexstudios.jiujiuwarps.commands.subcommands;

import org.bukkit.entity.Player;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import one.oth3r.directionhud.DirectionHUD;

public enum Create {
    INSTANCE;
    public void execute(Player sender, String name) {
        if (!Tasks.owns(sender)) { Tasks.player(sender, () -> execute(sender, name)); return; }
        DirectionHUD.getPlugin(DirectionHUD.class).publish(sender);
    }
}
