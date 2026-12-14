package me.bbb908.alwyn.Util.MenuUtil.Helpers;

import org.bukkit.inventory.ItemStack;

public class ItemHolder {

    public ItemStack itemStack;
    public int index = 0;
    public Runnable runnable = null;

    public ItemHolder setItemStack(ItemStack itemStack) {
        this.itemStack = itemStack;

        return this;
    }

    public ItemHolder setIndex(int index) {
        this.index = index;

        return this;
    }

    public ItemHolder addFunctionToItem(Runnable runnable) {
        this.runnable = runnable;

        return this;
    }
}
