package me.bbb908.alwyn.Util.CheckCategories;

import me.bbb908.alwyn.Checks.CheckType;

import java.util.Arrays;

public class CheckCategoryUtil {

    public static CheckType[] packetTypes = {
            CheckType.Heuristic,
            CheckType.HitValidation,
            CheckType.MInventory,
            CheckType.Clicks
    };

    public static boolean isPacketCheck(CheckType checkType) {
        return Arrays.asList(packetTypes).contains(checkType);
    }

}
