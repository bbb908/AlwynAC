package me.bbb908.alwyn.Listeners;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Alwyn;
import org.jetbrains.annotations.NotNull;

public class PacketProcessor implements PacketListener {

    @Override
    public void onPacketReceive(@NotNull PacketReceiveEvent event) {

        Profile profile = Alwyn.instance.getProfileFromPlayer(event.getPlayer());

        if (profile != null) {
            profile.processClientPacket(event);
        }

        if (Alwyn.instance.datasetManager != null) {
            Alwyn.instance.datasetManager.processPacket(event, profile);
        }

        Alwyn.instance.checkManager.processPacket(event, profile);

        if (Alwyn.instance.mitigationManager != null) {
            Alwyn.instance.mitigationManager.processClientPacket(event, profile);
        }

    }

    @Override
    public void onPacketSend(@NotNull PacketSendEvent event) {

        if (Alwyn.instance.mitigationManager != null) {
            Alwyn.instance.mitigationManager.processServerPacket(event);
        }

        for (Profile profile : Alwyn.instance.getProfilesList()) {
            profile.processServerPacket(event);
        }

    }

}
