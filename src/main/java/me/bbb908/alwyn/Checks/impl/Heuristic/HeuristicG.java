package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;

public class HeuristicG extends Check {

    public HeuristicG() {
        super("Aim", "G", CheckType.Heuristic, 3, CheckStatus.Experimental);
    }

    private int lastSens = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (lastSens != 0) {

            if (getProfile().getRotationPacker().sens != lastSens) {
                if (increaseBuffer(1) >= 3) {
                    flag("Incorrect sensitivity.");
                }
            } else resetBuffer();

        }

        lastSens = getProfile().getRotationPacker().sens;

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastSens = 0;
    }
}