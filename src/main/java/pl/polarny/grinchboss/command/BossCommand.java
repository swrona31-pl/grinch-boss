package pl.polarny.grinchboss.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.polarny.grinchboss.GrinchBossPlugin;

import java.util.List;
import java.util.stream.Stream;

public class BossCommand implements CommandExecutor, TabCompleter {

    private final GrinchBossPlugin plugin;

    public BossCommand(GrinchBossPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sender.sendMessage(plugin.render("<gray>/grinchboss <green><spawn|killall|reload></green></gray>"));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "spawn" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(plugin.render("<red>Tylko gracz może przywołać Grincha.</red>"));
                    return true;
                }
                boolean ok = plugin.getBossManager().spawn(player.getLocation());
                if (!ok) {
                    sender.sendMessage(plugin.msg("already-alive"));
                }
            }
            case "killall" -> {
                if (!plugin.getBossManager().isAlive()) {
                    sender.sendMessage(plugin.msg("not-alive"));
                    return true;
                }
                plugin.getBossManager().killAll();
                sender.sendMessage(plugin.render("<green>Grinch usunięty.</green>"));
            }
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage(plugin.msg("reloaded"));
            }
            default -> sender.sendMessage(plugin.render("<red>Nieznana komenda.</red>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return Stream.of("spawn", "killall", "reload")
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
