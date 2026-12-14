package me.bbb908.alwyn.Util.MenuUtil.Helpers;

public class AlignmentHelper {

    public static int getIndexFromRowColumn(int row, int column) {

        /*
            Row 1: 0-8
            Row 2: 9-17
         */

        int index = (row-1)*9;
        index+=column;

        return index;

    }
}
