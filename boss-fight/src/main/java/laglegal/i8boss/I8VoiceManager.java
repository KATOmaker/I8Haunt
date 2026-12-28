package laglegal.i8boss;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Collection;

/**
 * Sistema de dublagem do I8 (varias almas falando juntas).
 * Toca sons customizados do Resource Pack (<namespace>:voice.<id>)
 * e exibe legendas sincronizadas no chat, action bar e/ou title.
 */
public final class I8VoiceManager {

    public enum VoiceLine {
        PORTAL_OPEN("portal_open", "§5§l[I8] §dVocês quebraram o último selo... o Ovo do Dragão ecoou até nós.", true),
        INTRO_1("intro_1", "§8§l[I8] §7Vocês... finalmente ousaram entrar no nosso silêncio.", true),
        INTRO_2("intro_2", "§4§l[I8] §cNós observávamos de longe. Agora... não há mais para onde olhar.", true),
        ELEM_LIGHTNING("elem_lightning", "§b§l[I8] §3Os céus partem por nós!", false),
        ELEM_FIRE("elem_fire", "§6§l[I8] §cQue as cinzas lembrem seus nomes!", false),
        ELEM_EARTH("elem_earth", "§7§l[I8] §8A terra se curva... e esmaga.", false),
        ELEM_AIR("elem_air", "§f§l[I8] §7Respirem fundo. Pode ser o último ar.", false),
        TELEPORT_TAUNT("teleport_taunt", "§4§l[I8] §cAtrás de você...", false),
        RAID_1("raid_1", "§5§l[I8] §dDespertem, perdidos. Alimentem nosso coro!", false),
        PHASE2_START("phase2_start", "§4§l[I8] §cCHEGA! Vocês ferem a casca... mas somos INFINITOS!", true),
        PHASE2_SHIELD("phase2_shield", "§d§l[I8] §5Quebrem os quatro altares, se conseguirem suportar a tempestade!", true),
        SHIELD_BREAK("shield_break", "§c§l[I8] §4NÃO! Nossas vozes...!", false),
        PHASE2_RAID("phase2_raid", "§5§l[I8] §dVenham, ecos do vazio. Devorem os invasores!", false),
        PHASE2_METEOR("phase2_meteor", "§6§l[I8] §cO céu inteiro cairá sobre vocês!", false),
        PHASE3_START("phase3_start", "§4§l[I8] §0§k|§r §4§lAGORA VOCÊS OUVIRÃO TODAS AS NOSSAS ALMAS! §0§k|", true),
        PHASE3_CLONES("phase3_clones", "§4§l[I8] §cQual de nós é real? TODOS nós somos.", true),
        CLONE_HIT("clone_hit", "§8§l[I8] §7Hahaha... apenas uma sombra!", false),
        COMBO_VORTEX("combo_vortex", "§b§l[I8] §3Vórtice Elétrico! Nada escapa do vento!", false),
        COMBO_ERUPTION("combo_eruption", "§6§l[I8] §cErupção Sísmica! Ardam sob o chão!", false),
        BLINK_STRIKE("blink_strike", "§4§l[I8] §cLento demais...", false),
        PLAYER_DOWN("player_down", "§4§l[I8] §cMais uma alma se junta ao coro...", false),
        ENRAGE("enrage", "§4§l[I8] §cSE NÓS CAIRMOS, VOCÊS VÃO JUNTO!", true),
        LAST_BREATH("last_breath", "§4§l[I8] §cNÃO... NÃO PODE... ACABAR...", true),
        VICTORY("victory", "§7§l[I8] §fO silêncio... enfim... voltamos a descansar.", true),
        DEFEAT("defeat", "§4§l[I8] §cFiquem. Agora vocês também pertencem a este lugar.", true);

        private final String id;
        private final String subtitle;
        private final boolean dramaticTitle;

        VoiceLine(String id, String subtitle, boolean dramaticTitle) {
            this.id = id;
            this.subtitle = subtitle;
            this.dramaticTitle = dramaticTitle;
        }

        public String id() { return id; }
        public String subtitle() { return subtitle; }
        public boolean dramaticTitle() { return dramaticTitle; }
    }

    private final I8BossConfig cfg;

    public I8VoiceManager(I8BossConfig cfg) {
        this.cfg = cfg;
    }

    public void play(Collection<Player> players, VoiceLine line) {
        if (!cfg.voiceEnabled() || players == null || players.isEmpty()) return;
        String soundKey = cfg.voiceNamespace() + ":voice." + line.id();
        Component text = Component.text(line.subtitle());

        for (Player p : players) {
            if (!p.isOnline()) continue;
            // Toca o audio customizado do resource pack na posicao do player
            p.playSound(p.getLocation(), soundKey, SoundCategory.VOICE, cfg.voiceVolume(), 1.0f);
            if (cfg.subtitlesInChat()) {
                p.sendMessage(text);
            }
            if (cfg.subtitlesInActionbar()) {
                p.sendActionBar(text);
            }
            if (cfg.dramaticTitles() && line.dramaticTitle()) {
                p.showTitle(Title.title(
                        Component.text("§4§lI8"),
                        text,
                        Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2600), Duration.ofMillis(600))
                ));
            }
        }
    }
}
