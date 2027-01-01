package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import me.bbb908.alwyn.Util.Math.MathUtil;

import java.util.ArrayList;
import java.util.List;

public class ClicksD extends Check {

    public ClicksD() {
        super("Clicks", "D", CheckType.Clicks, 5, CheckStatus.Experimental);
    }

    private final List<Double> cps = new ArrayList<>();

    private final List<Long> clickIntervals = new ArrayList<>();
    private long lastSwingTime = -1L;
    private boolean isDigging = false;

    private static final int SAMPLE_SIZE = 5;
    private static final long MAX_INTERVAL_MS = 750L;

    private double lastCps = -1;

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

                    if (cps.size() >= 3) {
                        double avgCps = MathUtil.getMean(cps);

                        if (lastCps != -1) {
                            double cpsDiff = Math.abs(avgCps - lastCps);

                            if (cpsDiff < 0.1) {
                                if (increaseBuffer(1) >= 3) {
                                    flag("Constant CPS.");
                                }
                            } else {
                                resetBuffer();
                            }
                        }

                        lastCps = avgCps;

                        cps.clear();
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
        lastCps = -1;
    }
}