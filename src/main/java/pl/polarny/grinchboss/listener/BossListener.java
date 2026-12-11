package pl.polarny.grinchboss.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.projectiles.ProjectileSource;
import pl.polarny.grinchboss.GrinchBossPlugin;
import pl.polarny.grinchboss.boss.BossManager;

public class BossListener implements Listener {

    private final GrinchBossPlugin plugin;
    private final BossManager manager;

    public BossListener(GrinchBossPlugin plugin) {
        this.plugin = plugin;
        this.manager = plugin.getBossManager();
    }

    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        // Boss hits a player -> use configured boss damage.
        if (manager.isBoss(event.getDamager()) && event.getEntity() instanceof Player) {
            event.setDamage(plugin.getConfig().getDouble("boss.damage", 7.0));
            return;
        }

        // Player (or their projectile) hits the boss -> record damage + refresh.
        if (manager.isBoss(event.getEntity())) {
            Player attacker = resolvePlayer(event.getDamager());
            if (attacker != null) {
                manager.recordDamage(attacker, event.getFinalDamage());
            }
            Bukkit.getScheduler().runTask(plugin, manager::onBossDamaged);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (manager.isBoss(event.getEntity())) {
            event.getDrops().clear();      // custom loot only
            event.setDroppedExp(0);
            manager.onBossDeath();
        }
    }

    @EventHandler
    public void onCombust(EntityCombustEvent event) {
        if (manager.isBoss(event.getEntity())
                && !plugin.getConfig().getBoolean("boss.burns-in-daylight", false)) {
            event.setCancelled(true);
        }
    }

    private Player resolvePlayer(org.bukkit.entity.Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player p) {
                return p;
            }
        }
        return null;
    }
}
