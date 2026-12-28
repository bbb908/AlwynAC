package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAnimation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.Profile;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Iterator;
import java.util.Locale;

public abstract class ClickerCheck extends Check {

    protected static final double NOTIFY_VIOLATION_LEVEL = 50.0;

    protected static final int PROTOCOL_1_8 = 47;
    protected static final int PROTOCOL_1_18_2 = 758;
    protected static final int PROTOCOL_1_21_2 = 768;

    protected ClickerCheck(String checkClass, int maxFlags, CheckStatus status) {
        super("Clicks", checkClass, CheckType.Clicks, maxFlags, status);
    }

    protected boolean addViolation(double points, String verbose) {
        if (points <= 0.0) {
            return false;
        }

        increaseBuffer(points);
        if (getBuffer() < NOTIFY_VIOLATION_LEVEL) {
            return false;
        }

        double level = getBuffer();
        decreaseBuffer(NOTIFY_VIOLATION_LEVEL);
        flag(verbose + " [" + formatDouble(level, 1) + " VL]");
        return true;
    }

    protected boolean isSpectator() {
        return getProfile().getPlayer().getGameMode() == GameMode.SPECTATOR;
    }

    protected boolean isCreative() {
        return getProfile().getPlayer().getGameMode() == GameMode.CREATIVE;
    }

    protected boolean isMainHandEmpty() {
        ItemStack hand = getProfile().getPlayer().getInventory().getItemInMainHand();
        return hand == null || hand.getType().isAir();
    }

    protected static int protocolOf(PacketReceiveEvent event) {
        User user = event.getUser();
        if (user == null || user.getClientVersion() == null) {
            return 0;
        }
        return user.getClientVersion().getProtocolVersion();
    }

    protected static boolean isMovementPacket(PacketTypeCommon type) {
        return type == PacketType.Play.Client.PLAYER_FLYING
                || type == PacketType.Play.Client.PLAYER_POSITION
                || type == PacketType.Play.Client.PLAYER_ROTATION
                || type == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
    }

    protected static boolean isClientTick(PacketReceiveEvent event, int protocol) {
        if (protocol >= PROTOCOL_1_21_2) {
            return event.getPacketType() == PacketType.Play.Client.CLIENT_TICK_END;
        }
        return isMovementPacket(event.getPacketType());
    }

    protected static boolean isAttackPacket(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) {
            return false;
        }
        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        return packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK;
    }

    protected static boolean isMainHandSwing(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.ANIMATION) {
            return false;
        }
        WrapperPlayClientAnimation animation = new WrapperPlayClientAnimation(event);
        InteractionHand hand = animation.getHand();
        return hand == null || hand == InteractionHand.MAIN_HAND;
    }

    protected boolean isClickStateExempt(long now, long digGraceMs) {
        if (isSpectator()) {
            return true;
        }
        Profile profile = getProfile();
        return profile.wasDiggingRecently(now, digGraceMs) || profile.isRecentlyPlacing(now);
    }

    protected static long estimatedClientTick(long now) {
        return now / 50L;
    }

    protected static double standardDeviation(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return 0.0;
        }

        double sum = 0.0;
        for (Number value : values) {
            sum += value.doubleValue();
        }
        double mean = sum / values.size();

        double squaredDifferences = 0.0;
        for (Number value : values) {
            double difference = value.doubleValue() - mean;
            squaredDifferences += difference * difference;
        }
        return Math.sqrt(squaredDifferences / values.size());
    }

    protected static double populationStd(Collection<? extends Number> values) {
        return standardDeviation(values);
    }

    protected static double sampleStd(Collection<? extends Number> values) {
        return Math.sqrt(sampleVariance(values));
    }

    protected static String formatDouble(double value, int places) {
        return String.format(Locale.ROOT, "%." + places + "f", value);
    }

    protected static double mean(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return 0.0;
        }
        return sum(values) / values.size();
    }

    protected static double sum(Collection<? extends Number> values) {
        double total = 0.0;
        for (Number value : values) {
            total += value.doubleValue();
        }
        return total;
    }

    protected static double sampleVariance(Collection<? extends Number> values) {
        int size = values.size();
        if (size < 2) {
            return 0.0;
        }
        double average = mean(values);
        double squares = 0.0;
        for (Number value : values) {
            double diff = value.doubleValue() - average;
            squares += diff * diff;
        }
        return squares / (size - 1);
    }

    protected static double sampleSkewness(Collection<? extends Number> values) {
        int n = values.size();
        if (n < 3) {
            return Double.NaN;
        }
        double average = mean(values);
        double variance = sampleVariance(values);
        double std = Math.sqrt(variance);
        if (std == 0.0 || !Double.isFinite(std)) {
            return 0.0;
        }
        double cubes = 0.0;
        for (Number value : values) {
            double diff = value.doubleValue() - average;
            cubes += diff * diff * diff;
        }
        return (cubes * n) / ((n - 1.0) * (n - 2.0) * std * std * std);
    }

    protected static double sampleKurtosis(Collection<? extends Number> values) {
        int n = values.size();
        if (n < 4) {
            return Double.NaN;
        }
        double average = mean(values);
        double variance = sampleVariance(values);
        double std = Math.sqrt(variance);
        if (std == 0.0 || !Double.isFinite(std)) {
            return 0.0;
        }
        double fourths = 0.0;
        for (Number value : values) {
            double diff = value.doubleValue() - average;
            double squared = diff * diff;
            fourths += squared * squared;
        }
        double stdFourth = Math.pow(std, 4.0);
        double first = fourths * n * (n + 1.0)
                / ((n - 1.0) * (n - 2.0) * (n - 3.0) * stdFourth);
        double second = 3.0 * Math.pow(n - 1.0, 2.0) / ((n - 2.0) * (n - 3.0));
        return first - second;
    }

    protected static double semiVariance(Collection<? extends Number> values) {
        int n = values.size();
        if (n <= 1) {
            return 0.0;
        }
        double average = mean(values);
        double squares = 0.0;
        for (Number value : values) {
            if (value.doubleValue() <= average) {
                double diff = value.doubleValue() - average;
                squares += diff * diff;
            }
        }
        return squares / (n - 1.0);
    }

    protected static int countOf(Collection<? extends Number> values, Number target) {
        int count = 0;
        for (Number value : values) {
            if (value.doubleValue() == target.doubleValue()) {
                count++;
            }
        }
        return count;
    }

    protected static int getOutliers(Collection<? extends Number> values) {
        int count = 0;
        for (Number value : values) {
            if (value.doubleValue() > 3) {
                count++;
            }
        }
        return count;
    }

    protected static double averageDifference(Collection<? extends Number> values) {
        if (values == null || values.size() < 2) {
            return 0.0;
        }
        Iterator<? extends Number> iterator = values.iterator();
        double previous = iterator.next().doubleValue();
        double differences = 0.0;
        int count = 0;
        while (iterator.hasNext()) {
            double current = iterator.next().doubleValue();
            differences += Math.abs(current - previous);
            previous = current;
            count++;
        }
        return count == 0 ? 0.0 : differences / count;
    }

    protected static double oscillation(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return 0.0;
        }
        double lowest = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        for (Number value : values) {
            double current = value.doubleValue();
            if (current < lowest) {
                lowest = current;
            }
            if (current > highest) {
                highest = current;
            }
        }
        return highest - lowest;
    }

    protected static double product(Collection<? extends Number> values) {
        double result = 1.0;
        for (Number value : values) {
            result *= value.doubleValue();
        }
        return result;
    }

    protected static int distributionW(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return 0;
        }
        int f = countOf(values, 1) + 1;
        int s = countOf(values, 2) + 1;
        int t = countOf(values, 3) + 1;
        int f1 = countOf(values, 4) + 1;
        int f2 = countOf(values, 5) + 1;
        int w = ((f + s) / (t + f1 + f2)) * 50;
        return w / values.size();
    }

    protected static double distributionRatio(Collection<? extends Number> values) {
        return (countOf(values, 1) + 1.0) / (countOf(values, 3) + 1.0);
    }

    protected static double round(double value, int places) {
        if (!Double.isFinite(value) || places < 0) {
            return value;
        }
        try {
            return BigDecimal.valueOf(value).setScale(places, RoundingMode.HALF_UP).doubleValue();
        } catch (NumberFormatException exception) {
            return value;
        }
    }
}
