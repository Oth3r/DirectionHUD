package com.artillexstudios.jiujiuwarps.utils;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.LANG;

public class StarUtils {

    public static String getFormatted(float filled, int max) {
        StringBuilder stars = new StringBuilder();
        int starAm = Math.round(filled);
        for (int i = 0; i < starAm; i++) {
            stars.append(LANG.getString("placeholders.star.bright"));
            max--;
        }
        for (int i = 0; i < max; i++) {
            stars.append(LANG.getString("placeholders.star.dark"));
        }
        return stars.toString();
    }
}
