package laglegal.i8boss;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

/**
 * Gerencia o acesso pos-Ender Dragon a dimensao do I8 ("i8_void"):
 *  1. Receita do item "Selo do I8" (usa Elytra, Bafo do Dragao, Estrela do Nether,
 *     Casco de Shulker, Fragmento de Eco e Lingote de Netherite).
 *  2. Ritual no Ovo do Dragao sobre Obsidiana Chorona + 4 Hastes do End/Lanternas de Alma.
 *  3. Abre uma Fenda do Vazio temporaria que puxa os jogadores para a boss fight!
 */
public final class VoidPortalManager implements Listener {

    private final I8BossPlugin plugin;
    private final I8BossConfig cfg;
    private final NamespacedKey sealKey;
    private final NamespacedKey recipeKey;

    private Location portalLocation;
    private int portalSecondsLeft;
    private BukkitTask portalTask;

    public VoidPortalManager(I8BossPlugin plugin, I8BossConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.sealKey = new NamespacedKey(plugin, "void_seal");
        this.recipeKey = new NamespacedKey(plugin, "void_seal_recipe");
    }

    public void registerRecipe() {
        plugin.getServer().removeRecipe(recipeKey);
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createSealItem(1));
        recipe.shape("EYE", "DND", "SBS");
        recipe.setIngredient('E', Material.ECHO_SHARD);
        recipe.setIngredient('Y', Material.ELYTRA);
        recipe.setIngredient('D', Material.DRAGON_BREATH);
        recipe.setIngredient('N', Material.NETHER_STAR);
        recipe.setIngredient('S', Material.SHULKER_SHELL);
        recipe.setIngredient('B', Material.NETHERITE_INGOT);
        plugin.getServer().addRecipe(recipe);
    }

    public ItemStack createSealItem(int amount) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("§4§lSelo do I8 §8(Coração do Silêncio)"));
            meta.lore(List.of(
                    Component.text("§7Forjado com ecos do fim após a queda do Dragão."),
                    Component.text("§7"),
                    Component.text("§dRitual para abrir a Fenda do Vazio:"),
                    Component.text("§e1. §fColoque um §dOvo do Dragão §fsobre §5Obsidiana Chorona"),
                    Component.text("§e2. §fColoque §f4 Hastes do End §fou §bLanternas de Alma"),
                    Component.text("§7   nos 4 lados (a 2 blocos de distância)"),
                    Component.text("§e3. §fClique com botão direito no Ovo segurando este Selo")
            ));
            meta.setEnchantmentGlintOverride(true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(sealKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isSealItem(ItemStack item) {
        if (item == null || item.getType() != Material.ECHO_SHARD || !item.hasItemMeta()) return false;
        Byte flag = item.getItemMeta().getPersistentDataContainer().get(sealKey, PersistentDataType.BYTE);
        return flag != null && flag == 1;
    }

    public boolean isPortalOpen() {
        return portalLocation != null && portalSecondsLeft > 0;
    }

    /** Abre a Fenda do Vazio no local informado. */
    public void openPortal(Location loc, Player opener) {
        closePortal();
        World w = loc.getWorld();
        if (w == null) return;
        portalLocation = loc.clone().add(0, 1.5, 0);
        portalSecondsLeft = cfg.portalDurationSeconds();

        w.strikeLightningEffect(loc);
        w.playSound(loc, Sound.ENTITY_WITHER_SPAWN, SoundCategory.MASTER, 1.4f, 0.55f);
        w.playSound(loc, Sound.BLOCK_END_PORTAL_SPAWN, SoundCategory.MASTER, 1.5f, 0.6f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, portalLocation, 2, 0.8, 0.8, 0.8, 0, null, true);

        plugin.voice().play(List.of(opener), I8VoiceManager.VoiceLine.PORTAL_OPEN);
        plugin.getServer().broadcast(Component.text(
                "§5§l[Fenda do Vazio] §d" + opener.getName() + " §fquebrou o selo do Ovo do Dragão! "
                        + "A Fenda para o domínio de §4§lI8 §ffoi aberta por §e" + portalSecondsLeft + "s§f!"));

        portalTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickPortal, 5L, 5L);
    }

    private void tickPortal() {
        if (portalLocation == null || portalLocation.getWorld() == null) {
            closePortal();
            return;
        }
        World w = portalLocation.getWorld();
        double x = portalLocation.getX(), y = portalLocation.getY(), z = portalLocation.getZ();

        // Anel visual da Fenda do Vazio
        w.spawnParticle(Particle.PORTAL, x, y, z, 25, 0.8, 1.2, 0.8, 0.6, null, true);
        w.spawnParticle(Particle.REVERSE_PORTAL, x, y, z, 15, 0.7, 1.0, 0.7, 0.2, null, true);
        w.spawnParticle(Particle.DUST, x, y, z, 8, 1.0, 1.2, 1.0, 0.05,
                new Particle.DustOptions(Color.fromRGB(165, 0, 0), 2.0f), true);
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, x, y, z, 4, 0.6, 0.9, 0.6, 0.02, null, true);

        // Jogadores que encostarem na Fenda entram na sala do boss
        for (Player p : w.getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            if (p.getLocation().distance(portalLocation) <= 2.4) {
                plugin.enterThroughPortal(p);
            }
        }

        // Diminui timer a cada 4 ticks de task (4 * 5 = 20 ticks = 1s)
        if (plugin.getServer().getCurrentTick() % 20 < 5) {
            portalSecondsLeft--;
            if (portalSecondsLeft <= 0) {
                closePortal();
            }
        }
    }

    public void closePortal() {
        if (portalTask != null) {
            portalTask.cancel();
            portalTask = null;
        }
        portalLocation = null;
        portalSecondsLeft = 0;
    }

    /** Verifica se o Ovo do Dragao esta montado no altar correto. */
    public boolean isValidAltar(Block eggBlock) {
        if (eggBlock.getType() != Material.DRAGON_EGG) return false;
        Block base = eggBlock.getRelative(0, -1, 0);
        if (base.getType() != Material.CRYING_OBSIDIAN) return false;
        int[][] dirs = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
        for (int[] d : dirs) {
            Material m = base.getRelative(d[0], 1, d[1]).getType();
            if (m != Material.END_ROD && m != Material.SOUL_LANTERN) {
                return false;
            }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAltarInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null || clicked.getType() != Material.DRAGON_EGG) return;

        Player p = event.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!isSealItem(hand)) return;

        // Impede o teleporte vanilla do Ovo do Dragao ao usar o Selo
        event.setCancelled(true);

        if (isPortalOpen()) {
            p.sendMessage("§c[I8Boss] Ja existe uma Fenda do Vazio aberta!");
            return;
        }
        if (p.getLevel() < cfg.minLevel() && !p.hasPermission("i8boss.admin")) {
            p.sendMessage("§c[I8Boss] Nivel minimo necessario para romper o selo: " + cfg.minLevel());
            return;
        }
        if (!isValidAltar(clicked)) {
            p.sendMessage("§c[I8Boss] Altar incompleto! Coloque §5Obsidiana Chorona §cembaixo do Ovo do Dragao e §f4 Hastes do End §c(ou Lanternas de Alma) a 2 blocos de cada lado (N/S/L/O).");
            return;
        }

        if (cfg.consumeSeal()) {
            hand.setAmount(hand.getAmount() - 1);
        }
        if (cfg.consumeDragonEgg()) {
            clicked.setType(Material.AIR);
        }
        openPortal(clicked.getLocation().add(0.5, 0.0, 0.5), p);
    }
}
