package laglegal.haunt;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * I8Haunt - manifestacoes visuais do I8.
 *
 * Regras garantidas pelo codigo:
 *  - 0% de atuacao no mundo: nenhum bloco e colocado/removido/modificado,
 *    nenhum item e dropado/coletado, nenhuma entidade e ferida ou empurrada.
 *  - 0% de interacao com jogadores: os manequins nao tem IA, nao atacam,
 *    nao seguem, nao falam e nao podem ser interagidos.
 *  - Alvo sempre sorteado entre jogadores online (nunca fixo em um so).
 *  - 100% das entidades spawnam longe de QUALQUER jogador online.
 *  - Assim que QUALQUER jogador olha para uma delas com linha de visao livre,
 *    toda a manifestacao some imediatamente (com som).
 */
public final class I8Haunt extends JavaPlugin implements Listener, CommandExecutor {

    private HauntConfig cfg;
    private ResolvableProfile profile;
    private BukkitTask scheduleTask;
    private BukkitTask sightTask;
    private HauntSession active;
    private long nextAppearanceMillis;
    private final Deque<UUID> recentTargets = new ArrayDeque<>();
    private UUID lastTargetUuid;
    private int totalAppearances;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfiguration();
        getServer().getPluginManager().registerEvents(this, this);
        startTasks();
        getLogger().info("I8Haunt ativado (proxima manifestacao em "
                + formatRemaining(nextAppearanceMillis - System.currentTimeMillis()) + ").");
    }

    @Override
    public void onDisable() {
        if (scheduleTask != null) scheduleTask.cancel();
        if (sightTask != null) sightTask.cancel();
        if (active != null) active.vanish(null, "desligamento");
        getLogger().info("I8Haunt desativado.");
    }

    private void reloadConfiguration() {
        reloadConfig();
        cfg = new HauntConfig(getConfig());
        profile = I8Entity.buildProfile(cfg);
        nextAppearanceMillis = System.currentTimeMillis() + cfg.rollNextDelayMillis();
    }

    private void startTasks() {
        if (scheduleTask != null) scheduleTask.cancel();
        if (sightTask != null) sightTask.cancel();

        // 1x por segundo: controla agenda e expiracao
        scheduleTask = getServer().getScheduler().runTaskTimer(this, () -> {
            if (active != null) {
                if (active.isExpired()) {
                    active.vanish(null, "tempo limite");
                }
                return;
            }
            if (System.currentTimeMillis() >= nextAppearanceMillis) {
                boolean occurred = tryAppearance(null, null, false);
                if (occurred) {
                    scheduleNext();
                } else {
                    long retry = cfg.retryMinutes() * 60_000L;
                    nextAppearanceMillis = System.currentTimeMillis() + retry;
                    debug("Nenhuma manifestacao elegivel; nova tentativa em "
                            + (cfg.retryMinutes()) + " min.");
                }
            }
        }, 20L, 20L);

        // A cada poucos ticks: detecta se algum jogador avistou o I8
        sightTask = getServer().getScheduler().runTaskTimer(this, this::checkSight,
                cfg.checkSightTicks(), cfg.checkSightTicks());
    }

    private void scheduleNext() {
        nextAppearanceMillis = System.currentTimeMillis() + cfg.rollNextDelayMillis();
        debug("Proxima manifestacao em " + formatRemaining(nextAppearanceMillis - System.currentTimeMillis()));
    }

    private boolean tryAppearance(Player forcedTarget, HauntForm forcedForm, boolean ignoreAtmosphere) {
        if (active != null && !active.isEnded()) return false;

        Player target = forcedTarget != null ? forcedTarget : pickRandomTarget();
        if (target == null) {
            debug("Sem jogadores elegiveis online.");
            return false;
        }

        if (forcedTarget == null && !ignoreAtmosphere && !atmosphereMatches(target)) {
            debug("Alvo " + target.getName() + " fora da atmosfera preferida; adiando.");
            return false;
        }

        HauntForm form = forcedForm != null ? forcedForm : HauntForm.rollForLevel(target.getLevel());
        List<Mannequin> spawned = findAndSpawn(target, form);
        if (spawned == null || spawned.isEmpty()) {
            debug("Nao foi possivel posicionar " + form.key() + " com seguranca para " + target.getName() + ".");
            return false;
        }

        active = new HauntSession(this, cfg, form, target, spawned);
        active.start();
        totalAppearances++;
        lastTargetUuid = target.getUniqueId();
        rememberTarget(target.getUniqueId());

        // Som sutil de surgimento (apenas client-side, no alvo).
        // A forma SOLITARY (e as silenciosas) nao toca som ao aparecer.
        if (cfg.soundEnabled() && (form.ambientSound() || form.heavySound())) {
            Mannequin first = spawned.get(0);
            target.playSound(first.getLocation(), cfg.spawnSound(),
                    org.bukkit.SoundCategory.MASTER, cfg.spawnVolume(), cfg.spawnPitch());
        }
        getLogger().info("I8 manifestou: " + active.describe()
                + " | nivel=" + target.getLevel()
                + " | formas liberadas=" + HauntForm.unlockedCount(target.getLevel()));
        return true;
    }

    /** Sorteia um jogador online elegivel, evitando repetir os ultimos alvos. */
    private Player pickRandomTarget() {
        List<Player> eligible = new ArrayList<>();
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) continue;
            if (!cfg.allowedWorlds().contains(p.getWorld().getName())) continue;
            eligible.add(p);
        }
        if (eligible.isEmpty()) return null;

        List<Player> fresh = new ArrayList<>();
        for (Player p : eligible) {
            if (!recentTargets.contains(p.getUniqueId())) fresh.add(p);
        }
        List<Player> pool = fresh.isEmpty() ? eligible : fresh;
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    private void rememberTarget(UUID uuid) {
        recentTargets.addLast(uuid);
        while (recentTargets.size() > Math.max(1, cfg.recentTargetMemory())) {
            recentTargets.removeFirst();
        }
    }

    /** Chuva, noite ou caverna tem preferencia; fora disso ainda ha pequena chance. */
    private boolean atmosphereMatches(Player player) {
        World w = player.getWorld();
        boolean rain = w.hasStorm();
        long time = w.getTime();
        boolean night = time >= cfg.nightStart() && time <= cfg.nightEnd();
        boolean cave = isInCave(player);
        if (rain || night || cave) {
            debug("Atmosfera ok: chuva=" + rain + " noite=" + night + " caverna=" + cave);
            return true;
        }
        return ThreadLocalRandom.current().nextDouble() < cfg.chanceOutsideAtmosphere();
    }

    private boolean isInCave(Player player) {
        Location loc = player.getLocation();
        Block feet = loc.getBlock();
        if (feet.getLightFromSky() > 4) return false;
        int highest = player.getWorld().getHighestBlockYAt(loc);
        return highest - loc.getBlockY() > 5;
    }

    /**
     * Procura um ponto de spawn que satisfaca TODAS as restricoes:
     *  - terra firme e espaco livre para todas as entidades da formacao
     *  - distancia >= minDistanceFromAnyPlayer de QUALQUER jogador online
     *  - linha de visao livre do alvo ate cada entidade
     */
    private List<Mannequin> findAndSpawn(Player target, HauntForm form) {
        World world = target.getWorld();
        Location targetLoc = target.getLocation();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double minD = cfg.minDistanceFromAnyPlayer();
        double maxD = cfg.maxDistanceFromTarget();

        for (int attempt = 0; attempt < cfg.maxPositionAttempts(); attempt++) {
            double angle = rnd.nextDouble() * 2.0 * Math.PI;
            double distance = minD + rnd.nextDouble() * (maxD - minD);
            int x = (int) Math.floor(targetLoc.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(targetLoc.getZ() + Math.sin(angle) * distance);

            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block surface = world.getHighestBlockAt(x, z);
            if (surface == null || !surface.getType().isSolid() || surface.isLiquid()) continue;

            Location center = new Location(world, x + 0.5, surface.getY() + 1.0, z + 0.5);
            Vector toward = new Vector(targetLoc.getX() - center.getX(), 0, targetLoc.getZ() - center.getZ());
            if (toward.lengthSquared() < 0.0001) continue;
            toward.normalize();
            Vector right = new Vector(-toward.getZ(), 0, toward.getX());
            float yaw = (float) Math.toDegrees(Math.atan2(-toward.getX(), toward.getZ()));

            List<Location> spots = new ArrayList<>();
            boolean valid = true;
            for (HauntForm.Offset offset : form.offsets()) {
                Location spot = center.clone()
                        .add(toward.clone().multiply(offset.forward()))
                        .add(right.clone().multiply(offset.right()))
                        .add(0, offset.up(), 0);
                if (!isSpotSafe(world, spot, target, offset.up() > 0.3)) {
                    valid = false;
                    break;
                }
                spots.add(spot);
            }
            if (!valid) continue;

            List<Mannequin> created = new ArrayList<>();
            boolean ok = true;
            for (int i = 0; i < spots.size(); i++) {
                Mannequin m = I8Entity.spawn(spots.get(i), yaw, cfg, profile, form.offsets()[i].pose());
                if (m == null) {
                    ok = false;
                    break;
                }
                created.add(m);
            }
            if (!ok) {
                for (Mannequin m : created) if (m.isValid()) m.remove();
                continue;
            }
            debug("Spawn ok: " + form.key() + " x" + created.size()
                    + " distancia do alvo=" + Math.round(center.distance(targetLoc)) + " blocos.");
            return created;
        }
        return null;
    }

    private boolean isSpotSafe(World world, Location spot, Player target, boolean floating) {
        // Espacolivre para a entidade (altura ~1.9)
        if (!spot.getBlock().getType().isAir()) return false;
        if (!spot.clone().add(0, 1, 0).getBlock().getType().isAir()) return false;
        if (!floating && !spot.clone().add(0, -1, 0).getBlock().getType().isSolid()) return false;

        // 100% longe de QUALQUER jogador online (mesmo mundo)
        for (Player p : getServer().getOnlinePlayers()) {
            if (!p.getWorld().equals(world)) continue;
            if (p.getLocation().distance(spot) < cfg.minDistanceFromAnyPlayer()) return false;
            if (p.getEyeLocation().distance(spot.clone().add(0, 1.6, 0))
                    < cfg.minDistanceFromAnyPlayer()) return false;
        }

        // Linha de visao livre para que o jogador POSSA avista-lo (e ele suma)
        if (cfg.requireLineOfSight()) {
            Location head = spot.clone().add(0, 1.55, 0);
            if (!target.hasLineOfSight(head)) return false;
        }
        return true;
    }

    /** Se QUALQUER jogador olhar para qualquer I8 com linha de visao livre, some na hora. */
    private void checkSight() {
        HauntSession session = active;
        if (session == null || session.isEnded()) return;

        for (Player player : getServer().getOnlinePlayers()) {
            for (Mannequin m : session.entities()) {
                if (!m.isValid()) continue;
                if (!player.getWorld().equals(m.getWorld())) continue;
                Location head = m.getEyeLocation();
                if (!player.hasLineOfSight(head)) continue;
                if (isLookingAt(player, head)) {
                    session.vanish(player, "avistado por " + player.getName());
                    return;
                }
            }
        }
    }

    private boolean isLookingAt(Player player, Location point) {
        Vector to = point.toVector().subtract(player.getEyeLocation().toVector());
        if (to.lengthSquared() < 1.0) return false;
        to.normalize();
        return to.dot(player.getEyeLocation().getDirection().normalize()) >= cfg.sightCosine();
    }

    void onSessionEnded(HauntSession session, String reason) {
        if (active == session) {
            active = null;
            debug("Manifestacao encerrada: " + reason + ".");
        }
        scheduleNext();
    }

    void vanish(HauntSession session, Player witness, String reason) {
        session.vanish(witness, reason);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§e[I8Haunt] /i8haunt test [jogador] | reload | status");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "test" -> {
                Player forced = null;
                if (args.length > 1) {
                    forced = getServer().getPlayerExact(args[1]);
                    if (forced == null) {
                        sender.sendMessage("§c[I8Haunt] Jogador nao encontrado/online: " + args[1]);
                        return true;
                    }
                }
                if (active != null && !active.isEnded()) {
                    sender.sendMessage("§c[I8Haunt] Ja existe uma manifestacao ativa: " + active.describe());
                    return true;
                }
                boolean ok = tryAppearance(forced, null, true);
                if (ok) {
                    sender.sendMessage("§a[I8Haunt] Teste disparado: " + active.describe()
                            + ". Sumira assim que alguem olhar.");
                } else {
                    sender.sendMessage("§c[I8Haunt] Nao foi possivel posicionar o I8 com seguranca agora. Tente de novo.");
                }
                return true;
            }
            case "reload" -> {
                if (active != null) active.vanish(null, "reload");
                reloadConfiguration();
                startTasks();
                sender.sendMessage("§a[I8Haunt] Config recarregada. Proxima em "
                        + formatRemaining(nextAppearanceMillis - System.currentTimeMillis()) + ".");
                return true;
            }
            case "status" -> {
                sender.sendMessage("§e[I8Haunt] Ativa: "
                        + (active == null ? "nao" : active.describe()));
                sender.sendMessage("§e[I8Haunt] Proxima manifestacao em: "
                        + formatRemaining(nextAppearanceMillis - System.currentTimeMillis())
                        + " | total=" + totalAppearances
                        + " | ultimo alvo=" + (lastTargetUuid == null ? "-"
                        : String.valueOf(getServer().getPlayer(lastTargetUuid) != null
                                ? getServer().getPlayer(lastTargetUuid).getName() : lastTargetUuid)));
                sender.sendMessage("§e[I8Haunt] Distancia minima de qualquer jogador: "
                        + cfg.minDistanceFromAnyPlayer() + " blocos | formas: 10 (2/4/6/8/10 por nivel)");
                return true;
            }
            default -> {
                sender.sendMessage("§e[I8Haunt] /i8haunt test [jogador] | reload | status");
                return true;
            }
        }
    }

    // Listeners de protecao absoluta: o I8 nao pode ser ferido nem interagido
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (I8Entity.isHauntEntity(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (I8Entity.isHauntEntity(event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(EntityInteractEvent event) {
        if (I8Entity.isHauntEntity(event.getEntity())) event.setCancelled(true);
    }

    private void debug(String msg) {
        if (cfg != null && cfg.debug()) getLogger().info("[DEBUG] " + msg);
    }

    private static String formatRemaining(long millis) {
        long seconds = Math.max(0, millis / 1000L);
        long minutes = seconds / 60L;
        return minutes + "m" + (seconds % 60L) + "s";
    }
}
