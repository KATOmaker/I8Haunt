package laglegal.i8boss;

import com.destroystokyo.paper.SkinParts;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Maquina de estados completa da boss fight do I8 (Fases 1, 2 e 3).
 *
 * O boss combina:
 *  - Um WitherSkeleton invisivel (hitbox real, combate, knockback, IA escalada)
 *  - Um Mannequin visual com a SKIN REAL assinada do I8 sincronizado a cada tick
 *  - 4 Cristais das Almas (Fase 2) que blindam o I8 ate serem destruidos
 *  - 3 clones ilusorios do I8 (Fase 3) que confundem os jogadores
 *  - Raids de mobs tematicos, teleportes, combos duplos e dublagem sincronizada
 */
public final class I8BossFight {

    public enum State { LOBBY, COUNTDOWN, ACTIVE, LOOT, DEFEAT, ENDED }

    public static final String TAG_BOSS = "i8boss_core";
    public static final String TAG_VISUAL = "i8boss_visual";
    public static final String TAG_CLONE = "i8boss_clone";
    public static final String TAG_CRYSTAL = "i8boss_crystal";
    public static final String TAG_MINION = "i8boss_minion";

    private final I8BossPlugin plugin;
    private final I8BossConfig cfg;
    private final VoidDimension dimension;
    private final I8VoiceManager voice;
    private final I8BossElements elements;

    private final Set<UUID> participants = new HashSet<>();
    private final Set<UUID> fallen = new HashSet<>();
    private final Map<UUID, GameMode> previousModes = new HashMap<>();
    private final List<EnderCrystal> crystals = new ArrayList<>();
    private final List<Mannequin> clones = new ArrayList<>();
    private final List<Mob> minions = new ArrayList<>();

    private State state = State.LOBBY;
    private WitherSkeleton bossCore;
    private Mannequin bossVisual;
    private BossBar bossBar;
    private BukkitTask loopTask;
    private int ticks;
    private int countdownSeconds;
    private int lootSeconds;
    private int phase = 1;
    private boolean raid1Triggered;
    private boolean shieldActive;
    private boolean enraged;
    private double currentDamage;
    private final boolean solo;

    public I8BossFight(I8BossPlugin plugin, I8BossConfig cfg, VoidDimension dimension,
                       I8VoiceManager voice, I8BossElements elements, boolean solo) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.dimension = dimension;
        this.voice = voice;
        this.elements = elements;
        this.solo = solo;
    }

    public State state() { return state; }
    public int phase() { return phase; }
    public boolean isShieldActive() { return shieldActive; }
    public boolean containsPlayer(UUID uuid) { return participants.contains(uuid); }
    public boolean isFallen(UUID uuid) { return fallen.contains(uuid); }
    public Set<UUID> participants() { return participants; }
    public int aliveCount() {
        int alive = 0;
        for (UUID id : participants) {
            if (fallen.contains(id)) continue;
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && p.isOnline() && !p.isDead()) alive++;
        }
        return alive;
    }
    public Location spectatorSpawn() {
        Location c = dimension.center().clone();
        c.setY(cfg.floorY() + 14.0);
        return c;
    }
    public boolean isBossCore(Entity e) { return e != null && bossCore != null && e.getUniqueId().equals(bossCore.getUniqueId()); }

    public boolean addPlayer(Player p) {
        if (state != State.LOBBY && state != State.COUNTDOWN && state != State.ACTIVE) return false;
        if (participants.contains(p.getUniqueId())) return true;
        if (!cfg.pullAllPlayers() && participants.size() >= cfg.maxPlayers()) return false;
        participants.add(p.getUniqueId());
        previousModes.putIfAbsent(p.getUniqueId(), p.getGameMode());
        p.teleport(dimension.playerSpawn());
        p.sendMessage("§5[I8] §dVocê foi puxado para o Vazio do I8 (" + participants.size() + " alma(s)).");
        return true;
    }

    /** Adiciona um jogador que entrou tarde no servidor durante a luta como espectador preso na dimensao. */
    public void addLateSpectator(Player p) {
        if (state != State.ACTIVE && state != State.COUNTDOWN) return;
        participants.add(p.getUniqueId());
        fallen.add(p.getUniqueId());
        previousModes.putIfAbsent(p.getUniqueId(), p.getGameMode());
        p.teleport(spectatorSpawn());
        p.setGameMode(GameMode.SPECTATOR);
        if (bossBar != null) bossBar.addPlayer(p);
        p.sendMessage("§4§l[I8] §cA batalha final já começou! Você ficará como espectador preso no Vazio até o desfecho.");
    }

    /** Puxa TODOS os jogadores online do servidor para a dimensao do I8. */
    public void pullAllOnlinePlayers() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (!participants.contains(p.getUniqueId())) {
                addPlayer(p);
            }
        }
    }

    /** Chamado quando um jogador morre dentro da dimensao durante a luta. */
    public void onPlayerDied(Player p) {
        UUID id = p.getUniqueId();
        if (!participants.contains(id) || fallen.contains(id)) return;
        if (state != State.ACTIVE && state != State.COUNTDOWN) return;

        fallen.add(id);
        previousModes.putIfAbsent(id, p.getGameMode());

        int alive = aliveCount();
        List<Player> everyone = onlinePlayers();
        if (alive <= 0) {
            triggerDefeatEnding();
        } else {
            voice.play(everyone, I8VoiceManager.VoiceLine.PLAYER_DOWN);
            plugin.getServer().broadcast(Component.text(
                    "§4§l[I8] §c" + p.getName() + " caiu! Sua alma agora assiste presa no Vazio... §7(" + alive + " vivo(s))"));
        }
    }

    /** Chamado no respawn de um jogador caido: mantem em SPECTATOR e preso na dimensao. */
    public void applySpectatorOnRespawn(Player p) {
        if (!fallen.contains(p.getUniqueId())) return;
        if (state != State.ACTIVE && state != State.COUNTDOWN && state != State.DEFEAT) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (state != State.ACTIVE && state != State.COUNTDOWN && state != State.DEFEAT) return;
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(spectatorSpawn());
            p.showTitle(Title.title(
                    Component.text("§4§lVOCÊ CAIU"),
                    Component.text("§7Preso como espectador até o fim da batalha..."),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2600), Duration.ofMillis(800))
            ));
        }, 1L);
    }

    /** Final Ruim: todos os jogadores morreram! */
    private void triggerDefeatEnding() {
        if (state == State.DEFEAT || state == State.ENDED) return;
        state = State.DEFEAT;
        if (loopTask != null) { loopTask.cancel(); loopTask = null; }
        if (bossBar != null) {
            bossBar.setColor(BarColor.RED);
            bossBar.setTitle("§4§l" + cfg.bossName() + " — VITÓRIA DAS SOMBRAS");
        }

        World w = dimension.getOrCreate();
        w.setStorm(true);
        w.setThundering(true);

        List<Player> everyone = onlinePlayers();
        voice.play(everyone, I8VoiceManager.VoiceLine.DEFEAT);
        plugin.getServer().broadcast(Component.text(
                "§4§l[FINAL RUIM] §cTodas as almas caíram diante de I8... o Vazio venceu."));

        for (Player p : everyone) {
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, SoundCategory.MASTER, 1.4f, 0.5f);
            p.showTitle(Title.title(
                    Component.text("§4§lFINAL RUIM"),
                    Component.text("§cTodas as almas pertencem agora ao I8..."),
                    Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(5000), Duration.ofMillis(1200))
            ));
        }

        lootSeconds = cfg.defeatScreenSeconds();
        loopTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (lootSeconds <= 0 || onlinePlayers().isEmpty()) {
                cleanup();
                return;
            }
            for (Player p : onlinePlayers()) {
                p.sendActionBar(Component.text("§4Retornando em §f" + lootSeconds + "s§4..."));
            }
            lootSeconds--;
        }, 20L, 20L);
    }

    public void removePlayer(Player p, boolean teleportBack) {
        UUID id = p.getUniqueId();
        participants.remove(id);
        fallen.remove(id);
        restoreGameMode(p);
        if (bossBar != null) bossBar.removePlayer(p);
        if (teleportBack && p.isOnline()) teleportToHub(p);
        if (state == State.ACTIVE && aliveCount() <= 0) {
            if (!onlinePlayers().isEmpty()) {
                triggerDefeatEnding();
            } else {
                cleanup();
            }
        } else if (participants.isEmpty() && state != State.ENDED) {
            cleanup();
        }
    }

    private void restoreGameMode(Player p) {
        GameMode prev = previousModes.remove(p.getUniqueId());
        if (prev != null && p.isOnline()) {
            p.setGameMode(prev);
        } else if (p.isOnline() && p.getGameMode() == GameMode.SPECTATOR) {
            p.setGameMode(GameMode.SURVIVAL);
        }
    }

    public void beginCountdown() {
        if (state != State.LOBBY) return;
        state = State.COUNTDOWN;
        countdownSeconds = solo ? cfg.soloCountdown() : cfg.groupCountdown();
        loopTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickCountdown, 20L, 20L);
    }

    private void tickCountdown() {
        List<Player> players = onlinePlayers();
        if (players.isEmpty()) { cleanup(); return; }
        if (countdownSeconds <= 0) {
            loopTask.cancel();
            startFight();
            return;
        }
        for (Player p : players) {
            p.sendActionBar(Component.text("§4§lI8 desperta em §f" + countdownSeconds + "s§4§l..."));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.MASTER, 0.8f,
                    countdownSeconds <= 3 ? 1.5f : 0.7f);
        }
        countdownSeconds--;
    }

    private void startFight() {
        state = State.ACTIVE;
        phase = 1;
        ticks = 0;

        // Garante que TODOS os jogadores online estejam na dimensao quando o I8 spawna
        if (cfg.pullAllPlayers()) {
            pullAllOnlinePlayers();
        }

        World w = dimension.getOrCreate();
        w.setStorm(false);
        w.setThundering(false);

        List<Player> players = alivePlayers();
        if (players.isEmpty()) players = onlinePlayers();
        double avgLevel = players.stream().mapToInt(Player::getLevel).average().orElse(cfg.minLevel());
        int extraLevels = (int) Math.max(0, Math.round(avgLevel - cfg.minLevel()));
        int extraPlayers = Math.max(0, players.size() - 1);

        double maxHp = cfg.baseHealth()
                * (1.0 + extraPlayers * cfg.healthPerExtraPlayer())
                * (1.0 + extraLevels * cfg.healthPerLevel());
        currentDamage = cfg.damageP1() * (1.0 + extraLevels * cfg.damagePerLevel());

        Location center = dimension.center();
        bossCore = w.spawn(center, WitherSkeleton.class, CreatureSpawnEvent.SpawnReason.CUSTOM, false, sk -> {
            sk.setInvisible(true);
            sk.setSilent(true);
            sk.setRemoveWhenFarAway(false);
            sk.setPersistent(false);
            sk.setCanPickupItems(false);
            sk.addScoreboardTag(TAG_BOSS);
            sk.getEquipment().clear();
            setAttr(sk, Attribute.MAX_HEALTH, maxHp);
            sk.setHealth(maxHp);
            setAttr(sk, Attribute.ATTACK_DAMAGE, currentDamage);
            setAttr(sk, Attribute.ARMOR, cfg.armor());
            setAttr(sk, Attribute.ARMOR_TOUGHNESS, cfg.armorToughness());
            setAttr(sk, Attribute.MOVEMENT_SPEED, 0.34);
            setAttr(sk, Attribute.KNOCKBACK_RESISTANCE, 0.85);
            setAttr(sk, Attribute.FOLLOW_RANGE, 64.0);
        });

        bossVisual = spawnI8Visual(center, cfg.scaleP1(), TAG_VISUAL, true);

        bossBar = Bukkit.createBossBar("§4§l" + cfg.bossName() + " §7— Fase 1", BarColor.PURPLE, BarStyle.SEGMENTED_10);
        for (Player p : players) bossBar.addPlayer(p);

        w.strikeLightningEffect(center);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, center.clone().add(0, 1, 0), 2, 1, 1, 1, 0, null, true);
        voice.play(players, I8VoiceManager.VoiceLine.INTRO_1);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (state == State.ACTIVE) voice.play(onlinePlayers(), I8VoiceManager.VoiceLine.INTRO_2);
        }, 70L);

        loopTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickActive, 2L, 2L);
    }

    private void tickActive() {
        if (state != State.ACTIVE) return;
        List<Player> players = alivePlayers();
        if (players.isEmpty()) {
            if (onlinePlayers().isEmpty()) cleanup();
            else triggerDefeatEnding();
            return;
        }
        if (bossCore == null || bossCore.isDead() || !bossCore.isValid()) {
            onBossDefeated();
            return;
        }
        ticks++;

        // Sincroniza o manequim visual do I8 com a hitbox real
        if (bossVisual != null && bossVisual.isValid()) {
            bossVisual.teleport(bossCore.getLocation());
            bossVisual.setRotation(bossCore.getLocation().getYaw(), bossCore.getLocation().getPitch());
        }

        // Atualiza BossBar e checa transicoes de fase
        double maxHp = bossCore.getAttribute(Attribute.MAX_HEALTH).getValue();
        double ratio = Math.max(0.0, Math.min(1.0, bossCore.getHealth() / maxHp));
        bossBar.setProgress(ratio);
        bossBar.setTitle((shieldActive ? "§d§l[ESCUDO] " : "§4§l") + cfg.bossName()
                + " §7— Fase " + phase + (enraged ? " §c[FÚRIA]" : ""));

        if (phase == 1 && !raid1Triggered && ratio <= 0.80) {
            raid1Triggered = true;
            voice.play(players, I8VoiceManager.VoiceLine.RAID_1);
            spawnRaid(players, 4, EntityType.WITHER_SKELETON);
        }
        if (phase == 1 && ratio <= cfg.phase2Threshold()) {
            enterPhase2();
        } else if (phase == 2 && !shieldActive && ratio <= cfg.phase3Threshold()) {
            enterPhase3();
        } else if (phase == 3 && !enraged && ratio <= cfg.enrageThreshold()) {
            enraged = true;
            voice.play(players, I8VoiceManager.VoiceLine.ENRAGE);
            bossBar.setColor(BarColor.RED);
            setAttr(bossCore, Attribute.MOVEMENT_SPEED, 0.42);
            setAttr(bossCore, Attribute.ATTACK_DAMAGE, currentDamage * 1.25);
        }

        // Particulas constantes de aura
        if (ticks % 4 == 0) {
            Location l = bossCore.getLocation().add(0, 1.2, 0);
            Color auraColor = shieldActive ? Color.fromRGB(185, 60, 255)
                    : (phase == 3 ? Color.fromRGB(220, 0, 0) : Color.fromRGB(140, 0, 0));
            l.getWorld().spawnParticle(Particle.DUST, l, 6, 0.7, 1.1, 0.7, 0.05,
                    new Particle.DustOptions(auraColor, 1.8f), true);
            if (phase >= 2) {
                l.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, l, 3, 0.6, 1.0, 0.6, 0.02, null, true);
            }
        }

        // Limpa cristais quebrados na Fase 2
        if (shieldActive) {
            crystals.removeIf(c -> c == null || !c.isValid() || c.isDead());
            if (crystals.isEmpty()) {
                shieldActive = false;
                bossCore.setInvulnerable(false);
                voice.play(players, I8VoiceManager.VoiceLine.SHIELD_BREAK);
                bossCore.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER,
                        bossCore.getLocation().add(0, 1.5, 0), 2, 1, 1, 1, 0, null, true);
                bossCore.getWorld().playSound(bossCore.getLocation(),
                        Sound.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.HOSTILE, 1.4f, 0.6f);
            }
        }

        // Cadencia de ataques por fase
        int interval = switch (phase) {
            case 1 -> 55; // ~5.5s
            case 2 -> 42; // ~4.2s
            default -> enraged ? 26 : 32; // ~2.6s - 3.2s
        };
        if (ticks % interval == 0) {
            castRandomAbility(players);
        }

        // Teleporte periodico
        int tpInterval = phase == 3 ? 65 : 100;
        if (ticks % tpInterval == 0 && !shieldActive) {
            teleportBehindRandom(players, phase == 3);
        }
    }

    private void castRandomAbility(List<Player> players) {
        World w = dimension.getOrCreate();
        Location origin = bossCore.getLocation();
        int roll = ThreadLocalRandom.current().nextInt(phase == 3 ? 6 : 4);

        switch (roll) {
            case 0 -> {
                voice.play(players, I8VoiceManager.VoiceLine.ELEM_LIGHTNING);
                elements.lightningStorm(w, players, currentDamage, phase == 1 ? 3 : 6);
            }
            case 1 -> {
                voice.play(players, phase >= 2
                        ? I8VoiceManager.VoiceLine.PHASE2_METEOR
                        : I8VoiceManager.VoiceLine.ELEM_FIRE);
                if (phase == 1) elements.ringOfFire(w, origin, players, currentDamage);
                else elements.meteorShower(w, players, phase == 3 ? 8 : 5, currentDamage);
            }
            case 2 -> {
                voice.play(players, I8VoiceManager.VoiceLine.ELEM_EARTH);
                if (phase == 1) elements.stonePillars(w, players, currentDamage);
                else elements.earthSlam(w, origin, players, currentDamage);
            }
            case 3 -> {
                voice.play(players, I8VoiceManager.VoiceLine.ELEM_AIR);
                if (ThreadLocalRandom.current().nextBoolean()) elements.updraft(w, players, currentDamage);
                else elements.voidPull(w, dimension.center(), players);
            }
            case 4 -> {
                voice.play(players, I8VoiceManager.VoiceLine.COMBO_VORTEX);
                elements.comboElectricVortex(w, dimension.center(), players, currentDamage);
            }
            case 5 -> {
                voice.play(players, I8VoiceManager.VoiceLine.COMBO_ERUPTION);
                elements.comboSeismicEruption(w, origin, players, currentDamage);
            }
        }
    }

    public void forcePhase(int targetPhase) {
        if (state != State.ACTIVE) return;
        if (targetPhase == 2 && phase < 2) enterPhase2();
        else if (targetPhase == 3 && phase < 3) enterPhase3();
    }

    private void enterPhase2() {
        phase = 2;
        shieldActive = true;
        World w = dimension.getOrCreate();
        w.setStorm(true);
        w.setThundering(true);

        List<Player> players = onlinePlayers();
        currentDamage = cfg.damageP2() * (1.0 + Math.max(0, averageExtraLevels(players)) * cfg.damagePerLevel());
        setAttr(bossCore, Attribute.ATTACK_DAMAGE, currentDamage);
        setAttr(bossCore, Attribute.MOVEMENT_SPEED, 0.36);
        setAttr(bossVisual, Attribute.SCALE, cfg.scaleP2());

        bossCore.teleport(dimension.center());
        bossCore.setInvulnerable(true);
        bossBar.setColor(BarColor.YELLOW);

        // 4 Cristais das Almas nos 4 altares elementais
        crystals.clear();
        for (Location altar : dimension.altarLocations()) {
            EnderCrystal c = w.spawn(altar, EnderCrystal.class, CreatureSpawnEvent.SpawnReason.CUSTOM, cr -> {
                cr.setShowingBottom(true);
                cr.addScoreboardTag(TAG_CRYSTAL);
                cr.customName(Component.text("§d§lCristal das Almas"));
                cr.setCustomNameVisible(true);
            });
            crystals.add(c);
            w.strikeLightningEffect(altar);
        }

        voice.play(players, I8VoiceManager.VoiceLine.PHASE2_START);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (state == State.ACTIVE) {
                voice.play(onlinePlayers(), I8VoiceManager.VoiceLine.PHASE2_SHIELD);
                spawnRaid(onlinePlayers(), 5, EntityType.BLAZE);
            }
        }, 65L);
    }

    private void enterPhase3() {
        phase = 3;
        shieldActive = false;
        bossCore.setInvulnerable(false);
        clearCrystals();

        World w = dimension.getOrCreate();
        w.setStorm(true);
        w.setThundering(true);

        List<Player> players = onlinePlayers();
        currentDamage = cfg.damageP3() * (1.0 + Math.max(0, averageExtraLevels(players)) * cfg.damagePerLevel());
        setAttr(bossCore, Attribute.ATTACK_DAMAGE, currentDamage);
        setAttr(bossCore, Attribute.MOVEMENT_SPEED, 0.40);
        setAttr(bossVisual, Attribute.SCALE, cfg.scaleP3());
        bossBar.setColor(BarColor.RED);

        for (Player p : players) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
        }

        voice.play(players, I8VoiceManager.VoiceLine.PHASE3_START);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (state == State.ACTIVE) {
                voice.play(onlinePlayers(), I8VoiceManager.VoiceLine.PHASE3_CLONES);
                spawnClones();
                spawnRaid(onlinePlayers(), 4, EntityType.VINDICATOR);
            }
        }, 60L);
    }

    private void spawnClones() {
        clearClones();
        Location c = dimension.center();
        double[][] offsets = {{10, 0}, {-10, 0}, {0, -10}};
        for (double[] off : offsets) {
            Location loc = c.clone().add(off[0], 0, off[1]);
            Mannequin clone = spawnI8Visual(loc, cfg.scaleP3() * 0.9, TAG_CLONE, false);
            clone.setGlowing(false);
            clones.add(clone);
            c.getWorld().spawnParticle(Particle.LARGE_SMOKE, loc.add(0, 1, 0), 20, 0.6, 1.0, 0.6, 0.05, null, true);
        }
    }

    public void onCloneHit(Entity entity, Player attacker) {
        if (!clones.contains(entity)) return;
        entity.getWorld().spawnParticle(Particle.DUST, entity.getLocation().add(0, 1, 0),
                20, 0.6, 1.0, 0.6, 0.1, new Particle.DustOptions(Color.fromRGB(140, 0, 0), 2.0f), true);
        entity.remove();
        clones.remove(entity);
        voice.play(List.of(attacker), I8VoiceManager.VoiceLine.CLONE_HIT);
        attacker.damage(currentDamage * 0.45);
    }

    private void teleportBehindRandom(List<Player> players, boolean blinkStrike) {
        Player target = players.get(ThreadLocalRandom.current().nextInt(players.size()));
        Location behind = target.getLocation().clone()
                .subtract(target.getLocation().getDirection().setY(0).normalize().multiply(3.5));
        behind.setY(dimension.center().getY());
        bossCore.getWorld().spawnParticle(Particle.PORTAL, bossCore.getLocation().add(0, 1, 0), 30, 0.6, 1.0, 0.6, 0.4, null, true);
        bossCore.teleport(behind);
        bossCore.getWorld().playSound(behind, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.2f, 0.55f);
        if (blinkStrike) {
            voice.play(List.of(target), I8VoiceManager.VoiceLine.BLINK_STRIKE);
            target.damage(currentDamage * 0.7);
        } else {
            voice.play(List.of(target), I8VoiceManager.VoiceLine.TELEPORT_TAUNT);
        }
    }

    private void spawnRaid(List<Player> players, int count, EntityType type) {
        World w = dimension.getOrCreate();
        Location c = dimension.center();
        for (int i = 0; i < count; i++) {
            double ang = 2.0 * Math.PI * i / count;
            Location loc = c.clone().add(Math.cos(ang) * 9.0, 0, Math.sin(ang) * 9.0);
            Entity e = w.spawnEntity(loc, type, CreatureSpawnEvent.SpawnReason.CUSTOM);
            if (e instanceof Mob m) {
                m.addScoreboardTag(TAG_MINION);
                m.customName(Component.text("§5Eco de Alma"));
                m.setCustomNameVisible(false);
                if (!players.isEmpty()) m.setTarget(players.get(i % players.size()));
                minions.add(m);
            }
            w.strikeLightningEffect(loc);
        }
    }

    private void onBossDefeated() {
        state = State.LOOT;
        if (loopTask != null) loopTask.cancel();
        clearCrystals();
        clearClones();
        clearMinions();
        if (bossVisual != null && bossVisual.isValid()) bossVisual.remove();

        World w = dimension.getOrCreate();
        w.setStorm(false);
        w.setThundering(false);

        List<Player> players = onlinePlayers();
        // Restaura quem estava como espectador para poder comemorar e pegar o loot!
        for (Player p : players) {
            if (fallen.contains(p.getUniqueId())) {
                restoreGameMode(p);
                p.teleport(dimension.playerSpawn());
            }
        }
        fallen.clear();
        voice.play(players, I8VoiceManager.VoiceLine.LAST_BREATH);
        Location c = dimension.center();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, c.clone().add(0, 2, 0), 5, 3, 2, 3, 0, null, true);
        w.spawnParticle(Particle.SOUL, c.clone().add(0, 2, 0), 120, 4, 3, 4, 0.2, null, true);

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            List<Player> now = onlinePlayers();
            voice.play(now, I8VoiceManager.VoiceLine.VICTORY);
            dropLoot(c);
            for (Player p : now) {
                p.giveExp(cfg.rewardXp());
                p.sendMessage("§a§l[I8] §eVitória! Você recebeu §f" + cfg.rewardXp()
                        + " XP§e e tem §f" + cfg.lootTimeSeconds() + "s§e para coletar o loot.");
            }
        }, 55L);

        lootSeconds = cfg.lootTimeSeconds();
        loopTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            List<Player> now = onlinePlayers();
            if (now.isEmpty() || lootSeconds <= 0) {
                cleanup();
                return;
            }
            for (Player p : now) {
                p.sendActionBar(Component.text("§eRetornando ao hub em §f" + lootSeconds + "s§e..."));
            }
            lootSeconds--;
        }, 80L, 20L);
    }

    private void dropLoot(Location loc) {
        List<I8BossConfig.LootEntry> table = cfg.lootTable();
        int totalWeight = table.stream().mapToInt(I8BossConfig.LootEntry::weight).sum();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < cfg.lootRolls(); i++) {
            int pick = rnd.nextInt(totalWeight), acc = 0;
            I8BossConfig.LootEntry chosen = table.get(0);
            for (I8BossConfig.LootEntry e : table) {
                acc += e.weight();
                if (pick < acc) { chosen = e; break; }
            }
            int amt = chosen.min() + rnd.nextInt(chosen.max() - chosen.min() + 1);
            loc.getWorld().dropItemNaturally(loc, new ItemStack(chosen.material(), amt));
        }
    }

    private Mannequin spawnI8Visual(Location loc, double scale, String tag, boolean isReal) {
        ResolvableProfile.Builder builder = ResolvableProfile.resolvableProfile()
                .name(isReal ? "I8" : "I8 ")
                .uuid(isReal ? cfg.profileUuid() : UUID.randomUUID());
        if (!cfg.skinValue().isBlank() && !cfg.skinSignature().isBlank()) {
            builder.addProperty(new ProfileProperty("textures", cfg.skinValue(), cfg.skinSignature()));
        }
        ResolvableProfile profile = builder.build();
        return loc.getWorld().spawn(loc, Mannequin.class, CreatureSpawnEvent.SpawnReason.CUSTOM, false, m -> {
            m.setProfile(profile);
            m.customName(Component.text(isReal ? "§4§lI8" : "§cI8"));
            m.setCustomNameVisible(true);
            m.setImmovable(true);
            m.setAI(false);
            m.setGravity(false);
            m.setInvulnerable(isReal);
            m.setSilent(true);
            m.setPersistent(false);
            m.setPose(Pose.STANDING, false);
            setAttr(m, Attribute.SCALE, scale);
            SkinParts.Mutable parts = m.getSkinParts();
            if (parts != null) {
                parts.setJacketEnabled(true);
                parts.setHatsEnabled(true);
                parts.setLeftSleeveEnabled(true);
                parts.setRightSleeveEnabled(true);
                parts.setLeftPantsEnabled(true);
                parts.setRightPantsEnabled(true);
                m.setSkinParts(parts);
            }
            m.addScoreboardTag(tag);
        });
    }

    public void cleanup() {
        if (state == State.ENDED) return;
        state = State.ENDED;
        if (loopTask != null) { loopTask.cancel(); loopTask = null; }
        if (bossBar != null) { bossBar.removeAll(); bossBar = null; }
        if (bossCore != null && bossCore.isValid()) bossCore.remove();
        if (bossVisual != null && bossVisual.isValid()) bossVisual.remove();
        clearCrystals();
        clearClones();
        clearMinions();
        for (Player p : onlinePlayers()) {
            restoreGameMode(p);
            teleportToHub(p);
        }
        participants.clear();
        fallen.clear();
        previousModes.clear();
        plugin.onFightEnded(this);
    }

    private void clearCrystals() {
        for (EnderCrystal c : crystals) if (c != null && c.isValid()) c.remove();
        crystals.clear();
    }
    private void clearClones() {
        for (Mannequin c : clones) if (c != null && c.isValid()) c.remove();
        clones.clear();
    }
    private void clearMinions() {
        for (Mob m : minions) if (m != null && m.isValid()) m.remove();
        minions.clear();
    }

    private void teleportToHub(Player p) {
        World hub = plugin.getServer().getWorld(cfg.returnWorld());
        if (hub == null) hub = plugin.getServer().getWorlds().get(0);
        p.teleport(new Location(hub, cfg.returnX(), cfg.returnY(), cfg.returnZ(), cfg.returnYaw(), 0f));
    }

    private int averageExtraLevels(List<Player> players) {
        double avg = players.stream().mapToInt(Player::getLevel).average().orElse(cfg.minLevel());
        return (int) Math.max(0, Math.round(avg - cfg.minLevel()));
    }

    private List<Player> onlinePlayers() {
        List<Player> out = new ArrayList<>();
        for (UUID id : participants) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    private List<Player> alivePlayers() {
        List<Player> out = new ArrayList<>();
        for (UUID id : participants) {
            if (fallen.contains(id)) continue;
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && p.isOnline() && !p.isDead()) out.add(p);
        }
        return out;
    }

    private static void setAttr(LivingEntity e, Attribute attr, double value) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst != null) inst.setBaseValue(value);
    }
}
