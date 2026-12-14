package me.bbb908.alwyn.Util.MenuUtil.Helpers;

import java.util.HashMap;

public class ItemFunctions {

    HashMap<Integer,Runnable> itemSlots;

    public ItemFunctions(HashMap<Integer,Runnable> itemSlots) {
        this.itemSlots = itemSlots;
    }

    public void runItemFunction(int index) {
        if (itemSlots.containsKey(index)) {
            itemSlots.get(index).run();
        }
    }

}
