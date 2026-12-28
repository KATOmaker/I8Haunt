package laglegal.haunt;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Uma manifestacao ativa do I8 (1 a 8 manequins), com particulas forcadas
 * (visiveis mesmo a 48-96 blocos) e sons client-side tocados na posicao do jogador.
 */
public final class HauntSession {

    private final I8Haunt plugin;
    private final HauntConfig cfg;
    private final HauntForm form;
    private final UUID targetUuid;
    private final String targetName;
    private final List<Mannequin> entities;
    private final boolean closeScare;
    private final long sightEnabledAtMillis;
    private final long expiresAt;
    private final long createdAt;
    private BukkitTask animationTask;
    private int ticks;
    private boolean ended;

    public HauntSession(I8Haunt plugin, HauntConfig cfg, HauntForm form,
                        Player target, List<Mannequin> entities, boolean closeScare) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.form = form;
        this.targetUuid = target.getUniqueId();
        this.targetName = target.getName();
        this.entities = new ArrayList<>(entities);
        this.closeScare = closeScare;
        this.createdAt = System.currentTimeMillis();
        this.sightEnabledAtMillis = createdAt + (closeScare ? cfg.closeSightGraceTicks() * 50L : 0L);
        this.expiresAt = createdAt + cfg.maxLifetimeSeconds() * 1000L;
    }

    public void start() {
        // Rajada imediata ao surgir para ficar visivel desde o primeiro instante
        for (Mannequin m : entities) {
            if (m.isValid()) {
                emitBurst(m.getLocation(), 18, 0.7, 1.1, 0.7);
            }
        }
        animationTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::animate, 2L, 4L);
    }

    public boolean isExpired() {
        return System.currentTimeMillis() >= expiresAt;
    }

    public boolean contains(org.bukkit.entity.Entity entity) {
        if (entity == null) return false;
        for (Mannequin m : entities) {
            if (m.isValid() && m.getUniqueId().equals(entity.getUniqueId())) return true;
        }
        return false;
    }

    public List<Mannequin> entities() { return entities; }
    public HauntForm form() { return form; }
    public UUID targetUuid() { return targetUuid; }
    public String targetName() { return targetName; }
    public boolean isEnded() { return ended; }
    public boolean isCloseScare() { return closeScare; }
    public boolean canTriggerSight() { return System.currentTimeMillis() >= sightEnabledAtMillis; }
    public long createdAt() { return createdAt; }
    public String describe() {
        return form.key() + " (" + form.count() + "x I8, alvo: " + targetName
                + (closeScare ? ", PERTO/SUSTO" : ", longe") + ")";
    }

    private void animate() {
        if (ended) return;
        if (isExpired()) {
            plugin.vanish(this, null, "tempo limite");
            return;
        }
        ticks++;

        for (Mannequin m : entities) {
            if (!m.isValid()) continue;
            if (form.flicker()) {
                // Pisca a cada ~0,5s sem remover a entidade
                m.setInvisible((ticks / 3) % 2 == 1);
            }
            emitBloodParticles(m);
        }

        // Toca sons diretamente na posicao do jogador alvo (100% audivel a qualquer distancia)
        if (cfg.soundEnabled() && form.ambientSound() && ticks % 30 == 0) {
            playToTarget(cfg.spawnSound(), cfg.spawnVolume() * 0.85f, 0.65f);
        }
        if (cfg.soundEnabled() && form.heavySound() && ticks % 22 == 0) {
            playToTarget(cfg.heavySound(), cfg.heavyVolume(), 0.85f);
        }
    }

    private Location firstValidLocation() {
        for (Mannequin m : entities) {
            if (m.isValid()) return m.getLocation();
        }
        return null;
    }

    private void playToTarget(Sound sound, float volume, float pitch) {
        Player target = plugin.getServer().getPlayer(targetUuid);
        if (target != null && target.isOnline()) {
            target.playSound(target.getLocation(), sound, SoundCategory.MASTER, volume, pitch);
        }
    }

    private void emitBurst(Location loc, int count, double ox, double oy, double oz) {
        if (!cfg.particlesEnabled() || loc == null) return;
        World w = loc.getWorld();
        if (w == null) return;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        Particle.DustOptions blood = new Particle.DustOptions(cfg.particleColor(),
                Math.max(cfg.particleSize(), 2.2f));
        // force = true: garante visibilidade ate 512 blocos (sem isso, corta em 32 blocos!)
        w.spawnParticle(Particle.DUST, x, y + 1.1, z, count, ox, oy, oz, 0.08, blood, true);
        w.spawnParticle(Particle.LARGE_SMOKE, x, y + 1.0, z, Math.max(6, count / 2),
                ox * 0.8, oy * 0.9, oz * 0.8, 0.02, null, true);
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 1.2, z, Math.max(4, count / 3),
                ox * 0.6, oy * 0.7, oz * 0.6, 0.02, null, true);
    }

    private void emitBloodParticles(Mannequin m) {
        if (!cfg.particlesEnabled()) return;
        HauntForm.BloodStyle style = form.bloodStyle();
        if (style == HauntForm.BloodStyle.NONE) return;

        World w = m.getWorld();
        Location loc = m.getLocation();
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        Particle.DustOptions blood = new Particle.DustOptions(cfg.particleColor(), cfg.particleSize());
        int d = Math.max(1, (int) Math.round(cfg.particleDensity()));

        // Todas as chamadas usam force = true para aparecer mesmo a 48-96 blocos de distancia.
        switch (style) {
            case DRIP -> {
                w.spawnParticle(Particle.DUST, x, y + 1.65, z, 4 * d,
                        0.50, 0.25, 0.50, 0.02, blood, true);
                w.spawnParticle(Particle.DUST, x, y + 0.95, z, 3 * d,
                        0.40, 0.80, 0.40, 0.02, blood, true);
                if (ticks % 2 == 0) {
                    w.spawnParticle(Particle.SMOKE, x, y + 1.1, z, 2 * d,
                            0.40, 0.75, 0.40, 0.01, null, true);
                }
                if (ticks % 5 == 0) {
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 1.55, z, 1,
                            0.25, 0.25, 0.25, 0.01, null, true);
                }
            }
            case COLUMN -> {
                w.spawnParticle(Particle.DUST, x, y + 2.0, z, 10 * d,
                        0.60, 2.2, 0.60, 0.15, blood, true);
                w.spawnParticle(Particle.LARGE_SMOKE, x, y + 1.5, z, 3 * d,
                        0.45, 1.5, 0.45, 0.02, null, true);
            }
            case MIST -> {
                w.spawnParticle(Particle.DUST, x, y + 1.0, z, 7 * d,
                        1.5, 1.3, 1.5, 0.05, blood, true);
                w.spawnParticle(Particle.LARGE_SMOKE, x, y + 0.8, z, 3 * d,
                        1.2, 0.9, 1.2, 0.01, null, true);
            }
            case RAIN -> {
                w.spawnParticle(Particle.DUST, x, y + 3.6, z, 9 * d,
                        1.4, 1.5, 1.4, 0.05, blood, true);
                w.spawnParticle(Particle.FALLING_DRIPSTONE_LAVA, x, y + 3.2, z, 4 * d,
                        1.2, 0.4, 1.2, 0.0, null, true);
            }
            case ORBIT -> {
                double a = Math.toRadians(ticks * 14.0);
                w.spawnParticle(Particle.DUST, x + Math.cos(a) * 1.6, y + 1.0,
                        z + Math.sin(a) * 1.6, 5 * d, 0.25, 0.40, 0.25, 0.04, blood, true);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, x - Math.cos(a) * 1.6, y + 1.0,
                        z - Math.sin(a) * 1.6, 2, 0.15, 0.25, 0.15, 0.01, null, true);
            }
            case GLITCH -> {
                w.spawnParticle(Particle.DUST, x, y + 1.1, z, 6 * d,
                        0.95, 1.4, 0.95, 0.25, blood, true);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 1.2, z, 3,
                        0.45, 0.75, 0.45, 0.03, null, true);
                w.spawnParticle(Particle.LARGE_SMOKE, x, y + 1.0, z, 2,
                        0.5, 0.8, 0.5, 0.04, null, true);
            }
            case HEAVY -> {
                w.spawnParticle(Particle.DUST, x, y + 1.5, z, 11 * d,
                        1.2, 1.9, 1.2, 0.10, blood, true);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 0.6, z, 4,
                        0.9, 1.1, 0.9, 0.03, null, true);
                w.spawnParticle(Particle.LARGE_SMOKE, x, y + 1.1, z, 4,
                        0.9, 1.2, 0.9, 0.02, null, true);
            }
            default -> {}
        }
    }

    /** Encerra a manifestacao, toca o som de sumida na posicao do jogador e remove TODAS as entidades. */
    public void vanish(Player witness, String reason) {
        if (ended) return;
        ended = true;
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }

        if (cfg.particlesEnabled()) {
            for (Mannequin m : entities) {
                if (m.isValid()) {
                    Location loc = m.getLocation();
                    loc.getWorld().spawnParticle(Particle.DUST,
                            loc.getX(), loc.getY() + 1.1, loc.getZ(),
                            22, 0.9, 1.3, 0.9, 0.15,
                            new Particle.DustOptions(Color.fromRGB(165, 0, 0), Math.max(cfg.particleSize(), 2.2f)),
                            true);
                    loc.getWorld().spawnParticle(Particle.LARGE_SMOKE,
                            loc.getX(), loc.getY() + 1.0, loc.getZ(),
                            14, 0.7, 1.1, 0.7, 0.05, null, true);
                    loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME,
                            loc.getX(), loc.getY() + 1.1, loc.getZ(),
                            8, 0.6, 0.9, 0.6, 0.04, null, true);
                }
            }
        }

        // Toca som diretamente na posicao dos jogadores afetados (audivel de verdade!)
        if (cfg.soundEnabled()) {
            if (witness != null && witness.isOnline()) {
                witness.playSound(witness.getLocation(), cfg.vanishSound(), SoundCategory.MASTER,
                        cfg.vanishVolume(), cfg.vanishPitch());
                witness.playSound(witness.getLocation(), Sound.ENTITY_ENDERMAN_STARE, SoundCategory.MASTER,
                        Math.min(1.0f, cfg.vanishVolume() * 0.5f), 0.5f);
            }
            Player target = plugin.getServer().getPlayer(targetUuid);
            if (target != null && target.isOnline() && (witness == null || !target.equals(witness))) {
                target.playSound(target.getLocation(), cfg.vanishSound(), SoundCategory.MASTER,
                        cfg.vanishVolume(), cfg.vanishPitch());
            }
        }

        for (Mannequin m : entities) {
            if (m.isValid()) m.remove();
        }
        entities.clear();
        plugin.onSessionEnded(this, reason);
    }
}
