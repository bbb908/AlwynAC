package me.bbb908.alwyn.Util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Identifies Bedrock edition players connected through Geyser/Floodgate.
 */
public final class BedrockUtil {

    private static final Map<UUID, Boolean> CACHE = new ConcurrentHashMap<>();

    private static volatile boolean floodgateInitialized;
    private static volatile Object floodgateApi;
    private static volatile Method isFloodgatePlayerMethod;

    private BedrockUtil() {
    }

    public static boolean isBedrockPlayer(Player player) {
        if (player == null) {
            return false;
        }
        return isBedrockUuid(player.getUniqueId());
    }

    public static boolean isBedrockUuid(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        Boolean cached = CACHE.get(uuid);
        if (cached != null) {
            return cached;
        }

        boolean result = isFloodgateUuid(uuid) || isFloodgatePlayer(uuid);
        CACHE.put(uuid, result);
        return result;
    }

    /**
     * Floodgate assigns Bedrock players UUIDs of the form
     * 00000000-0000-0000-000X-XXXXXXXXXXXX, so the most significant bits are 0.
     */
    public static boolean isFloodgateUuid(UUID uuid) {
        return uuid.getMostSignificantBits() == 0L;
    }

    private static boolean isFloodgatePlayer(UUID uuid) {
        initFloodgate();
        Object api = floodgateApi;
        Method method = isFloodgatePlayerMethod;
        if (api == null || method == null) {
            return false;
        }
        try {
            Object result = method.invoke(api, uuid);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void initFloodgate() {
        if (floodgateInitialized) {
            return;
        }
        synchronized (BedrockUtil.class) {
            if (floodgateInitialized) {
                return;
            }
            floodgateInitialized = true;
            try {
                Plugin floodgate = Bukkit.getPluginManager().getPlugin("floodgate");
                if (floodgate == null) {
                    return;
                }
                ClassLoader classLoader = floodgate.getClass().getClassLoader();
                Class<?> apiClass = Class.forName(
                        "org.geysermc.floodgate.api.FloodgateApi", true, classLoader);
                Object api = apiClass.getMethod("getInstance").invoke(null);
                if (api == null) {
                    return;
                }
                Method method = apiClass.getMethod("isFloodgatePlayer", UUID.class);
                floodgateApi = api;
                isFloodgatePlayerMethod = method;
            } catch (Throwable ignored) {
                // Floodgate not installed or API unavailable; UUID detection still applies.
            }
        }
    }
}
