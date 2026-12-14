package me.bbb908.alwyn.Util;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.PlayerData.Profile;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.awt.*;

public class FlagUtil {

    public static void sendFlagMessage(Check check, @Nullable String verbose, Profile profile) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("alwyn.alerts")
                    && (Alwyn.instance.alertManager == null
                    || Alwyn.instance.alertManager.isEnabled(player))) {

                String flagsMessage = (check.checkStatus == CheckStatus.Active) ? " §f"+((int) Math.ceil(check.flags))+"§c/§f"+check.maxFlags : ((check.checkStatus == CheckStatus.Mitigation) ? " §f[§cMitigation§f]" : " §f[§cExperimental§f]");

                TextComponent msg = new TextComponent("§cAlwyn §0» §c"+profile.getPlayer().getName()+" §fflagged §c"+check.checkType.name()+flagsMessage);

                String[] hoverMessage = {
                        "§c *** Player ***",
                        "§cPing: §f" + profile.getPlayer().getPing(),
                        "",
                        "§c *** Check ***",
                        "§cVerbose: §f" + verbose,
                        "§cCheckType: §f" + check.checkName + " " + check.checkClass
                };

                String hoverText = String.join("\n", hoverMessage);

                HoverEvent hoverEvent = new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hoverText));

                msg.setHoverEvent(hoverEvent);

                player.sendMessage(msg);
            }
        }
    }

}
