package me.bbb908.alwyn.Checks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.impl.Clicks.*;
import me.bbb908.alwyn.Checks.impl.Heuristic.*;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryDelay;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryDelay2;
import me.bbb908.alwyn.Checks.impl.Inventory.InventoryMove;
import me.bbb908.alwyn.Checks.impl.Rotation.AimCloud;
import me.bbb908.alwyn.Checks.impl.Rotation.AimFlash;
import me.bbb908.alwyn.Checks.impl.Scaffold.*;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.BedrockUtil;
import me.bbb908.alwyn.Util.CheckCategories.CheckCategoryUtil;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CheckManager {

    public HashMap<Profile, List<Check>> checkList = new HashMap<>();

    private final CheckSettingsManager checkSettingsManager;

    public void createChecksForProfile(Profile profile) {

        List<Check> checks = createCheckInstances();
        boolean bedrock = BedrockUtil.isBedrockPlayer(profile.getPlayer());
        checks.removeIf(check -> bedrock ? check.isBedrockExempt() : check.isBedrockOnly());

        for (Check check : checks) {
            check.setProfile(profile);
            checkSettingsManager.apply(check);
            if (bedrock && check.checkType != CheckType.Scaffold) {
                check.checkStatus = CheckStatus.Experimental;
            }
        }

        checkList.put(profile, checks);

    }

    public static List<Check> createCheckInstances() {

        CheckListBuilder checkListBuilder = new CheckListBuilder();

        checkListBuilder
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

                .addCheck(new AimCloud())
                .addCheck(new AimFlash())

                .addCheck(new ScaffoldConstant())
                .addCheck(new ScaffoldPitch())
                .addCheck(new ScaffoldRots())
                .addCheck(new ScaffoldTiming())
                .addCheck(new ScaffoldConsistency())
                .addCheck(new ScaffoldCursor())
                .addCheck(new ScaffoldKinematics())
                .addCheck(new ScaffoldRepetition())
                .addCheck(new ScaffoldFlick())
                .addCheck(new ScaffoldOverlap())
                .addCheck(new ScaffoldPattern())
                .addCheck(new ScaffoldRightClick())

                .addCheck(new InventoryDelay())
                .addCheck(new InventoryDelay2())
                .addCheck(new InventoryMove())

                .addCheck(new ClicksA())
                .addCheck(new ClicksB())
                .addCheck(new ClicksC())
                .addCheck(new ClicksD())
                .addCheck(new ClicksE())
                .addCheck(new ClicksF())
                .addCheck(new ClicksG())
                .addCheck(new ClicksH())
                .addCheck(new ClicksI())
                .addCheck(new ClicksJ())
                .addCheck(new ClicksK())
                .addCheck(new ClicksL())
                .addCheck(new ClicksM())
                .addCheck(new ClicksN())
                .addCheck(new ClicksO())
                .addCheck(new ClicksP())
                .addCheck(new ClicksQ())
                .addCheck(new ClicksR())
                .addCheck(new ClicksS())
                .addCheck(new ClicksT())
                .addCheck(new ClicksU())
                .addCheck(new ClicksV())
                .addCheck(new ClicksW())
                .addCheck(new ClicksX())
                .addCheck(new ClicksY())
                .addCheck(new ClicksZ())
                .addCheck(new ClicksAA());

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
        },(60*5)*20,(60*5)*20);
    }

    public void reloadCheckSettings() {
        checkSettingsManager.reload(createCheckInstances());

        for (Map.Entry<Profile, List<Check>> entry : checkList.entrySet()) {
            List<Check> checks = entry.getValue();
            checkSettingsManager.applyAll(checks);
            boolean bedrock = BedrockUtil.isBedrockPlayer(entry.getKey().getPlayer());
            for (Check check : checks) {
                if (bedrock && check.checkType != CheckType.Scaffold) {
                    check.checkStatus = CheckStatus.Experimental;
                }
                if (check instanceof AimFlash) {
                    ((AimFlash) check).reloadSettings(Alwyn.instance.getConfig());
                }
            }
        }
    }

    public CheckSettingsManager getCheckSettingsManager() {
        return checkSettingsManager;
    }

    public List<Check> getChecksForProfile(Profile profile) {
        return checkList.get(profile);
    }

    public void resetChecksForProfile(Profile profile) {
        List<Check> checks = checkList.get(profile);
        if (checks == null) {
            return;
        }

        for (Check check : checks) {
            check.resetForRespawn();
        }
    }

    public void processPacket(PacketReceiveEvent event,Profile profile) {

        if (profile==null || profile.getMovementPacker().hasTeleportedRecently()) return;

        List<Check> checks = checkList.get(profile);
        if (checks == null) return;

        boolean bedrock = BedrockUtil.isBedrockPlayer(profile.getPlayer());

        if (PacketCategoryUtil.isMovementPacket(event.getPacketType())) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Motion
                        && shouldProcess(check, bedrock)) {
                    check.processPacket(event);
                }
            }
        }

        if (PacketCategoryUtil.isRotationPacket(event.getPacketType())
                || PacketCategoryUtil.isAttackPacket(event)) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Rotation
                        && shouldProcess(check, bedrock)) {
                    check.processPacket(event);
                }
            }
        }

        if (PacketCategoryUtil.isBlockPlacePacket(event)
                || PacketCategoryUtil.isFlyingPacket(event.getPacketType())) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Scaffold
                        && shouldProcess(check, bedrock)) {
                    check.processPacket(event);
                }
            }
        } else if (PacketCategoryUtil.isInventoryClick(event)) {
            for (Check check : checks) {
                if (check.enabled && check.checkType == CheckType.Inventory
                        && shouldProcess(check, bedrock)) {
                    check.processPacket(event);
                }
            }
        }

        for (Check check : checks) {
            if (check.enabled && CheckCategoryUtil.isPacketCheck(check.checkType)
                    && shouldProcess(check, bedrock)) {
                check.processPacket(event);
            }
        }
    }

    private static boolean shouldProcess(Check check, boolean bedrock) {
        if (bedrock) {
            return !check.isBedrockExempt();
        }
        return !check.isBedrockOnly();

    }

}
