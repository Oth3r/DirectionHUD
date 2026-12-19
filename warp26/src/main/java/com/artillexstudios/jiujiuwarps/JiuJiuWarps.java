package com.artillexstudios.jiujiuwarps;

import com.artillexstudios.axapi.AxPlugin;
import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.dependencies.DependencyManagerWrapper;
import com.artillexstudios.jiujiuwarps.utils.BoundedTaskQueue;
import com.artillexstudios.jiujiuwarps.guis.GuiLoads;
import com.artillexstudios.jiujiuwarps.guis.GuiLifecycle;
import com.artillexstudios.jiujiuwarps.guis.HeadTextures;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.axapi.libs.boostedyaml.dvs.versioning.BasicVersioning;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.metrics.AxMetrics;
import com.artillexstudios.axapi.utils.AsyncUtils;
import com.artillexstudios.axapi.utils.MessageUtils;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axapi.utils.featureflags.FeatureFlags;
import com.artillexstudios.axapi.utils.logging.LoggerNameFormat;
import com.artillexstudios.axguiframework.GuiManager;
import com.artillexstudios.axguiframework.GuiUpdater;
import com.artillexstudios.jiujiuwarps.category.CategoryManager;
import com.artillexstudios.jiujiuwarps.commands.CommandManager;
import com.artillexstudios.jiujiuwarps.database.Database;
import com.artillexstudios.jiujiuwarps.database.impl.H2;
import com.artillexstudios.jiujiuwarps.database.impl.MySQL;
import com.artillexstudios.jiujiuwarps.database.impl.PostgreSQL;
import com.artillexstudios.jiujiuwarps.guis.BlacklistGui;
import com.artillexstudios.jiujiuwarps.guis.CategoryGui;
import com.artillexstudios.jiujiuwarps.guis.EditWarpGui;
import com.artillexstudios.jiujiuwarps.guis.FavoritesGui;
import com.artillexstudios.jiujiuwarps.guis.MyWarpsGui;
import com.artillexstudios.jiujiuwarps.guis.RateWarpGui;
import com.artillexstudios.jiujiuwarps.guis.RecentsGui;
import com.artillexstudios.jiujiuwarps.guis.WarpsGui;
import com.artillexstudios.jiujiuwarps.guis.WhitelistGui;
import com.artillexstudios.jiujiuwarps.hooks.HookManager;
import com.artillexstudios.jiujiuwarps.input.InputListener;
import com.artillexstudios.jiujiuwarps.libraries.Libraries;
import com.artillexstudios.jiujiuwarps.listeners.MoveListener;
import com.artillexstudios.jiujiuwarps.listeners.PlayerListeners;
import com.artillexstudios.jiujiuwarps.listeners.WorldListeners;
import com.artillexstudios.jiujiuwarps.placeholders.WarpPlaceholders;
import com.artillexstudios.jiujiuwarps.sorting.SortingManager;
import com.artillexstudios.jiujiuwarps.utils.UpdateNotifier;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import com.artillexstudios.jiujiuwarps.warps.WarpQueue;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;

import java.io.File;

public class JiuJiuWarps extends AxPlugin {
    private static AxPlugin instance;
    private static BoundedTaskQueue threadedQueue;
    private static Database database;
    public static MessageUtils MESSAGEUTILS;
    public static Config CONFIG;
    public static Config HOOKS;
    public static Config LANG;
    public static Config CURRENCIES;
    public static Config INPUT;
    private static AxMetrics metrics;

    public static BoundedTaskQueue getThreadedQueue() {
        return threadedQueue;
    }

    public static Database getDatabase() {
        return database;
    }

    public static AxPlugin getInstance() {
        return instance;
    }

    @Override
    public void dependencies(DependencyManagerWrapper manager) {
        instance = this;
        Libraries.load(this, manager);
    }

    // todo future plans
    // - desc color codes
    // - teleport price tax
    public void enable() {

        instance = this;

        CONFIG = new Config(new File(getDataFolder(), "warps.yml"), getResource("warps.yml"), GeneralSettings.builder().setUseDefaults(false).build(), LoaderSettings.builder().setAutoUpdate(true).build(), DumperSettings.DEFAULT, UpdaterSettings.builder().setVersioning(new BasicVersioning("version")).build());
        HOOKS = new Config(new File(getDataFolder(), "hooks.yml"), getResource("hooks.yml"), GeneralSettings.builder().setUseDefaults(false).build(), LoaderSettings.builder().setAutoUpdate(true).build(), DumperSettings.DEFAULT, UpdaterSettings.builder().setVersioning(new BasicVersioning("version")).build());
        LANG = new Config(new File(getDataFolder(), "lang.yml"), getResource("lang.yml"), GeneralSettings.builder().setUseDefaults(false).build(), LoaderSettings.builder().setAutoUpdate(true).build(), DumperSettings.DEFAULT, UpdaterSettings.builder().setKeepAll(true).setVersioning(new BasicVersioning("version")).build());
        CURRENCIES = new Config(new File(getDataFolder(), "currencies.yml"), getResource("currencies.yml"), GeneralSettings.builder().setUseDefaults(false).build(), LoaderSettings.builder().setAutoUpdate(true).build(), DumperSettings.DEFAULT, UpdaterSettings.builder().setKeepAll(true).setVersioning(new BasicVersioning("version")).build());
        INPUT = new Config(new File(getDataFolder(), "input.yml"), getResource("input.yml"), GeneralSettings.builder().setUseDefaults(false).build(), LoaderSettings.builder().setAutoUpdate(true).build(), DumperSettings.DEFAULT, UpdaterSettings.builder().setKeepAll(true).setVersioning(new BasicVersioning("version")).build());

        threadedQueue = new BoundedTaskQueue("JiuJiuwarp-Datastore-thread", CONFIG.getInt("performance.database-queue-capacity", 8192), getLogger());

        GuiLoads.start(CONFIG.getInt("gui-loading-threads", 2), CONFIG.getInt("performance.gui-queue-capacity", 256));

        MESSAGEUTILS = new one.oth3r.directionhud.WarpMessages(LANG.getBackingDocument(), CONFIG.getBackingDocument());

        CategoryGui.reload();
        GuiManager.registerGuiType("categories", CategoryGui.class);
        WarpsGui.reload();
        GuiManager.registerGuiType("warps", WarpsGui.class);
        RateWarpGui.reload();
        EditWarpGui.reload();
        FavoritesGui.reload();
        GuiManager.registerGuiType("favorites", FavoritesGui.class);
        RecentsGui.reload();
        GuiManager.registerGuiType("recents", RecentsGui.class);
        MyWarpsGui.reload();
        GuiManager.registerGuiType("my-warps", MyWarpsGui.class);
        WhitelistGui.reload();
        BlacklistGui.reload();

        WarpPlaceholders.load();

        switch (CONFIG.getString("database.type").toLowerCase()) {
//            case "sqlite" -> database = new SQLite();
            case "mysql" -> database = new MySQL();
            case "postgresql" -> database = new PostgreSQL();
            default -> database = new H2();
        }

        database.setup();

        HookManager.setupHooks();

        CategoryManager.reload();
        SortingManager.reload();

        CommandManager.load();

        WarpManager.load();
        WarpQueue.start();

        getServer().getPluginManager().registerEvents(new WorldListeners(), this);
        getServer().getPluginManager().registerEvents(new PlayerListeners(), this);
        getServer().getPluginManager().registerEvents(new MoveListener(), this);
        getServer().getPluginManager().registerEvents(new InputListener(), this);




        Bukkit.getConsoleSender().sendMessage(StringUtils.formatToString("&#44f1d7[JiuJiuwarp] Loaded plugin! Using &f" + database.getType() + " &#44f1d7database to store data!"));

        // Upstream update notifications do not apply to this maintained fork.
    }

    public void disable() {
        if (metrics != null) metrics.cancel();
        CommandManager.stop();
        GuiLifecycle.stop();
        GuiLoads.stop();
        WarpQueue.stop();
        Users.clear();
        HeadTextures.clear();
        com.artillexstudios.jiujiuwarps.input.InputListener.inputPlayers.clear();
        GuiUpdater.stop();
        var queue = threadedQueue;
        var closingDatabase = database;
        if (queue != null) queue.closeAfterDrain(() -> {
            try {
                if (closingDatabase != null) closingDatabase.disable();
            } finally {
                if (threadedQueue == queue) {
                    one.oth3r.directionhud.WarpBridge.ready = false;
                    WarpManager.clear();
                }
            }
        });
    }

    public void updateFlags() {
        Config config = new Config(new File(getDataFolder(), "warps.yml"));
        FeatureFlags.PLACEHOLDER_API_HOOK.set(true);
        FeatureFlags.PLACEHOLDER_API_IDENTIFIER.set("jiujiuwarps");
        FeatureFlags.ASYNC_UTILS_POOL_SIZE.set(config.getInt("gui-loading-threads", 2));
        FeatureFlags.ENABLE_PACKET_LISTENERS.set(false);
        FeatureFlags.LOGGER_NAME_FORMAT.set(LoggerNameFormat.NAMEABLE);
    }
}
