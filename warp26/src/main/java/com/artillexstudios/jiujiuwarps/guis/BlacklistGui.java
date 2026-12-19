package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.nms.wrapper.ServerPlayerWrapper;
import com.artillexstudios.axapi.placeholders.PlaceholderHandler;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axguiframework.PaginatedGuiFrame;
import com.artillexstudios.axguiframework.actions.GuiActions;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.axguiframework.libs.gui.guis.PaginatedGui;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.database.impl.Base;
import com.artillexstudios.jiujiuwarps.enums.AccessList;
import com.artillexstudios.jiujiuwarps.input.InputManager;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class BlacklistGui extends GuardedPagedFrame implements LazyPages.Holder {
    private final LazyPages<Base.AccessPlayer> lazyPages;
    @Override public LazyPages<Base.AccessPlayer> pages() { return lazyPages; }
    private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/blacklist.yml"),
            JiuJiuWarps.getInstance().getResource("guis/blacklist.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private final PaginatedGui gui;
    private final Warp warp;
    private final WarpUser user;
    private static final AccessList accessList = AccessList.BLACKLIST;

    public BlacklistGui(Player player, Warp warp) {
        super(GUI.getInt("auto-update-ticks", -1), GUI, player);
        this.user = Users.get(player);
        this.warp = warp;

        gui = Gui.paginated()
                .disableAllInteractions()
                .title(Component.empty())
                .rows(GUI.getInt("rows", 5))
                .pageSize(GUI.getInt("page-size", 27))
                .create();

        lazyPages = new LazyPages<>(this, GUI.getInt("page-size",27), this::renderPlayer);
        addReplacement(new Replacements("%page%", () -> String.valueOf(lazyPages.page())));
        addReplacement(new Replacements("%current_page%", () -> String.valueOf(lazyPages.page())));
        addReplacement(new Replacements("%max_page%", () -> String.valueOf(lazyPages.count())));
        addReplacement(new Replacements("%pages%", () -> String.valueOf(lazyPages.count())));
        addReplacement(new Replacements("%warp%", warp.getName()));
        addPlaceholderParameter(warp);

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
        createItem("add", event -> {
            GuiActions.run(player, this, event, section.getStringList("add.actions"));
            if (event.isRightClick() && event.isShiftClick()) {
                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    JiuJiuWarps.getDatabase().clearList(warp, accessList);
                    MESSAGEUTILS.sendLang(player, accessList.name().toLowerCase() + ".clear");
                    open();
                });
                return;
            }
            InputManager.getInput(player, "add-player", result -> {
                if (result.equalsIgnoreCase(player.getName())) {
                    MESSAGEUTILS.sendLang(player, "errors." + accessList.name().toLowerCase() + "-self");
                    open();
                    return;
                }
                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    UUID uuid = JiuJiuWarps.getDatabase().getUUIDFromName(result);
                    if (uuid == null) {
                        MESSAGEUTILS.sendLang(player, "errors.player-not-found");
                    } else {
                        JiuJiuWarps.getDatabase().addToList(warp, accessList, Bukkit.getOfflinePlayer(uuid));
                        MESSAGEUTILS.sendLang(player, accessList.name().toLowerCase() + ".add", Map.of("%player%", result));
                    }
                    Tasks.player(player, this::open);
                });
            });
        });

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

    public CompletableFuture<Void> load() {
        return Tasks.player(player, () -> {
            lazyPages.entries(warp.getAccessList(accessList), lazyPages.page());
            updateTitle();
        });
    }
    private AxGuiItem renderPlayer(Base.AccessPlayer accessPlayer) {
        ItemBuilder builder = ItemBuilder.create(section.getSection(accessList.getRoute()));
        String texture = HeadTextures.get(accessPlayer.uuid());
        if (builder.get().getType() == Material.PLAYER_HEAD && texture != null) builder.setTextureValue(texture);
        builder.setName(PlaceholderHandler.parse(GUI.getString(accessList.getRoute()+".name"),accessPlayer,player));
        List<String> lore = new ArrayList<>(GUI.getStringList(accessList.getRoute()+".lore"));
        lore.replaceAll(line -> PlaceholderHandler.parse(line,accessPlayer,player));
        builder.setLore(lore);
        return new AxGuiItem(builder.get(), event -> Admission.run(player, () -> JiuJiuWarps.getThreadedQueue().submit(() -> {
            JiuJiuWarps.getDatabase().removeFromList(warp,accessList,Bukkit.getOfflinePlayer(accessPlayer.uuid()));
            MESSAGEUTILS.sendLang(player,accessList.name().toLowerCase()+".remove",Map.of("%player%",accessPlayer.name()));
            Tasks.player(player,this::open);
        })));
    }
}
