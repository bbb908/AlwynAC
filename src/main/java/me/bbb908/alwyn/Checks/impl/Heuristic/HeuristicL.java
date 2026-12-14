package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public class HeuristicL extends Check {

    // ---- tunables (log real data before trusting these) ----
    private static final long COMBAT_MS = 4000;          // sampler stays alive this long after last attack
    private static final double MIN_DIST = 1.5;          // bearing is unstable when too close
    private static final double MIN_OMEGA = 1.0;         // deg/tick of target bearing change on each side of reversal
    private static final long ISOLATION_MS = 400;        // no other reversal this long before the inflection
    private static final long PRE_WINDOW_MS = 300;      // attacker must have been tracking the old direction
    private static final double PRE_TRACK_DEG = 2.0;
    private static final double RESPONSE_DEG = 1.0;      // cumulative new-direction yaw that counts as a response
    private static final long TIMEOUT_MS = 700;          // no response by now -> slow sample
    private static final long MAX_GAP_MS = 120;          // rotation packet gap that invalidates a measurement (lag)
    private static final int MAX_PING = 250;

    private static final long FAST_MS = 110;             // ping-adjusted latency below this is "inhuman"
    private static final int WINDOW = 12;
    private static final int MIN_SAMPLES = 8;
    private static final double FAST_RATIO = 0.60;
    private static final double FLAG_BUFFER = 3.0;

    private record Inflection(long ts, double newSign, double oldSign) {}
    private record Sample(long ts, double dyaw) {}

    private static class Pending {
        final long t; final double newSign; double cumulative = 0;
        Pending(long t, double newSign) { this.t = t; this.newSign = newSign; }
    }

    // shared between main-thread sampler and packet thread
    private volatile int targetId = -1;
    private volatile long lastAttackMs = 0;
    private final AtomicBoolean samplerRunning = new AtomicBoolean(false);
    private final ConcurrentLinkedQueue<Inflection> inflections = new ConcurrentLinkedQueue<>();

    // sampler-thread-only state
    private int samplerTarget = -1;
    private boolean haveBearing, haveOmega;
    private double lastBearing, lastOmega;
    private long lastReversalMs = 0;

    // packet-thread-only state
    private final Deque<Sample> history = new ArrayDeque<>(48);
    private final Deque<Long> latencies = new ArrayDeque<>(WINDOW + 1);
    private Pending pending = null;
    private long lastRotMs = 0;

    public HeuristicL() {
        super("Aim", "L", CheckType.Heuristic, 5, CheckStatus.Mitigation);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            WrapperPlayClientInteractEntity w = new WrapperPlayClientInteractEntity(event);
            if (w.getAction() != WrapperPlayClientInteractEntity.InteractAction.ATTACK) return;

            if (w.getEntityId() != targetId) {
                pending = null;
                latencies.clear();
                inflections.clear();
            }
            targetId = w.getEntityId();
            lastAttackMs = System.currentTimeMillis();
            startSampler();
            return;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        RotationPacker rp = getProfile().getRotationPacker();
        if (rp.deltaYaw == -9e9f) return;

        long now = System.currentTimeMillis();

        // out of combat: drop everything
        if (now - lastAttackMs > COMBAT_MS) {
            pending = null;
            history.clear();
            inflections.clear();
            lastRotMs = 0;
            return;
        }

        // lag / batching makes timing meaningless
        if (lastRotMs != 0 && now - lastRotMs > MAX_GAP_MS) {
            pending = null;
        }
        lastRotMs = now;

        Sample s = new Sample(now, rp.signedDeltaYaw);
        history.addLast(s);
        while (history.size() > 40) history.removeFirst();

        if (pending != null) resolve(s);

        Inflection inf;
        while ((inf = inflections.poll()) != null) {
            startPending(inf);
        }
    }

    /** Begin measuring a response, replaying packets that arrived before the event was delivered. */
    private void startPending(Inflection inf) {
        int ping = getProfile().getPlayer().getPing();
        if (ping > MAX_PING) return;

        // pre-tracking gate: were they following the old direction?
        double pre = 0;
        for (Sample s : history) {
            if (s.ts() >= inf.ts() - PRE_WINDOW_MS && s.ts() <= inf.ts()) {
                pre += s.dyaw() * inf.oldSign();
            }
        }
        if (pre < PRE_TRACK_DEG) return;

        pending = new Pending(inf.ts(), inf.newSign());
        for (Sample s : history) {
            if (pending == null) break;
            resolve(s);
        }
    }

    private void resolve(Sample s) {
        if (pending == null || s.ts() <= pending.t) return;

        pending.cumulative += s.dyaw() * pending.newSign;
        double moved = s.dyaw() * pending.newSign;

        if (pending.cumulative >= RESPONSE_DEG && moved > 0) {
            long raw = s.ts() - pending.t;
            long adjusted = raw - getProfile().getPlayer().getPing();
            pending = null;
            record(adjusted);
        } else if (s.ts() - pending.t > TIMEOUT_MS) {
            pending = null;
            record(TIMEOUT_MS);
        }
    }

    private void record(long adjustedLatency) {
        latencies.addLast(adjustedLatency);
        while (latencies.size() > WINDOW) latencies.removeFirst();

        if (latencies.size() < MIN_SAMPLES) return;

        int fast = 0;
        for (long l : latencies) if (l < FAST_MS) fast++;
        double ratio = fast / (double) latencies.size();

        debug(""+ratio);

        if (ratio >= FAST_RATIO) {
            if (increaseBuffer(1.0) >= FLAG_BUFFER) {
                flag(String.format("fast=%d/%d ratio=%.2f last=%dms", fast, latencies.size(), ratio, adjustedLatency));
                resetBuffer();
                latencies.clear();
            }
        } else {
            decreaseBuffer(0.5);
        }
    }

    // ------------------------------------------------------------------
    // Main-thread sampler: target bearing -> inflection events
    // ------------------------------------------------------------------

    private void startSampler() {
        if (!samplerRunning.compareAndSet(false, true)) return;

        Bukkit.getScheduler().runTask(Alwyn.instance, () -> new BukkitRunnable() {
            @Override
            public void run() {
                Player p = getProfile().getPlayer();
                long now = System.currentTimeMillis();

                if (p == null || !p.isOnline() || now - lastAttackMs > COMBAT_MS) {
                    haveBearing = haveOmega = false;
                    samplerRunning.set(false);
                    cancel();
                    return;
                }

                int id = targetId;
                if (id != samplerTarget) {
                    samplerTarget = id;
                    haveBearing = haveOmega = false;
                    lastReversalMs = 0;
                }

                Entity t = SpigotReflectionUtil.getEntityById(p.getWorld(), id);
                if (t == null || t.isDead()) {
                    haveBearing = haveOmega = false;
                    return;
                }

                Location eye = p.getEyeLocation();
                Location tl = t.getLocation();
                double dx = tl.getX() - eye.getX();
                double dz = tl.getZ() - eye.getZ();

                if (Math.hypot(dx, dz) < MIN_DIST) {
                    haveBearing = haveOmega = false;
                    return;
                }

                // same convention as Minecraft yaw (increases clockwise)
                double bearing = Math.toDegrees(Math.atan2(-dx, dz));

                if (haveBearing) {
                    double omega = RotationPacker.wrapAngleTo180((float) (bearing - lastBearing));

                    if (haveOmega
                            && Math.abs(omega) >= MIN_OMEGA
                            && Math.abs(lastOmega) >= MIN_OMEGA
                            && Math.signum(omega) != Math.signum(lastOmega)) {

                        // only isolated reversals are measurable
                        if (lastReversalMs == 0 || now - lastReversalMs >= ISOLATION_MS) {
                            inflections.add(new Inflection(now, Math.signum(omega), Math.signum(lastOmega)));
                        }
                        lastReversalMs = now;
                    }

                    lastOmega = omega;
                    haveOmega = true;
                }

                lastBearing = bearing;
                haveBearing = true;
            }
        }.runTaskTimer(Alwyn.instance, 1L, 1L));
    }
}