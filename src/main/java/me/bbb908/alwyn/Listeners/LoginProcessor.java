package me.bbb908.alwyn.Listeners;

import me.bbb908.alwyn.Menu.MainMenu;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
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
        Alwyn.instance.decommissionProfile(Alwyn.instance.getProfileFromPlayer(event.getPlayer()));
    }

    // Not a login, but I am lazy
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Alwyn.instance.getProfileFromPlayer(event.getPlayer()).getMovementPacker().processTeleport(new MovementPacker.MoveData(
                event.getRespawnLocation().getBlockX(),
                event.getRespawnLocation().getBlockY(),
                event.getRespawnLocation().getBlockZ(),
                true,
                event.getRespawnLocation().getYaw(),
                event.getRespawnLocation().getPitch()
        ));
    }
}
