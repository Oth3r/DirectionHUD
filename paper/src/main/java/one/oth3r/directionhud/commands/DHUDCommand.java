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
import java.util.Arrays;

public class DHUDCommand implements CommandExecutor, TabCompleter {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
        if(sub.equals("help")){
            one.oth3r.directionhud.WarpMessages.legacy(sender,"§b/jjwarp §f全服地标   §b/jjwarp create §f发布   §b/jjwarp go <名称> §f传送");
            one.oth3r.directionhud.WarpMessages.legacy(sender,"§b/jjwarp info <名称> §f详情   §b/jjwarp edit §f管理我的地标");
            return true;
        }
        if (!(sender instanceof org.bukkit.entity.Player plr)) {
            if (sender.hasPermission("directionhud.reload") && args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                DHud.reload(null);
            } else {
                sender.sendMessage("请在游戏内使用 /jjwarp。控制台可使用 jjwarp reload 重载配置。");
            }
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload") && plr.hasPermission("directionhud.reload")) {
            DHud.reload(new DPlayer(plr));
            return true;
        }
        if (!one.oth3r.directionhud.PlayerLoops.ready(plr)) {
            one.oth3r.directionhud.WarpMessages.error(plr,"坐标数据未就绪，请稍后再试。");
            return true;
        }
        if(List.of("list","open","go","warp","info","edit","delete","settings").contains(sub)){
            one.oth3r.directionhud.DirectionHUD.getPlugin(one.oth3r.directionhud.DirectionHUD.class)
                    .warpCommand(plr,sub,String.join(" ",Arrays.copyOfRange(args,1,args.length)));
            return true;
        }
        if (sub.equals("create") || sub.equals("set")) {
            one.oth3r.directionhud.DirectionHUD.getPlugin(one.oth3r.directionhud.DirectionHUD.class).publish(plr);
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
        var choices = new ArrayList<>(DHud.CMDSuggester(player,args.length,args));
        if(args.length==1) for(String key:List.of("create","go","list","edit","info","help","delete"))
            if(key.startsWith(args[0])) choices.add(key);
        return choices;
    }
}
