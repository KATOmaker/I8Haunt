package laglegal.i8boss;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * I8BossFight - Plugin standalone da boss fight epica do I8 (NÃO instalado ainda).
 *
 * Recursos:
 *  - Dimensao propria "i8_void" com arena monumental e 4 altares elementais
 *  - 3 fases cinematograficas (Despertar / Tempestade do Vazio / Coro das Mil Almas)
 *  - 4 elementos (Eletrico, Fogo, Terra, Ar) + 2 combos duplos na Fase 3
 *  - Teleportes, clones ilusorios, raids de mobs e escudo com Cristais das Almas
 *  - Dublagem customizada via Resource Pack (i8boss:voice.<id>) + legendas
 *  - Escalonamento baseado no LagLegalMastery (+50% HP/player, +2% HP/+1% dmg por nivel)
 */
public final class I8BossPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private I8BossConfig cfg;
    private VoidDimension dimension;
    private I8VoiceManager voice;
    private I8BossElements elements;
    private VoidPortalManager portalManager;
    private I8BossFight activeFight;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadAll();
        if (getCommand("i8boss") != null) {
            getCommand("i8boss").setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(portalManager, this);
        if (cfg.portalEnabled()) {
            portalManager.registerRecipe();
        }
        getLogger().info("I8BossFight v" + getPluginMeta().getVersion() + " ativado (dimensao: " + cfg.dimensionName() + ").");
    }

    @Override
    public void onDisable() {
        if (portalManager != null) portalManager.closePortal();
        if (activeFight != null) activeFight.cleanup();
        getLogger().info("I8BossFight desativado.");
    }

    private void reloadAll() {
        reloadConfig();
        cfg = new I8BossConfig(getConfig());
        dimension = new VoidDimension(this, cfg);
        voice = new I8VoiceManager(cfg);
        elements = new I8BossElements(this);
        if (portalManager == null) {
            portalManager = new VoidPortalManager(this, cfg);
        }
    }

    public I8BossConfig cfg() { return cfg; }
    public I8VoiceManager voice() { return voice; }

    /** Puxa um jogador que entrou na Fenda do Vazio (ou todos online, se configurado). */
    void enterThroughPortal(Player p) {
        if (activeFight == null) {
            activeFight = new I8BossFight(this, cfg, dimension, voice, elements, false);
            if (cfg.pullAllPlayers()) {
                activeFight.pullAllOnlinePlayers();
            } else {
                activeFight.addPlayer(p);
            }
            activeFight.beginCountdown();
        } else if (activeFight.containsPlayer(p.getUniqueId())) {
            return;
        } else if (!activeFight.addPlayer(p)) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("§cA Fenda está cheia ou a luta já começou!"));
        }
    }

    void onFightEnded(I8BossFight fight) {
        if (activeFight == fight) activeFight = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§5[I8Boss] §e/i8boss solo | group | join | start | leave | status | arena | phase <2|3> | stop | reload");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "solo", "group" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("§cApenas jogadores podem entrar na arena.");
                    return true;
                }
                if (activeFight != null) {
                    sender.sendMessage("§c[I8Boss] Ja ha uma sala/luta ativa. Use /i8boss join ou aguarde.");
                    return true;
                }
                if (p.getLevel() < cfg.minLevel() && !p.hasPermission("i8boss.admin")) {
                    p.sendMessage("§c[I8Boss] Nivel minimo necessario: " + cfg.minLevel());
                    return true;
                }
                boolean solo = sub.equals("solo");
                activeFight = new I8BossFight(this, cfg, dimension, voice, elements, solo);
                if (cfg.pullAllPlayers() && !solo) {
                    activeFight.pullAllOnlinePlayers();
                } else {
                    activeFight.addPlayer(p);
                }
                if (solo || cfg.pullAllPlayers()) {
                    if (cfg.pullAllPlayers() && solo) {
                        activeFight.pullAllOnlinePlayers();
                    }
                    activeFight.beginCountdown();
                } else {
                    p.sendMessage("§d[I8Boss] Sala em grupo criada! Outros jogadores podem usar §f/i8boss join§d. Use §f/i8boss start§d para iniciar.");
                }
                return true;
            }
            case "join" -> {
                if (!(sender instanceof Player p)) return true;
                if (activeFight == null) {
                    p.sendMessage("§c[I8Boss] Nenhuma sala aberta agora.");
                    return true;
                }
                if (!activeFight.addPlayer(p)) {
                    p.sendMessage("§c[I8Boss] Nao foi possivel entrar (luta ja comecou ou sala cheia).");
                }
                return true;
            }
            case "start" -> {
                if (activeFight == null) {
                    sender.sendMessage("§c[I8Boss] Nenhuma sala aberta.");
                    return true;
                }
                if (activeFight.state() == I8BossFight.State.LOBBY) {
                    activeFight.beginCountdown();
                    sender.sendMessage("§a[I8Boss] Contagem regressiva iniciada!");
                }
                return true;
            }
            case "leave" -> {
                if (sender instanceof Player p && activeFight != null && activeFight.containsPlayer(p.getUniqueId())) {
                    if (activeFight.isFallen(p.getUniqueId())
                            && (activeFight.state() == I8BossFight.State.ACTIVE
                                || activeFight.state() == I8BossFight.State.COUNTDOWN
                                || activeFight.state() == I8BossFight.State.DEFEAT)
                            && !p.hasPermission("i8boss.admin")) {
                        p.sendMessage("§4§l[I8] §cSua alma está presa no Vazio até o fim da batalha!");
                        return true;
                    }
                    activeFight.removePlayer(p, true);
                    p.sendMessage("§e[I8Boss] Voce saiu do Vazio do I8.");
                }
                return true;
            }
            case "seal" -> {
                if (!sender.hasPermission("i8boss.admin")) return true;
                Player target = args.length > 1
                        ? getServer().getPlayerExact(args[1])
                        : (sender instanceof Player pl ? pl : null);
                if (target == null) {
                    sender.sendMessage("§c[I8Boss] Jogador nao encontrado.");
                    return true;
                }
                target.getInventory().addItem(portalManager.createSealItem(1));
                sender.sendMessage("§a[I8Boss] Selo do I8 entregue para " + target.getName() + ".");
                return true;
            }
            case "portal" -> {
                if (!sender.hasPermission("i8boss.admin") || !(sender instanceof Player p)) return true;
                portalManager.openPortal(p.getLocation().add(0, 0.5, 0), p);
                return true;
            }
            case "info" -> {
                sender.sendMessage("§5§l[I8Boss] Como chegar na dimensao do I8 (pós-Ender Dragon):");
                sender.sendMessage("§e1. §fCrafte o §4Selo do I8§f:");
                sender.sendMessage("§7   [Echo Shard] [Elytra] [Echo Shard]");
                sender.sendMessage("§7   [Dragon Breath] [Nether Star] [Dragon Breath]");
                sender.sendMessage("§7   [Shulker Shell] [Netherite Ingot] [Shulker Shell]");
                sender.sendMessage("§e2. §fColoque um §dOvo do Dragão §fsobre §5Obsidiana Chorona §fe §f4 Hastes do End §fou §bLanternas de Alma §fa 2 blocos (N/S/L/O).");
                sender.sendMessage("§e3. §fClique com botão direito no Ovo segurando o Selo para abrir a §5Fenda do Vazio§f!");
                return true;
            }
            case "arena" -> {
                if (!sender.hasPermission("i8boss.admin")) return true;
                dimension.buildArena(dimension.getOrCreate());
                sender.sendMessage("§a[I8Boss] Arena reconstruida na dimensao " + cfg.dimensionName() + ".");
                return true;
            }
            case "phase" -> {
                if (!sender.hasPermission("i8boss.admin") || activeFight == null || args.length < 2) return true;
                try {
                    int ph = Integer.parseInt(args[1]);
                    activeFight.forcePhase(ph);
                    sender.sendMessage("§a[I8Boss] Fase forcada para " + ph + ".");
                } catch (NumberFormatException ignored) {}
                return true;
            }
            case "stop" -> {
                if (!sender.hasPermission("i8boss.admin")) return true;
                if (activeFight != null) activeFight.cleanup();
                sender.sendMessage("§a[I8Boss] Batalha encerrada.");
                return true;
            }
            case "reload" -> {
                if (!sender.hasPermission("i8boss.admin")) return true;
                if (activeFight != null) activeFight.cleanup();
                reloadAll();
                sender.sendMessage("§a[I8Boss] Config recarregada.");
                return true;
            }
            case "status" -> {
                if (activeFight == null) {
                    sender.sendMessage("§e[I8Boss] Nenhuma batalha ativa.");
                } else {
                    sender.sendMessage("§e[I8Boss] Estado=" + activeFight.state()
                            + " | Fase=" + activeFight.phase()
                            + " | Jogadores=" + activeFight.participants().size()
                            + " | Escudo=" + activeFight.isShieldActive());
                }
                return true;
            }
            default -> {
                sender.sendMessage("§5[I8Boss] §e/i8boss solo | group | join | start | leave | status");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("info", "solo", "group", "join", "start", "leave", "status", "seal", "portal", "arena", "phase", "stop", "reload")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("phase")) {
            out.addAll(List.of("2", "3"));
        }
        return out;
    }

    // ==================== Protecao da dimensao e combate ====================

    private boolean inVoid(Entity e) {
        return e.getWorld().getName().equals(cfg.dimensionName());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (inVoid(event.getPlayer()) && !event.getPlayer().hasPermission("i8boss.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (inVoid(event.getPlayer()) && !event.getPlayer().hasPermission("i8boss.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (event.getLocation().getWorld().getName().equals(cfg.dimensionName())) {
            event.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!inVoid(event.getEntity())) return;
        // Sem PvP dentro da arena
        if (event.getEntity() instanceof Player && event.getDamager() instanceof Player) {
            event.setCancelled(true);
            return;
        }
        // Bater em um clone falso da Fase 3 causa dano de volta!
        if (activeFight != null && event.getEntity().getScoreboardTags().contains(I8BossFight.TAG_CLONE)
                && event.getDamager() instanceof Player p) {
            event.setCancelled(true);
            activeFight.onCloneHit(event.getEntity(), p);
        }
        // Escudo ativo protege o boss core
        if (activeFight != null && activeFight.isShieldActive() && activeFight.isBossCore(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVisualDamage(EntityDamageEvent event) {
        if (event.getEntity().getScoreboardTags().contains(I8BossFight.TAG_VISUAL)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        if (activeFight != null && activeFight.containsPlayer(p.getUniqueId())) {
            activeFight.onPlayerDied(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        if (activeFight != null && activeFight.isFallen(p.getUniqueId())
                && (activeFight.state() == I8BossFight.State.ACTIVE
                    || activeFight.state() == I8BossFight.State.COUNTDOWN
                    || activeFight.state() == I8BossFight.State.DEFEAT)) {
            event.setRespawnLocation(activeFight.spectatorSpawn());
            activeFight.applySpectatorOnRespawn(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleportLock(PlayerTeleportEvent event) {
        if (activeFight == null || event.getTo() == null || event.getTo().getWorld() == null) return;
        I8BossFight.State st = activeFight.state();
        if (st != I8BossFight.State.ACTIVE && st != I8BossFight.State.COUNTDOWN && st != I8BossFight.State.DEFEAT) return;
        Player p = event.getPlayer();
        if (!activeFight.isFallen(p.getUniqueId())) return;
        // Impede que o espectador caido saia da dimensao antes da batalha terminar
        if (!event.getTo().getWorld().getName().equals(cfg.dimensionName())) {
            event.setCancelled(true);
            p.sendActionBar(net.kyori.adventure.text.Component.text("§4§lSua alma está presa no Vazio até o fim da batalha!"));
        }
    }

    @EventHandler
    public void onJoinDuringFight(PlayerJoinEvent event) {
        if (activeFight == null || !cfg.pullLateJoiners()) return;
        I8BossFight.State st = activeFight.state();
        if (st == I8BossFight.State.ACTIVE || st == I8BossFight.State.COUNTDOWN) {
            Player joined = event.getPlayer();
            getServer().getScheduler().runTaskLater(this, () -> {
                if (joined.isOnline() && activeFight != null
                        && (activeFight.state() == I8BossFight.State.ACTIVE
                            || activeFight.state() == I8BossFight.State.COUNTDOWN)) {
                    activeFight.addLateSpectator(joined);
                }
            }, 15L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (activeFight != null && activeFight.containsPlayer(p.getUniqueId())) {
            activeFight.removePlayer(p, false);
        }
    }
}
