package laglegal.haunt;

import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Leitura tipada e segura do config.yml do I8Haunt.
 */
public final class HauntConfig {

    public record IntervalOption(int minutes, int weight) {}

    private final String entityName;
    private final boolean showName;
    private final UUID profileUuid;
    private final String skinTexturesValue;
    private final String skinTexturesSignature;
    private final boolean cape;
    private final boolean jacket;
    private final boolean hats;

    private final List<IntervalOption> intervals;
    private final int jitterMinutes;
    private final int retryMinutes;
    private final int maxLifetimeSeconds;
    private final int checkSightTicks;
    private final int recentTargetMemory;

    private final List<String> allowedWorlds;
    private final double minDistanceFromAnyPlayer;
    private final double maxDistanceFromTarget;
    private final boolean requireLineOfSight;
    private final double sightCosine;
    private final int maxPositionAttempts;

    private final long nightStart;
    private final long nightEnd;
    private final double chanceOutsideAtmosphere;

    private final boolean particlesEnabled;
    private final int particleRed;
    private final int particleGreen;
    private final int particleBlue;
    private final double particleDensity;

    private final boolean soundEnabled;
    private final Sound spawnSound;
    private final float spawnVolume;
    private final float spawnPitch;
    private final Sound vanishSound;
    private final float vanishVolume;
    private final float vanishPitch;
    private final Sound heavySound;
    private final float heavyVolume;

    private final boolean debug;

    public HauntConfig(FileConfiguration cfg) {
        ConfigurationSection entity = cfg.getConfigurationSection("entity");
        entityName = str(entity, "name", "I8");
        showName = bool(entity, "show-name", true);
        profileUuid = parseUuid(str(entity, "profile-uuid", "742408728da244fb9d5acae51ab2dc39"));
        skinTexturesValue = str(entity, "skin-textures-value", "");
        skinTexturesSignature = str(entity, "skin-textures-signature", "");
        cape = bool(entity, "cape", false);
        jacket = bool(entity, "jacket", true);
        hats = bool(entity, "hats", true);

        ConfigurationSection timing = cfg.getConfigurationSection("timing");
        List<IntervalOption> parsedIntervals = new ArrayList<>();
        List<?> rawIntervals = timing != null ? timing.getList("intervals") : null;
        if (rawIntervals != null) {
            for (Object entry : rawIntervals) {
                if (entry instanceof ConfigurationSection sec) {
                    int minutes = Math.max(1, sec.getInt("minutes", 35));
                    int weight = Math.max(1, sec.getInt("weight", 10));
                    parsedIntervals.add(new IntervalOption(minutes, weight));
                }
            }
        }
        if (parsedIntervals.isEmpty()) {
            parsedIntervals.add(new IntervalOption(35, 35));
            parsedIntervals.add(new IntervalOption(60, 25));
            parsedIntervals.add(new IntervalOption(120, 20));
            parsedIntervals.add(new IntervalOption(180, 20));
        }
        intervals = List.copyOf(parsedIntervals);
        jitterMinutes = Math.max(0, intOf(timing, "jitter-minutes", 4));
        retryMinutes = Math.max(1, intOf(timing, "retry-minutes", 10));
        maxLifetimeSeconds = Math.max(5, intOf(timing, "max-lifetime-seconds", 75));
        checkSightTicks = Math.max(1, intOf(timing, "check-sight-ticks", 2));
        recentTargetMemory = Math.max(0, intOf(timing, "recent-target-memory", 3));

        ConfigurationSection placement = cfg.getConfigurationSection("placement");
        List<String> worlds = placement != null ? placement.getStringList("allowed-worlds") : List.of();
        allowedWorlds = worlds.isEmpty() ? List.of("world") : List.copyOf(worlds);
        minDistanceFromAnyPlayer = Math.max(16.0, doubleOf(placement, "min-distance-from-any-player", 48.0));
        maxDistanceFromTarget = Math.max(minDistanceFromAnyPlayer + 8.0,
                doubleOf(placement, "max-distance-from-target", 96.0));
        requireLineOfSight = bool(placement, "require-line-of-sight", true);
        double coneDegrees = Math.max(5.0, Math.min(80.0, doubleOf(placement, "sight-cone-degrees", 30.0)));
        sightCosine = Math.cos(Math.toRadians(coneDegrees));
        maxPositionAttempts = Math.max(5, intOf(placement, "max-position-attempts", 60));

        ConfigurationSection atmosphere = cfg.getConfigurationSection("atmosphere");
        nightStart = longOf(atmosphere, "night-start", 12500L);
        nightEnd = longOf(atmosphere, "night-end", 23500L);
        chanceOutsideAtmosphere = Math.max(0.0, Math.min(1.0,
                doubleOf(atmosphere, "chance-outside-atmosphere", 0.20)));

        ConfigurationSection particles = cfg.getConfigurationSection("particles");
        particlesEnabled = bool(particles, "enabled", true);
        List<Integer> rgb = particles != null ? particles.getIntegerList("color-rgb") : List.of();
        particleRed = rgb.size() > 0 ? clampColor(rgb.get(0)) : 145;
        particleGreen = rgb.size() > 1 ? clampColor(rgb.get(1)) : 0;
        particleBlue = rgb.size() > 2 ? clampColor(rgb.get(2)) : 0;
        particleDensity = Math.max(0.0, Math.min(2.0, doubleOf(particles, "density", 1.0)));

        ConfigurationSection sound = cfg.getConfigurationSection("sound");
        soundEnabled = bool(sound, "enabled", true);
        spawnSound = parseSound(str(sound, "spawn-sound", "AMBIENT_CAVE"), Sound.AMBIENT_CAVE);
        spawnVolume = (float) Math.max(0.0, Math.min(1.0, doubleOf(sound, "spawn-volume", 0.35)));
        spawnPitch = (float) Math.max(0.1, Math.min(3.0, doubleOf(sound, "spawn-pitch", 0.80)));
        vanishSound = parseSound(str(sound, "vanish-sound", "ENTITY_ENDERMAN_TELEPORT"),
                Sound.ENTITY_ENDERMAN_TELEPORT);
        vanishVolume = (float) Math.max(0.0, Math.min(1.0, doubleOf(sound, "vanish-volume", 0.55)));
        vanishPitch = (float) Math.max(0.1, Math.min(3.0, doubleOf(sound, "vanish-pitch", 0.70)));
        heavySound = parseSound(str(sound, "heavy-sound", "ENTITY_WARDEN_HEARTBEAT"),
                Sound.ENTITY_WARDEN_HEARTBEAT);
        heavyVolume = (float) Math.max(0.0, Math.min(1.0, doubleOf(sound, "heavy-volume", 0.30)));

        ConfigurationSection general = cfg.getConfigurationSection("general");
        debug = bool(general, "debug", false);
    }

    private static String str(ConfigurationSection sec, String key, String def) {
        if (sec == null) return def;
        String v = sec.getString(key);
        return v == null ? def : v;
    }

    private static boolean bool(ConfigurationSection sec, String key, boolean def) {
        return sec == null ? def : sec.getBoolean(key, def);
    }

    private static int intOf(ConfigurationSection sec, String key, int def) {
        return sec == null ? def : sec.getInt(key, def);
    }

    private static long longOf(ConfigurationSection sec, String key, long def) {
        return sec == null ? def : sec.getLong(key, def);
    }

    private static double doubleOf(ConfigurationSection sec, String key, double def) {
        return sec == null ? def : sec.getDouble(key, def);
    }

    private static int clampColor(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static Sound parseSound(String name, Sound fallback) {
        try {
            Sound found = org.bukkit.Registry.SOUNDS.get(
                    net.kyori.adventure.key.Key.key("minecraft", name.trim().toLowerCase(Locale.ROOT)));
            return found == null ? fallback : found;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static UUID parseUuid(String raw) {
        String value = raw.trim().replace("-", "");
        if (value.length() == 32) {
            value = value.substring(0, 8) + "-" + value.substring(8, 12) + "-"
                    + value.substring(12, 16) + "-" + value.substring(16, 20) + "-"
                    + value.substring(20);
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return UUID.fromString("74240872-8da2-44fb-9d5a-cae51ab2dc39");
        }
    }

    public String entityName() { return entityName; }
    public boolean showName() { return showName; }
    public UUID profileUuid() { return profileUuid; }
    public String skinTexturesValue() { return skinTexturesValue; }
    public String skinTexturesSignature() { return skinTexturesSignature; }
    public boolean cape() { return cape; }
    public boolean jacket() { return jacket; }
    public boolean hats() { return hats; }

    public List<IntervalOption> intervals() { return intervals; }
    public int jitterMinutes() { return jitterMinutes; }
    public int retryMinutes() { return retryMinutes; }
    public int maxLifetimeSeconds() { return maxLifetimeSeconds; }
    public int checkSightTicks() { return checkSightTicks; }
    public int recentTargetMemory() { return recentTargetMemory; }

    public List<String> allowedWorlds() { return allowedWorlds; }
    public double minDistanceFromAnyPlayer() { return minDistanceFromAnyPlayer; }
    public double maxDistanceFromTarget() { return maxDistanceFromTarget; }
    public boolean requireLineOfSight() { return requireLineOfSight; }
    public double sightCosine() { return sightCosine; }
    public int maxPositionAttempts() { return maxPositionAttempts; }

    public long nightStart() { return nightStart; }
    public long nightEnd() { return nightEnd; }
    public double chanceOutsideAtmosphere() { return chanceOutsideAtmosphere; }

    public boolean particlesEnabled() { return particlesEnabled; }
    public org.bukkit.Color particleColor() {
        return org.bukkit.Color.fromRGB(particleRed, particleGreen, particleBlue);
    }
    public double particleDensity() { return particleDensity; }

    public boolean soundEnabled() { return soundEnabled; }
    public Sound spawnSound() { return spawnSound; }
    public float spawnVolume() { return spawnVolume; }
    public float spawnPitch() { return spawnPitch; }
    public Sound vanishSound() { return vanishSound; }
    public float vanishVolume() { return vanishVolume; }
    public float vanishPitch() { return vanishPitch; }
    public Sound heavySound() { return heavySound; }
    public float heavyVolume() { return heavyVolume; }

    public boolean debug() { return debug; }

    /** Sorteia um intervalo ponderado, em milissegundos, com jitter. */
    public long rollNextDelayMillis() {
        int total = 0;
        for (IntervalOption opt : intervals) total += opt.weight;
        int pick = java.util.concurrent.ThreadLocalRandom.current().nextInt(total);
        int acc = 0;
        int chosen = intervals.get(intervals.size() - 1).minutes();
        for (IntervalOption opt : intervals) {
            acc += opt.weight;
            if (pick < acc) {
                chosen = opt.minutes();
                break;
            }
        }
        int jitter = jitterMinutes == 0 ? 0
                : java.util.concurrent.ThreadLocalRandom.current().nextInt(jitterMinutes * 2 + 1) - jitterMinutes;
        return Math.max(60L, (chosen + jitter) * 60_000L);
    }
}
