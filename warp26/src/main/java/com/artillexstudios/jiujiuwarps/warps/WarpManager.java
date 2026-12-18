package com.artillexstudios.jiujiuwarps.warps;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class WarpManager {
    private static final List<Warp> warps = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void load() {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            one.oth3r.directionhud.WarpBridge.migrate();
            JiuJiuWarps.getDatabase().loadWarps();
            one.oth3r.directionhud.HeatStore.start();
            one.oth3r.directionhud.WarpBridge.ready = true;
        });
    }

    public static List<Warp> getWarps() {
        return warps;
    }

    public static List<Warp> getWarps(OfflinePlayer offlinePlayer) {
        return getWarps(offlinePlayer.getUniqueId());
    }

    public static List<Warp> getWarps(UUID uuid) {
        List<Warp> collected = new ArrayList<>();
        for (Warp warp : warps) {
            if (!warp.getOwner().equals(uuid)) continue;
            collected.add(warp);
        }
        return collected;
    }

    private static final java.util.Map<Integer,Warp> ids = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentMap<String,Warp> names =
            new java.util.concurrent.ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
    static void rename(Warp warp,String previous){
        if(ids.get(warp.getId())!=warp)return;
        names.remove(previous,warp);
        names.put(warp.getName(),warp);
    }
    private static void index(Warp w){ids.put(w.getId(),w);names.put(w.getName(),w);}
    public static Warp getWarp(int id) {
        return ids.get(id);
    }
    public static void addAll(List<Warp> loaded) { loaded.forEach(WarpManager::index); warps.addAll(loaded); one.oth3r.directionhud.WarpBridge.invalidate(); }
    public static void add(Warp warp) { index(warp); warps.add(warp); one.oth3r.directionhud.WarpBridge.invalidate(); }
    public static void remove(Warp warp) { ids.remove(warp.getId(),warp); names.remove(warp.getName(),warp); warps.remove(warp); one.oth3r.directionhud.WarpBridge.invalidate(); }
    public static void clear() { warps.clear(); ids.clear(); names.clear(); one.oth3r.directionhud.WarpBridge.invalidate(); }

    @Nullable
    public static Warp getWarp(String name) {
        return getWarp(name, false);
    }

    @Nullable
    public static Warp getWarp(String name, boolean caseSensitive) {
        Warp match=name==null?null:names.get(name);
        return match!=null && (!caseSensitive || match.getName().equals(name))?match:null;
    }
}
