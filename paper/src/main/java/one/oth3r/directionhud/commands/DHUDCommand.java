package one.oth3r.directionhud.commands;

import one.oth3r.directionhud.common.DHud;
import one.oth3r.directionhud.common.utils.Helper;
import one.oth3r.directionhud.utils.DPlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;

public class DHUDCommand implements CommandExecutor, TabCompleter {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof org.bukkit.entity.Player plr)) {
            if (sender.hasPermission("directionhud.reload") && args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                DHud.reload(null);
            } else {
                sender.sendMessage("请在游戏内使用 /jjcoor。控制台可使用 jjcoor reload 重载配置。");
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload") && plr.hasPermission("directionhud.reload")) {
            DHud.reload(new DPlayer(plr));
            return true;
        }
        if (!one.oth3r.directionhud.PlayerLoops.ready(plr)) {
            plr.sendMessage("§e坐标数据未就绪，请稍后再试。");
            return true;
        }
        if (args.length == 0 && one.oth3r.directionhud.DirectionHUD.getPlugin(
                one.oth3r.directionhud.DirectionHUD.class).openBoard(plr)) return true;
        DPlayer player = new DPlayer(plr);
        DHud.CMDExecutor(player, Helper.Command.quoteHandler(args));
        return true;
    }
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        // if not player no tab complete
        if (!(sender instanceof org.bukkit.entity.Player plr)) {
            return new ArrayList<>();
        }
        DPlayer player = new DPlayer(plr);
        if (!org.bukkit.Bukkit.isOwnedByCurrentRegion(plr) || !one.oth3r.directionhud.PlayerLoops.ready(plr)) return List.of();
        // fix args
        args = Helper.Command.quoteHandler(args);
        return DHud.CMDSuggester(player,args.length,args);
    }
}
