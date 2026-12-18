package one.oth3r.directionhud.common.files.playerdata;

import one.oth3r.directionhud.utils.DPlayer;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerData {

    public static class Queue {
        /**
         * anyone in the savePlayers list will have the playerData saved to file and removed from the list every second
         */
        private static final Set<DPlayer> SAVE = ConcurrentHashMap.newKeySet();

        private static final ConcurrentHashMap<DPlayer, Integer> EXPIRE = new ConcurrentHashMap<>();

        public static void addSavePlayer(DPlayer player) {
            SAVE.add(player);
        }

        public static void updateExpireTime(DPlayer player) {
            if (!PlayerFiles.active()) EXPIRE.put(player, 30);
        }

        /**
         * ticks both the SAVE and EXPIRE lists
         */
        public static void tick() {
            for (DPlayer player : SAVE) savePending(player);
            for (DPlayer player : EXPIRE.keySet()) expire(player);
        }

        public static void tick(DPlayer player) {
            savePending(player);
            if (!PlayerFiles.active()) expire(player);
        }

        private static void savePending(DPlayer player) {
            if (!SAVE.remove(player)) return;
            PData data = playerData.get(player);
            if (data != null) {
                CachedPData cached = playerCache.get(player);
                if (cached != null) {
                    data.inbox = cached.getInbox();
                    data.socialCooldown = cached.getSocialCooldown();
                }
                updateExpireTime(player);
                try { data.save(); }
                catch (RuntimeException error) { SAVE.add(player); throw error; }
            }
        }

        private static void expire(DPlayer player) {
            EXPIRE.computeIfPresent(player, (key, seconds) -> {
                if (seconds > 1) return seconds - 1;
                if (SAVE.contains(key)) return 30;
                removePlayerData(key);
                return null;
            });
        }

        /**
         * removes the player from the system
         */
        private static void clearPlayer(DPlayer player) {
            SAVE.remove(player);
            EXPIRE.remove(player);
        }
    }

    private static final DefaultPData defaults = new DefaultPData();

    /**
     * sets the DirectionHUD defaults
     * @param newDefaults the new default playerdata settings
     */
    public static void setDefaults(DefaultPData newDefaults, boolean save) {
        defaults.copyFileData(newDefaults);
        if (save) defaults.save();
    }

    /**
     * loads the `default-playerdata` file into the system <br>
     * this is only a separate method because we cant get the original defaults file using the get() as it provides a copy
     */
    public static void loadDefaults() {
        defaults.load();
    }
    
    public static DefaultPData getDefaults() {
        return new DefaultPData(defaults);
    }

    private static final Map<DPlayer, CachedPData> playerCache = new ConcurrentHashMap<>();

    /**
     * clears everything inside the playerCache map
     */
    public static void clearPlayerCache() {
        playerCache.clear();
    }

    public static void setPlayerCache(DPlayer player, CachedPData pCache) {
        playerCache.put(player,pCache);
    }

    public static void removePlayerCache(DPlayer player) {
        playerCache.remove(player);
    }

    /**
     * gets the pData for the player, creating a new one if they don't have
     * @return the pData
     */
    public static CachedPData getPCache(DPlayer player) {
        CachedPData cached = playerCache.get(player);
        if (cached != null) return cached;
        CachedPData created = new CachedPData(player.getPData());
        CachedPData existing = playerCache.putIfAbsent(player, created);
        return existing == null ? created : existing;
    }


    private static final Map<DPlayer, PData> playerData = new ConcurrentHashMap<>();

    /**
     * clears everything inside the playerData map
     */
    public static boolean loaded(DPlayer player) { return playerData.containsKey(player); }

    public static void flushSessions() {
        for (DPlayer player : playerData.keySet()) {
            try { removePlayer(player); }
            catch (RuntimeException e) { one.oth3r.directionhud.DirectionHUD.LOGGER.severe("存档写入失败：" + e); }
        }
    }

    public static void clearPlayerData() {
        Queue.SAVE.clear();
        Queue.EXPIRE.clear();
        playerData.clear();
    }

    /**
     * set a player's pData, making sure that the pData isnt null
     */
    public static void setPlayerData(DPlayer player, PData pData) {
        // make sure the pData isnt null, if it is and the player doesn't have a pData, make a new one for them
        playerData.put(player, Objects.requireNonNullElseGet(pData, () -> new PData(player)));
    }

    public static void discardSession(DPlayer player) {
        Queue.clearPlayer(player);
        removePlayerCache(player);
        playerData.remove(player);
    }

    public static void removePlayerData(DPlayer player) {
        playerData.remove(player);
    }

    /**
     * gets the pData for the player, loading from the file if not gotten recently
     * @return the pData
     */
    public static PData getPData(DPlayer player) {
        Queue.updateExpireTime(player);
        PData data = playerData.get(player);
        if (data != null) return data;
        if (PlayerFiles.active()) throw new IllegalStateException("No active player data session");
        PData created = new PData(player);
        created.load();
        PData existing = playerData.putIfAbsent(player, created);
        return existing == null ? created : existing;
    }

    /**
     * adds the player into the system (eg. when they first join)
     */
    public static void addPlayer(DPlayer player) {
        // get a new pData object
        PData pData = new PData(player);
        // load the pData object
        pData.load();
        // put the pData into the map
        playerData.put(player, pData);
    }

    /**
     * removes a player from the system
     */
    public static void removePlayer(DPlayer player) {
        PData data = playerData.remove(player);
        CachedPData cached = playerCache.get(player);
        if (data != null && cached != null) {
            data.inbox = cached.getInbox();
            data.socialCooldown = cached.getSocialCooldown();
        }
        Queue.clearPlayer(player);
        removePlayerCache(player);
        if (data != null) data.save();
    }
}
