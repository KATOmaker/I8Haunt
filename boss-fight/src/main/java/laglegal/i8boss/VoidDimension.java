package laglegal.i8boss;

import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

/**
 * Gera e mantem a dimensao exclusiva do I8 ("i8_void"):
 * um vazio eterno com uma arena circular monumental de ardosia profunda,
 * obsidiana chorona, 4 altares elementais (Eletrico, Fogo, Terra, Ar),
 * pilares de energia e borda protegida por barreiras invisiveis.
 */
public final class VoidDimension {

    private final I8BossPlugin plugin;
    private final I8BossConfig cfg;
    private World world;

    public VoidDimension(I8BossPlugin plugin, I8BossConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
    }

    public World getOrCreate() {
        if (world != null) return world;
        World existing = plugin.getServer().getWorld(cfg.dimensionName());
        if (existing != null) {
            world = existing;
            configureRules(world);
            return world;
        }
        WorldCreator creator = new WorldCreator(cfg.dimensionName())
                .type(WorldType.FLAT)
                .environment(World.Environment.THE_END)
                .generator(new VoidChunkGenerator())
                .generateStructures(false);
        world = creator.createWorld();
        if (world != null) {
            configureRules(world);
            buildArena(world);
        }
        return world;
    }

    private void configureRules(World w) {
        w.setDifficulty(Difficulty.HARD);
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        w.setGameRule(GameRule.MOB_GRIEFING, false);
        w.setGameRule(GameRule.KEEP_INVENTORY, false);
        w.setGameRule(GameRule.DO_FIRE_TICK, false);
        w.setTime(18000L);
        w.setSpawnLocation(0, cfg.floorY() + 1, 20);
    }

    public Location center() {
        return new Location(getOrCreate(), 0.5, cfg.floorY() + 1.0, 0.5);
    }

    public Location playerSpawn() {
        return new Location(getOrCreate(), 0.5, cfg.floorY() + 1.0, cfg.arenaRadius() - 8.5, 180f, 0f);
    }

    /** Posicao dos 4 altares elementais (usados na Fase 2 para os Cristais das Almas). */
    public Location[] altarLocations() {
        World w = getOrCreate();
        int r = Math.max(12, cfg.arenaRadius() - 12);
        int y = cfg.floorY() + 2;
        return new Location[]{
                new Location(w,  r + 0.5, y,  0.5), // Leste: Eletrico
                new Location(w,  0.5,     y, -r + 0.5), // Norte: Fogo
                new Location(w, -r + 0.5, y,  0.5), // Oeste: Terra
                new Location(w,  0.5,     y,  r + 0.5)  // Sul:   Ar
        };
    }

    public void buildArena(World w) {
        int r = cfg.arenaRadius();
        int y = cfg.floorY();

        for (int x = -r - 3; x <= r + 3; x++) {
            for (int z = -r - 3; z <= r + 3; z++) {
                double dist = Math.sqrt(x * x + z * z);
                if (dist <= r) {
                    // Camada de base
                    w.getBlockAt(x, y - 1, z).setType(Material.BEDROCK, false);
                    // Padrao radial sombrio
                    Material floor;
                    if (dist < 4.5) {
                        floor = Material.CRYING_OBSIDIAN;
                    } else if (dist < 5.5 || (dist >= r - 2.0 && dist <= r - 1.0)) {
                        floor = Material.REDSTONE_BLOCK;
                    } else if ((Math.abs(x) <= 1 || Math.abs(z) <= 1) && dist < r - 3) {
                        floor = Material.OBSIDIAN;
                    } else if (((x + z) & 1) == 0) {
                        floor = Material.POLISHED_DEEPSLATE;
                    } else {
                        floor = Material.DEEPSLATE_TILES;
                    }
                    w.getBlockAt(x, y, z).setType(floor, false);
                    // Limpa ar acima
                    for (int dy = 1; dy <= 16; dy++) {
                        w.getBlockAt(x, y + dy, z).setType(Material.AIR, false);
                    }
                }
                // Parede de barreira invisivel na borda
                if (dist > r && dist <= r + 1.5) {
                    w.getBlockAt(x, y, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                    for (int dy = 1; dy <= 18; dy++) {
                        w.getBlockAt(x, y + dy, z).setType(Material.BARRIER, false);
                    }
                }
            }
        }

        // Iluminacao oculta no centro e anel
        w.getBlockAt(0, y, 0).setType(Material.SEA_LANTERN, false);

        // 8 pilares monumentais em volta da arena
        int pillarR = r - 4;
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI / 4.0);
            int px = (int) Math.round(Math.cos(ang) * pillarR);
            int pz = (int) Math.round(Math.sin(ang) * pillarR);
            int height = (i % 2 == 0) ? 14 : 10;
            for (int dy = 1; dy <= height; dy++) {
                w.getBlockAt(px, y + dy, pz).setType(
                        dy == height ? Material.CRYING_OBSIDIAN : Material.POLISHED_BLACKSTONE, false);
            }
            w.getBlockAt(px, y + height + 1, pz).setType(
                    i % 2 == 0 ? Material.SOUL_FIRE : Material.SHROOMLIGHT, false);
        }

        // 4 altares elementais (Leste=Eletrico, Norte=Fogo, Oeste=Terra, Sul=Ar)
        Material[] altarMats = {
                Material.COPPER_BLOCK,      // Eletrico
                Material.MAGMA_BLOCK,       // Fogo
                Material.CRACKED_DEEPSLATE_BRICKS, // Terra
                Material.AMETHYST_BLOCK     // Ar
        };
        Location[] altars = altarLocations();
        for (int i = 0; i < altars.length; i++) {
            int ax = altars[i].getBlockX();
            int az = altars[i].getBlockZ();
            w.getBlockAt(ax, y, az).setType(altarMats[i], false);
            w.getBlockAt(ax, y + 1, az).setType(altarMats[i], false);
            w.getBlockAt(ax + 1, y, az).setType(altarMats[i], false);
            w.getBlockAt(ax - 1, y, az).setType(altarMats[i], false);
            w.getBlockAt(ax, y, az + 1).setType(altarMats[i], false);
            w.getBlockAt(ax, y, az - 1).setType(altarMats[i], false);
        }

        plugin.getLogger().info("Arena da dimensao '" + cfg.dimensionName() + "' construida com raio " + r + ".");
    }

    /** Gerador de chunks completamente vazio (void). */
    private static final class VoidChunkGenerator extends ChunkGenerator {
        @Override
        public boolean shouldGenerateNoise() { return false; }
        @Override
        public boolean shouldGenerateSurface() { return false; }
        @Override
        public boolean shouldGenerateCaves() { return false; }
        @Override
        public boolean shouldGenerateDecorations() { return false; }
        @Override
        public boolean shouldGenerateMobs() { return false; }
        @Override
        public boolean shouldGenerateStructures() { return false; }
        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, 101.0, 20.5);
        }
    }
}
