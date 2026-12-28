package laglegal.haunt;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Uma manifestacao ativa do I8 (1 a 8 manequins), com particulas e som client-side.
 * A sessao termina imediatamente quando QUALQUER jogador avista uma das entidades,
 * ou apos o tempo limite de seguranca.
 */
public final class HauntSession {

    private final I8Haunt plugin;
    private final HauntConfig cfg;
    private final HauntForm form;
    private final UUID targetUuid;
    private final String targetName;
    private final List<Mannequin> entities;
    private final long expiresAt;
    private final long createdAt;
    private BukkitTask animationTask;
    private int ticks;
    private boolean ended;

    public HauntSession(I8Haunt plugin, HauntConfig cfg, HauntForm form,
                        Player target, List<Mannequin> entities) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.form = form;
        this.targetUuid = target.getUniqueId();
        this.targetName = target.getName();
        this.entities = new ArrayList<>(entities);
        this.createdAt = System.currentTimeMillis();
        this.expiresAt = createdAt + cfg.maxLifetimeSeconds() * 1000L;
    }

    public void start() {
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
    public long createdAt() { return createdAt; }
    public String describe() {
        return form.key() + " (" + form.count() + "x I8, alvo: " + targetName + ")";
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

        if (cfg.soundEnabled() && form.ambientSound() && ticks % 35 == 0) {
            playToTarget(firstValidSoundLocation(), cfg.spawnSound(), cfg.spawnVolume(), 0.75f);
        }
        if (cfg.soundEnabled() && form.heavySound() && ticks % 55 == 0) {
            playToTarget(firstValidSoundLocation(), cfg.heavySound(), cfg.heavyVolume(), 0.85f);
        }
    }

    private Location firstValidSoundLocation() {
        for (Mannequin m : entities) {
            if (m.isValid()) return m.getLocation();
        }
        return null;
    }

    private void playToTarget(Location loc, org.bukkit.Sound sound, float volume, float pitch) {
        if (loc == null) return;
        Player target = plugin.getServer().getPlayer(targetUuid);
        if (target != null && target.isOnline()) {
            target.playSound(loc, sound, SoundCategory.MASTER, volume, pitch);
        }
    }

    private void emitBloodParticles(Mannequin m) {
        if (!cfg.particlesEnabled()) return;
        HauntForm.BloodStyle style = form.bloodStyle();
        if (style == HauntForm.BloodStyle.NONE) return;

        World w = m.getWorld();
        Location loc = m.getLocation();
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        Particle.DustOptions blood = new Particle.DustOptions(cfg.particleColor(), 1.45f);
        int d = Math.max(1, (int) Math.round(cfg.particleDensity()));

        switch (style) {
            case DRIP -> {
                // Sangue escorrendo para baixo ao redor do corpo
                w.spawnParticle(Particle.DUST, x, y + 1.55, z, 2 * d,
                        0.45, 0.20, 0.45, 0.02, blood);
                w.spawnParticle(Particle.DUST, x, y + 0.9, z, 2 * d,
                        0.35, 0.75, 0.35, -0.55, blood);
            }
            case COLUMN -> {
                // Coluna vertical de poeira vermelha
                w.spawnParticle(Particle.DUST, x, y + 1.8, z, 7 * d,
                        0.55, 2.0, 0.55, 0.25, blood);
            }
            case MIST -> {
                // Neblina densa e lenta
                w.spawnParticle(Particle.DUST, x, y + 1.0, z, 5 * d,
                        1.4, 1.2, 1.4, 0.06, blood);
            }
            case RAIN -> {
                // Chuva de sangue caindo do alto
                w.spawnParticle(Particle.DUST, x, y + 3.5, z, 6 * d,
                        1.2, 1.4, 1.2, -0.85, blood);
            }
            case ORBIT -> {
                // Anel de poeira vermelha girando
                double a = Math.toRadians(ticks * 12.0);
                w.spawnParticle(Particle.DUST, x + Math.cos(a) * 1.6, y + 1.0,
                        z + Math.sin(a) * 1.6, 3 * d, 0.25, 0.35, 0.25, 0.05, blood);
            }
            case GLITCH -> {
                // Rajadas irregulares ao redor do vulto
                w.spawnParticle(Particle.DUST, x, y + 1.0, z, 4 * d,
                        0.9, 1.4, 0.9, 0.35, blood);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 1.2, z, 1,
                        0.4, 0.7, 0.4, 0.02);
            }
            case HEAVY -> {
                // Sangue pesado + chamas de alma escuras
                w.spawnParticle(Particle.DUST, x, y + 1.4, z, 8 * d,
                        1.1, 1.8, 1.1, -0.45, blood);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y + 0.4, z, 2,
                        0.8, 1.0, 0.8, 0.03);
            }
            default -> {}
        }
    }

    /** Encerra a manifestacao, toca o som de sumida e remove TODAS as entidades. */
    public void vanish(Player witness, String reason) {
        if (ended) return;
        ended = true;
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }

        Location soundLoc = firstValidSoundLocation();
        if (cfg.particlesEnabled() && form.bloodStyle() != HauntForm.BloodStyle.NONE && soundLoc != null) {
            soundLoc.getWorld().spawnParticle(Particle.DUST,
                    soundLoc.getX(), soundLoc.getY() + 1.0, soundLoc.getZ(),
                    14, 0.8, 1.2, 0.8, 0.65,
                    new Particle.DustOptions(Color.fromRGB(145, 0, 0), 1.6f));
        }

        if (cfg.soundEnabled() && soundLoc != null) {
            if (witness != null && witness.isOnline()) {
                witness.playSound(soundLoc, cfg.vanishSound(), SoundCategory.MASTER,
                        cfg.vanishVolume(), cfg.vanishPitch());
            }
            Player target = plugin.getServer().getPlayer(targetUuid);
            if (target != null && target.isOnline() && (witness == null || !target.equals(witness))) {
                target.playSound(soundLoc, cfg.vanishSound(), SoundCategory.MASTER,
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
