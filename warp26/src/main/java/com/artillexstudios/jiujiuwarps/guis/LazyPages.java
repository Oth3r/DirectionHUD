package com.artillexstudios.jiujiuwarps.guis;

import com.artillexstudios.axguiframework.PaginatedGuiFrame;
import com.artillexstudios.axguiframework.actions.Action;
import com.artillexstudios.axguiframework.actions.GuiActions;
import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;
import java.util.function.Function;

/** Stores source data only; builds at most one page of expensive items. */
public final class LazyPages<T> {
    private final PaginatedGuiFrame frame;
    private final Function<T, AxGuiItem> render;
    private List<T> entries = List.of();
    private int page = 1;
    private final int pageSize;

    public LazyPages(PaginatedGuiFrame frame, int pageSize, Function<T, AxGuiItem> render) {
        this.frame = frame;
        this.pageSize = Math.clamp(pageSize, 1, 54);
        this.render = render;
    }

    public void entries(List<T> entries, int requested) {
        this.entries = List.copyOf(entries);
        page = Math.clamp(requested, 1, count());
        draw();
    }

    public void change(String argument) {
        int requested = switch (argument.toLowerCase(java.util.Locale.ROOT)) {
            case "next" -> page + 1;
            case "previous" -> page - 1;
            default -> Integer.parseInt(argument);
        };
        page = Math.clamp(requested, 1, count());
        draw();
        frame.getGui().update();
        frame.updateTitle();
    }

    private void draw() {
        frame.getGui().clearPageItems();
        int end = Math.min(entries.size(), page * pageSize);
        for (int i = (page - 1) * pageSize; i < end; i++) frame.getGui().addItem(render.apply(entries.get(i)));
    }

    public int page() { return page; }
    public int count() { return Math.max(1, (entries.size() + pageSize - 1) / pageSize); }

    public interface Holder { LazyPages<?> pages(); }

    public static void registerAction() {
        GuiActions.register(new Action("page") {
            @Override public void run(Player player, GuiFrame<?> frame, InventoryClickEvent event, String arguments) {
                if (frame instanceof Holder holder) holder.pages().change(arguments);
                else if (frame instanceof PaginatedGuiFrame paginated) {
                    if (arguments.equalsIgnoreCase("next")) paginated.getGui().next();
                    else if (arguments.equalsIgnoreCase("previous")) paginated.getGui().previous();
                    else paginated.getGui().setPageNum(Integer.parseInt(arguments));
                    frame.updateTitle();
                }
            }
        });
    }
}
