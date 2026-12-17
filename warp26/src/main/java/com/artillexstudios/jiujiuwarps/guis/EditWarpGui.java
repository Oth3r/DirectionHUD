package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axapi.items.WrappedItemStack;
import com.artillexstudios.axapi.items.components.DataComponents;
import com.artillexstudios.axapi.libs.boostedyaml.settings.dumper.DumperSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.general.GeneralSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.loader.LoaderSettings;
import com.artillexstudios.axapi.libs.boostedyaml.settings.updater.UpdaterSettings;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axapi.utils.NumberUtils;
import com.artillexstudios.axapi.utils.StringUtils;
import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.actions.GuiActions;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import com.artillexstudios.axguiframework.libs.gui.guis.Gui;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.axintegrations.types.CurrencyIntegration;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.category.Category;
import com.artillexstudios.jiujiuwarps.category.CategoryManager;
import com.artillexstudios.jiujiuwarps.enums.Access;
import com.artillexstudios.jiujiuwarps.enums.AccessList;
import com.artillexstudios.jiujiuwarps.input.InputManager;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.utils.WarpNameUtils;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class EditWarpGui extends GuardedGuiFrame<Gui> {
    private static final Config GUI = new Config(new File(JiuJiuWarps.getInstance().getDataFolder(), "guis/edit-warp.yml"),
            JiuJiuWarps.getInstance().getResource("guis/edit-warp.yml"),
            GeneralSettings.builder().setUseDefaults(false).build(),
            LoaderSettings.builder().build(),
            DumperSettings.DEFAULT,
            UpdaterSettings.builder().build()
    );

    private final Gui gui;
    private final Warp warp;
    private final WarpUser user;

    public EditWarpGui(Player player, Warp warp) {
        super(GUI.getInt("auto-update-ticks", -1), GUI, player);
        this.user = Users.get(player);
        this.warp = warp;

        gui = Gui.gui()
                .disableAllInteractions()
                .title(Component.empty())
                .rows(GUI.getInt("rows", 5))
                .create();

        addReplacement(new Replacements("%warp%", warp.getName()));
        addPlaceholderParameter(warp);

        setGui(gui, () -> parseText(GUI.getString("title", "")));
        GuiLifecycle.bind(this, player);
        user.addGui(this);

        gui.setPlayerInventoryAction(event -> Admission.run(player, () -> {
            if (event.getCurrentItem() == null) return;
            warp.setIcon(event.getCurrentItem().getType());
            JiuJiuWarps.getThreadedQueue().submit(() -> {
                JiuJiuWarps.getDatabase().updateWarp(warp);
                MESSAGEUTILS.sendLang(player, "editor.update-icon");
            });
            open();
        }));
    }

    public static boolean reload() {
        return GUI.reload();
    }

    public void open() {
        if (!Tasks.owns(player)) { Tasks.player(player, this::open); return; }
        if (!player.isOnline()) return;
        AxGuiItem guiItem = createItem("name-icon", event -> {
            GuiActions.run(player, this, event, section.getStringList("name-icon.actions"));
            if (event.isShiftClick() && event.isRightClick()) {
                warp.setIcon(null);
                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    JiuJiuWarps.getDatabase().updateWarp(warp);
                    MESSAGEUTILS.sendLang(player, "editor.remove-icon");
                });
                open();
                return;
            }
            InputManager.getInput(player, "rename", result -> {
                if (result.isBlank()) {
                    MESSAGEUTILS.sendLang(player, "errors.invalid-name");
                    open();
                    return;
                }

                switch (WarpNameUtils.isAllowed(result)) {
                    case DISALLOWED -> {
                        MESSAGEUTILS.sendLang(player, "errors.disallowed-name-blacklisted");
                        return;
                    }
                    case CONTAINS_SPACES -> {
                        MESSAGEUTILS.sendLang(player, "errors.disallowed-name-space");
                        return;
                    }
                    case INVALID_LENGTH -> {
                        MESSAGEUTILS.sendLang(player, "errors.disallowed-name-length");
                        return;
                    }
                }

                JiuJiuWarps.getThreadedQueue().submit(() -> {
                    if (!warp.setName(result.replace(" ", "_"))) {
                        MESSAGEUTILS.sendLang(player, "errors.name-exists");
                    } else {
                            JiuJiuWarps.getDatabase().updateWarp(warp);
                            MESSAGEUTILS.sendLang(player, "editor.update-name");
                    }
                    Tasks.player(player, this::open);
                });
            });
        });

        ItemStack mt = guiItem.getItemStack();
        if (warp.getIcon() != null) mt.setType(warp.getIcon());
        guiItem.setItemStack(mt);

        createItem("location", event -> {
            GuiActions.run(player, this, event, section.getStringList("location.actions"));
            warp.setLocation(player.getLocation());
            JiuJiuWarps.getThreadedQueue().submit(() -> {
                JiuJiuWarps.getDatabase().updateWarp(warp);
                MESSAGEUTILS.sendLang(player, "editor.update-location");
            });
            open();
        });

        createItem("transfer", event -> {
            GuiActions.run(player, this, event, section.getStringList("transfer.actions"));
            InputManager.getInput(player, "transfer", result -> {
                player.closeInventory();
                if (result.equalsIgnoreCase(player.getName())) {
                    MESSAGEUTILS.sendLang(player, "errors.transfer-self");
                    return;
                }

                Player transferTo = Bukkit.getPlayer(result);
                if (transferTo == null) {
                    MESSAGEUTILS.sendLang(player, "errors.player-not-online", Map.of(
                            "%player%", result,
                            "%warp%", warp.getName()
                    ));
                    return;
                }
                java.util.UUID previousOwner=warp.getOwner();
                Tasks.player(transferTo, () -> {
                    WarpUser transferUser=Users.get(transferTo);
                    long limit=transferUser.getWarpLimit();
                    long count=WarpManager.getWarps(transferTo).size();
                    Tasks.player(player, () -> Admission.run(player, () -> {
                        if (!warp.getOwner().equals(previousOwner) || !transferTo.isOnline() || count>=limit) {
                            MESSAGEUTILS.sendLang(player,"errors.transfer-failed",Map.of("%player%",result,"%warp%",warp.getName())); return;
                        }
                        JiuJiuWarps.getThreadedQueue().submit(() -> {
                            warp.setOwner(transferTo.getUniqueId());
                            warp.setOwnerName(result);
                            JiuJiuWarps.getDatabase().updateWarp(warp);
                            JiuJiuWarps.getDatabase().removeFromList(warp,AccessList.WHITELIST,transferTo);
                            JiuJiuWarps.getDatabase().removeFromList(warp,AccessList.BLACKLIST,transferTo);
                            Tasks.player(transferTo, () -> MESSAGEUTILS.sendLang(transferTo,"editor.new-owner",Map.of("%player%",player.getName(),"%warp%",warp.getName())));
                            Tasks.player(player, () -> MESSAGEUTILS.sendLang(player,"editor.transferred",Map.of("%player%",result,"%warp%",warp.getName())));
                        });
                    }));
                });
            });
        });

        createItem("category", event -> {
            GuiActions.run(player, this, event, section.getStringList("category.actions"));
            Category category = warp.getCategory();
            ArrayList<Category> categories = new ArrayList<>(CategoryManager.getCategories().values());
            int idx = category == null ? -1 : categories.indexOf(category);
            if (event.isLeftClick()) {
                idx++;
                if (idx >= categories.size()) idx = 0;
            } else if (event.isRightClick()) {
                if (idx == -1) idx = 0;
                if (event.isShiftClick()) {
                    idx = -1;
                } else {
                    idx--;
                    if (idx < 0) idx = categories.size() - 1;
                }
            }
            warp.setCategory(idx == -1 ? null : categories.get(idx));
            JiuJiuWarps.getThreadedQueue().submit(() -> JiuJiuWarps.getDatabase().updateWarp(warp));
            open();
        });

        createItem("price", event -> {
            GuiActions.run(player, this, event, section.getStringList("price.actions"));
            if (warp.getEarnedMoney() > 0) warp.withdrawMoney();
            CurrencyIntegration currency = warp.getCurrencyIntegration();
            List<CurrencyIntegration> currencies = CurrencyIntegration.list();
            int idx = currency == null ? -1 : currencies.indexOf(currency);
            if (event.isLeftClick()) {
                if (event.isShiftClick()) {
                    InputManager.getInput(player, "price", result -> {
                        if (!NumberUtils.isInt(result)) {
                            MESSAGEUTILS.sendLang(player, "errors.not-a-number");
                        } else {
                            int price = Integer.parseInt(result);
                            if (price < 1) {
                                MESSAGEUTILS.sendLang(player, "errors.must-be-positive");
                                open();
                                return;
                            }
                            warp.setTeleportPrice(price);
                            JiuJiuWarps.getThreadedQueue().submit(() -> JiuJiuWarps.getDatabase().updateWarp(warp));
                        }
                        open();
                    });
                    return;
                }
                idx++;
                if (idx >= currencies.size()) idx = 0;
            } else if (event.isRightClick()) {
                if (idx == -1) idx = 0;
                if (event.isShiftClick()) {
                    idx = -1;
                    warp.setTeleportPrice(0);
                } else {
                    idx--;
                    if (idx < 0) idx = currencies.size() - 1;
                }
            }
            warp.setCurrency(idx == -1 ? null : currencies.get(idx));
            JiuJiuWarps.getThreadedQueue().submit(() -> JiuJiuWarps.getDatabase().updateWarp(warp));
            open();
        });

        createItem("delete", event -> {
            if (event.isShiftClick() && event.isRightClick()) {
                GuiActions.run(player, this, event, section.getStringList("delete.actions"));
                warp.delete();
                Tasks.player(player, player::closeInventory);
            }
        });

        createItem("bank", event -> {
            GuiActions.run(player, this, event, section.getStringList("bank.actions"));
            warp.withdrawMoney();
            open();
        });

        ItemBuilder builder = ItemBuilder.create(section.getSection("description"));
        WrappedItemStack wrap = WrappedItemStack.wrap(builder.get());
        List<String> lore = new ArrayList<>();
        String[] description = warp.getDescription().split("\n", CONFIG.getInt("warp-description.max-lines", 3));
        for (Component line : wrap.get(DataComponents.LORE).lines()) {
            String serialized = StringUtils.MINI_MESSAGE.serialize(line);
            if (serialized.contains("%description%")) {
                for (String s : description) {
                    lore.add(serialized.replace("%description%", s));
                }
                continue;
            }
            lore.add(serialized);
        }
        builder.setLore(lore);

        createItem("description", builder.get(), event -> {
            GuiActions.run(player, this, event, section.getStringList("description.actions"));
            var realDesc = warp.getRealDescription();
            List<String> desc = realDesc == null ? new ArrayList<>() : new ArrayList<>(Arrays.stream(realDesc.split("\n")).toList());
            if (event.isLeftClick()) {
                if (CONFIG.getInt("warp-description.max-lines") <= desc.size()) {
                    MESSAGEUTILS.sendLang(player, "errors.max-lines");
                    open();
                    return;
                }
                InputManager.getInput(player, "add-line", result -> {
                    int maxLineLength = CONFIG.getInt("warp-description.max-line-length");
                    if (result.length() > CONFIG.getInt("warp-description.max-line-length")) {
                        MESSAGEUTILS.sendLang(player, "errors.max-length", Map.of("%length%", String.valueOf(maxLineLength)));
                        Tasks.player(player, this::open);
                        return;
                    }
                    desc.add(result);
                    warp.setDescription(desc);
                    JiuJiuWarps.getThreadedQueue().submit(() -> {
                        JiuJiuWarps.getDatabase().updateWarp(warp);
                        Tasks.player(player, this::open);
                    });
                });
                return;
            } else if (event.isRightClick()) {
                if (desc.isEmpty()) return;
                if (event.isShiftClick()) {
                    desc.clear();
                    warp.setDescription(desc);
                    JiuJiuWarps.getThreadedQueue().submit(() -> JiuJiuWarps.getDatabase().updateWarp(warp));
                    open();
                    return;
                }
                desc.removeLast();
                warp.setDescription(desc);
                JiuJiuWarps.getThreadedQueue().submit(() -> JiuJiuWarps.getDatabase().updateWarp(warp));
                open();
            }
        }, new Replacements(), List.of());

        createItem("whitelist", event -> {
            GuiActions.run(player, this, event, section.getStringList("whitelist.actions"));
            new WhitelistGui(player, warp).open();
        });

        createItem("blacklist", event -> {
            GuiActions.run(player, this, event, section.getStringList("blacklist.actions"));
            new BlacklistGui(player, warp).open();
        });

        gui.update();
        gui.open(player);
    }
}
