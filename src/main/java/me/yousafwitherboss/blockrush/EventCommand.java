package me.yousafwitherboss.blockrush;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EventCommand implements TabExecutor {

    private static final List<String> PLAYER = List.of("join", "leave");
    private static final List<String> HOST = List.of("start", "stop", "addall", "stage", "time", "setspectate", "status", "reload");

    private final BlockRush plugin;

    EventCommand(BlockRush plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        boolean host = sender.hasPermission("blockrush.host");
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (HOST.contains(action) && !host) {
            say(sender, "no-permission");
            return true;
        }

        switch (action) {
            case "join" -> join(sender);
            case "leave" -> {
                if (sender instanceof Player player) {
                    say(sender, plugin.game().leave(player) ? "left" : "not-in");
                }
            }
            case "start" -> plugin.game().start(sender);
            case "stop" -> say(sender, plugin.game().stop() ? "stopped" : "not-running");
            case "addall" -> addAll(sender);
            case "stage" -> stage(sender, args);
            case "time" -> time(sender, args);
            case "setspectate" -> {
                if (sender instanceof Player player) {
                    plugin.arena().setSpectate(player.getLocation());
                    say(sender, "spectate-saved");
                }
            }
            case "status" -> sender.sendMessage(plugin.game().status());
            case "reload" -> {
                plugin.reload();
                say(sender, "reloaded");
            }
            default -> {
                say(sender, "help");
                if (host) {
                    say(sender, "help-host");
                }
            }
        }
        return true;
    }

    private void join(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("blockrush.play")) {
            say(sender, "no-permission");
        } else if (plugin.game().isRunning()) {
            say(sender, "running");
        } else if (plugin.game().join(player)) {
            say(sender, "joined", Placeholder.unparsed("count", String.valueOf(plugin.game().waitingCount())));
        } else {
            say(sender, "already-in");
        }
    }

    private void addAll(CommandSender sender) {
        if (plugin.game().isRunning()) {
            say(sender, "running");
            return;
        }
        int added = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player != sender && player.hasPermission("blockrush.play") && plugin.game().join(player)) {
                added++;
            }
        }
        say(sender, "added-all", Placeholder.unparsed("count", String.valueOf(added)));
    }

    private void stage(CommandSender sender, String[] args) {
        String name = args.length < 2 ? "" : args[1];
        Stage stage = plugin.settings().stage(name);
        if (stage == null && !name.equalsIgnoreCase("auto")) {
            say(sender, "bad-stage", Placeholder.unparsed("list", String.join(", ", stageNames())));
            return;
        }
        plugin.game().forceStage(stage == null ? null : stage.name());
        say(sender, "stage-set", Placeholder.unparsed("stage", stage == null ? "auto" : stage.name()));
    }

    private void time(CommandSender sender, String[] args) {
        String value = args.length < 2 ? "" : args[1];
        double seconds = 0;
        if (!value.equalsIgnoreCase("auto")) {
            try {
                seconds = Double.parseDouble(value);
            } catch (NumberFormatException e) {
                seconds = -1;
            }
            if (!(seconds >= 0.5 && seconds <= 60)) {
                say(sender, "bad-number");
                return;
            }
        }
        plugin.game().forceSeconds(seconds);
        say(sender, "time-set", Placeholder.unparsed("time", seconds == 0 ? "auto" : seconds + "s"));
    }

    private List<String> stageNames() {
        return plugin.settings().stages.stream().map(Stage::name).toList();
    }

    private void say(CommandSender sender, String key, TagResolver... tags) {
        sender.sendMessage(plugin.settings().chat(key, tags));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        boolean host = sender.hasPermission("blockrush.host");
        if (args.length == 1) {
            options.addAll(PLAYER);
            if (host) {
                options.addAll(HOST);
            }
        } else if (args.length == 2 && host) {
            if (args[0].equalsIgnoreCase("stage")) {
                options.addAll(stageNames());
                options.add("auto");
            } else if (args[0].equalsIgnoreCase("time")) {
                options.addAll(List.of("5", "4", "3", "2", "auto"));
            }
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }
}
