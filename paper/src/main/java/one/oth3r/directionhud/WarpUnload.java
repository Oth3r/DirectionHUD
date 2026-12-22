package one.oth3r.directionhud;

import bukkit.com.rylinaux.plugman.api.GentleUnload;
import bukkit.com.rylinaux.plugman.api.PlugManAPI;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** Optional PlugManX 3.2.1 integration. Never loaded without the manager. */
final class WarpUnload implements GentleUnload, Listener, AutoCloseable {
    private static final Pattern DISABLE = Pattern.compile(
            "(?i)^\\s*/?(?:plugmanx?:)?(?:plugman|plm)\\s+disable\\s+(JiuJiuwarp|all)\\s*$");
    private final Plugin plugin;
    private final BooleanSupplier ready;
    private final Map<Plugin, GentleUnload> registrations;

    private WarpUnload(Plugin plugin, BooleanSupplier ready, Map<Plugin, GentleUnload> registrations) {
        this.plugin = plugin;
        this.ready = ready;
        this.registrations = registrations;
    }

    @SuppressWarnings("unchecked")
    static WarpUnload register(Plugin plugin, BooleanSupplier ready) throws ReflectiveOperationException {
        // 3.2.1 returns a copy from getGentleUnloads() and has no unregister API.
        // Verify access before registering. Never change anyone else's entry.
        var field = PlugManAPI.class.getDeclaredField("gentleUnloads");
        field.setAccessible(true);
        var entries = (Map<Plugin, GentleUnload>) field.get(null);
        if (entries == null) throw new IllegalStateException("PlugManX 注册表未初始化");
        var bridge = new WarpUnload(plugin, ready, entries);
        if (!PlugManAPI.pleaseAddMeToGentleUnload(plugin, bridge))
            throw new IllegalStateException("已有地标卸载钩子");
        return bridge;
    }

    static AutoCloseable install(Plugin plugin, BooleanSupplier ready) throws ReflectiveOperationException {
        var bridge = register(plugin, ready);
        try {
            plugin.getServer().getPluginManager().registerEvents(bridge, plugin);
        } catch (RuntimeException | LinkageError failure) {
            bridge.close();
            throw failure;
        }
        plugin.getLogger().info("已接入 PlugManX 卸载保护，交易或写入期间拒绝热加载。");
        return bridge;
    }

    @Override public boolean askingForGentleUnload() {
        if (!plugin.isEnabled()) return true;
        if (ready.getAsBoolean()) return true;
        plugin.getLogger().warning("地标交易或数据库写入尚未结束，请稍后再试。已拒绝本次热加载。");
        return false;
    }

    // PlugManX's separate disable path skips GentleUnload. Guard only an
    // authorised request for this plugin (or all), never another plugin.
    boolean blockDisable(CommandSender sender, String command) {
        var match = DISABLE.matcher(command);
        if (!match.matches() || !sender.hasPermission("plugman.disable")) return false;
        if ("all".equalsIgnoreCase(match.group(1)) && !sender.hasPermission("plugman.disable.all")) return false;
        if (askingForGentleUnload()) return false;
        sender.sendMessage("地标交易或写入进行中，本次停用已取消。请稍后重试。");
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void player(PlayerCommandPreprocessEvent event) {
        if (blockDisable(event.getPlayer(), event.getMessage())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void console(ServerCommandEvent event) {
        if (blockDisable(event.getSender(), event.getCommand())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void remote(RemoteServerCommandEvent event) {
        if (blockDisable(event.getSender(), event.getCommand())) event.setCancelled(true);
    }

    @Override public void close() {
        registrations.remove(plugin, this);
        HandlerList.unregisterAll(this);
    }
}
