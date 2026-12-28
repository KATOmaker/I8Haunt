package laglegal.haunt;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * I8Haunt - manifestacoes visuais do I8, particulas forcadas, sons audiveis,
 * jogador fantasma na Tab list e mensagens estilo vanilla ("I8 entrou no jogo").
 *
 * Regras garantidas pelo codigo:
 *  - 0% de atuacao no mundo: nenhum bloco e colocado/removido/modificado,
 *    nenhum item e dropado/coletado, nenhuma entidade e ferida ou empurrada.
 *  - 0% de interacao com jogadores: os manequins nao tem IA, nao atacam,
 *    nao seguem, nao falam e nao podem ser interagidos.
 *  - Alvo sempre sorteado entre jogadores online (nunca fixo em um so).
 *  - 100% das entidades spawnam longe de QUALQUER jogador online.
 *  - Assim que QUALQUER jogador olha para uma delas com linha de visao livre,
 *    toda a manifestacao some imediatamente (com som e particulas).
 */
public final class I8Haunt extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private HauntConfig cfg;
    private ResolvableProfile profile;
    private I8TabGhost tabGhost;
    private BukkitTask scheduleTask;
    private BukkitTask sightTask;
    private HauntSession active;
    private long nextAppearanceMillis;
    private long nextTabPresenceMillis;
    private final Deque<UUID> recentTargets = new ArrayDeque<>();
    private UUID lastTargetUuid;
    private int totalAppearances;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfiguration();
        if (getCommand("i8haunt") != null) {
            getCommand("i8haunt").setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        startTasks();
        getLogger().info("I8Haunt v" + getPluginMeta().getVersion()
                + " ativado (proxima manifestacao em "
                + formatRemaining(nextAppearanceMillis - System.currentTimeMillis())
                + " | tabGhost=" + cfg.tabGhostEnabled() + ").");
    }

    @Override
    public void onDisable() {
        if (scheduleTask != null) scheduleTask.cancel();
        if (sightTask != null) sightTask.cancel();
        if (active != null) active.vanish(null, "desligamento");
        if (tabGhost != null) tabGhost.cleanup();
        getLogger().info("I8Haunt desativado.");
    }

    private void reloadConfiguration() {
        reloadConfig();
        cfg = new HauntConfig(getConfig());
        profile = I8Entity.buildProfile(cfg);
        if (tabGhost == null) {
            tabGhost = new I8TabGhost(this, cfg);
        } else {
            tabGhost.updateConfig(cfg);
        }
        nextAppearanceMillis = System.currentTimeMillis() + cfg.rollNextDelayMillis();
        nextTabPresenceMillis = System.currentTimeMillis() + cfg.rollNextTabPresenceMillis();
    }

    private void startTasks() {
        if (scheduleTask != null) scheduleTask.cancel();
        if (sightTask != null) sightTask.cancel();

        // 1x por segundo: controla agenda de manifestacoes, expiracao e presenca aleatoria no TAB
        scheduleTask = getServer().getScheduler().runTaskTimer(this, () -> {
            long now = System.currentTimeMillis();

            if (active != null) {
                if (active.isExpired()) {
                    active.vanish(null, "tempo limite");
                }
                return;
            }

            if (now >= nextAppearanceMillis) {
                String result = tryAppearance(null, null, false, null);
                if (result == null) {
                    scheduleNext();
                } else {
                    long retry = cfg.retryMinutes() * 60_000L;
                    nextAppearanceMillis = now + retry;
                    debug("Nenhuma manifestacao elegivel (" + result + "); nova tentativa em "
                            + cfg.retryMinutes() + " min.");
                }
            }

            // Presenca ocasional apenas no Tab/chat ("I8 entrou no jogo" ... depois "I8 saiu do jogo")
            if (cfg.tabGhostEnabled() && cfg.tabRandomEnabled()
                    && !tabGhost.isVisible() && now >= nextTabPresenceMillis) {
                nextTabPresenceMillis = now + cfg.rollNextTabPresenceMillis();
                if (!getServer().getOnlinePlayers().isEmpty()) {
                    tabGhost.show(true, true);
                    tabGhost.hideAfterSeconds(cfg.tabRandomDurationSeconds(), true);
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

    /**
     * Tenta iniciar uma manifestacao.
     * @param forcedClose null = sorteia raro baseado em close-spawn.chance; true = forca perto; false = forca longe.
     * @return null se deu certo; ou uma mensagem curta explicando o motivo da falha.
     */
    private String tryAppearance(Player forcedTarget, HauntForm forcedForm,
                                 boolean ignoreAtmosphere, Boolean forcedClose) {
        if (active != null && !active.isEnded()) {
            return "ja existe uma manifestacao ativa: " + active.describe();
        }

        Player target = forcedTarget != null ? forcedTarget : pickRandomTarget();
        if (target == null) {
            return "sem jogadores elegiveis online (mundos permitidos: " + String.join(", ", cfg.allowedWorlds()) + ")";
        }

        if (forcedTarget != null && !cfg.allowedWorlds().contains(target.getWorld().getName())) {
            return target.getName() + " esta no mundo '" + target.getWorld().getName()
                    + "', fora de placement.allowed-worlds (" + String.join(", ", cfg.allowedWorlds()) + ")";
        }

        if (forcedTarget == null && !ignoreAtmosphere && !atmosphereMatches(target)) {
            return "alvo " + target.getName() + " fora da atmosfera preferida";
        }

        boolean closeScare = forcedClose != null
                ? forcedClose
                : (cfg.closeSpawnEnabled() && ThreadLocalRandom.current().nextDouble() < cfg.closeSpawnChance());

        HauntForm form = forcedForm != null
                ? forcedForm
                : (closeScare ? pickCloseForm(target.getLevel()) : HauntForm.rollForLevel(target.getLevel()));

        List<Mannequin> spawned = closeScare
                ? findAndSpawnClose(target, form)
                : findAndSpawn(target, form);

        // Se o spawn de perto nao achou espaco em volta do player, cai para o modo longe
        if ((spawned == null || spawned.isEmpty()) && closeScare && forcedClose == null) {
            closeScare = false;
            form = forcedForm != null ? forcedForm : HauntForm.rollForLevel(target.getLevel());
            spawned = findAndSpawn(target, form);
        }

        if (spawned == null || spawned.isEmpty()) {
            if (closeScare) {
                return "nenhum ponto livre perto de " + target.getName() + " ("
                        + cfg.closeMinDistance() + "-" + cfg.closeMaxDistance() + " blocos)";
            }
            return "nenhum ponto livre com linha de visao entre "
                    + (int) cfg.minDistanceFromAnyPlayer() + " e "
                    + (int) cfg.maxDistanceFromTarget() + " blocos de " + target.getName();
        }

        active = new HauntSession(this, cfg, form, target, spawned, closeScare);
        active.start();
        totalAppearances++;
        lastTargetUuid = target.getUniqueId();
        rememberTarget(target.getUniqueId());

        // Coloca o jogador fantasma I8 no Tab + mensagem "I8 entrou no jogo"
        if (tabGhost != null && cfg.tabGhostEnabled()) {
            tabGhost.show(true, true);
        }

        // Som de surgimento na posicao do jogador alvo (100% audivel independente da distancia!)
        if (cfg.soundEnabled()) {
            if (closeScare) {
                target.playSound(target.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_STARE,
                        SoundCategory.MASTER, Math.min(1.0f, cfg.spawnVolume()), 0.55f);
                target.playSound(target.getLocation(), cfg.spawnSound(),
                        SoundCategory.MASTER, Math.min(1.0f, cfg.spawnVolume()), 0.55f);
            } else {
                if (form.ambientSound()) {
                    target.playSound(target.getLocation(), cfg.spawnSound(),
                            SoundCategory.MASTER, cfg.spawnVolume(), cfg.spawnPitch());
                }
                if (form.heavySound()) {
                    target.playSound(target.getLocation(), cfg.heavySound(),
                            SoundCategory.MASTER, cfg.heavyVolume(), 0.85f);
                }
            }
        }

        getLogger().info("I8 manifestou: " + active.describe()
                + " | nivel=" + target.getLevel()
                + " | formas liberadas=" + HauntForm.unlockedCount(target.getLevel()));
        return null;
    }

    /** Para sustos de perto, prioriza formas compactas (1-2 entidades) que cabem ao lado do jogador. */
    private static HauntForm pickCloseForm(int level) {
        int unlocked = HauntForm.unlockedCount(level);
        List<HauntForm> candidates = new ArrayList<>();
        for (int i = 0; i < unlocked; i++) {
            HauntForm f = HauntForm.values()[i];
            if (f.count() <= 2) candidates.add(f);
        }
        if (candidates.isEmpty()) return HauntForm.SOLITARY;
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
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
        if (!spot.getBlock().getType().isAir()) return false;
        if (!spot.clone().add(0, 1, 0).getBlock().getType().isAir()) return false;
        if (!floating && !spot.clone().add(0, -1, 0).getBlock().getType().isSolid()) return false;

        for (Player p : getServer().getOnlinePlayers()) {
            if (!p.getWorld().equals(world)) continue;
            if (p.getLocation().distance(spot) < cfg.minDistanceFromAnyPlayer()) return false;
            if (p.getEyeLocation().distance(spot.clone().add(0, 1.6, 0))
                    < cfg.minDistanceFromAnyPlayer()) return false;
        }

        if (cfg.requireLineOfSight()) {
            Location head = spot.clone().add(0, 1.55, 0);
            if (!target.hasLineOfSight(head)) return false;
        }
        return true;
    }

    /**
     * Procura um ponto de susto BEM PERTO do alvo (ex: ao lado ou atras dele),
     * sem exigir distancia minima dos jogadores, mas mantendo chao solido e ar livre.
     */
    private List<Mannequin> findAndSpawnClose(Player target, HauntForm form) {
        World world = target.getWorld();
        Location targetLoc = target.getLocation();
        Vector look = targetLoc.getDirection().setY(0);
        if (look.lengthSquared() < 0.0001) look = new Vector(0, 0, 1);
        look.normalize();
        double baseAngle = Math.atan2(look.getZ(), look.getX());
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double minD = cfg.closeMinDistance();
        double maxD = cfg.closeMaxDistance();

        for (int attempt = 0; attempt < cfg.maxPositionAttempts(); attempt++) {
            double angleOffset;
            if (cfg.closePreferBehind() && attempt < 40) {
                // atras ou de lado (+/- 75 a 180 graus em relacao a direcao olhada)
                double side = rnd.nextBoolean() ? 1.0 : -1.0;
                angleOffset = side * Math.toRadians(75.0 + rnd.nextDouble() * 105.0);
            } else {
                angleOffset = rnd.nextDouble() * 2.0 * Math.PI;
            }
            double angle = baseAngle + angleOffset;
            double distance = minD + rnd.nextDouble() * (maxD - minD);
            int x = (int) Math.floor(targetLoc.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(targetLoc.getZ() + Math.sin(angle) * distance);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;

            // Busca o chao mais proximo da altura do jogador (funciona em cavernas e casas!)
            int baseY = targetLoc.getBlockY();
            Location center = findGroundNearY(world, x, baseY, z);
            if (center == null) continue;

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
                if (!spot.getBlock().getType().isAir()
                        || !spot.clone().add(0, 1, 0).getBlock().getType().isAir()
                        || (offset.up() <= 0.3 && !spot.clone().add(0, -1, 0).getBlock().getType().isSolid())) {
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
                if (m == null) { ok = false; break; }
                created.add(m);
            }
            if (!ok) {
                for (Mannequin m : created) if (m.isValid()) m.remove();
                continue;
            }
            debug("Spawn CLOSE ok: " + form.key() + " x" + created.size()
                    + " distancia=" + Math.round(center.distance(targetLoc) * 10.0) / 10.0 + " blocos.");
            return created;
        }
        return null;
    }

    private static Location findGroundNearY(World world, int x, int baseY, int z) {
        int[] offsets = {0, 1, -1, 2, -2, 3, -3, 4, -4};
        for (int dy : offsets) {
            int y = baseY + dy;
            if (y <= world.getMinHeight() + 1 || y >= world.getMaxHeight() - 2) continue;
            Block below = world.getBlockAt(x, y - 1, z);
            Block feet = world.getBlockAt(x, y, z);
            Block head = world.getBlockAt(x, y + 1, z);
            if (below.getType().isSolid() && !below.isLiquid()
                    && feet.getType().isAir() && head.getType().isAir()) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return null;
    }

    /** Se QUALQUER jogador olhar para qualquer I8 com linha de visao livre, some na hora. */
    private void checkSight() {
        HauntSession session = active;
        if (session == null || session.isEnded() || !session.canTriggerSight()) return;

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
            if (tabGhost != null && cfg.tabGhostEnabled() && !"desligamento".equals(reason) && !"reload".equals(reason)) {
                tabGhost.hideAfterSeconds(cfg.tabLingerSeconds(), true);
            }
        }
        scheduleNext();
    }

    void vanish(HauntSession session, Player witness, String reason) {
        session.vanish(witness, reason);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "test" -> {
                Player forced = null;
                if (args.length > 1) {
                    forced = getServer().getPlayerExact(args[1]);
                    if (forced == null) {
                        sender.sendMessage("§c[I8Haunt] Jogador nao encontrado/online: " + args[1]);
                        return true;
                    }
                }
                HauntForm forcedForm = null;
                Boolean forcedClose = null;
                if (args.length > 2) {
                    String a2 = args[2].toLowerCase(Locale.ROOT);
                    if (a2.equals("close") || a2.equals("perto")) {
                        forcedClose = true;
                    } else if (a2.equals("far") || a2.equals("longe")) {
                        forcedClose = false;
                    } else {
                        forcedForm = HauntForm.byKey(args[2]);
                        if (forcedForm == null) {
                            sender.sendMessage("§c[I8Haunt] Forma invalida: " + args[2]
                                    + ". Disponiveis: " + listFormKeys() + " (ou close/far)");
                            return true;
                        }
                    }
                }
                if (args.length > 3) {
                    String a3 = args[3].toLowerCase(Locale.ROOT);
                    if (a3.equals("close") || a3.equals("perto")) forcedClose = true;
                    else if (a3.equals("far") || a3.equals("longe")) forcedClose = false;
                }
                String err = tryAppearance(forced, forcedForm, true, forcedClose);
                if (err == null) {
                    sender.sendMessage("§a[I8Haunt] Teste disparado: " + active.describe()
                            + ". Sumira assim que alguem olhar.");
                } else {
                    sender.sendMessage("§c[I8Haunt] Falha: " + err);
                }
                return true;
            }
            case "scare" -> {
                Player forced = null;
                if (args.length > 1) {
                    forced = getServer().getPlayerExact(args[1]);
                    if (forced == null) {
                        sender.sendMessage("§c[I8Haunt] Jogador nao encontrado/online: " + args[1]);
                        return true;
                    }
                }
                String err = tryAppearance(forced, null, true, true);
                if (err == null) {
                    sender.sendMessage("§a[I8Haunt] Susto de perto disparado: " + active.describe() + "!");
                } else {
                    sender.sendMessage("§c[I8Haunt] Falha: " + err);
                }
                return true;
            }
            case "distance", "distancia" -> {
                handleDistanceCommand(sender, args);
                return true;
            }
            case "tab" -> {
                String mode = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "toggle";
                boolean turnOn = switch (mode) {
                    case "on", "show", "entrar" -> true;
                    case "off", "hide", "sair" -> false;
                    default -> !tabGhost.isVisible();
                };
                if (turnOn) {
                    if (!cfg.tabGhostEnabled()) {
                        sender.sendMessage("§c[I8Haunt] tab-ghost.enabled esta false no config.yml.");
                        return true;
                    }
                    tabGhost.show(true, true);
                    sender.sendMessage("§a[I8Haunt] Fantasma " + cfg.entityName() + " adicionado no TAB.");
                } else {
                    tabGhost.hide(true);
                    sender.sendMessage("§e[I8Haunt] Fantasma " + cfg.entityName() + " removido do TAB.");
                }
                return true;
            }
            case "vanish" -> {
                if (active == null || active.isEnded()) {
                    sender.sendMessage("§e[I8Haunt] Nenhuma manifestacao ativa agora.");
                    return true;
                }
                active.vanish(null, "comando vanish");
                sender.sendMessage("§a[I8Haunt] Manifestacao encerrada.");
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
                sender.sendMessage("§e[I8Haunt] Versao: " + getPluginMeta().getVersion()
                        + " | Ativa: " + (active == null ? "nao" : active.describe()));
                sender.sendMessage("§e[I8Haunt] Tab fantasma: "
                        + (tabGhost != null && tabGhost.isVisible() ? "ONLINE" : "offline")
                        + " (habilitado=" + cfg.tabGhostEnabled()
                        + ", proximo pulso=" + formatRemaining(nextTabPresenceMillis - System.currentTimeMillis()) + ")");
                sender.sendMessage("§e[I8Haunt] Proxima manifestacao em: "
                        + formatRemaining(nextAppearanceMillis - System.currentTimeMillis())
                        + " | total=" + totalAppearances
                        + " | ultimo alvo=" + (lastTargetUuid == null ? "-"
                        : String.valueOf(getServer().getPlayer(lastTargetUuid) != null
                                ? getServer().getPlayer(lastTargetUuid).getName() : lastTargetUuid)));
                sender.sendMessage("§e[I8Haunt] Distancia longe: "
                        + cfg.minDistanceFromAnyPlayer() + "-" + cfg.maxDistanceFromTarget()
                        + " | perto (raro): " + cfg.closeMinDistance() + "-" + cfg.closeMaxDistance()
                        + " (" + Math.round(cfg.closeSpawnChance() * 100) + "%) | mundos: "
                        + String.join(", ", cfg.allowedWorlds()));
                return true;
            }
            default -> {
                sendUsage(sender);
                return true;
            }
        }
    }

    private void handleDistanceCommand(CommandSender sender, String[] args) {
        if (args.length == 1) {
            sender.sendMessage("§e[I8Haunt] Distancias atuais:");
            sender.sendMessage("§e - Longe (normal): §f" + cfg.minDistanceFromAnyPlayer()
                    + " §ea §f" + cfg.maxDistanceFromTarget() + " §eblocos");
            sender.sendMessage("§e - Perto (susto raro): §f" + cfg.closeMinDistance()
                    + " §ea §f" + cfg.closeMaxDistance() + " §eblocos (chance: §f"
                    + Math.round(cfg.closeSpawnChance() * 100) + "%§e, habilitado=" + cfg.closeSpawnEnabled() + ")");
            sender.sendMessage("§7Use: /i8haunt distance <min> <max> | distance far <min> <max> | distance close <min> <max> [chance%]");
            return;
        }
        try {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("close") || sub.equals("perto")) {
                if (args.length < 4) {
                    sender.sendMessage("§c[I8Haunt] Uso: /i8haunt distance close <min> <max> [chance% ou 0-1]");
                    return;
                }
                double min = Math.max(1.5, Double.parseDouble(args[2]));
                double max = Math.max(min + 0.5, Double.parseDouble(args[3]));
                getConfig().set("placement.close-spawn.min-distance", min);
                getConfig().set("placement.close-spawn.max-distance", max);
                if (args.length >= 5) {
                    double ch = Double.parseDouble(args[4].replace("%", ""));
                    if (ch > 1.0) ch = ch / 100.0;
                    ch = Math.max(0.0, Math.min(1.0, ch));
                    getConfig().set("placement.close-spawn.chance", ch);
                    getConfig().set("placement.close-spawn.enabled", ch > 0.0);
                }
                saveConfig();
                reloadConfiguration();
                sender.sendMessage("§a[I8Haunt] Distancia PERTO salva: " + cfg.closeMinDistance()
                        + "-" + cfg.closeMaxDistance() + " blocos (chance: "
                        + Math.round(cfg.closeSpawnChance() * 100) + "%).");
            } else {
                int idx = (sub.equals("far") || sub.equals("longe")) ? 2 : 1;
                if (args.length < idx + 2) {
                    sender.sendMessage("§c[I8Haunt] Uso: /i8haunt distance [far] <min> <max>");
                    return;
                }
                double min = Math.max(2.0, Double.parseDouble(args[idx]));
                double max = Math.max(min + 2.0, Double.parseDouble(args[idx + 1]));
                getConfig().set("placement.min-distance-from-any-player", min);
                getConfig().set("placement.max-distance-from-target", max);
                saveConfig();
                reloadConfiguration();
                sender.sendMessage("§a[I8Haunt] Distancia LONGE salva: " + cfg.minDistanceFromAnyPlayer()
                        + "-" + cfg.maxDistanceFromTarget() + " blocos.");
            }
        } catch (NumberFormatException ex) {
            sender.sendMessage("§c[I8Haunt] Valores numericos invalidos. Ex: /i8haunt distance 20 60");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : List.of("test", "scare", "distance", "tab", "vanish", "status", "reload")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(sub);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("test") || args[0].equalsIgnoreCase("scare"))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            for (Player p : getServer().getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(pref)) out.add(p.getName());
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("test")) {
            String pref = args[2].toLowerCase(Locale.ROOT);
            for (String mode : List.of("close", "far")) {
                if (mode.startsWith(pref)) out.add(mode);
            }
            for (HauntForm f : HauntForm.values()) {
                if (f.key().startsWith(pref)) out.add(f.key());
            }
        } else if (args.length == 4 && args[0].equalsIgnoreCase("test")) {
            String pref = args[3].toLowerCase(Locale.ROOT);
            for (String mode : List.of("close", "far")) {
                if (mode.startsWith(pref)) out.add(mode);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("distance") || args[0].equalsIgnoreCase("distancia"))) {
            for (String sub : List.of("far", "close")) {
                if (sub.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(sub);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("tab")) {
            for (String sub : List.of("on", "off", "toggle")) {
                if (sub.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(sub);
            }
        }
        return out;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage("§e[I8Haunt] /i8haunt test [jogador] [forma] [close|far] | scare [jogador] | distance [far|close] <min> <max> [chance] | tab [on|off|toggle] | vanish | reload | status");
    }

    private static String listFormKeys() {
        List<String> keys = new ArrayList<>();
        for (HauntForm f : HauntForm.values()) keys.add(f.key());
        return String.join(", ", keys);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (tabGhost != null && tabGhost.isVisible()) {
            Player joined = event.getPlayer();
            getServer().getScheduler().runTaskLater(this, () -> tabGhost.sendIfVisibleTo(joined), 10L);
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
