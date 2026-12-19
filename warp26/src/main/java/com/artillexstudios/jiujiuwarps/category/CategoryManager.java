package com.artillexstudios.jiujiuwarps.category;

import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;

import java.util.LinkedHashMap;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;

public class CategoryManager {
    // Ignore retired IDs even when an existing server keeps the old warps.yml.
    private enum Type {
        building("建筑"), pvp("竞技"), event("活动"), fun("休闲");
        final String label;
        Type(String label) { this.label = label; }
    }

    private static volatile java.util.Map<String, Category> categories = java.util.Map.of();

    public static void reload() {
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            LinkedHashMap<String, Category> loaded = new LinkedHashMap<>();
            for (Type type : Type.values()) {
                String raw = type.name();
                Section section = CONFIG.getSection("categories." + raw);
                String name = section == null ? type.label : section.getString("name", type.label);
                if (name == null || name.isBlank()) name = type.label;
                int id = JiuJiuWarps.getDatabase().getCategoryId(raw);

                Category category = new Category(id, raw, name, section);
                loaded.put(raw, category);
            }

            categories = java.util.Collections.unmodifiableMap(loaded);
            for (Warp warp : WarpManager.getWarps()) {
                Category curr = warp.getCategory();
                if (curr == null) continue;
                Category nw = categories.get(curr.raw());
                warp.setCategory(nw);
            }
        });
    }

    public static java.util.Map<String, Category> getCategories() {
        return categories;
    }
}
