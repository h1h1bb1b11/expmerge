package com.expmerge;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /xpm 命令：reload / stats / merge / toggle / status / help。 */
public final class ExpCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB_COMMANDS = List.of("reload", "stats", "merge", "toggle", "status", "help");

    private final ExpMergePlugin plugin;

    ExpCommand(ExpMergePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("expmerge.admin")) {
            send(sender, Lang.tr("no-permission"));
            return true;
        }

        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> reload(sender);
            case "stats" -> stats(sender);
            case "merge" -> merge(sender, args);
            case "toggle" -> toggle(sender);
            case "status" -> status(sender);
            case "help" -> help(sender);
            default -> send(sender, Lang.tr("unknown"));
        }
        return true;
    }

    private void reload(CommandSender sender) {
        plugin.reloadAll();
        String message = plugin.getConfig().getString("reload-message", "");
        if (message == null || message.isBlank()) {
            message = Lang.tr("reloaded", "language", Lang.language());
        }
        send(sender, message);
    }

    private void stats(CommandSender sender) {
        Stats stats = plugin.getStats();
        String millis = String.format(Locale.ROOT, "%.2f", plugin.getService().lastScanMillis());
        for (String line : Lang.trList("stats",
                "merges", stats.sessionMerges(),
                "orbs", stats.sessionOrbs(),
                "exp", stats.sessionExp(),
                "tmerges", stats.totalMerges(),
                "torbs", stats.totalOrbs(),
                "texp", stats.totalExp(),
                "cycles", stats.cycles(),
                "ms", millis)) {
            send(sender, line);
        }
    }

    private void merge(CommandSender sender, String[] args) {
        World world = null;
        if (args.length > 1) {
            world = Bukkit.getWorld(args[1]);
            if (world == null) {
                send(sender, Lang.tr("world-not-found", "world", args[1]));
                return;
            }
        }
        int[] result = plugin.getService().mergeNow(world);
        send(sender, Lang.tr("merge-done", "merges", result[0], "orbs", result[1]));
    }

    private void toggle(CommandSender sender) {
        MergeService service = plugin.getService();
        boolean enable = !service.isEnabled();
        service.setEnabled(enable);
        send(sender, Lang.tr(enable ? "toggled-on" : "toggled-off"));
    }

    private void status(CommandSender sender) {
        Settings settings = plugin.getSettings();
        send(sender, Lang.tr("status",
                "state", Lang.tr(plugin.getService().isEnabled() ? "state-on" : "state-off"),
                "mode", settings.mode,
                "radius", String.format(Locale.ROOT, "%.1f", settings.radius),
                "interval", settings.checkInterval,
                "ms", String.format(Locale.ROOT, "%.2f", plugin.getService().lastScanMillis()),
                "pulls", plugin.getService().pendingPulls()));
    }

    private void help(CommandSender sender) {
        for (String line : Lang.trList("help", "version", plugin.getPluginMeta().getVersion())) {
            send(sender, line);
        }
    }

    private static void send(CommandSender sender, String message) {
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', Lang.prefix() + message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("expmerge.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUB_COMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("merge")) {
            List<String> names = new ArrayList<>();
            for (World world : Bukkit.getWorlds()) {
                names.add(world.getName());
            }
            return filter(names, args[1]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(value);
            }
        }
        return result;
    }
}
