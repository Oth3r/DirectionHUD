package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.io.File;
import com.artillexstudios.jiujiuwarps.utils.Tasks;

public class CategoryGui extends GuardedGuiFrame<Gui> {
    private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/categories.yml"),
            JiuJiuWarps.getInstance().getResource("guis/categories.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private final WarpUser user;

    public CategoryGui(Player player) {
        super(GUI.getInt("auto-update-ticks", -1), GUI, player);
        this.user = Users.get(player);

        gui = Gui.gui()
                .disableAllInteractions()
                .title(Component.empty())
                .rows(GUI.getInt("rows", 5))
                .create();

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
        gui.update();
        gui.open(player);
    }
}
