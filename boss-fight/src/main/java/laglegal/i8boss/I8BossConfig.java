package laglegal.i8boss;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Configuracao tipada do I8BossFight. */
public final class I8BossConfig {

    public record LootEntry(Material material, int min, int max, int weight) {}

    private final String dimensionName;
    private final int floorY;
    private final int arenaRadius;
    private final String returnWorld;
    private final double returnX, returnY, returnZ;
    private final float returnYaw;

    private final int minLevel;
    private final int maxPlayers;
    private final boolean pullAllPlayers;
    private final boolean pullLateJoiners;
    private final int soloCountdown;
    private final int groupCountdown;
    private final int lootTimeSeconds;
    private final int defeatScreenSeconds;

    private final String bossName;
    private final UUID profileUuid;
    private final String skinValue;
    private final String skinSignature;
    private final double baseHealth;
    private final double healthPerExtraPlayer;
    private final double healthPerLevel;
    private final double damagePerLevel;
    private final double armor;
    private final double armorToughness;
    private final double damageP1, damageP2, damageP3;
    private final double scaleP1, scaleP2, scaleP3;
    private final double phase2Threshold;
    private final double phase3Threshold;
    private final double enrageThreshold;
    private final int rewardXp;

    private final int lootRolls;
    private final List<LootEntry> lootTable;

    private final boolean voiceEnabled;
    private final String voiceNamespace;
    private final float voiceVolume;
    private final boolean subtitlesInChat;
    private final boolean subtitlesInActionbar;
    private final boolean dramaticTitles;

    private final boolean portalEnabled;
    private final int portalDurationSeconds;
    private final boolean consumeSeal;
    private final boolean consumeDragonEgg;

    public I8BossConfig(FileConfiguration cfg) {
        ConfigurationSection dim = cfg.getConfigurationSection("dimension");
        dimensionName = str(dim, "name", "i8_void");
        floorY = intOf(dim, "floor-y", 100);
        arenaRadius = Math.max(20, intOf(dim, "arena-radius", 34));
        returnWorld = str(dim, "return-world", "hub");
        returnX = doubleOf(dim, "return-x", 0.5);
        returnY = doubleOf(dim, "return-y", 117.0);
        returnZ = doubleOf(dim, "return-z", 0.5);
        returnYaw = (float) doubleOf(dim, "return-yaw", 0.0);

        ConfigurationSection entry = cfg.getConfigurationSection("entry");
        minLevel = Math.max(0, intOf(entry, "min-level", 20));
        maxPlayers = Math.max(1, intOf(entry, "max-players", 100));
        pullAllPlayers = bool(entry, "pull-all-players", true);
        pullLateJoiners = bool(entry, "pull-late-joiners", true);
        soloCountdown = Math.max(3, intOf(entry, "solo-countdown-seconds", 15));
        groupCountdown = Math.max(3, intOf(entry, "group-countdown-seconds", 10));
        lootTimeSeconds = Math.max(10, intOf(entry, "loot-time-seconds", 45));
        defeatScreenSeconds = Math.max(3, intOf(entry, "defeat-screen-seconds", 8));

        ConfigurationSection boss = cfg.getConfigurationSection("boss");
        bossName = str(boss, "name", "I8, Coro das Almas");
        profileUuid = parseUuid(str(boss, "profile-uuid", "00000018-0018-4018-8018-000000000018"));
        skinValue = str(boss, "skin-textures-value", "");
        skinSignature = str(boss, "skin-textures-signature", "");
        baseHealth = Math.max(100.0, doubleOf(boss, "base-health", 2600.0));
        healthPerExtraPlayer = Math.max(0.0, doubleOf(boss, "health-per-extra-player", 0.55));
        healthPerLevel = Math.max(0.0, doubleOf(boss, "health-per-level", 0.025));
        damagePerLevel = Math.max(0.0, doubleOf(boss, "damage-per-level", 0.015));
        armor = Math.max(0.0, doubleOf(boss, "armor", 14.0));
        armorToughness = Math.max(0.0, doubleOf(boss, "armor-toughness", 8.0));
        damageP1 = Math.max(2.0, doubleOf(boss, "damage-phase-1", 20.0));
        damageP2 = Math.max(2.0, doubleOf(boss, "damage-phase-2", 28.0));
        damageP3 = Math.max(2.0, doubleOf(boss, "damage-phase-3", 36.0));
        scaleP1 = Math.max(0.8, doubleOf(boss, "scale-phase-1", 1.35));
        scaleP2 = Math.max(0.8, doubleOf(boss, "scale-phase-2", 1.65));
        scaleP3 = Math.max(0.8, doubleOf(boss, "scale-phase-3", 2.00));
        phase2Threshold = clamp01(doubleOf(boss, "phase-2-threshold", 0.66));
        phase3Threshold = clamp01(doubleOf(boss, "phase-3-threshold", 0.33));
        enrageThreshold = clamp01(doubleOf(boss, "enrage-threshold", 0.15));
        rewardXp = Math.max(0, intOf(boss, "reward-xp", 2500));

        ConfigurationSection loot = cfg.getConfigurationSection("loot");
        lootRolls = Math.max(1, intOf(loot, "rolls", 8));
        List<LootEntry> parsed = new ArrayList<>();
        if (loot != null) {
            for (String line : loot.getStringList("table")) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length < 4) continue;
                Material mat = Material.matchMaterial(parts[0].toUpperCase());
                if (mat == null) continue;
                try {
                    int min = Math.max(1, Integer.parseInt(parts[1]));
                    int max = Math.max(min, Integer.parseInt(parts[2]));
                    int weight = Math.max(1, Integer.parseInt(parts[3]));
                    parsed.add(new LootEntry(mat, min, max, weight));
                } catch (NumberFormatException ignored) {}
            }
        }
        if (parsed.isEmpty()) {
            parsed.add(new LootEntry(Material.NETHERITE_INGOT, 2, 4, 20));
            parsed.add(new LootEntry(Material.DIAMOND_BLOCK, 3, 6, 25));
            parsed.add(new LootEntry(Material.ENCHANTED_GOLDEN_APPLE, 2, 4, 18));
        }
        lootTable = List.copyOf(parsed);

        ConfigurationSection voice = cfg.getConfigurationSection("voice");
        voiceEnabled = bool(voice, "enabled", true);
        voiceNamespace = str(voice, "namespace", "i8boss");
        voiceVolume = (float) Math.max(0.0, Math.min(2.0, doubleOf(voice, "volume", 1.0)));
        subtitlesInChat = bool(voice, "subtitles-in-chat", true);
        subtitlesInActionbar = bool(voice, "subtitles-in-actionbar", true);
        dramaticTitles = bool(voice, "dramatic-titles", true);

        ConfigurationSection portal = cfg.getConfigurationSection("portal");
        portalEnabled = bool(portal, "enabled", true);
        portalDurationSeconds = Math.max(15, intOf(portal, "duration-seconds", 60));
        consumeSeal = bool(portal, "consume-seal", true);
        consumeDragonEgg = bool(portal, "consume-dragon-egg", false);
    }

    private static String str(ConfigurationSection s, String k, String d) {
        return s == null ? d : (s.getString(k) == null ? d : s.getString(k));
    }
    private static boolean bool(ConfigurationSection s, String k, boolean d) { return s == null ? d : s.getBoolean(k, d); }
    private static int intOf(ConfigurationSection s, String k, int d) { return s == null ? d : s.getInt(k, d); }
    private static double doubleOf(ConfigurationSection s, String k, double d) { return s == null ? d : s.getDouble(k, d); }
    private static double clamp01(double v) { return Math.max(0.05, Math.min(0.95, v)); }
    private static UUID parseUuid(String raw) {
        try { return UUID.fromString(raw.trim()); }
        catch (IllegalArgumentException ex) { return UUID.fromString("00000018-0018-4018-8018-000000000018"); }
    }

    public String dimensionName() { return dimensionName; }
    public int floorY() { return floorY; }
    public int arenaRadius() { return arenaRadius; }
    public String returnWorld() { return returnWorld; }
    public double returnX() { return returnX; }
    public double returnY() { return returnY; }
    public double returnZ() { return returnZ; }
    public float returnYaw() { return returnYaw; }

    public int minLevel() { return minLevel; }
    public int maxPlayers() { return maxPlayers; }
    public boolean pullAllPlayers() { return pullAllPlayers; }
    public boolean pullLateJoiners() { return pullLateJoiners; }
    public int soloCountdown() { return soloCountdown; }
    public int groupCountdown() { return groupCountdown; }
    public int lootTimeSeconds() { return lootTimeSeconds; }
    public int defeatScreenSeconds() { return defeatScreenSeconds; }

    public String bossName() { return bossName; }
    public UUID profileUuid() { return profileUuid; }
    public String skinValue() { return skinValue; }
    public String skinSignature() { return skinSignature; }
    public double baseHealth() { return baseHealth; }
    public double healthPerExtraPlayer() { return healthPerExtraPlayer; }
    public double healthPerLevel() { return healthPerLevel; }
    public double damagePerLevel() { return damagePerLevel; }
    public double armor() { return armor; }
    public double armorToughness() { return armorToughness; }
    public double damageP1() { return damageP1; }
    public double damageP2() { return damageP2; }
    public double damageP3() { return damageP3; }
    public double scaleP1() { return scaleP1; }
    public double scaleP2() { return scaleP2; }
    public double scaleP3() { return scaleP3; }
    public double phase2Threshold() { return phase2Threshold; }
    public double phase3Threshold() { return phase3Threshold; }
    public double enrageThreshold() { return enrageThreshold; }
    public int rewardXp() { return rewardXp; }

    public int lootRolls() { return lootRolls; }
    public List<LootEntry> lootTable() { return lootTable; }

    public boolean voiceEnabled() { return voiceEnabled; }
    public String voiceNamespace() { return voiceNamespace; }
    public float voiceVolume() { return voiceVolume; }
    public boolean subtitlesInChat() { return subtitlesInChat; }
    public boolean subtitlesInActionbar() { return subtitlesInActionbar; }
    public boolean dramaticTitles() { return dramaticTitles; }

    public boolean portalEnabled() { return portalEnabled; }
    public int portalDurationSeconds() { return portalDurationSeconds; }
    public boolean consumeSeal() { return consumeSeal; }
    public boolean consumeDragonEgg() { return consumeDragonEgg; }
}
