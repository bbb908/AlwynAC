package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

public class HeuristicU extends Check {

    public HeuristicU() {
        super("Aim", "U", CheckType.Heuristic, 4, CheckStatus.Experimental);
    }

    private static final double PITCH_HEAVY = 8.0;
    private static final double YAW_FROZEN = 0.8;
    private static final int WINDOW = 13;
    private static final int TRAIN = 4;

    Deque<Boolean> window = new ArrayDeque<>();

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {

            if (window.size() >= WINDOW && countHeavy() >= TRAIN) {
                increaseBuffer(1.5);

                if (getBuffer() >= 3) {
                    flag("Vertical snap train. heavy=" + countHeavy() + " buffer=" + getBuffer());
                    resetBuffer();
                    window.clear();
                }
            } else {
                decreaseBuffer(0.5);
            }
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            window.add(false);
            trim();
        }

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        window.add(dPitch >= PITCH_HEAVY && dYaw < YAW_FROZEN);
        trim();
    }

    private int countHeavy() {
        int count = 0;
        for (boolean b : window) if (b) count++;
        return count;
    }

    private void trim() {
        while (window.size() > WINDOW) window.removeFirst();
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        window.clear();
    }

}
