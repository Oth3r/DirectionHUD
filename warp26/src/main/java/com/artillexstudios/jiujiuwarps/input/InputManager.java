package com.artillexstudios.jiujiuwarps.input;

import com.artillexstudios.axapi.gui.AnvilInput;
import com.artillexstudios.axapi.gui.SignInput;
import com.artillexstudios.axapi.items.WrappedItemStack;
import com.artillexstudios.axapi.libs.boostedyaml.block.implementation.Section;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.axapi.utils.ItemBuilder;
import com.artillexstudios.axapi.utils.StringUtils;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.INPUT;

public class InputManager {

    public static void getInput(Player player, String route, Consumer<String> originalConsumer) {
        Consumer<String> consumer = result -> com.artillexstudios.jiujiuwarps.guis.Admission.run(player, () -> originalConsumer.accept(result));
        Section section = INPUT.getSection(route);
        switch (InputType.valueOf(section.getString("type").toUpperCase(Locale.ENGLISH))) {
            case SIGN -> openSign(player, section, consumer);
            case ANVIL -> openAnvil(player, section, consumer);
            case CHAT -> openChat(player, section, consumer);
        }
    }

    private static void openSign(Player player, Section section, Consumer<String> consumer) {
        new SignInput(player, StringUtils.formatList(section.getStringList("sign")).toArray(Component[]::new), (pl, result) -> {
            try {
                String res = result[0];
                Scheduler.get().run(player, task -> {
                    if (res.isBlank()) {
                        consumer.accept("");
                        return;
                    }
                    consumer.accept(res);
                }, () -> {});
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }).open();
    }

    private static void openAnvil(Player player, Section section, Consumer<String> consumer) {
        AtomicBoolean ended = new AtomicBoolean(false);
        new AnvilInput(
                player,
                WrappedItemStack.wrap(ItemBuilder.create(section.getSection("anvil.item")).get()),
                StringUtils.format(section.getString("anvil.title")),
                clickEvent -> {
                    clickEvent.setCancelled(true);
                    if (ended.get()) return;
                    if (clickEvent.getSlot() != 2) return;
                    ItemStack item = clickEvent.getInventory().getItem(2);
                    if (item == null) return;
                    ended.set(true);
                    String res = item.getItemMeta().getDisplayName();
                    clickEvent.getInventory().clear();
                    clickEvent.getWhoClicked().closeInventory();
                    Scheduler.get().run(player, task -> {
                        consumer.accept(res);
                    }, () -> {});
                },
                closeEvent -> {
                    closeEvent.getInventory().clear();
                    if (ended.get()) return;
                    closeEvent.getPlayer().closeInventory();
                    Scheduler.get().run(player, task -> {
                        consumer.accept("");
                    }, () -> {});
                }
        ).open();
    }

    private static void openChat(Player player, Section section, Consumer<String> consumer) {
        player.closeInventory();
        one.oth3r.directionhud.WarpMessages.legacy(player,String.join("\n", StringUtils.formatListToString(section.getStringList("chat"))));
        InputListener.getInputPlayers().put(player, consumer);
    }
}
