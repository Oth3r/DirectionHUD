package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.axapi.utils.NumberUtils;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.actions.GuiActions;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.input.InputManager;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.List;
import java.util.Map;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class RateWarpGui extends GuardedGuiFrame<Gui> {
    private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/rate-warp.yml"),
            JiuJiuWarps.getInstance().getResource("guis/rate-warp.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private final Warp warp;
    private final WarpUser user;

    public RateWarpGui(Player player, Warp warp) {
        super(GUI.getInt("auto-update-ticks", -1), GUI, player);
        this.user = Users.get(player);
        this.warp = warp;
        this.gui = Gui.gui()
            .disableAllInteractions()
            .title(StringUtils.format(GUI.getString("title", ""), Map.of("%warp%", warp.getName())))
            .rows(GUI.getInt("rows", 5))
            .create();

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
        Section favorite = section.getSection("favorite");
        if (favorite != null) {
            List<String> slots = section.getStringList("favorite.slot");
            List<Integer> slotOverrides = getSlots(slots.isEmpty() ? List.of(section.getString("favorite.slot", "")) : slots);

            boolean isFavorite = user.getFavorites().contains(warp);
            createItem("favorite." + (isFavorite ? "favorite" : "not-favorite"), event -> {
                GuiActions.run(player, this, event, section.getStringList("favorite.actions"));
                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    if (isFavorite) {
                        JiuJiuWarps.getDatabase().removeFromFavorites(player, warp);
                        MESSAGEUTILS.sendLang(player, "favorite.remove", Map.of("%warp%", warp.getName()));
                    } else {
                        JiuJiuWarps.getDatabase().addToFavorites(player, warp);
                        MESSAGEUTILS.sendLang(player, "favorite.add", Map.of("%warp%", warp.getName()));
                    }
                    Tasks.player(player, this::open);
                });
            }, slotOverrides);
        }

        createItem("teleport", event -> {
            GuiActions.run(player, this, event, section.getStringList("teleport.actions"));
            warp.teleportPlayer(player);
        });

        createItem("rate", event -> {
            GuiActions.run(player, this, event, section.getStringList("rate.actions"));
            if (event.isRightClick()) {
                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    JiuJiuWarps.getDatabase().removeRating(player, warp);
                    MESSAGEUTILS.sendLang(player, "rate.remove");
                    Tasks.player(player, this::open);
                });
            }
            if (event.isLeftClick()) {
                InputManager.getInput(player, "rate", result -> {
                    if (!NumberUtils.isInt(result)) {
                        MESSAGEUTILS.sendLang(player, "errors.not-a-number");
                    } else {
                        int i = Math.clamp(Integer.parseInt(result), 1, 5);
                        JiuJiuWarps.getThreadedQueue().submit(() -> {
                            JiuJiuWarps.getDatabase().setRating(player, warp, i);
                            MESSAGEUTILS.sendLang(player, "rate.add", Map.of("%rating%", "" + i));
                        });
                    }
                    Tasks.player(player, this::open);
                });
            }
        });

        gui.update();
        gui.open(player);
    }
}
