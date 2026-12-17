package one.oth3r.directionhud.utils;

import net.kyori.adventure.text.TextComponent;
import one.oth3r.directionhud.common.utils.DirectionHudData;
import one.oth3r.otterlib.chat.LoaderText;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;

public class PluginData extends DirectionHudData {
    private final BossBarManager bossBarManager = new BossBarManager();
    private final java.util.Set<DPlayer> clientPlayers = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Plugin plugin;

    public PluginData(boolean isMod, String primary, String secondary) {
        super(isMod, primary, secondary);
    }

    @Override
    public CTxT getCTxTFromObj(Object obj) {
        return switch (obj) {
            case CTxT txt -> txt.clone();
            case LoaderText<?> txt -> new CTxT(txt.b());
            case TextComponent ignored -> new CTxT((TextComponent) obj);
            // else, try to convert into a string
            case null, default -> new CTxT(String.valueOf(obj));
        };
    }

    public BossBarManager getBossBarManager() {
        return bossBarManager;
    }

    public java.util.Set<DPlayer> getClientPlayers() {
        return clientPlayers;
    }

    public void setClientPlayers(ArrayList<DPlayer> clientPlayers) {
        this.clientPlayers.clear();
        this.clientPlayers.addAll(clientPlayers);
    }

    public Plugin getPlugin() {
        return plugin;
    }

    public void setPlugin(Plugin plugin) {
        this.plugin = plugin;
    }
}
