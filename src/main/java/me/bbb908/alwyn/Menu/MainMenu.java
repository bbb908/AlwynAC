package me.bbb908.alwyn.Menu;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Util.MenuUtil.Helpers.AlignmentHelper;
import me.bbb908.alwyn.Util.MenuUtil.Helpers.ItemHolder;
import me.bbb908.alwyn.Util.MenuUtil.MenuBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class MainMenu {
    public static void openMainMenu(Player player) {

        MenuBuilder menuBuilder = new MenuBuilder(Alwyn.instance)
                .setMenuName("Main Menu")
                .fillItem(new ItemStack(Material.GRAY_STAINED_GLASS_PANE))
                .setInvRowCount(3)
                .addItem(new ItemHolder()
                        .setItemStack(new ItemStack(Material.DIAMOND_SWORD))
                        .setIndex(AlignmentHelper.getIndexFromRowColumn(2,5))
                        .addFunctionToItem(() -> {
                            Alwyn.instance.getLogger().info("Hey! Item worked!");
                        }));

        menuBuilder.openUIForPlayer(player);

    }
}
