package com.artillexstudios.jiujiuwarps.sorting;

import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.jiujiuwarps.enums.Sorting;

import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;

public class SortingManager {
    private static volatile List<Sort> enabledSorting = List.of();

    public static void reload() {
        List<Sort> result = new java.util.ArrayList<>();

        LinkedList<Sort> sorts = new LinkedList<>();
        Sort def = null;
        for (String raw : CONFIG.getSection("sorting").getRoutesAsStrings(false)) {
            Section section = CONFIG.getSection("sorting." + raw);

            Section forwards = section.getSection("forwards");
            if (forwards.getBoolean("enabled")) {
                Sort sort = new Sort(forwards.getString("name"), Sorting.valueOf(raw.toUpperCase(Locale.ENGLISH)), false);
                sorts.add(sort);
                if (forwards.getBoolean("default")) def = sort;
            }
            Section backwards = section.getSection("backwards");
            if (backwards.getBoolean("enabled")) {
                Sort sort = new Sort(backwards.getString("name"), Sorting.valueOf(raw.toUpperCase(Locale.ENGLISH)), true);
                sorts.add(sort);
                if (backwards.getBoolean("default")) def = sort;
            }
        }

        boolean go = false;
        for (Iterator<Sort> it = sorts.iterator(); it.hasNext(); ) {
            Sort sort = it.next();
            if (go) {
                result.add(sort);
                it.remove();
                continue;
            }
            if (sort != def) continue;
            go = true;
            result.add(sort);
            it.remove();

        }
        result.addAll(sorts);
        enabledSorting = List.copyOf(result);
    }

    public static List<Sort> getEnabledSorting() {
        return enabledSorting;
    }
}
