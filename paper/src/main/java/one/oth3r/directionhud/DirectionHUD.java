package one.oth3r.directionhud;

import one.oth3r.directionhud.commands.DHUDCommand;
import one.oth3r.directionhud.common.Assets;
import one.oth3r.directionhud.common.Events;
import one.oth3r.directionhud.common.LoopManager;
import one.oth3r.directionhud.utils.DPlayer;
import one.oth3r.directionhud.utils.PluginData;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.logging.Logger;

public class DirectionHUD extends com.artillexstudios.jiujiuwarps.JiuJiuWarps implements PluginMessageListener {
    public static Logger LOGGER;
    private volatile PlaceBoard board;

    public void publish(org.bukkit.entity.Player player){ if(board!=null) board.publish(player); }
    public void warpCommand(org.bukkit.entity.Player player,String action,String name){if(board!=null)board.command(player,action,name);}
    public boolean hasBoard(){return board!=null;}
    public void openSettings(org.bukkit.entity.Player player,String page){
        if(board!=null)board.settings(player,page);
    }

    public boolean openBoard(org.bukkit.entity.Player player) {
        if (board == null) return false;
        board.open(player);
        return true;
    }


    private static final PluginData pluginData = new PluginData(false, "#3b82f6", "#ffee35");

    void pruneBoard(long now){
        var current=board;
        if(current!=null)current.prune(now);
    }
    public static PluginData getData() {
        return pluginData;
    }

    @Override
    public void enable() {
        getData().setPlugin(this);
        var folder = getDataFolder().toPath();
        var previous = folder.resolveSibling("DirectionHUD");
        if (!java.nio.file.Files.exists(folder) && java.nio.file.Files.isDirectory(previous)) {
            getLogger().warning("使用已有的 DirectionHUD 数据目录：" + previous);
            folder = previous;
        }
        getData().setDataDirectory(folder + "/");
        getData().setConfigDirectory(folder + "/");
        getData().setVersion(getPluginMeta().getVersion());
        LOGGER = this.getLogger();

        Events.init(false);
        Events.serverStart();

        saveDefaultConfig();
        Landmarks.init(this);
        if (getServer().getPluginManager().isPluginEnabled("JiuJiuLib")) {
            try {
                board = new PlaceBoard(this);
                getLogger().info("玩家坐标分享已启用。");
            } catch (Exception | LinkageError e) {
                getLogger().log(java.util.logging.Level.SEVERE, "无法加载玩家坐标，已保留原文件。", e);
            }
        }
        super.enable();
        if (board != null) board.connect();
        DHUDCommand handler = new DHUDCommand();
        var root = Objects.requireNonNull(getCommand("jjwarp"));
        root.setExecutor(handler);
        root.setTabCompleter(handler);

        //LOOP & EVENTS
        getServer().getPluginManager().registerEvents(new EventManager(), this);
        one.oth3r.directionhud.common.files.playerdata.PlayerFiles.start();
        PlayerLoops.start(this);

        // register incoming and outgoing packets
        this.getServer().getMessenger().registerIncomingPluginChannel(this, PacketHelper.getChannel(Assets.packets.INITIALIZATION), this);
        this.getServer().getMessenger().registerOutgoingPluginChannel(this, PacketHelper.getChannel(Assets.packets.PLAYER_DATA));
        this.getServer().getMessenger().registerOutgoingPluginChannel(this, PacketHelper.getChannel(Assets.packets.HUD));
    }

    @Override
    public void disable() {
        if (board != null) { board.close(); board = null; }
        Landmarks.stop();
        WarpBridge.ready=false;
        super.disable();
        PlayerLoops.stop();
        getServer().getGlobalRegionScheduler().cancelTasks(this);
        getServer().getAsyncScheduler().cancelTasks(this);
        org.bukkit.event.HandlerList.unregisterAll(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        try {
            Events.serverEnd();
        } finally {
            one.oth3r.directionhud.common.files.playerdata.PlayerFiles.stop();
            getData().getClientPlayers().clear();
            getData().getBossBarManager().clear();
            getData().setPlugin(null);
        }
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, org.bukkit.entity.Player player, byte[] message) {

        if (channel.equals(PacketHelper.getChannel(Assets.packets.INITIALIZATION))) {
            // if the client has directionhud, add them to the list & send the data packets
            DPlayer dPlayer = new DPlayer(player);
            if (!getData().getClientPlayers().add(dPlayer)) return;
            if (PlayerLoops.ready(player)) dPlayer.runOwned(dPlayer::sendPDataPackets);
        }
    }

    // plugin.yml already requires 26.2. Keep the previous accessor for API consumers.
    public static float getMCVersion() {
        return parseVersion(Bukkit.getMinecraftVersion());
    }

    static float parseVersion(String version) {
        String[] parts = version.split("\\.");
        int start = parts[0].equals("1") ? 1 : 0;
        return Float.parseFloat(parts[start] + "." + (parts.length > start + 1 ? parts[start+1] : "0"));
    }
}
