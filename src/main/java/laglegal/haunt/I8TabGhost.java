package laglegal.haunt;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.world.level.GameType;
import org.bukkit.SoundCategory;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gerencia o jogador fantasma "I8" na Tab list e as mensagens falsas de entrada/saida no chat.
 *
 * Nao cria um ServerPlayer real: usa apenas pacotes PlayerInfoUpdate / PlayerInfoRemove.
 * Zero impacto no mundo, nao ocupa vaga real de jogador e nao pode sofrer dano.
 */
public final class I8TabGhost {

    private static final EnumSet<ClientboundPlayerInfoUpdatePacket.Action> ADD_ACTIONS = EnumSet.of(
            ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
            ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
            ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
            ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
            ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
            ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT
    );

    private final I8Haunt plugin;
    private HauntConfig cfg;
    private boolean visible;
    private BukkitTask lingerTask;
    private GameProfile cachedProfile;

    public I8TabGhost(I8Haunt plugin, HauntConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.cachedProfile = buildGameProfile(cfg);
    }

    public void updateConfig(HauntConfig newCfg) {
        boolean wasVisible = this.visible;
        if (wasVisible) {
            hide(false);
        }
        this.cfg = newCfg;
        this.cachedProfile = buildGameProfile(newCfg);
        if (wasVisible && newCfg.tabGhostEnabled()) {
            show(false, false);
        }
    }

    public boolean isVisible() {
        return visible;
    }

    private static GameProfile buildGameProfile(HauntConfig cfg) {
        String value = cfg.skinTexturesValue();
        String sig = cfg.skinTexturesSignature();
        if (value.isBlank() || sig.isBlank()) {
            value = I8Entity.DEFAULT_SKIN_VALUE;
            sig = I8Entity.DEFAULT_SKIN_SIGNATURE;
        }
        Multimap<String, Property> props = HashMultimap.create();
        props.put("textures", new Property("textures", value, sig));
        return new GameProfile(cfg.profileUuid(), cfg.entityName(), new PropertyMap(props));
    }

    private ClientboundPlayerInfoUpdatePacket buildAddPacket() {
        ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
                cachedProfile.id(),
                cachedProfile,
                true,
                cfg.tabLatency(),
                GameType.SURVIVAL,
                Component.literal(cfg.tabDisplayName()),
                true,
                0,
                null
        );
        return new ClientboundPlayerInfoUpdatePacket(ADD_ACTIONS, entry);
    }

    private ClientboundPlayerInfoRemovePacket buildRemovePacket() {
        return new ClientboundPlayerInfoRemovePacket(List.of(cachedProfile.id()));
    }

    /** Exibe o I8 no Tab list e opcionalmente envia mensagem de entrada e som. */
    public void show(boolean announceJoin, boolean playJoinSound) {
        if (!cfg.tabGhostEnabled()) return;
        cancelLinger();

        boolean alreadyVisible = visible;
        visible = true;
        ClientboundPlayerInfoUpdatePacket packet = buildAddPacket();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            sendPacket(p, packet);
            if (!alreadyVisible && playJoinSound && cfg.soundEnabled() && cfg.joinSoundEnabled()) {
                p.playSound(p.getLocation(), cfg.joinSound(), SoundCategory.MASTER,
                        cfg.joinSoundVolume(), cfg.joinSoundPitch());
            }
        }

        if (!alreadyVisible && announceJoin && cfg.chatMessagesEnabled()) {
            String msg = pickMessage(cfg.joinMessages(), "§eI8 entrou no jogo");
            if (!msg.isBlank()) {
                broadcastMessage(msg);
            }
            if (cfg.ambientMessagesEnabled()
                    && !cfg.ambientMessages().isEmpty()
                    && ThreadLocalRandom.current().nextDouble() < cfg.ambientMessageChance()) {
                String ambient = pickMessage(cfg.ambientMessages(), "");
                if (!ambient.isBlank()) {
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        if (visible) broadcastMessage(ambient);
                    }, 60L + ThreadLocalRandom.current().nextInt(80));
                }
            }
        }
    }

    /** Remove o I8 do Tab list e opcionalmente envia mensagem de saida. */
    public void hide(boolean announceLeave) {
        cancelLinger();
        if (!visible) return;
        visible = false;

        ClientboundPlayerInfoRemovePacket packet = buildRemovePacket();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            sendPacket(p, packet);
        }

        if (announceLeave && cfg.chatMessagesEnabled()) {
            String msg = pickMessage(cfg.leaveMessages(), "§eI8 saiu do jogo");
            if (!msg.isBlank()) {
                broadcastMessage(msg);
            }
        }
    }

    /** Agenda a remocao do I8 do Tab list depois de N segundos. */
    public void hideAfterSeconds(int seconds, boolean announceLeave) {
        if (!visible) return;
        cancelLinger();
        if (seconds <= 0) {
            hide(announceLeave);
            return;
        }
        lingerTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            lingerTask = null;
            hide(announceLeave);
        }, seconds * 20L);
    }

    /** Quando um novo jogador entra enquanto o I8 esta ativo no Tab, reenvia o pacote. */
    public void sendIfVisibleTo(Player player) {
        if (!visible || !cfg.tabGhostEnabled() || player == null || !player.isOnline()) return;
        sendPacket(player, buildAddPacket());
    }

    public void cleanup() {
        hide(false);
    }

    private void cancelLinger() {
        if (lingerTask != null) {
            lingerTask.cancel();
            lingerTask = null;
        }
    }

    private void broadcastMessage(String formatted) {
        net.kyori.adventure.text.Component component =
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                        .deserialize(formatted);
        plugin.getServer().broadcast(component);
        plugin.getLogger().info("[I8Tab] " + formatted.replaceAll("§.", ""));
    }

    private static String pickMessage(List<String> list, String fallback) {
        if (list == null || list.isEmpty()) return fallback;
        return list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    private void sendPacket(Player player, Packet<?> packet) {
        try {
            ((CraftPlayer) player).getHandle().connection.send(packet);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Falha ao enviar pacote de Tab do I8 para "
                    + player.getName() + ": " + ex.getMessage());
        }
    }
}
