package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.Math.MathUtil;

import java.util.ArrayList;
import java.util.List;

public class ClicksA extends Check {

    public ClicksA() {
        super("Clicks", "A", CheckType.Clicks, 3, CheckStatus.Experimental);
    }

    private final List<Double> cps = new ArrayList<>();

    private final List<Long> clickIntervals = new ArrayList<>();
    private long lastSwingTime = -1L;
    private boolean isDigging = false;

    private static final int SAMPLE_SIZE = 2;
    private static final long MAX_INTERVAL_MS = 750L;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            WrapperPlayClientPlayerDigging digging = new WrapperPlayClientPlayerDigging(event);
            DiggingAction action = digging.getAction();

            if (action == DiggingAction.START_DIGGING) {
                isDigging = true;
            } else if (action == DiggingAction.CANCELLED_DIGGING || action == DiggingAction.FINISHED_DIGGING) {
                isDigging = false;
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            if (isDigging) {
                return;
            }

            long now = System.currentTimeMillis();

            if (lastSwingTime != -1L) {
                long interval = now - lastSwingTime;

                if (interval > MAX_INTERVAL_MS) {
                    clickIntervals.clear();
                } else if (interval > 0) {
                    clickIntervals.add(interval);
                }

                if (clickIntervals.size() >= SAMPLE_SIZE) {
                    long totalTimeMs = 0;
                    for (long delay : clickIntervals) {
                        totalTimeMs += delay;
                    }

                    double averageDelay = (double) totalTimeMs / clickIntervals.size();

                    double estimatedCps = 1000.0 / averageDelay;

                    cps.add(estimatedCps);

                    if (cps.size() >= 10) {
                        MathUtil.IQRInfo iqrInfo = MathUtil.calculateIQRInfo(cps);

                        if (iqrInfo == null || MathUtil.min(cps) < 5) {
                            cps.clear();
                            return;
                        }

                        double lowerFence = iqrInfo.q1 - (1.5*iqrInfo.IQR);
                        double upperFence = iqrInfo.q3 + (1.5*iqrInfo.IQR);

                        int outliers = 0;

                        for (double currentCps : cps) {
                            if (currentCps < lowerFence) outliers++;
                            if (currentCps > upperFence) outliers++;
                        }


                        cps.clear();

                        if (outliers == 0) {
                            resetBuffer();
                            return;
                        }

                        if (increaseBuffer(outliers) >= 8) {
                            flag("Too many outliers.");
                        }

                    }

                    clickIntervals.clear();
                }
            }

            lastSwingTime = now;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        cps.clear();
        clickIntervals.clear();
        lastSwingTime = -1L;
        isDigging = false;
    }
}