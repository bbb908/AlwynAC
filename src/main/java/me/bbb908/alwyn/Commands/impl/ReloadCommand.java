package me.bbb908.alwyn.Commands.impl;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Commands.SubCommand;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;

public final class ReloadCommand extends SubCommand {

    @Override
    public @NotNull String name() {
        return "reload";
    }

    @Override
    public @NotNull String usage() {
        return "/alwyn reload";
    }

    @Override
    public @NotNull String description() {
        return "reload config and checks";
    }

    @Override
    public boolean canUse(@NotNull CommandSender sender) {
        return sender.hasPermission("alwyn.command");
    }

    @Override
    public void execute(@NotNull CommandSender sender, @NotNull String[] args) {
        boolean success = Alwyn.instance.reloadConfigs();
        sender.sendMessage(PREFIX + (success
                ? "§aConfiguration and checks reloaded."
                : "§cReload failed. Check the console for details."));
    }
}
