package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.nms.wrapper.ServerPlayerWrapper;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.axapi.utils.AsyncUtils;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axguiframework.PaginatedGuiFrame;
import com.artillexstudios.axguiframework.actions.GuiActions;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.axguiframework.utils.CooldownManager;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.category.Category;
import com.artillexstudios.jiujiuwarps.guis.actions.BackAction;
import com.artillexstudios.jiujiuwarps.guis.actions.CategoryAction;
import com.artillexstudios.jiujiuwarps.input.InputManager;
import com.artillexstudios.jiujiuwarps.sorting.WarpComparator;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.LANG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class WarpsGui extends GuardedPagedFrame implements LazyPages.Holder {
    private final LazyPages<Warp> lazyPages;
    @Override public LazyPages<Warp> pages() { return lazyPages; }
    private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/warps.yml"),
            JiuJiuWarps.getInstance().getResource("guis/warps.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private Category category = null;
    private String search = null;
    private final WarpUser user;

    public WarpsGui(Player player, Category category, @Nullable String search) {
        this(player);
        this.category = category;
        this.search = search;
    }

    public WarpsGui(Player player) {
        super(GUI.getInt("auto-update-ticks", -1), GUI, player);
        this.user = Users.get(player);

        gui = Gui.paginated()
                .disableAllInteractions()
                .title(Component.empty())
                .rows(GUI.getInt("rows", 5))
                .pageSize(GUI.getInt("page-size", 27))
                .create();

        lazyPages = new LazyPages<>(this, GUI.getInt("page-size", 27), this::renderWarp);

        addReplacement(new Replacements("%page%", () -> String.valueOf(lazyPages.page())));
        addReplacement(new Replacements("%current_page%", () -> String.valueOf(lazyPages.page())));
        addReplacement(new Replacements("%max_page%", () -> String.valueOf(lazyPages.count())));
        addReplacement(new Replacements("%pages%", () -> String.valueOf(lazyPages.count())));
        addReplacement(new Replacements("%category_selected%", () -> Optional.ofNullable(category).map(Category::formatted).orElse(LANG.getString("placeholders.no-category"))));
        addReplacement(new Replacements("%search%", () -> Optional.ofNullable(search).orElse(LANG.getString("placeholders.no-search"))));

        setGui(gui, () -> parseText(GUI.getString("title", "")));
        GuiLifecycle.bind(this, player);
        user.addGui(this);
    }

    public static boolean reload() {
        long cd = CONFIG.getLong("gui-refresh-cooldown-milliseconds", 50);
        CooldownManager.setCooldownMillis(cd);

        GuiActions.register(new CategoryAction());
        GuiActions.register(new BackAction());
        LazyPages.registerAction();

        return GUI.reload();
    }

    public void open() {
        if (!Tasks.owns(player)) { Tasks.player(player, this::open); return; }
        if (!player.isOnline()) return;
        open(1);
    }

    public void open(int page) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> open(page)); return; }
        if (!player.isOnline()) return;
        createItem("search", event -> {
            GuiActions.run(player, this, event, section.getStringList("search.actions"));
            if (event.isShiftClick()) {
                search = null;
                MESSAGEUTILS.sendLang(player, "search.reset");
                open();
                return;
            }
            InputManager.getInput(player, "search", result -> {
                if (result.isBlank()) search = null;
                else search = result;
                if (search == null)
                    MESSAGEUTILS.sendLang(player, "search.reset");
                else
                    MESSAGEUTILS.sendLang(player, "search.show", Map.of("%search%", search));
                open();
            });
        });

        createItem("sorting", event -> {
            GuiActions.run(player, this, event, section.getStringList("sorting.actions"));
            if (event.isShiftClick()) {
                user.resetSorting();
            } else {
                if (event.isLeftClick()) user.changeSorting(1);
                if (event.isRightClick()) user.changeSorting(-1);
            }
            open(lazyPages.page());
        });

        createItem("category", event -> {
            GuiActions.run(player, this, event, section.getStringList("category.actions"));
            if (event.isShiftClick()) {
                user.resetCategory();
                category = null;
                open(lazyPages.page());
                return;
            }
            if (event.isLeftClick()) user.changeCategory(1);
            if (event.isRightClick()) user.changeCategory(-1);
            category = user.getCategory();
            open(lazyPages.page());
        });

        loadWarps(page).thenRun(() -> {
            gui.open(player, 1);
        });
    }

    public void update() {
        loadWarps().thenRun(() -> {
            gui.update();
        });
    }

    public CompletableFuture<Void> loadWarps() { return loadWarps(lazyPages.page()); }

    public CompletableFuture<Void> loadWarps(int requestedPage) {
        var comparator = new WarpComparator(user.getSorting(), player);
        var selectedCategory = category;
        String query = search == null ? null : search.toLowerCase(java.util.Locale.ROOT);
        var candidates = WarpManager.getWarps();
        var snapshot = List.copyOf(candidates);
        return GuiLoads.load(player, () -> snapshot.stream().filter(w -> selectedCategory == null || Objects.equals(w.getCategory(), selectedCategory))
                .filter(w -> query == null || w.getName().toLowerCase(java.util.Locale.ROOT).contains(query) || w.getOwnerName().toLowerCase(java.util.Locale.ROOT).contains(query))
                .sorted(comparator).toList(), entries -> {
            lazyPages.entries(entries, requestedPage);
            updateTitle();
        });
    }

    private AxGuiItem renderWarp(Warp warp) {
        Material icon = warp.getIcon();
                    ItemBuilder builder = ItemBuilder.create(new ItemStack(icon));
                    builder.setName(parseText(GUI.getString("warp.name"), warp));

                    String[] description = warp.getDescription().split("\n", CONFIG.getInt("warp-description.max-lines", 3));

                    List<String> lore = new ArrayList<>();
                    List<String> lore2 = new ArrayList<>(GUI.getStringList("warp.lore"));
                    for (int j = 0; j < lore2.size(); j++) {
                        String line = lore2.get(j);
                        if (!line.contains("%description%")) {
                            lore.add(line);
                            continue;
                        }
                        for (int k = description.length - 1; k >= 0; k--) {
                            lore.add(j, line.replace("%description%", description[k]));
                        }
                    }
                    builder.setLore(parseText(lore, warp));
                    if (icon == Material.PLAYER_HEAD) {
                        String texture = HeadTextures.get(warp.getOwner());
                    if (texture != null) builder.setTextureValue(texture);
                    }


        return new AxGuiItem(builder.get(), event -> { if (event.isLeftClick()) warp.teleportPlayer(player); else new RateWarpGui(player,warp).open(); });
    }
}
