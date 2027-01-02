package me.bbb908.alwyn.Commands.impl;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Commands.SubCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;

public final class AlertsCommand extends SubCommand {

    @Override
    public @NotNull String name() {
        return "alerts";
    }

    @Override
    public @NotNull String usage() {
        return "/alwyn alerts";
    }

    @Override
    public @NotNull String description() {
        return "toggle your alerts";
    }

    @Override
    public boolean canUse(@NotNull CommandSender sender) {
        return sender.hasPermission("alwyn.alerts") || sender.hasPermission("alwyn.command");
    }

    @Override
    public void execute(@NotNull CommandSender sender, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(PREFIX + "§cOnly players can toggle alerts.");
            return;
        }

        boolean enabled = Alwyn.instance.alertManager.toggle(player);
        player.sendMessage(PREFIX + (enabled ? "§aAlerts enabled." : "§cAlerts disabled."));
    }
}
