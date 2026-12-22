package com.artillexstudios.jiujiuwarps.guis;
import com.artillexstudios.axapi.config.Config;
import com.artillexstudios.axguiframework.GuiFrame;
import com.artillexstudios.axguiframework.item.AxGuiItem;
import com.artillexstudios.axguiframework.replacements.Replacements;
import com.artillexstudios.axguiframework.libs.gui.guis.BaseGui;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryClickEvent;
import java.util.List;
import java.util.function.Consumer;
public abstract class GuardedGuiFrame<T extends BaseGui> extends GuiFrame<T> {
    protected GuardedGuiFrame(int ticks, Config config, Player player) { super(ticks,config,player); }
    @Override protected AxGuiItem createItem(String path,ItemStack item,Consumer<InventoryClickEvent> action,Replacements replacements,List<Integer> slots) {
        return super.createItem(path,item,event -> Admission.run(player,() -> { if(action != null) action.accept(event); }),replacements,slots);
    }
}
