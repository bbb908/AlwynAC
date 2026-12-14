package me.bbb908.alwyn.Checks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.impl.Clicks.*;
import me.bbb908.alwyn.Checks.impl.Heuristic.*;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryDelay;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryDelay2;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryMove;
import me.bbb908.alwyn.Checks.impl.Rotation.AimCloud;
import me.bbb908.alwyn.Checks.impl.Scaffold.*;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.CheckCategories.CheckCategoryUtil;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class CheckManager {

    public HashMap<Profile, List<Check>> checkList = new HashMap<>();

    private final CheckSettingsManager checkSettingsManager;

    public void createChecksForProfile(Profile profile) {

        List<Check> checks = createCheckInstances();

        for (Check check : checks) {
            check.setProfile(profile);
            checkSettingsManager.apply(check);
        }

        checkList.put(profile, checks);

    }

    public static List<Check> createCheckInstances() {

        CheckListBuilder checkListBuilder = new CheckListBuilder();

        checkListBuilder
                // Heuristics
                .addCheck(new HeuristicA())
                .addCheck(new HeuristicB())
                .addCheck(new HeuristicC())
                .addCheck(new HeuristicD())
                .addCheck(new HeuristicE())
                .addCheck(new HeuristicF())
                .addCheck(new HeuristicG())
                .addCheck(new HeuristicH())
                .addCheck(new HeuristicI())
                .addCheck(new HeuristicJ())
                .addCheck(new HeuristicK())
                .addCheck(new HeuristicL())
                .addCheck(new HeuristicM())
                .addCheck(new HeuristicN())
                .addCheck(new HeuristicO())
                .addCheck(new HeuristicP())
                .addCheck(new HeuristicQ())
                .addCheck(new HeuristicR())
                .addCheck(new HeuristicS())
                .addCheck(new HeuristicT())
                .addCheck(new HeuristicV())
                .addCheck(new HeuristicW())
                .addCheck(new HeuristicX())
                .addCheck(new HeuristicY())
                .addCheck(new HeuristicZ())
                .addCheck(new HeuristicAA())
                .addCheck(new HeuristicAB())
                .addCheck(new HeuristicAC())
                .addCheck(new HeuristicAD())
                .addCheck(new HeuristicAE())
                .addCheck(new HeuristicAF())
                .addCheck(new HeuristicAG())
                .addCheck(new HeuristicAH())
                .addCheck(new HeuristicAI())

                // Rotation
                .addCheck(new AimCloud())

                // Scaffold
                .addCheck(new ScaffoldConstant())
                .addCheck(new ScaffoldPitch())
                .addCheck(new ScaffoldRots())
                .addCheck(new ScaffoldTiming())
                .addCheck(new ScaffoldConsistency())
                .addCheck(new ScaffoldCursor())
                .addCheck(new ScaffoldKinematics())

                // Inventory
                .addCheck(new InventoryDelay())
                .addCheck(new InventoryDelay2())
                .addCheck(new InventoryMove())

                // Clicks
                .addCheck(new ClicksA())
                .addCheck(new ClicksB())
                .addCheck(new ClicksC())
                .addCheck(new ClicksD());

        return checkListBuilder.getChecks();

    }

    public static class CheckListBuilder {
        public List<Check> checks = new ArrayList<>();

        public CheckListBuilder addCheck(Check check) {
            checks.add(check);
            return this;
        }

        public List<Check> getChecks() {
            return checks;
        }
    }

    public CheckManager() {
        checkSettingsManager = new CheckSettingsManager(Alwyn.instance.getDataFolder(), Alwyn.instance.getLogger());
        checkSettingsManager.reload(createCheckInstances());

        Bukkit.getScheduler().scheduleSyncRepeatingTask(Alwyn.instance, new Runnable() {
            @Override
            public void run() {

                for (Profile profile : Alwyn.instance.getProfilesList()) {
                    List<Check> checks = checkList.get(profile);
                    if (checks == null) {
                        continue;
                    }

                    for (Check check : checks) {
                        check.resetFlags();
                    }
                }

                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.hasPermission("alwyn.alerts")
                            && (Alwyn.instance.alertManager == null
                            || Alwyn.instance.alertManager.isEnabled(player))) {
                        player.sendMessage("§cAlwyn §0» §aViolations for all online players got reset");
                    }
                }

            }
        },(60*5)*20,(60*5)*20); //every 5m
    }

    public void reloadCheckSettings() {
        checkSettingsManager.reload(createCheckInstances());

        for (List<Check> checks : checkList.values()) {
            checkSettingsManager.applyAll(checks);
        }
    }

    public CheckSettingsManager getCheckSettingsManager() {
        return checkSettingsManager;
    }

    public void processPacket(PacketReceiveEvent event,Profile profile) {

        if (profile==null || profile.getMovementPacker().hasTeleportedRecently()) return;

        List<Check> checks = checkList.get(profile);
        if (checks == null) return;

        if (PacketCategoryUtil.isMovementPacket(event.getPacketType())) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Motion) {
                    check.processPacket(event);
                }
            }
        }

        // Rotation checks also see attacks so they can track combat windows and
        // apply mitigation. Position-and-rotation packets count as rotation.
        if (PacketCategoryUtil.isRotationPacket(event.getPacketType())
                || PacketCategoryUtil.isAttackPacket(event)) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Rotation) {
                    check.processPacket(event);
                }
            }
        } else if (PacketCategoryUtil.isBlockPlacePacket(event)) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Scaffold) {
                    check.processPacket(event);
                }
            }
        } else if (PacketCategoryUtil.isInventoryClick(event)) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Inventory) {
                    check.processPacket(event);
                }
            }
        }

        for (Check check : checks) {
            if (check.enabled && CheckCategoryUtil.isPacketCheck(check.checkType)) {
                check.processPacket(event);
            }
        }

    }

}
