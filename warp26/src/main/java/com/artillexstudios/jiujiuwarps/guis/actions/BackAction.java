package com.artillexstudios.jiujiuwarps.guis.actions;

import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.actions.Action;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import org.apache.commons.collections4.queue.CircularFifoQueue;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.NoSuchElementException;

public class BackAction extends Action {

    public BackAction() {
        super("back");
    }

    @Override
    public void run(Player player, GuiFrame<?> gui, InventoryClickEvent event, String arguments) {
        WarpUser user = Users.get(player);
        CircularFifoQueue<GuiFrame<?>> last = user.getLastGuis();

        if (last.size() < 2) { player.closeInventory(); return; }
        GuiFrame<?> lastEl = last.get(last.size() - 1);
        if (lastEl == null) return;
        last.remove(lastEl);

        GuiFrame<?> secondLastEl;
        try {
            secondLastEl = last.get(last.size() - 1);
        } catch (NoSuchElementException ex) {
            player.closeInventory();
            return;
        }

        secondLastEl.open();
    }
}
