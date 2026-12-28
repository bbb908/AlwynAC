package me.bbb908.alwyn.Listeners;

import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Alwyn;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;

public class LoginProcessor implements Listener {
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Alwyn.instance.createUserProfile(event.getPlayer());

        if (event.getPlayer().isOp() && Alwyn.instance.aimCloudClient != null) {
            Alwyn.instance.aimCloudClient.notifyOpOnJoin(event.getPlayer());
        }
    }

    @EventHandler
    public void onLeave(PlayerQuitEvent event) {
        if (Alwyn.instance.datasetManager != null) {
            Alwyn.instance.datasetManager.onPlayerQuit(event.getPlayer());
        }
        Alwyn.instance.decommissionProfile(Alwyn.instance.getProfileFromPlayer(event.getPlayer()));
    }

    // Not a login, but I am lazy
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Profile profile = Alwyn.instance.getProfileFromPlayer(event.getPlayer());
        if (profile == null) {
            return;
        }

        org.bukkit.Location location = event.getRespawnLocation();
        profile.resetForRespawn(
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch()
        );
    }
}
