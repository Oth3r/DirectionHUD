package com.artillexstudios.jiujiuwarps.sorting;

import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;

public class WarpComparator implements Comparator<Warp> {
    private final Sort sort;
    private final org.bukkit.Location origin;
    private record Key(String name,int visits,float rating,int ratings,int favorites,double distance,long created) {}
    private final java.util.Map<Warp,Key> keys = new java.util.HashMap<>();
    private Key key(Warp w) { return keys.computeIfAbsent(w,warp -> new Key(warp.getName(),warp.getUniqueVisits(),sort.sorting() == com.artillexstudios.jiujiuwarps.enums.Sorting.RATING ? warp.getRating() : 0,warp.getRatingAmount(),warp.getFavorites(),sort.sorting() == com.artillexstudios.jiujiuwarps.enums.Sorting.DISTANCE ? distance(warp) : 0,warp.getCreated())); }

    public WarpComparator(Sort sort, Player player) {
        this.sort = sort;
        this.origin = player.getLocation().clone();
    }

    @Override
    public int compare(@NotNull Warp w1, @NotNull Warp w2) {
        Key a=key(w1),b=key(w2);
        return switch (sort.sorting()) {
            case ALPHABETICAL -> a.name().compareTo(b.name());
            case VISITS -> Integer.compare(a.visits(),b.visits());
            case RATING -> Float.compare(a.rating(),b.rating());
            case RATING_COUNT -> Integer.compare(a.ratings(),b.ratings());
            case FAVORITES -> Integer.compare(a.favorites(),b.favorites());
            case DISTANCE -> Double.compare(a.distance(),b.distance());
            case CREATION_DATE -> Long.compare(a.created(),b.created());
        } * (sort.reverse() ? -1 : 1);
    }

    private double distance(Warp warp) {
        if (!origin.getWorld().equals(warp.getLocation().getWorld())) return Double.MAX_VALUE;
        return origin.distanceSquared(warp.getLocation());
    }
}
