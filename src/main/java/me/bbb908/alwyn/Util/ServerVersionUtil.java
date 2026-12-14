package me.bbb908.alwyn.Util;

import org.bukkit.Bukkit;

public enum ServerVersionUtil {
    UNKNOWN(Integer.MAX_VALUE),
    v1_21_R6(31),
    v1_21_R5(30),
    v1_21_R4(29),
    v1_21_R3(28),
    v1_21_R2(27),
    v1_21_R1(26),
    v1_20_R4(25),
    v1_20_R3(24),
    v1_20_R2(23),
    v1_20_R1(22),
    v1_19_R3(21),
    v1_19_R2(20),
    v1_19_R1(19),
    v1_18_R2(18),
    v1_18_R1(17),
    v1_17_R1(16),
    v1_16_R3(15),
    v1_16_R2(14),
    v1_16_R1(13),
    v1_15_R1(12),
    v1_14_R1(11),
    v1_13_R2(10),
    v1_13_R1(9),
    v1_12_R1(8),
    v1_11_R1(7),
    v1_10_R1(6),
    v1_9_R2(5),
    v1_9_R1(4),
    v1_8_R3(3),
    v1_8_R2(2),
    v1_8_R1(1);

    /*
    We're going to cache this the first time we get it.
     */
    private static ServerVersionUtil VERSION;
    public final int value;

    ServerVersionUtil(int value) {
        this.value = value;
    }

    public static ServerVersionUtil getVersion() {

        if (VERSION == null) {

            String serverPackageName = Bukkit.getServer().getClass().getPackage().getName();

            ServerVersionUtil version;

            try {

                version = valueOf(serverPackageName.substring(serverPackageName.lastIndexOf(".") + 1).trim());

            } catch (IllegalArgumentException e) {

                version = UNKNOWN;
            }

            VERSION = version;
        }

        return VERSION;
    }

    public boolean isHigherThan(ServerVersionUtil target) {
        return VERSION.value > target.value;
    }

    public boolean isHigherThanOrEquals(ServerVersionUtil target) {
        return VERSION.value >= target.value;
    }

    public boolean isLowerThan(ServerVersionUtil target) {
        return VERSION.value < target.value;
    }

    public boolean isLowerThanOrEquals(ServerVersionUtil target) {
        return VERSION.value <= target.value;
    }

    public boolean equals(ServerVersionUtil target) {
        return VERSION.value == target.value;
    }

    @Override
    public String toString() {
        return this.name().substring(1).replace("_", ".");
    }
}