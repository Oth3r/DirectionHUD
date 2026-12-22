package one.oth3r.directionhud.common.files;

import one.oth3r.directionhud.DirectionHUD;
import one.oth3r.directionhud.common.Events;
import one.oth3r.directionhud.common.files.dimension.Dimension;
import one.oth3r.directionhud.common.files.playerdata.PlayerData;

public class FileData {
    /**
     * directionHUD config file
     */
    private static final Config config = new Config();

    public static boolean simplifiedChinese() { return "zh_cn".equalsIgnoreCase(config.getLang()); }
    public static int maxY() { return config.getLocation().getMaxY(); }
    public static int maxXZ() { return config.getLocation().getMaxXZ(); }
    public static int hudInterval() { return config.getHud().getLoop(); }
    public static boolean hudDisplayEnabled() { return config.getHud().getDisplayEnabled(); }
    public static int particleInterval() { return config.getDestination().getLoop(); }
    public static boolean enabled(one.oth3r.directionhud.common.hud.module.Module module) {
        return Boolean.TRUE.equals(config.getHud().getEnabledModules().get(module));
    }

    public static boolean socialEnabled() { return config.getSocial().getEnabled(); }
    public static boolean speedEnabled() {
        return Boolean.TRUE.equals(config.getHud().getEnabledModules().get(
                one.oth3r.directionhud.common.hud.module.Module.SPEED));
    }

    public static Config getConfig() {
        return new Config(config);
    }

    public static void setConfig(Config newConfig) {
        config.copyFileData(newConfig);
    }

    /**
     * global destinations
     */
    private static final GlobalDest globalDestinations = new GlobalDest();

    public static GlobalDest getGlobal() {
        return new GlobalDest(globalDestinations);
    }

    public static void setGlobalDestinations(GlobalDest globalDestinations, boolean save) {
        FileData.globalDestinations.copyFileData(globalDestinations);
        if (save) globalDestinations.save();
    }

    /**
     * loads the global destinations to object, as {@link #getGlobal()} returns a copy of the object
     */
    public static void loadGlobalDestinations() {
        globalDestinations.load();
    }

    public static void loadFiles() {
        config.load();
        LangReader.loadLanguageFile();
        Events.registerDisplays();
        PlayerData.loadDefaults();
        Dimension.loadDimensionSettings();
        new ModuleText().load();
        // the server has to be started to edit per world data
        if (DirectionHUD.getData().isServerStarted() && config.getDestination().getGlobal().isEnabled()) loadGlobalDestinations();
    }

    /**
     * clears the per-server data
     */
    public static void clearServerData() {
        globalDestinations.copyFileData(new GlobalDest());
    }
}
