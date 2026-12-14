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

        Alwyn.instance.checkManager.processPacket(event, Alwyn.instance.getProfileFromPlayer(event.getPlayer()));

    }

    @Override
    public void onPacketSend(@NotNull PacketSendEvent event) {

        for (Profile profile : Alwyn.instance.getProfilesList()) {
            profile.processServerPacket(event);
        }

    }

}
