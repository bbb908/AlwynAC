package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class ClicksE extends ClickerCheck {

    private static final int MAX_CPS = 20;
    private static final long INTERACTION_CANCEL_MS = 1000L;

    private enum MoveType {
        FLYING,
        POSITION,
        LOOK,
        POSITION_AND_ROTATION,
        CLIENT_TICK_END
    }

    private final int[] attackCountArray = new int[20];
    private final List<Long> attacksDuringFlyingPackets = new ArrayList<>();
    private final Deque<Long> swingTimestamps = new ArrayDeque<>();

    private int attackArrayIndex;
    private long lastTickTimeStamp;
    private long lastFlag;

    private MoveType lastMovePacketType;
    private int countAccuratePositionPackets;

    private boolean hasReportedPosition;
    private double lastReportedPositionX;
    private double lastReportedPositionY;
    private double lastReportedPositionZ;

    public ClicksE() {
        super("E", 2, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            handleInteraction(event);
            return;
        }
        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            if (isMainHandSwing(event)) {
                handleSwing();
            }
            return;
        }

        int protocol = protocolOf(event);
        if (!isClientTick(event, protocol)) {
            return;
        }

        MoveType moveType = moveTypeOf(event.getPacketType());
        if (moveType == null) {
            return;
        }

        clientTickUpdate(event, moveType, protocol, System.currentTimeMillis());
    }

    private void handleSwing() {
        if (isSpectator()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (isClickStateExempt(now, 250L)) {
            return;
        }

        while (!swingTimestamps.isEmpty() && now - swingTimestamps.peekFirst() >= 1000L) {
            swingTimestamps.removeFirst();
        }
        swingTimestamps.addLast(now);

        int swingCps = swingTimestamps.size();
        if (swingCps > MAX_CPS) {
            addViolation(1, "swinging too quickly (" + swingCps + " cps)");
            lastFlag = now;
        }
    }

    private void handleInteraction(PacketReceiveEvent event) {
        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        long now = System.currentTimeMillis();
        int protocol = protocolOf(event);

        if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK
                && !isSpectator()) {
            if (protocol <= PROTOCOL_1_8) {
                attackCountArray[attackArrayIndex]++;
            } else {
                attacksDuringFlyingPackets.add(now);
            }
        }

        if (now - lastFlag < INTERACTION_CANCEL_MS) {
            event.setCancelled(true);
        }
    }

    private void clientTickUpdate(PacketReceiveEvent event, MoveType pt, int protocol, long now) {
        if (isSpectator()) {
            attackCountArray[attackArrayIndex] = 0;
            prepareNextTick(pt, now);
            return;
        }

        boolean positionReminderPacket = protocol > PROTOCOL_1_8
                && pt != MoveType.CLIENT_TICK_END
                && isPositionReminderPacket(event, protocol);

        if (protocol <= PROTOCOL_1_8) {
            countAccuratePositionPackets = 20;
        } else if (pt == MoveType.CLIENT_TICK_END) {
            attackCountArray[attackArrayIndex] = attacksDuringFlyingPackets.size();
            countAccuratePositionPackets++;
        } else if (lastMovePacketType != null) {
            boolean uncertainTick = positionReminderPacket
                    || lastMovePacketType == MoveType.FLYING
                    || lastMovePacketType == MoveType.LOOK
                    || now - lastTickTimeStamp >= 100L;

            if (uncertainTick) {
                countAccuratePositionPackets = 0;
                long elapsed = now - lastTickTimeStamp;
                int ticksToAdvance = positionReminderPacket
                        ? 20
                        : (int) Math.max(0, Math.min(20, elapsed / 50L - 1));
                redistributeAttacks(now, ticksToAdvance);
            } else {
                attackCountArray[attackArrayIndex] = attacksDuringFlyingPackets.size();
                countAccuratePositionPackets++;
            }
        }

        int sum = 0;
        for (int attacks : attackCountArray) {
            sum += attacks;
        }

        if (sum > MAX_CPS) {
            int addedVl = countAccuratePositionPackets > 20 ? 3 : 1;
            addViolation(addedVl, "attacking too quickly (" + sum + " c/s)");
            lastFlag = now;
        }

        prepareNextTick(pt, now);
    }

    private boolean isPositionReminderPacket(PacketReceiveEvent event, int protocol) {
        PacketTypeCommon type = event.getPacketType();
        if (type != PacketType.Play.Client.PLAYER_POSITION
                && type != PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            return false;
        }

        WrapperPlayClientPlayerFlying flying = new WrapperPlayClientPlayerFlying(event);
        if (!flying.hasPositionChanged()) {
            return false;
        }

        Vector3d position = flying.getLocation().getPosition();
        double positionX = position.getX();
        double positionY = position.getY();
        double positionZ = position.getZ();

        boolean reminder = hasReportedPosition && isWithinPositionReminderThreshold(
                protocol,
                positionX - lastReportedPositionX,
                positionY - lastReportedPositionY,
                positionZ - lastReportedPositionZ
        );
        hasReportedPosition = true;
        lastReportedPositionX = positionX;
        lastReportedPositionY = positionY;
        lastReportedPositionZ = positionZ;
        return reminder;
    }

    static boolean isWithinPositionReminderThreshold(
            int protocolVersion, double offsetX, double offsetY, double offsetZ
    ) {
        double distanceSquared = offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ;
        double movementThresholdSquared = protocolVersion >= PROTOCOL_1_18_2
                ? 0.0002 * 0.0002
                : 9.0E-4;
        return distanceSquared <= movementThresholdSquared;
    }

    private void redistributeAttacks(long now, int ticksToAdvance) {
        int newIndex = attackArrayIndex + ticksToAdvance;
        while (newIndex > 19) {
            newIndex -= 20;
        }
        while (newIndex < 0) {
            newIndex += 20;
        }
        attackArrayIndex = newIndex;

        for (int i = 0; i < ticksToAdvance; i++) {
            int index = attackArrayIndex - i;
            while (index > 19) {
                index -= 20;
            }
            while (index < 0) {
                index += 20;
            }
            attackCountArray[index] = 0;
        }

        for (long timeStampFromAttack : attacksDuringFlyingPackets) {
            long timeDiff = now - timeStampFromAttack;
            int ticks = (int) (timeDiff / 50f);
            if (ticks < 20) {
                int index = attackArrayIndex - ticks;
                while (index > 19) {
                    index -= 20;
                }
                while (index < 0) {
                    index += 20;
                }
                attackCountArray[index]++;
            }
        }
    }

    private void prepareNextTick(MoveType pt, long now) {
        attacksDuringFlyingPackets.clear();
        lastMovePacketType = pt;

        attackArrayIndex++;
        if (attackArrayIndex > 19) {
            attackArrayIndex = 0;
        }
        attackCountArray[attackArrayIndex] = 0;
        lastTickTimeStamp = now;
    }

    private static MoveType moveTypeOf(PacketTypeCommon type) {
        if (type == PacketType.Play.Client.PLAYER_FLYING) {
            return MoveType.FLYING;
        }
        if (type == PacketType.Play.Client.PLAYER_POSITION) {
            return MoveType.POSITION;
        }
        if (type == PacketType.Play.Client.PLAYER_ROTATION) {
            return MoveType.LOOK;
        }
        if (type == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            return MoveType.POSITION_AND_ROTATION;
        }
        if (type == PacketType.Play.Client.CLIENT_TICK_END) {
            return MoveType.CLIENT_TICK_END;
        }
        return null;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        for (int i = 0; i < attackCountArray.length; i++) {
            attackCountArray[i] = 0;
        }
        attacksDuringFlyingPackets.clear();
        swingTimestamps.clear();
        attackArrayIndex = 0;
        lastTickTimeStamp = 0L;
        lastFlag = 0L;
        lastMovePacketType = null;
        countAccuratePositionPackets = 0;
        hasReportedPosition = false;
        lastReportedPositionX = 0.0;
        lastReportedPositionY = 0.0;
        lastReportedPositionZ = 0.0;
    }
}
