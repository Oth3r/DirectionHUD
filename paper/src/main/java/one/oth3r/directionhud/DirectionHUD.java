package one.oth3r.directionhud;

import one.oth3r.directionhud.commands.DestinationCommand;
import one.oth3r.directionhud.commands.DHUDCommand;
import one.oth3r.directionhud.commands.HUDCommand;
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

public class DirectionHUD extends JavaPlugin implements PluginMessageListener {
    public static Logger LOGGER;


    private static final PluginData pluginData = new PluginData(false, "#3b82f6", "#ffee35");

    public static PluginData getData() {
        return pluginData;
    }

    @Override
    public void onEnable() {
        getData().setPlugin(this);
        getData().setDataDirectory(this.getDataFolder().getPath()+"/");
        getData().setConfigDirectory(this.getDataFolder().getPath()+"/");
        getData().setVersion(Objects.requireNonNull(Bukkit.getServer().getPluginManager().getPlugin("DirectionHUD")).getPluginMeta().getVersion());
        LOGGER = this.getLogger();

        Events.init(false);
        Events.serverStart();

        //COMMANDS
        Objects.requireNonNull(getCommand("destination")).setExecutor(new DestinationCommand());
        Objects.requireNonNull(getCommand("destination")).setTabCompleter(new DestinationCommand());
        Objects.requireNonNull(getCommand("hud")).setExecutor(new HUDCommand());
        Objects.requireNonNull(getCommand("hud")).setTabCompleter(new HUDCommand());
        Objects.requireNonNull(getCommand("directionhud")).setExecutor(new DHUDCommand());
        Objects.requireNonNull(getCommand("directionhud")).setTabCompleter(new DHUDCommand());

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
    public void onDisable() {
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
    public void onPluginMessageReceived(@NotNull String channel, org.bukkit.entity.@NotNull Player player, byte @NotNull [] message) {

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
