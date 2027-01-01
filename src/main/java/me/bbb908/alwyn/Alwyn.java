package me.bbb908.alwyn;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import me.bbb908.alwyn.Checks.CheckManager;
import me.bbb908.alwyn.Commands.AlwynCommand;
import me.bbb908.alwyn.Engines.AimCloudClient;
import me.bbb908.alwyn.Listeners.LoginProcessor;
import me.bbb908.alwyn.Listeners.PacketProcessor;
import me.bbb908.alwyn.Managers.AlertManager;
import me.bbb908.alwyn.Managers.AnnouncementManager;
import me.bbb908.alwyn.Managers.DatasetManager;
import me.bbb908.alwyn.Managers.MitigationManager;
import me.bbb908.alwyn.Managers.PunishmentManager;
import me.bbb908.alwyn.Managers.StatsManager;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.ConfigDefaults;
import me.bbb908.alwyn.Util.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

public final class Alwyn extends JavaPlugin {

    HashMap<Player, Profile> playerProfileHashMap = new HashMap<>();

    public Callable<String> isUsingAPI;
    public static Alwyn instance;
    public CheckManager checkManager;
    public AimCloudClient aimCloudClient;
    public AlertManager alertManager;
    public MitigationManager mitigationManager;
    public PunishmentManager punishmentManager;
    public AnnouncementManager announcementManager;
    public StatsManager statsManager;
    public DatasetManager datasetManager;
    public volatile long enabledAt = System.currentTimeMillis();

    @Override
    public void onLoad() {
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
        PacketEvents.getAPI().load();
    }

    @Override
    public void onEnable() {
        // Plugin startup logic
        instance = this;
        enabledAt = System.currentTimeMillis();
        saveDefaultConfig();
        ConfigDefaults.apply(this, "config.yml", new File(getDataFolder(), "config.yml"));
        reloadConfig();
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("[Alwyn] Could not create the plugin data folder.");
        }
        alertManager = new AlertManager();
        mitigationManager = new MitigationManager(this);
        getServer().getPluginManager().registerEvents(mitigationManager, this);

        statsManager = new StatsManager(getDataFolder(), getLogger());
        datasetManager = new DatasetManager();

        aimCloudClient = new AimCloudClient(getConfig());
        if (!aimCloudClient.canSend()) {
            getLogger().warning("[AimCloud] No API key configured (aim-cloud.api-key); "
                    + "the Cloud rotation check is disabled.");
            aimCloudClient.notifyFailure("No API key configured (aim-cloud.api-key).");
        } else {
            getLogger().info("[AimCloud] Aim detector enabled (3 x 30 rotations per request, threshold "
                    + aimCloudClient.getSettings().threshold() + ").");
        }

        getServer().getPluginManager().registerEvents(new LoginProcessor(),this);
        PacketEvents.getAPI().getEventManager().registerListener(new PacketProcessor(), PacketListenerPriority.HIGH);

        PacketEvents.getAPI().init();

        checkManager = new CheckManager();

        announcementManager = new AnnouncementManager(this);
        announcementManager.configure(checkManager.getCheckSettingsManager().getAnnouncementSettings());

        punishmentManager = new PunishmentManager(this);
        punishmentManager.configure(
                checkManager.getCheckSettingsManager().isWaveMode(),
                checkManager.getCheckSettingsManager().getWaveIntervalSeconds());

        AlwynCommand commandHandler = new AlwynCommand();
        PluginCommand alwynCommand = getCommand("alwyn");
        if (alwynCommand != null) {
            alwynCommand.setExecutor(commandHandler);
            alwynCommand.setTabCompleter(commandHandler);
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            createUserProfile(player);
        }

        int pluginId = 36064;
        Metrics metrics = new Metrics(this, pluginId);

        isUsingAPI = new Callable<String>() {
            @Override
            public String call() {
                return aimCloudClient.getSettings().hasApiKey() ? "Using cloud" : "Not using cloud";
            }
        };

        metrics.addCustomChart(new Metrics.SimplePie("cloud_checks", isUsingAPI));
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        if (announcementManager != null) {
            announcementManager.shutdown();
        }

        if (aimCloudClient != null) {
            aimCloudClient.close();
        }

        if (datasetManager != null) {
            datasetManager.shutdown();
        }

        if (PacketEvents.getAPI().isLoaded()) {
            PacketEvents.getAPI().terminate();
        }
    }

    public void createUserProfile(Player player) {

        if (!playerProfileHashMap.containsKey(player)) {
            Profile profile = new Profile(player);

            checkManager.createChecksForProfile(profile);

            playerProfileHashMap.put(player, profile);
        } else {
            recommissionProfile(playerProfileHashMap.get(player));
        }

    }

    public void recommissionProfile(Profile profile) {
        profile.setActive(true);
    }

    public void decommissionProfile(Profile profile) {
        profile.setActive(false);
    }

    public boolean reloadConfigs() {
        try {
            ConfigDefaults.apply(this, "config.yml", new File(getDataFolder(), "config.yml"));
            reloadConfig();

            if (aimCloudClient != null) {
                aimCloudClient.reload(getConfig());
                if (!aimCloudClient.canSend()) {
                    aimCloudClient.notifyFailure("No API key configured (aim-cloud.api-key).");
                }
            }

            if (checkManager != null) {
                checkManager.reloadCheckSettings();
                if (punishmentManager != null) {
                    punishmentManager.configure(
                            checkManager.getCheckSettingsManager().isWaveMode(),
                            checkManager.getCheckSettingsManager().getWaveIntervalSeconds());
                }
                if (announcementManager != null) {
                    announcementManager.configure(
                            checkManager.getCheckSettingsManager().getAnnouncementSettings());
                }
            }

            getLogger().info("[Alwyn] Configuration and checks reloaded.");
            return true;
        } catch (Exception e) {
            getLogger().severe("[Alwyn] Could not reload configuration: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public Profile getProfileFromPlayer(Player player) {
        return playerProfileHashMap.get(player);
    }

    public List<Profile> getProfilesList() {

        List<Profile> profiles = new ArrayList<>();

        for (Map.Entry<Player,Profile> entry : playerProfileHashMap.entrySet()) {

            profiles.add(entry.getValue());

        }

        return profiles;

    }

}
