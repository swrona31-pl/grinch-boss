package pl.polarny.grinchboss.boss;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import pl.polarny.grinchboss.GrinchBossPlugin;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Owns the single active Grinch boss: spawning, the boss bar,
 * the ability loop, damage tracking, enrage, death rewards and cleanup.
 */
public class BossManager {

    private final GrinchBossPlugin plugin;

    public final NamespacedKey bossKey;
    public final NamespacedKey minionKey;

    private Zombie boss;
    private BossBar bossBar;
    private BukkitTask abilityTask;
    private boolean enraged;
    private double maxHealth;

    private final Map<UUID, Double> damageDealt = new HashMap<>();
    private final Set<UUID> barViewers = new HashSet<>();

    public BossManager(GrinchBossPlugin plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "grinch_boss");
        this.minionKey = new NamespacedKey(plugin, "grinch_minion");
    }

    public boolean isAlive() {
        return boss != null && !boss.isDead() && boss.isValid();
    }

    public Zombie getBoss() {
        return boss;
    }

    public boolean isBoss(Entity entity) {
        return entity != null
                && entity.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE);
    }

    public boolean isMinion(Entity entity) {
        return entity != null
                && entity.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE);
    }

    // ---------------------------------------------------------------- spawn

    public boolean spawn(Location loc) {
        if (isAlive()) {
            return false;
        }
        var cfg = plugin.getConfig();

        World world = loc.getWorld();
        if (world == null) {
            return false;
        }

        this.enraged = false;
        this.damageDealt.clear();
        this.maxHealth = cfg.getDouble("boss.health", 300.0);

        Zombie z = world.spawn(loc, Zombie.class, zombie -> {
            zombie.setCustomNameVisible(true);
            zombie.customName(plugin.render(cfg.getString("boss.name", "The Grinch")));
            zombie.setRemoveWhenFarAway(false);
            zombie.setPersistent(true);
            zombie.setShouldBurnInDay(cfg.getBoolean("boss.burns-in-daylight", false));
            zombie.setBaby(false);

            // Max health (deprecated but stable across all versions).
            zombie.setMaxHealth(maxHealth);
            zombie.setHealth(maxHealth);

            // Grinch look: green leather armour.
            dressGrinch(zombie);

            zombie.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
        });

        applySpeed(z, cfg.getDouble("boss.speed", 1.3));

        this.boss = z;

        // Boss bar.
        this.bossBar = BossBar.bossBar(
                z.customName() == null ? Component.text("The Grinch") : z.customName(),
                1.0f,
                parseColor(cfg.getString("bossbar.color", "GREEN")),
                parseOverlay(cfg.getString("bossbar.style", "SEGMENTED_10"))
        );

        startAbilityLoop();

        Bukkit.getServer().sendMessage(plugin.msg("spawn"));
        world.playSound(loc, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.5f, 0.6f);
        return true;
    }

    private void dressGrinch(Zombie zombie) {
        var eq = zombie.getEquipment();
        if (eq == null) return;
        eq.setHelmet(dyed(Material.LEATHER_HELMET, Color.GREEN));
        eq.setChestplate(dyed(Material.LEATHER_CHESTPLATE, Color.fromRGB(0x2E8B57)));
        eq.setLeggings(dyed(Material.LEATHER_LEGGINGS, Color.RED));   // santa-stolen pants
        eq.setBoots(dyed(Material.LEATHER_BOOTS, Color.GREEN));
        eq.setItemInMainHand(new ItemStack(Material.STICK));
        // Don't drop the costume as loot.
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
    }

    private ItemStack dyed(Material mat, Color color) {
        ItemStack item = new ItemStack(mat);
        if (item.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void applySpeed(Zombie z, double multiplier) {
        // Potion-based speed keeps us off the churning Attribute enum.
        int amp = Math.max(0, (int) Math.round((multiplier - 1.0) / 0.2) - 1);
        z.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, amp, true, false));
    }

    // ------------------------------------------------------------ abilities

    private void startAbilityLoop() {
        long interval = plugin.getConfig().getLong("abilities.interval-ticks", 100L);
        this.abilityTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAbilities, interval, interval);
    }

    private void tickAbilities() {
        if (!isAlive()) {
            cleanup();
            return;
        }
        refreshBossBar();

        var cfg = plugin.getConfig();
        List<Runnable> pool = new ArrayList<>();
        if (cfg.getBoolean("abilities.present-bomb.enabled", true)) pool.add(this::presentBomb);
        if (cfg.getBoolean("abilities.summon-max.enabled", true))   pool.add(this::summonMax);
        if (cfg.getBoolean("abilities.steal.enabled", true))        pool.add(this::steal);
        if (pool.isEmpty()) return;

        Collections.shuffle(pool);
        // When enraged, the Grinch fires two abilities per cycle.
        int casts = enraged ? Math.min(2, pool.size()) : 1;
        for (int i = 0; i < casts; i++) {
            pool.get(i).run();
        }
    }

    private List<Player> nearbyPlayers(int radius) {
        List<Player> out = new ArrayList<>();
        for (Entity e : boss.getNearbyEntities(radius, radius, radius)) {
            if (e instanceof Player p && p.getGameMode() == GameMode.SURVIVAL) {
                out.add(p);
            }
        }
        return out;
    }

    private void presentBomb() {
        var cfg = plugin.getConfig();
        List<Player> targets = nearbyPlayers(cfg.getInt("abilities.present-bomb.radius", 25));
        if (targets.isEmpty()) return;

        Player target = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));
        Location at = target.getLocation();
        World w = at.getWorld();
        if (w == null) return;

        w.spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1, 0), 1);
        w.spawnParticle(Particle.ITEM, at.clone().add(0, 1, 0), 30, 0.5, 0.5, 0.5,
                new ItemStack(Material.FIREWORK_ROCKET));
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 1.4f);

        target.damage(cfg.getDouble("abilities.present-bomb.damage", 6.0), boss);
        Vector push = target.getLocation().toVector().subtract(boss.getLocation().toVector())
                .setY(0.6).normalize().multiply(cfg.getDouble("abilities.present-bomb.knockback", 1.5));
        target.setVelocity(push);
    }

    private void summonMax() {
        var cfg = plugin.getConfig();
        int maxAlive = cfg.getInt("abilities.summon-max.max-alive", 6);
        int radius = cfg.getInt("abilities.summon-max.radius", 20);

        long alive = boss.getWorld().getEntitiesByClass(Wolf.class).stream()
                .filter(this::isMinion).count();
        if (alive >= maxAlive) return;

        int amount = cfg.getInt("abilities.summon-max.amount", 3);
        List<Player> targets = nearbyPlayers(radius);

        for (int i = 0; i < amount && alive + i < maxAlive; i++) {
            Location at = boss.getLocation().clone().add(
                    ThreadLocalRandom.current().nextDouble(-2, 2), 0,
                    ThreadLocalRandom.current().nextDouble(-2, 2));
            boss.getWorld().spawn(at, Wolf.class, wolf -> {
                wolf.setAngry(true);
                wolf.setAdult();
                wolf.customName(plugin.render("<gray>Max</gray>"));
                wolf.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);
                if (!targets.isEmpty()) {
                    wolf.setTarget(targets.get(ThreadLocalRandom.current().nextInt(targets.size())));
                }
            });
        }
        boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.2f, 1f);
    }

    private void steal() {
        List<Player> targets = nearbyPlayers(plugin.getConfig().getInt("abilities.steal.radius", 25));
        if (targets.isEmpty()) return;
        Player target = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));
        Vector pull = boss.getLocation().toVector().subtract(target.getLocation().toVector())
                .setY(0.3).normalize().multiply(1.6);
        target.setVelocity(pull);
        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.7f);
        target.sendMessage(plugin.render("<green>Grinch ściąga cię do siebie!</green>"));
    }

    // -------------------------------------------------------------- damage

    /** Called from the listener when a player damages the boss. */
    public void recordDamage(Player player, double amount) {
        damageDealt.merge(player.getUniqueId(), amount, Double::sum);
    }

    /** Called next tick after the boss takes damage, to refresh bar + enrage. */
    public void onBossDamaged() {
        if (!isAlive()) return;
        refreshBossBar();

        double threshold = plugin.getConfig().getDouble("phases.enrage-at", 0.5);
        if (!enraged && boss.getHealth() / maxHealth <= threshold) {
            triggerEnrage();
        }
    }

    private void triggerEnrage() {
        enraged = true;
        var cfg = plugin.getConfig();
        applySpeed(boss, cfg.getDouble("phases.enrage-speed", 1.7));
        boss.addPotionEffect(new PotionEffect(PotionEffectType.INCREASE_DAMAGE, Integer.MAX_VALUE, 0, true, false));
        boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.5f, 1.2f);
        Bukkit.getServer().sendMessage(plugin.render(cfg.getString("phases.enrage-message", "")));
        if (bossBar != null) {
            bossBar.color(BossBar.Color.RED);
        }
    }

    // ------------------------------------------------------------ boss bar

    private void refreshBossBar() {
        if (bossBar == null || !isAlive()) return;

        float progress = (float) Math.max(0.0, Math.min(1.0, boss.getHealth() / maxHealth));
        bossBar.progress(progress);

        int viewDist = plugin.getConfig().getInt("bossbar.view-distance", 60);
        Set<UUID> shouldSee = new HashSet<>();
        for (Entity e : boss.getNearbyEntities(viewDist, viewDist, viewDist)) {
            if (e instanceof Player p) {
                shouldSee.add(p.getUniqueId());
                if (barViewers.add(p.getUniqueId())) {
                    p.showBossBar(bossBar);
                }
            }
        }
        barViewers.removeIf(id -> {
            if (!shouldSee.contains(id)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.hideBossBar(bossBar);
                return true;
            }
            return false;
        });
    }

    // --------------------------------------------------------------- death

    /** Called from the listener on the boss's death. Handles rewards + cleanup. */
    public void onBossDeath() {
        var cfg = plugin.getConfig();
        Location loc = boss != null ? boss.getLocation() : null;

        Bukkit.getServer().sendMessage(plugin.msg("death"));

        String top = topDamager();
        if (cfg.getBoolean("rewards.announce-top-damager", true) && top != null) {
            Bukkit.getServer().sendMessage(plugin.render(
                    cfg.getString("rewards.top-damager-message", "").replace("%player%", top)));
        }

        if (loc != null) {
            giveDrops(loc, cfg.getStringList("rewards.drops"));
            loc.getWorld().spawnParticle(Particle.FIREWORK, loc.clone().add(0, 1, 0), 60, 1, 1, 1, 0.2);
        }

        if (top != null) {
            for (String command : cfg.getStringList("rewards.death-commands")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        command.replace("%top%", top).replace("%killer%", top));
            }
        }

        cleanup();
    }

    private String topDamager() {
        return damageDealt.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(e -> {
                    var op = Bukkit.getOfflinePlayer(e.getKey());
                    return op.getName();
                })
                .orElse(null);
    }

    private void giveDrops(Location loc, List<String> drops) {
        for (String entry : drops) {
            String[] parts = entry.trim().split("\\s+");
            Material mat = Material.matchMaterial(parts[0]);
            if (mat == null) {
                plugin.getLogger().warning("Unknown drop material: " + parts[0]);
                continue;
            }
            int amount = 1;
            if (parts.length > 1) {
                try { amount = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
            }
            loc.getWorld().dropItemNaturally(loc, new ItemStack(mat, amount));
        }
    }

    // ------------------------------------------------------------- cleanup

    public void killAll() {
        if (boss != null && !boss.isDead()) {
            boss.remove();
        }
        removeMinions();
        cleanup();
    }

    private void removeMinions() {
        for (World w : Bukkit.getWorlds()) {
            for (Wolf wolf : w.getEntitiesByClass(Wolf.class)) {
                if (isMinion(wolf)) wolf.remove();
            }
        }
    }

    private void cleanup() {
        if (abilityTask != null) {
            abilityTask.cancel();
            abilityTask = null;
        }
        if (bossBar != null) {
            for (UUID id : barViewers) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.hideBossBar(bossBar);
            }
            bossBar = null;
        }
        barViewers.clear();
        removeMinions();
        boss = null;
        enraged = false;
    }

    // ---------------------------------------------------------- bar parsing
    // (helpers below)

    private BossBar.Color parseColor(String s) {
        try {
            return BossBar.Color.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BossBar.Color.GREEN;
        }
    }

    private BossBar.Overlay parseOverlay(String s) {
        return switch (s == null ? "" : s.toUpperCase(Locale.ROOT)) {
            case "SOLID" -> BossBar.Overlay.PROGRESS;
            case "SEGMENTED_6" -> BossBar.Overlay.NOTCHED_6;
            case "SEGMENTED_12" -> BossBar.Overlay.NOTCHED_12;
            case "SEGMENTED_20" -> BossBar.Overlay.NOTCHED_20;
            default -> BossBar.Overlay.NOTCHED_10;
        };
    }
}
