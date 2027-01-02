package me.bbb908.alwyn.Checks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Util.FlagUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public abstract class Check {
    public String checkName;
    public String checkClass;
    public CheckType checkType;
    public double flags = 0;
    public volatile int maxFlags;
    public volatile boolean enabled = true;
    private Profile profile;
    public volatile CheckStatus checkStatus;

    double buffer = 0;

    public Check(String checkName, String checkClass, CheckType checkType, int maxFlags, CheckStatus checkStatus) {
        this.checkName = checkName;
        this.checkClass = checkClass;
        this.checkType = checkType;
        this.maxFlags = maxFlags;
        this.checkStatus = checkStatus;
    }

    public Profile getProfile() {
        return profile;
    }

    public void setProfile(Profile profile) {
        this.profile = profile;
    }

    /**
     * Whether this check should be skipped entirely for Bedrock/Floodgate players.
     */
    public boolean isBedrockExempt() {
        return checkType == CheckType.Scaffold;
    }

    /**
     * Whether this check should only run for Bedrock/Floodgate players.
     */
    public boolean isBedrockOnly() {
        return checkType == CheckType.Heuristic;
    }

    public void resetFlags() {
        buffer = 0;
        flags = 0;
    }

    public void decreaseBuffer(double d) {
        buffer -= d;

        if (buffer < 0) {
            buffer = 0;
        }
    }

    public double getBuffer() {
        return buffer;
    }

    public void setback() {
        Bukkit.getScheduler().runTask(Alwyn.instance, new Runnable() {
            @Override
            public void run() {
                profile.getPlayer().teleport(new Location(
                        profile.getPlayer().getWorld(),
                        profile.getMovementPacker().lastPosition.x,
                        profile.getMovementPacker().lastPosition.y,
                        profile.getMovementPacker().lastPosition.z,
                        profile.getMovementPacker().lastPosition.yaw,
                        profile.getMovementPacker().lastPosition.pitch
                ));
            }
        });
    }

    public void flag(@Nullable String verbose) {
        if (!enabled) {
            return;
        }

        if (verbose == null) verbose="";

        FlagUtil.sendFlagMessage(this,verbose,profile);

        if (checkStatus == CheckStatus.Active) {
            flags += 1;

            if (flags >= maxFlags) {
                flags = 0;
                runMaxFlagsCommand();
            }
        }

    }

    public void mitigateAttack(double damageReductionPercent, long durationMillis) {
        if (Alwyn.instance.mitigationManager != null && profile != null) {
            Alwyn.instance.mitigationManager.mitigateAttack(
                    profile, damageReductionPercent, durationMillis);
        }
    }

    public void mitigateBlockPlacement(long durationMillis) {
        if (Alwyn.instance.mitigationManager != null && profile != null) {
            Alwyn.instance.mitigationManager.mitigateBlockPlacement(profile, durationMillis);
        }
    }

    private void runMaxFlagsCommand() {
        if (profile == null || profile.getPlayer() == null || !profile.getPlayer().isOnline()) {
            return;
        }

        if (Alwyn.instance.checkManager == null || Alwyn.instance.punishmentManager == null) {
            return;
        }

        CheckSettingsManager settingsManager = Alwyn.instance.checkManager.getCheckSettingsManager();
        List<String> commands = settingsManager.getMaxFlagsCommands();
        if (commands.isEmpty()) {
            return;
        }

        Player player = profile.getPlayer();
        String playerName = player.getName();
        String reason = checkType.name() + " " + checkName + " " + checkClass;
        List<String> formattedCommands = new ArrayList<>();
        for (String command : commands) {
            String formatted = command.trim();
            if (formatted.startsWith("/")) {
                formatted = formatted.substring(1);
            }

            formatted = formatted
                    .replace("%player%", playerName)
                    .replace("%uuid%", player.getUniqueId().toString())
                    .replace("%check%", checkName + " " + checkClass)
                    .replace("%class%", getClass().getSimpleName())
                    .replace("%type%", checkType.name())
                    .replace("%flags%", Integer.toString(maxFlags))
                    .replace("%reason%", reason);

            if (!formatted.isBlank()) {
                formattedCommands.add(formatted);
            }
        }

        if (formattedCommands.isEmpty()) {
            return;
        }

        java.util.UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTask(Alwyn.instance,
                () -> Alwyn.instance.punishmentManager.punish(uuid, playerName, reason, formattedCommands));
    }

    public void debug(String msg) {
        profile.getPlayer().sendMessage("§f[§cDebug§f] §7"+msg);
    }

    public double increaseBuffer(double a) {
        buffer += a;

        return buffer;
    }

    public void resetBuffer() {
        buffer = 0;
    }

    public void resetForRespawn() {
        resetBuffer();
    }

    public abstract void processPacket(PacketReceiveEvent event);
}
