package laglegal.i8boss;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Os 4 poderes elementais do I8 (Eletrico, Fogo, Terra, Ar) + 2 combos da Fase 3.
 * Todos tem telegraph visual justo antes do impacto e nao destroem blocos da arena.
 */
public final class I8BossElements {

    private final I8BossPlugin plugin;

    public I8BossElements(I8BossPlugin plugin) {
        this.plugin = plugin;
    }

    // ==================== ⚡ ELETRICO ====================

    /** Marca circulos azuis sob cada jogador e derruba raios apos 1.1s. */
    public void lightningStorm(World w, List<Player> players, double damage, int extraStrikes) {
        for (Player p : players) {
            if (!p.isOnline()) continue;
            Location target = p.getLocation().clone();
            telegraphRing(w, target, 2.5, Color.fromRGB(80, 210, 255), 22L, () -> {
                w.strikeLightningEffect(target);
                w.spawnParticle(Particle.ELECTRIC_SPARK, target.clone().add(0, 1, 0),
                        30, 1.0, 1.5, 1.0, 0.2, null, true);
                damageNear(players, target, 3.0, damage, null);
            });
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < extraStrikes; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double dist = 4.0 + rnd.nextDouble() * 20.0;
            Location spot = new Location(w, Math.cos(ang) * dist, plugin.cfg().floorY() + 1, Math.sin(ang) * dist);
            telegraphRing(w, spot, 2.2, Color.fromRGB(140, 230, 255), 18L + i * 6L, () -> {
                w.strikeLightningEffect(spot);
                damageNear(players, spot, 2.8, damage * 0.85, null);
            });
        }
    }

    // ==================== 🔥 FOGO ====================

    /** Anel de fogo expansivo saindo da posicao do I8. */
    public void ringOfFire(World w, Location origin, List<Player> players, double damage) {
        for (int step = 1; step <= 7; step++) {
            final double radius = step * 3.0;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (int i = 0; i < 24; i++) {
                    double a = 2.0 * Math.PI * i / 24.0;
                    double x = origin.getX() + Math.cos(a) * radius;
                    double z = origin.getZ() + Math.sin(a) * radius;
                    w.spawnParticle(Particle.FLAME, x, origin.getY() + 0.6, z,
                            2, 0.2, 0.4, 0.2, 0.02, null, true);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, origin.getY() + 0.2, z,
                            1, 0.1, 0.2, 0.1, 0.01, null, true);
                }
                w.playSound(origin, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.HOSTILE, 0.9f, 0.7f);
                for (Player p : players) {
                    if (!p.isOnline()) continue;
                    double d = p.getLocation().distance(origin);
                    if (Math.abs(d - radius) <= 1.8 && p.getLocation().getY() - origin.getY() < 2.2) {
                        p.damage(damage * 0.8);
                        p.setFireTicks(60);
                    }
                }
            }, step * 4L);
        }
    }

    /** Chuva de meteoros com telegraph vermelho no chao. */
    public void meteorShower(World w, List<Player> players, int count, double damage) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            Location spot;
            if (i < players.size() && players.get(i).isOnline()) {
                spot = players.get(i).getLocation().clone();
            } else {
                double ang = rnd.nextDouble() * Math.PI * 2;
                double dist = rnd.nextDouble() * (plugin.cfg().arenaRadius() - 5);
                spot = new Location(w, Math.cos(ang) * dist, plugin.cfg().floorY() + 1, Math.sin(ang) * dist);
            }
            final long delay = 20L + i * 5L;
            telegraphRing(w, spot, 3.5, Color.fromRGB(255, 65, 20), delay, () -> {
                w.spawnParticle(Particle.EXPLOSION_EMITTER, spot.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0, null, true);
                w.spawnParticle(Particle.LAVA, spot.clone().add(0, 0.8, 0), 25, 1.5, 1.0, 1.5, 0.1, null, true);
                w.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.2f, 0.65f);
                damageNear(players, spot, 3.8, damage, p -> p.setFireTicks(80));
            });
            // Trilha caindo do ceu
            for (int h = 0; h < 6; h++) {
                final double yOff = 22.0 - h * 3.5;
                plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                        w.spawnParticle(Particle.FLAME, spot.getX(), spot.getY() + yOff, spot.getZ(),
                                8, 0.5, 0.8, 0.5, 0.05, null, true), Math.max(1L, delay - (6 - h) * 3L));
            }
        }
    }

    // ==================== 🪨 TERRA ====================

    /** Impacto sismico com poeira pesada e knockback para cima/fora. */
    public void earthSlam(World w, Location origin, List<Player> players, double damage) {
        w.playSound(origin, Sound.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 1.2f, 0.6f);
        telegraphRing(w, origin, 8.5, Color.fromRGB(140, 105, 70), 18L, () -> {
            w.playSound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 1.0f, 0.5f);
            w.spawnParticle(Particle.EXPLOSION, origin.clone().add(0, 0.5, 0), 12, 5.0, 0.4, 5.0, 0.05, null, true);
            w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, origin.clone().add(0, 0.6, 0),
                    40, 6.0, 0.5, 6.0, 0.04, null, true);
            damageNear(players, origin, 9.0, damage, p -> {
                Vector push = p.getLocation().toVector().subtract(origin.toVector()).setY(0);
                if (push.lengthSquared() < 0.01) push = new Vector(1, 0, 0);
                p.setVelocity(push.normalize().multiply(1.35).setY(0.85));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1));
            });
        });
    }

    /** Fissuras/pilares de terra sob cada jogador. */
    public void stonePillars(World w, List<Player> players, double damage) {
        for (Player p : players) {
            if (!p.isOnline()) continue;
            Location spot = p.getLocation().clone();
            telegraphRing(w, spot, 2.2, Color.fromRGB(120, 90, 60), 20L, () -> {
                w.playSound(spot, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.9f, 0.5f);
                w.spawnParticle(Particle.DUST, spot.clone().add(0, 1.8, 0), 28,
                        0.6, 2.0, 0.6, 0.1, new Particle.DustOptions(Color.fromRGB(95, 75, 55), 2.4f), true);
                damageNear(players, spot, 2.5, damage, player ->
                        player.setVelocity(player.getVelocity().setY(1.1)));
            });
        }
    }

    // ==================== 🌪️ AR ====================

    /** Rajada vertical que lanca todos os jogadores para o alto. */
    public void updraft(World w, List<Player> players, double damage) {
        for (Player p : players) {
            if (!p.isOnline()) continue;
            Location loc = p.getLocation();
            w.spawnParticle(Particle.GUST_EMITTER_LARGE, loc, 2, 0.5, 0.5, 0.5, 0, null, true);
            w.spawnParticle(Particle.CLOUD, loc, 18, 1.2, 0.3, 1.2, 0.15, null, true);
            p.playSound(loc, Sound.ENTITY_BREEZE_WIND_BURST, SoundCategory.HOSTILE, 1.2f, 0.7f);
            p.setVelocity(p.getVelocity().setY(1.35));
            p.damage(damage * 0.4);
        }
    }

    /** Puxa todos os jogadores em direcao ao centro/boss. */
    public void voidPull(World w, Location center, List<Player> players) {
        w.playSound(center, Sound.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.HOSTILE, 1.2f, 1.1f);
        w.spawnParticle(Particle.PORTAL, center.clone().add(0, 1.2, 0), 70, 3.0, 1.5, 3.0, 0.6, null, true);
        for (Player p : players) {
            if (!p.isOnline()) continue;
            Vector to = center.toVector().subtract(p.getLocation().toVector());
            if (to.lengthSquared() < 1.0) continue;
            p.setVelocity(to.normalize().multiply(1.45).setY(0.45));
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0));
        }
    }

    // ==================== COMBOS FASE 3 ====================

    /** Ar + Eletrico: puxa para o centro e detona tempestade de raios! */
    public void comboElectricVortex(World w, Location center, List<Player> players, double damage) {
        voidPull(w, center, players);
        plugin.getServer().getScheduler().runTaskLater(plugin, () ->
                lightningStorm(w, players, damage * 1.15, 8), 16L);
    }

    /** Fogo + Terra: impacto sismico seguido de anel de fogo e meteoros! */
    public void comboSeismicEruption(World w, Location center, List<Player> players, double damage) {
        earthSlam(w, center, players, damage * 1.1);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            ringOfFire(w, center, players, damage);
            meteorShower(w, players, Math.max(5, players.size() * 2), damage * 0.95);
        }, 18L);
    }

    // ==================== HELPERS ====================

    private void telegraphRing(World w, Location center, double radius, Color color,
                               long delayTicks, Runnable onTrigger) {
        Particle.DustOptions opts = new Particle.DustOptions(color, 1.8f);
        for (long t = 0; t < delayTicks; t += 4) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (int i = 0; i < 16; i++) {
                    double a = 2.0 * Math.PI * i / 16.0;
                    w.spawnParticle(Particle.DUST,
                            center.getX() + Math.cos(a) * radius,
                            center.getY() + 0.15,
                            center.getZ() + Math.sin(a) * radius,
                            1, 0, 0, 0, 0, opts, true);
                }
            }, t);
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, onTrigger, delayTicks);
    }

    private void damageNear(List<Player> players, Location center, double radius, double damage,
                            java.util.function.Consumer<Player> extra) {
        for (Player p : players) {
            if (!p.isOnline()) continue;
            if (p.getLocation().distance(center) <= radius) {
                p.damage(damage);
                if (extra != null) extra.accept(p);
            }
        }
    }
}
