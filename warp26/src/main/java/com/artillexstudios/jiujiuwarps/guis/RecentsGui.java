package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.nms.wrapper.ServerPlayerWrapper;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axguiframework.PaginatedGuiFrame;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;

public class RecentsGui extends GuardedPagedFrame implements LazyPages.Holder {
    private final LazyPages<Warp> lazyPages;
    @Override public LazyPages<Warp> pages() { return lazyPages; }
        private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/recents.yml"),
            JiuJiuWarps.getInstance().getResource("guis/recents.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private final WarpUser user;

    public RecentsGui(Player player) {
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

        setGui(gui, () -> parseText(GUI.getString("title", "")));
        GuiLifecycle.bind(this, player);
        user.addGui(this);
    }

    public static boolean reload() {
        return GUI.reload();
    }

    public void open() {
        if (!Tasks.owns(player)) { Tasks.player(player, this::open); return; }
        if (!player.isOnline()) return;
        load().thenRun(() -> {
            updateTitle();
            gui.open(player);
        });
    }

    public void update() {
        load().thenRun(() -> {
            gui.update();
        });
    }

    public CompletableFuture<Void> load() { return load(lazyPages.page()); }

    public CompletableFuture<Void> load(int requestedPage) {
        var result = new CompletableFuture<Void>();
        long generation = user.nextLoad();
        try { JiuJiuWarps.getThreadedQueue().submit(() -> {
            var entries = JiuJiuWarps.getDatabase().getRecentWarps(player);
            Tasks.player(player, () -> {
                if (!Users.isCurrent(player,user) || !user.isLatest(generation)) throw new java.util.concurrent.CancellationException();
                lazyPages.entries(entries, requestedPage);
                updateTitle();
            }).whenComplete((v,e) -> { if(e == null) result.complete(null); else result.completeExceptionally(e); });
        }).exceptionally(e -> { result.completeExceptionally(e); return null; }); }
        catch (RuntimeException e) { result.completeExceptionally(e); }
        return result;
    }

    private AxGuiItem renderWarp(Warp warp) {
        Material icon = warp.getIcon();
                ItemBuilder builder = ItemBuilder.create(new ItemStack(icon));
                builder.setName(parseText(GUI.getString("warp.name"), warp));

                String[] description = warp.getDescription().split("\n", CONFIG.getInt("warp-description.max-lines", 3));

                List<String> lore = new ArrayList<>();
                List<String> lore2 = new ArrayList<>(GUI.getStringList("warp.lore"));
                for (int i = 0; i < lore2.size(); i++) {
                    String line = lore2.get(i);
                    if (!line.contains("%description%")) {
                        lore.add(line);
                        continue;
                    }
                    for (int j = description.length - 1; j >= 0; j--) {
                        lore.add(i, line.replace("%description%", description[j]));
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
