package pl.polarny.grinchboss;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.plugin.java.JavaPlugin;
import pl.polarny.grinchboss.boss.BossManager;
import pl.polarny.grinchboss.command.BossCommand;
import pl.polarny.grinchboss.listener.BossListener;

/**
 * GrinchBoss - a seasonal, fully configurable custom boss.
 *
 * Written against the Paper API using only stable, version-independent calls,
 * so a single jar runs on Paper/Spigot 1.20.x through 1.21.x.
 */
public final class GrinchBossPlugin extends JavaPlugin {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private BossManager bossManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.bossManager = new BossManager(this);

        BossCommand command = new BossCommand(this);
        getCommand("grinchboss").setExecutor(command);
        getCommand("grinchboss").setTabCompleter(command);

        getServer().getPluginManager().registerEvents(new BossListener(this), this);

        getLogger().info("GrinchBoss enabled. Ho ho... no.");
    }

    @Override
    public void onDisable() {
        if (bossManager != null) {
            bossManager.killAll();
        }
    }

    public BossManager getBossManager() {
        return bossManager;
    }

    /** Reads a message path from config and renders it via MiniMessage. */
    public Component msg(String path) {
        String raw = getConfig().getString("messages." + path, "");
        return MINI.deserialize(raw);
    }

    public Component render(String miniMessageString) {
        return MINI.deserialize(miniMessageString);
    }

    public static MiniMessage mini() {
        return MINI;
    }
}
