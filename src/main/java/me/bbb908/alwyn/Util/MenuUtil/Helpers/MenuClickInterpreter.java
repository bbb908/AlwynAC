package me.bbb908.alwyn.Util.MenuUtil.Helpers;

import me.bbb908.alwyn.Util.MenuUtil.MenuBuilder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;

public class MenuClickInterpreter implements Listener {

    MenuBuilder menuBuilder;
    ItemFunctions itemFunctions;

    public MenuClickInterpreter(MenuBuilder menuBuilder) {
        this.menuBuilder = menuBuilder;
        this.itemFunctions = new ItemFunctions(menuBuilder.itemFuncs);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {

        if (!(event.getWhoClicked() instanceof Player clicker)) {
            return;
        }

        if (!clicker.hasMetadata(menuBuilder.menuName)) {
            return;
        }

        event.setCancelled(true);
        itemFunctions.runItemFunction(event.getSlot());

    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {

        if (event.getPlayer() instanceof Player player) {

            if (player.hasMetadata(menuBuilder.menuName)) {
                player.removeMetadata(menuBuilder.menuName, menuBuilder.plugin);
                player.closeInventory();
            }

        }

    }
}
