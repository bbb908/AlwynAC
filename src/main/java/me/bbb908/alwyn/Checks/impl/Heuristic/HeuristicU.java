package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * HeuristicH - Vertical snap train.
 *
 * Detects pitch locked aim during an attack window: at least 4 of the 13
 * rotation packets preceding a hit carry a big pitch change (> 8 degrees) while
 * yaw is frozen (< 0.8 degrees).
 *
 * The camera in Minecraft drives horizontally nearly all of the time; purely
 * vertical corrections of this size occur while looking up/down a wall or at a
 * dropped opponent, and they never stack 4 deep inside one combat window. Aim
 * assists that solely handle the vertical component (or "look at feet" hacks)
 * do exactly that.
 *
 * Legit margin: no attack window in condensed-legit.csv has more than 2
 * pitch-heavy packets.
 */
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
                // healthy combat window: let old bad evidence decay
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

}
