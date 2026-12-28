package me.bbb908.alwyn.Managers;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks and applies active mitigations for players.
 *
 * <ul>
 *     <li>Attack mitigation scales incoming attack damage and horizontal knockback
 *     by the configured reduction percentage until it expires.</li>
 *     <li>Block placement mitigation cancels placement packets until it expires and
 *     sets the player back to the centre of the last block they stood on.</li>
 * </ul>
 *
 * Durations never stack: applying a mitigation while one is active keeps the
 * longer remaining duration instead of adding the new duration on top.
 */
public final class MitigationManager implements Listener {

    private static final long VELOCITY_WINDOW_MS = 1000L;

    private final Alwyn plugin;
    private final Map<UUID, PlayerMitigation> mitigations = new ConcurrentHashMap<>();
    private final Map<Integer, VelocityReduction> velocityReductions = new ConcurrentHashMap<>();

    public MitigationManager(Alwyn plugin) {
        this.plugin = plugin;
    }

    /**
     * Applies an attack mitigation.
     *
     * @param profile                  the attacking player's profile
     * @param damageReductionPercent   reduction to apply: use a 0.0-1.0 fraction
     *                                 (e.g. 0.5 = 50%) or a 1-100 percentage
     * @param durationMillis           how long the mitigation remains active
     */
    public void mitigateAttack(Profile profile, double damageReductionPercent, long durationMillis) {
        if (profile == null || profile.getPlayer() == null || durationMillis <= 0L) {
            return;
        }

        if (!Double.isFinite(damageReductionPercent)) {
            return;
        }

        // Accept both fraction style (0.25 = 25%) and percentage style (25 = 25%).
        double reduction = damageReductionPercent <= 1.0
                ? damageReductionPercent
                : damageReductionPercent / 100.0;
        reduction = Math.max(0.0, Math.min(1.0, reduction));
        if (reduction <= 0.0) {
            return;
        }

        PlayerMitigation mitigation = mitigations.computeIfAbsent(
                profile.getPlayer().getUniqueId(), ignored -> new PlayerMitigation());
        long now = System.currentTimeMillis();
        long newExpiry = now + durationMillis;

        synchronized (mitigation) {
            if (now >= mitigation.attackUntil) {
                mitigation.attackUntil = newExpiry;
                mitigation.attackReduction = reduction;
            } else {
                // Do not stack durations; keep the longest remaining time and
                // the strongest reduction applied during this window.
                mitigation.attackUntil = Math.max(mitigation.attackUntil, newExpiry);
                mitigation.attackReduction = Math.max(mitigation.attackReduction, reduction);
            }
        }
    }

    /**
     * Applies a block placement mitigation and sets the player back to the
     * centre of the last block they stood on.
     *
     * @param profile        the player's profile
     * @param durationMillis how long block placements remain blocked
     */
    public void mitigateBlockPlacement(Profile profile, long durationMillis) {
        if (profile == null || profile.getPlayer() == null || durationMillis <= 0L) {
            return;
        }

        PlayerMitigation mitigation = mitigations.computeIfAbsent(
                profile.getPlayer().getUniqueId(), ignored -> new PlayerMitigation());
        long now = System.currentTimeMillis();
        long newExpiry = now + durationMillis;

        synchronized (mitigation) {
            // Do not stack durations; keep the longest remaining time.
            mitigation.blockPlaceUntil = Math.max(mitigation.blockPlaceUntil, newExpiry);
        }

        setbackToLastGroundBlockCentre(profile);
    }

    public double getAttackReduction(UUID uuid) {
        AttackSnapshot snapshot = getAttackSnapshot(uuid, System.currentTimeMillis());
        return snapshot.reduction();
    }

    private AttackSnapshot getAttackSnapshot(UUID uuid, long now) {
        if (uuid == null) {
            return AttackSnapshot.NONE;
        }

        PlayerMitigation mitigation = mitigations.get(uuid);
        if (mitigation == null) {
            return AttackSnapshot.NONE;
        }

        synchronized (mitigation) {
            if (mitigation.attackUntil <= now || mitigation.attackReduction <= 0.0) {
                mitigation.attackReduction = 0.0;
                return AttackSnapshot.NONE;
            }
            return new AttackSnapshot(mitigation.attackReduction, mitigation.attackUntil);
        }
    }

    private boolean isBlockPlaceMitigated(UUID uuid, long now) {
        if (uuid == null) {
            return false;
        }

        PlayerMitigation mitigation = mitigations.get(uuid);
        if (mitigation == null) {
            return false;
        }

        synchronized (mitigation) {
            return mitigation.blockPlaceUntil > now;
        }
    }

    /**
     * Called after checks have processed an incoming packet. Enforces active
     * block placement mitigation and binds attack mitigations to the attacked
     * entity so its outgoing knockback can be reduced.
     */
    public void processClientPacket(PacketReceiveEvent event, Profile profile) {
        if (profile == null || profile.getPlayer() == null) {
            return;
        }

        UUID uuid = profile.getPlayer().getUniqueId();
        long now = System.currentTimeMillis();

        if (!event.isCancelled() && isBlockPlaceMitigated(uuid, now)
                && PacketCategoryUtil.isBlockPlacePacket(event)) {
            event.setCancelled(true);
            return;
        }

        if (event.isCancelled() || !PacketCategoryUtil.isAttackPacket(event)) {
            return;
        }

        AttackSnapshot snapshot = getAttackSnapshot(uuid, now);
        if (snapshot.reduction() <= 0.0) {
            return;
        }

        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        long expiresAt = Math.min(snapshot.until(), now + VELOCITY_WINDOW_MS);
        addVelocityReduction(packet.getEntityId(), snapshot.reduction(), expiresAt, now);
    }

    private void addVelocityReduction(int entityId, double reduction, long expiresAt, long now) {
        velocityReductions.compute(entityId, (ignored, existing) -> {
            if (existing == null || existing.expiresAt() < now) {
                return new VelocityReduction(reduction, expiresAt);
            }
            return new VelocityReduction(
                    Math.max(existing.reduction(), reduction),
                    Math.max(existing.expiresAt(), expiresAt));
        });
    }

    /**
     * Called for outgoing server packets before profiles read them, reducing
     * horizontal knockback for mitigated attacks.
     */
    public void processServerPacket(PacketSendEvent event) {
        if (event.isCancelled() || velocityReductions.isEmpty()) {
            return;
        }

        if (event.getPacketType() != PacketType.Play.Server.ENTITY_VELOCITY) {
            return;
        }

        WrapperPlayServerEntityVelocity wrapper = new WrapperPlayServerEntityVelocity(event);
        int entityId = wrapper.getEntityId();
        VelocityReduction reduction = velocityReductions.get(entityId);
        if (reduction == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if (reduction.expiresAt() < now) {
            velocityReductions.remove(entityId, reduction);
            return;
        }

        if (reduction.reduction() <= 0.0) {
            return;
        }

        Vector3d velocity = wrapper.getVelocity();
        double factor = 1.0 - reduction.reduction();
        wrapper.setVelocity(new Vector3d(
                velocity.x * factor,
                velocity.y,
                velocity.z * factor
        ));
        event.markForReEncode(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        UUID attackerUuid = resolveAttacker(event.getDamager());
        if (attackerUuid == null) {
            return;
        }

        double reduction = getAttackReduction(attackerUuid);
        if (reduction <= 0.0) {
            return;
        }

        if (reduction >= 1.0) {
            event.setCancelled(true);
            return;
        }

        event.setDamage(event.getDamage() * (1.0 - reduction));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        mitigations.remove(player.getUniqueId());
        velocityReductions.remove(player.getEntityId());
    }

    private void setbackToLastGroundBlockCentre(Profile profile) {
        Player player = profile.getPlayer();
        if (player == null) {
            return;
        }

        MovementPacker movementPacker = profile.getMovementPacker();
        MovementPacker.MoveData ground = movementPacker.lastGroundPosition;
        if (ground == null) {
            ground = movementPacker.lastPosition;
        }
        if (ground == null) {
            ground = movementPacker.currentPosition;
        }
        if (ground == null) {
            return;
        }

        double centreX = Math.floor(ground.x) + 0.5;
        double centreY = ground.y;
        double centreZ = Math.floor(ground.z) + 0.5;
        UUID uuid = player.getUniqueId();

        Bukkit.getScheduler().runTask(plugin, () -> {
            Player online = Bukkit.getPlayer(uuid);
            if (online == null || !online.isOnline()) {
                return;
            }

            Location current = online.getLocation();
            Location target = new Location(
                    online.getWorld(),
                    centreX,
                    centreY,
                    centreZ,
                    current.getYaw(),
                    current.getPitch()
            );
            online.teleport(target);

            Profile currentProfile = plugin.getProfileFromPlayer(online);
            if (currentProfile != null) {
                currentProfile.getMovementPacker().processTeleport(new MovementPacker.MoveData(
                        centreX,
                        centreY,
                        centreZ,
                        true,
                        current.getYaw(),
                        current.getPitch()
                ));
            }
        });
    }

    private static UUID resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player.getUniqueId();
        }
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            return shooter.getUniqueId();
        }
        return null;
    }

    private static final class PlayerMitigation {
        private long attackUntil;
        private double attackReduction;
        private long blockPlaceUntil;
    }

    private record AttackSnapshot(double reduction, long until) {
        private static final AttackSnapshot NONE = new AttackSnapshot(0.0, 0L);
    }

    private record VelocityReduction(double reduction, long expiresAt) {
    }
}
