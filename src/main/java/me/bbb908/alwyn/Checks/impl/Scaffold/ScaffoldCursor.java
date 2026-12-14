package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.ScaffoldingUtil;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

public class ScaffoldCursor extends Check {

    private static final int SAMPLE_SIZE = 12;

    private final Deque<CursorSample> samples = new ArrayDeque<>(SAMPLE_SIZE);
    private Vector3i lastBlockPos = null;
    private long lastPlaceTime = 0L;

    public ScaffoldCursor() {
        super("Scaffold", "Cursor", CheckType.Scaffold, 3, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        BlockFace face = packet.getFace();

        if (face == BlockFace.UP || face == BlockFace.DOWN || face == BlockFace.OTHER) return;

        if (!ScaffoldingUtil.isCheckable(packet, getProfile())) return;

        Vector3i blockPos = packet.getBlockPosition();
        Vector3f cursor = packet.getCursorPosition();

        if (lastBlockPos != null && lastBlockPos.equals(blockPos)) return;
        lastBlockPos = blockPos;

        long now = System.currentTimeMillis();
        if (now - lastPlaceTime > 2500L) {
            samples.clear();
        }
        lastPlaceTime = now;

        // - cursorY: Vertical hit coordinate (0.0 to 1.0)
        // - cursorH: Horizontal hit coordinate along the face (0.0 to 1.0)
        // - cursorDepth: The axis of the face itself (must be 0.0 or 1.0 in vanilla)
        float cursorY = cursor.getY();
        float cursorH;
        float cursorDepth;

        if (face == BlockFace.NORTH || face == BlockFace.SOUTH) {
            cursorH = cursor.getX();
            cursorDepth = cursor.getZ();
        } else { // EAST or WEST
            cursorH = cursor.getZ();
            cursorDepth = cursor.getX();
        }

        if (isInvalidFaceDepth(face, cursorDepth) || isOutOfBounds(cursorH) || isOutOfBounds(cursorY)) {
            if (increaseBuffer(1.0) >= 2.0) {
                flag(String.format("Invalid hitvec (face=%s, d=%.2f, h=%.2f, y=%.2f)",
                        face.name(), cursorDepth, cursorH, cursorY));
                setback();
            }
            return;
        }

        float currentPitch = getProfile().getMovementPacker().lastPosition.pitch;
        float currentYaw = getProfile().getMovementPacker().lastPosition.yaw;

        samples.addLast(new CursorSample(cursorH, cursorY, currentYaw, currentPitch));

        if (samples.size() >= SAMPLE_SIZE) {
            analyzeSamples();
            // Remove only a few so we have a sliding window rather// than waiting another 12 blocks
            for (int i = 0; i < 4; i++) {
                samples.pollFirst();
            }
        }
    }

    private void analyzeSamples() {
        double stdH = getStdDev(samples, s -> (double) s.cursorH);
        double stdY = getStdDev(samples, s -> (double) s.cursorY);
        double meanY = getMean(samples, s -> (double) s.cursorY);

        double stdPitch = getStdDev(samples, s -> (double) s.pitch);
        double stdYaw = getStdDev(samples, s -> (double) s.yaw);

        int distinctVectors = getDistinctCursorCount(samples);

        boolean isRotating = stdPitch > 0.4 || stdYaw > 0.4;

        if (isRotating && stdY < 0.005 && stdH < 0.005) {
            if (increaseBuffer(1.5) >= 3.0) {
                flag(String.format("Static cursor (stdY=%.4f, stdH=%.4f, stdP=%.2f)", stdY, stdH, stdPitch));
                setback();
            }
            return;
        }

        if (stdPitch > 1.75 && stdY == 0.0) {
            if (increaseBuffer(1.25) >= 2.5) {
                flag(String.format("Pitch-Cursor desync (stdP=%.2f, stdY=0.0)", stdPitch));
                setback();
            }
            return;
        }

        if ((meanY > 0.94 || meanY < 0.06) && stdY < 0.025 && isRotating) {
            if (increaseBuffer(1.0) >= 3.0) {
                flag(String.format("Edge-lock (meanY=%.3f, stdY=%.4f)", meanY, stdY));
                setback();
            }
            return;
        }

        if (isRotating && distinctVectors <= 2 && stdPitch > 0.8) {
            if (increaseBuffer(1.0) >= 3.5) {
                flag(String.format("Low entropy (distinct=%d/12, stdP=%.2f)", distinctVectors, stdPitch));
            }
            return;
        }

        decreaseBuffer(0.25);
    }

    private boolean isInvalidFaceDepth(BlockFace face, float depth) {
        if (face == BlockFace.NORTH || face == BlockFace.WEST) {
            return depth > 0.01f;
        } else {
            return depth < 0.99f;
        }
    }

    private boolean isOutOfBounds(float val) {
        return val < 0.0f || val > 1.0f || Float.isNaN(val);
    }

    private int getDistinctCursorCount(Collection<CursorSample> collection) {
        Set<Long> uniquePairs = new HashSet<>();
        for (CursorSample sample : collection) {
            long pair = ((long) Float.floatToIntBits(sample.cursorH) << 32)
                    | (Float.floatToIntBits(sample.cursorY) & 0xFFFFFFFFL);
            uniquePairs.add(pair);
        }
        return uniquePairs.size();
    }

    private double getMean(Collection<CursorSample> collection, ToDoubleFunction<CursorSample> extractor) {
        if (collection.isEmpty()) return 0.0;
        double sum = 0.0;
        for (CursorSample s : collection) {
            sum += extractor.applyAsDouble(s);
        }
        return sum / collection.size();
    }

    private double getStdDev(Collection<CursorSample> collection, ToDoubleFunction<CursorSample> extractor) {
        if (collection.size() <= 1) return 0.0;
        double mean = getMean(collection, extractor);
        double variance = 0.0;
        for (CursorSample s : collection) {
            double diff = extractor.applyAsDouble(s) - mean;
            variance += diff * diff;
        }
        return Math.sqrt(variance / collection.size());
    }

    @FunctionalInterface
    private interface ToDoubleFunction<T> {
        double applyAsDouble(T value);
    }

    private static class CursorSample {
        final float cursorH;
        final float cursorY;
        final float yaw;
        final float pitch;

        CursorSample(float cursorH, float cursorY, float yaw, float pitch) {
            this.cursorH = cursorH;
            this.cursorY = cursorY;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}