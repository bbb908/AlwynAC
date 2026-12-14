package me.bbb908.alwyn.Util.MenuUtil;

import me.bbb908.alwyn.Util.MenuUtil.Helpers.ItemFunctions;
import me.bbb908.alwyn.Util.MenuUtil.Helpers.ItemHolder;
import me.bbb908.alwyn.Util.MenuUtil.Helpers.MenuClickInterpreter;
import org.bukkit.Bukkit;
import org.bukkit.Utility;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;

public class MenuBuilder {
    public JavaPlugin plugin;

    public MenuBuilder(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    Inventory inv = null;
    public String menuName = "Unnamed Menu";
    int invRows = 3;
    HashMap<Integer, ItemStack> itemList = new HashMap<>();
    public HashMap<Integer,Runnable> itemFuncs = new HashMap<>();

    public MenuBuilder setInvRowCount(int invRows) {
        this.invRows = invRows;

        return this;
    }

    public MenuBuilder setMenuName(String menuName) {
        this.menuName = menuName;

        return this;
    }

    public void buildInventoryForPlayer(Player player) {
        inv = Bukkit.createInventory(player,9*invRows,menuName);

        //Put in items
        for (Map.Entry<Integer,ItemStack> itemData : itemList.entrySet()) {
            inv.setItem(itemData.getKey(),itemData.getValue());
        }

        plugin.getServer().getPluginManager().registerEvents(new MenuClickInterpreter(this),plugin);

    }

    public void openUIForPlayer(Player player) {
        if (inv == null) {
            buildInventoryForPlayer(player);
        }

        player.setMetadata(menuName,new FixedMetadataValue(plugin,true));
        player.openInventory(inv);
    }

    public void closeUIForPlayer(Player player) {
        if (player.hasMetadata(menuName)) {
            player.removeMetadata(menuName,plugin);
            player.closeInventory();
        }
    }

    public MenuBuilder addItem(ItemHolder itemHolder) {
        itemList.put(itemHolder.index,itemHolder.itemStack);

        if (itemHolder.runnable != null) {
            itemFuncs.put(itemHolder.index,itemHolder.runnable);
        }

        return this;
    }

    public MenuBuilder fillItem(ItemStack itemStack) {
        for (int i=0;i<9*invRows;i++) {
            if (!itemList.containsKey(i)) {
                addItem(new ItemHolder().setIndex(i).setItemStack(itemStack));
            }
        }

        return this;
    }

    @Utility
    public void addItemFunc(int index,Runnable runnable) {
        itemFuncs.put(index,runnable);
    }
}
