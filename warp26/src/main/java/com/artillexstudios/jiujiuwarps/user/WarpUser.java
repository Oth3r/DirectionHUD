package com.artillexstudios.jiujiuwarps.user;

import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.category.Category;
import com.artillexstudios.jiujiuwarps.category.CategoryManager;
import com.artillexstudios.jiujiuwarps.sorting.Sort;
import com.artillexstudios.jiujiuwarps.sorting.SortingManager;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.apache.commons.collections4.queue.CircularFifoQueue;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class WarpUser {
    private final Player player;
    private volatile int sortingIdx = 0;
    private volatile int categoryIdx = -1;
    private final CircularFifoQueue<GuiFrame<?>> lastGuis = new CircularFifoQueue<>(5);
    private final List<Warp> favorites = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile boolean active = true;
    private final java.util.concurrent.atomic.AtomicLong loadGeneration = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.Map<Integer,Integer> ratings=new java.util.concurrent.ConcurrentHashMap<>();
    public Integer rating(int id){return ratings.get(id);}
    public void rating(int id,int stars){
        if(stars==0)ratings.remove(id);
        else if(active){ratings.put(id,stars);if(!active)ratings.clear();}
    }
    public boolean isActive() { return active; }
    public long nextLoad() { return loadGeneration.incrementAndGet(); }
    public boolean isLatest(long generation) { return active && loadGeneration.get() == generation; }
    public void dispose() { active = false; ratings.clear(); nextLoad(); synchronized (lastGuis) { lastGuis.clear(); } favorites.clear(); }

    public WarpUser(Player player) {
        this.player = player;

        JiuJiuWarps.getThreadedQueue().submit(() -> {
            JiuJiuWarps.getDatabase().loadOrUpdate(player);
            if(active)((com.artillexstudios.jiujiuwarps.database.impl.Base)JiuJiuWarps.getDatabase()).loadRatings(this);
            var loaded = JiuJiuWarps.getDatabase().getFavoriteWarps(player);
            if (active) { favorites.addAll(loaded); if (!active) favorites.clear(); }
        });
    }

    public Player getPlayer() {
        return player;
    }

    public void resetSorting() {
        sortingIdx = 0;
    }

    public void changeSorting(int am) {
        sortingIdx += am;
    }

    public Sort getSorting() {
        int a = sortingIdx;
        var sorting = SortingManager.getEnabledSorting();
        if (sorting.isEmpty()) return new Sort("名称正序",com.artillexstudios.jiujiuwarps.enums.Sorting.ALPHABETICAL,false);
        return sorting.get(Math.floorMod(a,sorting.size()));
    }

    public void resetCategory() {
        categoryIdx = -1;
    }

    public void changeCategory(int am) {
        categoryIdx += am;
    }

    public Category getCategory() {
        int a = categoryIdx;
        var categories = new ArrayList<>(CategoryManager.getCategories().values());
        return categories.isEmpty() ? null : categories.get(Math.floorMod(a,categories.size()));
    }

    public CircularFifoQueue<GuiFrame<?>> getLastGuis() {
        return lastGuis;
    }

    public void addGui(GuiFrame<?> guiFrame) {
        if (active) { synchronized (lastGuis) { lastGuis.remove(guiFrame); lastGuis.add(guiFrame); } }
    }

    public List<Warp> getFavorites() {
        return favorites;
    }

    private volatile int cachedWarpLimit = 1;
    public int getWarpLimit() {
        if (!com.artillexstudios.jiujiuwarps.utils.Tasks.owns(player)) return cachedWarpLimit;
        return cachedWarpLimit = computeWarpLimit();
    }
    private int computeWarpLimit() {
        if (hasBypass(player)) return Integer.MAX_VALUE;
        int am = player.hasPermission("jiujiuwarps.warps.1") ? 1 : 0;
        for (PermissionAttachmentInfo pai : player.getEffectivePermissions()) {
            if (!pai.getValue()) continue;
            if (!pai.getPermission().startsWith("jiujiuwarps.warps.")) continue;

            int value;
            try { value = Integer.parseInt(pai.getPermission().substring(pai.getPermission().lastIndexOf('.') + 1)); } catch (NumberFormatException ignored) { continue; }
            if (value > am) am = value;
        }
        return am;
    }

    private static boolean hasBypass(OfflinePlayer offlinePlayer) {
        if (offlinePlayer.isOp()) return true;
        final Player player = offlinePlayer.getPlayer();
        if (player == null) return false;
        if (player.hasPermission("*")) return true;
        if (player.hasPermission("jiujiuwarps.warps.*")) return true;
        return false;
    }
}
