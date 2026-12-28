package laglegal.haunt;

import org.bukkit.entity.Pose;

import java.util.concurrent.ThreadLocalRandom;

/**
 * As 10 formas de manifestacao do I8.
 * Ordem = ordem de desbloqueio conforme o nivel de XP do jogador alvo:
 *   nivel  0-10  -> 2 formas (indices 0..1)
 *   nivel 11-20  -> 4 formas (indices 0..3)
 *   nivel 21-30  -> 6 formas (indices 0..5)
 *   nivel 31-40  -> 8 formas (indices 0..7)
 *   nivel 41+    -> 10 formas (indices 0..9)
 *
 * Todas as formas sao estritamente visuais: nenhuma interage com o mundo ou jogadores.
 * Todas agora emitem particulas forcadas (visiveis de longe) e som audivel.
 */
public enum HauntForm {

    SOLITARY("solitario", "I8 solitario, parado, com nevoa sutil e som ambiente", BloodStyle.DRIP,
            true, false, false, new Offset[]{
                    new Offset(0, 0, 0, Pose.STANDING)
            }),

    FIVE_IN_A_ROW("cinco_em_fila", "5 I8 lado a lado em uma fila", BloodStyle.DRIP,
            true, false, false, new Offset[]{
                    new Offset(0, 0, -2, Pose.STANDING),
                    new Offset(0, 0, -1, Pose.STANDING),
                    new Offset(0, 0, 0, Pose.STANDING),
                    new Offset(0, 0, 1, Pose.STANDING),
                    new Offset(0, 0, 2, Pose.STANDING)
            }),

    DISTANT_WATCHER("observador", "1 I8 imovel observando de longe, sangue pingando", BloodStyle.DRIP,
            true, false, false, new Offset[]{
                    new Offset(0, 0, 0, Pose.STANDING)
            }),

    TWIN_SHADOWS("ge_meos", "2 I8 assimetricos, um em pe e um agachado", BloodStyle.DRIP,
            true, false, false, new Offset[]{
                    new Offset(0, 0, -1, Pose.STANDING),
                    new Offset(0, 0, 1, Pose.SNEAKING)
            }),

    BLOOD_PILLAR("pilar_de_sangue", "1 I8 dentro de uma coluna de poeira vermelha", BloodStyle.COLUMN,
            true, true, false, new Offset[]{
                    new Offset(0, 0, 0, Pose.STANDING)
            }),

    SILENT_TRIANGLE("triangulo_silencioso", "3 I8 em triangulo, nevoa de sangue e som sutil", BloodStyle.MIST,
            true, false, false, new Offset[]{
                    new Offset(-1, 0, 0, Pose.STANDING),
                    new Offset(1, 0, -1.5, Pose.STANDING),
                    new Offset(1, 0, 1.5, Pose.STANDING)
            }),

    CROSS_FORMATION("cruz_flutuante", "4 I8 em cruz mais 1 flutuando acima, chuva de sangue", BloodStyle.RAIN,
            true, true, false, new Offset[]{
                    new Offset(0, 0, 0, Pose.STANDING),
                    new Offset(1, 0, 0, Pose.STANDING),
                    new Offset(-1, 0, 0, Pose.STANDING),
                    new Offset(2, 0, 0, Pose.STANDING),
                    new Offset(1, 1.4, 0, Pose.STANDING)
            }),

    GLITCH("pisca_pisca", "1 I8 piscando (aparece/desaparece) com som seco", BloodStyle.GLITCH,
            true, true, true, new Offset[]{
                    new Offset(0, 0, 0, Pose.STANDING)
            }),

    BLOOD_CIRCLE("circulo_de_sangue", "6 I8 em circulo com poeira vermelha orbitando", BloodStyle.ORBIT,
            true, true, false, circleOffsets(6, 3.0)),

    PHANTOM_PROCESSION("procissao", "8 I8 em duas fileiras, sangue denso + som pesado", BloodStyle.HEAVY,
            true, true, false, new Offset[]{
                    new Offset(0, 0, -3, Pose.STANDING),
                    new Offset(0, 0, -1, Pose.STANDING),
                    new Offset(0, 0, 1, Pose.STANDING),
                    new Offset(0, 0, 3, Pose.STANDING),
                    new Offset(2, 0, -3, Pose.STANDING),
                    new Offset(2, 0, -1, Pose.STANDING),
                    new Offset(2, 0, 1, Pose.STANDING),
                    new Offset(2, 0, 3, Pose.STANDING)
            });

    public enum BloodStyle { NONE, DRIP, COLUMN, MIST, RAIN, ORBIT, GLITCH, HEAVY }

    public record Offset(double forward, double up, double right, Pose pose) {}

    private final String key;
    private final String description;
    private final BloodStyle bloodStyle;
    private final boolean ambientSound;
    private final boolean heavySound;
    private final boolean flicker;
    private final Offset[] offsets;

    HauntForm(String key, String description, BloodStyle bloodStyle, boolean ambientSound,
              boolean heavySound, boolean flicker, Offset[] offsets) {
        this.key = key;
        this.description = description;
        this.bloodStyle = bloodStyle;
        this.ambientSound = ambientSound;
        this.heavySound = heavySound;
        this.flicker = flicker;
        this.offsets = offsets;
    }

    private static Offset[] circleOffsets(int count, double radius) {
        Offset[] arr = new Offset[count];
        for (int i = 0; i < count; i++) {
            double angle = 2.0 * Math.PI * i / count;
            arr[i] = new Offset(Math.cos(angle) * radius, 0, Math.sin(angle) * radius, Pose.STANDING);
        }
        return arr;
    }

    /** Busca uma forma pelo nome interno (case-insensitive). */
    public static HauntForm byKey(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String needle = raw.trim().toLowerCase();
        for (HauntForm form : values()) {
            if (form.key.equalsIgnoreCase(needle) || form.name().equalsIgnoreCase(needle)) {
                return form;
            }
        }
        return null;
    }

    /** Quantas formas estao liberadas para determinado nivel de XP. */
    public static int unlockedCount(int level) {
        int tier = (int) Math.ceil(Math.max(0, level) / 10.0);
        return Math.min(values().length, Math.max(2, tier * 2));
    }

    /** Sorteia uma forma entre as liberadas para o nivel informado. */
    public static HauntForm rollForLevel(int level) {
        return values()[ThreadLocalRandom.current().nextInt(unlockedCount(level))];
    }

    public String key() { return key; }
    public String description() { return description; }
    public BloodStyle bloodStyle() { return bloodStyle; }
    public boolean ambientSound() { return ambientSound; }
    public boolean heavySound() { return heavySound; }
    public boolean flicker() { return flicker; }
    public Offset[] offsets() { return offsets; }
    public int count() { return offsets.length; }
}
