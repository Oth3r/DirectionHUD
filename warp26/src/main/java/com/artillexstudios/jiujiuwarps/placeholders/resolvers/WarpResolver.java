package com.artillexstudios.jiujiuwarps.placeholders.resolvers;

import com.artillexstudios.axapi.placeholders.PlaceholderArgumentResolver;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;

import org.jetbrains.annotations.Nullable;

public class WarpResolver implements PlaceholderArgumentResolver<Warp> {

    @Nullable
    @Override
    public Warp resolve(String string) {
        return WarpManager.getWarp(string);
    }
}
