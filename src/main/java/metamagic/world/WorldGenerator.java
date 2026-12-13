package metamagic.world;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.Foundations;
import metamagic.foundation.SovereigntySource;
import metamagic.foundation.Strength;
import metamagic.magic.SpiritAffinity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Seeded procedural regional generation (§9, §11, §31), inspired by Dwarf
 * Fortress top-down: geography first (value-noise elevation/moisture, carved
 * river), then settlement + road, then histories, then spirit affinities.
 * Detailed local maps are generated <em>deferred</em> per overworld cell (§12):
 * unvisited cells remain abstract RegionCells until approached, at which point
 * {@link #generateLocalMap} builds them consistently with their history.
 * Generation of a cell reseeds the world RNG from (seed, cell) so a cell's
 * contents do not depend on visit order.
 */
public final class WorldGenerator {
    private WorldGenerator() {}

    public static final int LOCAL_W = 56;
    public static final int LOCAL_H = 36;
    private static final int REGION_W = 48;
    private static final int REGION_H = 32;

    private static final String[] REGION_NAMES = {
            "The Vale of Ashenwillow", "The Marches of Low Fen", "The Hollows of Saint Verra",
            "The Borderlands of Corm Hollow", "The Weald of Drifting Bells"
    };
    private static final String[] SETTLEMENT_NAMES = {
            "Millbrook", "Stoneford", "Fenwick", "Lowbridge", "Thornwall", "Marrowgate", "Eldermere", "Saltford"
    };
    private static final String[] NPC_NAMES = {
            "Alda Fenwick", "Bram the Carter", "Osric Vale", "Mira Lowbridge", "Tomas Reed",
            "Hella Stormdaughter", "Perrin Ashdown", "Sef Marrowgate"
    };

    // ------------------------------------------------------------------ world

    public static World generate(long seed) {
        Random rng = new Random(seed);
        Region region = new Region(REGION_NAMES[rng.nextInt(REGION_NAMES.length)], REGION_W, REGION_H, seed);
        double[][] elevation = noiseField(rng, REGION_W, REGION_H, 8);
        double[][] moisture = noiseField(rng, REGION_W, REGION_H, 6);

        for (int y = 0; y < REGION_H; y++) {
            for (int x = 0; x < REGION_W; x++) {
                double e = elevation[y][x], m = moisture[y][x];
                Terrain t;
                if (e < 0.20) t = Terrain.DEEP_WATER;
                else if (e < 0.30) t = Terrain.WATER;
                else if (e < 0.36) t = Terrain.SAND;
                else if (e > 0.90) t = Terrain.MOUNTAIN;
                else if (e > 0.80) t = Terrain.ROCK;
                else if (m > 0.62) t = Terrain.FOREST;
                else if (m > 0.45) t = Terrain.MEADOW;
                else t = Terrain.GRASS;
                region.setCell(x, y, new RegionCell(t, e, m));
            }
        }
        ensureFeature(region, Terrain.MOUNTAIN, elevation, true);
        ensureFeature(region, Terrain.DEEP_WATER, elevation, false);
        carveRiver(region, rng);
        placeSettlement(region, rng);
        carveRoad(region);
        placeHistoriesAndAffinities(region, rng);

        World world = new World(seed, region);
        Pos settlement = region.settlementCell();
        LocalMap start = generateLocalMap(world, settlement.x(), settlement.y());
        Entity player = EntityFactory.person(world, "You", true);
        EntityFactory.place(world, player, start.id(), LOCAL_W / 2 + 1, LOCAL_H / 2);
        player.addHistory(world.now(), null, "arrived in " + region.cellAt(settlement.x(), settlement.y()).settlementName());
        player.markPlayerTouched();
        world.setCurrentPlayerCharacterId(player.id());
        world.debug("world generated seed=" + seed + " region=" + region.name());
        return world;
    }

    private static double[][] noiseField(Random rng, int w, int h, int spacing) {
        int gw = w / spacing + 2, gh = h / spacing + 2;
        double[][] coarse = new double[gh][gw];
        for (int y = 0; y < gh; y++)
            for (int x = 0; x < gw; x++)
                coarse[y][x] = rng.nextDouble();
        double[][] fine = noiseFieldRaw(rng, w, h, Math.max(2, spacing / 2));
        double[][] out = new double[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double gx = (double) x / spacing, gy = (double) y / spacing;
                int x0 = (int) gx, y0 = (int) gy;
                double fx = gx - x0, fy = gy - y0;
                double v = lerp(lerp(coarse[y0][x0], coarse[y0][x0 + 1], fx),
                        lerp(coarse[y0 + 1][x0], coarse[y0 + 1][x0 + 1], fx), fy);
                out[y][x] = clamp01(v * 0.72 + fine[y][x] * 0.28);
            }
        }
        return out;
    }

    private static double[][] noiseFieldRaw(Random rng, int w, int h, int spacing) {
        int gw = w / spacing + 2, gh = h / spacing + 2;
        double[][] coarse = new double[gh][gw];
        for (int y = 0; y < gh; y++)
            for (int x = 0; x < gw; x++)
                coarse[y][x] = rng.nextDouble();
        double[][] out = new double[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double gx = (double) x / spacing, gy = (double) y / spacing;
                int x0 = (int) gx, y0 = (int) gy;
                double fx = gx - x0, fy = gy - y0;
                out[y][x] = lerp(lerp(coarse[y0][x0], coarse[y0][x0 + 1], fx),
                        lerp(coarse[y0 + 1][x0], coarse[y0 + 1][x0 + 1], fx), fy);
            }
        }
        return out;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }

    private static void ensureFeature(Region region, Terrain wanted, double[][] elevation, boolean highest) {
        boolean any = false;
        for (int y = 0; y < region.height() && !any; y++)
            for (int x = 0; x < region.width(); x++)
                if (region.cellAt(x, y).majorTerrain() == wanted) { any = true; break; }
        if (any) return;
        int bx = 0, by = 0;
        double best = highest ? -1 : 2;
        for (int y = 0; y < region.height(); y++)
            for (int x = 0; x < region.width(); x++) {
                double e = elevation[y][x];
                if (highest ? e > best : e < best) { best = e; bx = x; by = y; }
            }
        region.cellAt(bx, by).setMajorTerrain(wanted);
    }

    private static void carveRiver(Region region, Random rng) {
        // start at the highest land cell, walk downhill to water
        int sx = 0, sy = 0;
        double best = -1;
        for (int y = 0; y < region.height(); y++)
            for (int x = 0; x < region.width(); x++) {
                RegionCell c = region.cellAt(x, y);
                if (!c.majorTerrain().isWater() && c.elevation() > best) { best = c.elevation(); sx = x; sy = y; }
            }
        int x = sx, y = sy;
        for (int step = 0; step < 90; step++) {
            RegionCell c = region.cellAt(x, y);
            if (c == null) break;
            if (!c.majorTerrain().isWater()) {
                c.setMajorTerrain(c.elevation() > 0.75 ? Terrain.ROCK : Terrain.WATER);
            }
            if (c.majorTerrain() == Terrain.WATER || c.majorTerrain() == Terrain.DEEP_WATER) {
                // reached a lake/sea: continue a couple of cells to make a mouth, then stop
                if (step > 2) { /* keep walking while downhill */ }
            }
            int nx = x, ny = y;
            double low = Double.MAX_VALUE;
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
            for (int[] d : dirs) {
                RegionCell n = region.cellAt(x + d[0], y + d[1]);
                if (n != null && n.elevation() < low) { low = n.elevation(); nx = x + d[0]; ny = y + d[1]; }
            }
            if (nx == x && ny == y) break;
            x = nx; y = ny;
            if (region.cellAt(x, y).majorTerrain().isWater() && step > 6) break;
        }
        // a small chance of a second short stream tributary is folded into noise; one river is enough for v0.1
        rng.nextInt(1); // consume deterministically (keeps downstream draws stable if we later add features)
    }

    private static void placeSettlement(Region region, Random rng) {
        List<Pos> candidates = new ArrayList<>();
        for (int y = 1; y < region.height() - 1; y++) {
            for (int x = 1; x < region.width() - 1; x++) {
                RegionCell c = region.cellAt(x, y);
                if (c.majorTerrain() != Terrain.GRASS && c.majorTerrain() != Terrain.MEADOW) continue;
                if (nearWater(region, x, y, 3)) candidates.add(new Pos(x, y));
            }
        }
        if (candidates.isEmpty()) { // fallback: any grass/meadow
            for (int y = 1; y < region.height() - 1; y++)
                for (int x = 1; x < region.width() - 1; x++) {
                    Terrain t = region.cellAt(x, y).majorTerrain();
                    if (t == Terrain.GRASS || t == Terrain.MEADOW) candidates.add(new Pos(x, y));
                }
        }
        Pos picked = candidates.get(rng.nextInt(candidates.size()));
        String name = SETTLEMENT_NAMES[rng.nextInt(SETTLEMENT_NAMES.length)];
        region.cellAt(picked.x(), picked.y()).setSettlement(name, 40 + rng.nextInt(90));
        region.cellAt(picked.x(), picked.y()).addHistory("founded generations ago by the river");
    }

    private static boolean nearWater(Region region, int cx, int cy, int radius) {
        for (int y = cy - radius; y <= cy + radius; y++)
            for (int x = cx - radius; x <= cx + radius; x++) {
                RegionCell c = region.cellAt(x, y);
                if (c != null && c.majorTerrain().isWater()) return true;
            }
        return false;
    }

    private static void carveRoad(Region region) {
        Pos s = region.settlementCell();
        int x = s.x(), y = s.y();
        // road west to the region edge, then the major road continues abstractly beyond (§12)
        while (x > 0) {
            x--;
            RegionCell c = region.cellAt(x, y);
            if (c.majorTerrain() == Terrain.WATER || c.majorTerrain() == Terrain.DEEP_WATER
                    || c.majorTerrain() == Terrain.MOUNTAIN) {
                // ford/causeway: road over shallow terrain in the abstract layer
                c.setMajorTerrain(Terrain.ROAD);
            } else if (c.majorTerrain() != Terrain.ROAD) {
                c.setMajorTerrain(Terrain.ROAD);
            }
            // gentle meander
            if (y > 1 && y < region.height() - 2 && (x + y) % 7 == 0) {
                RegionCell n = region.cellAt(x, y + 1);
                if (n != null && !n.majorTerrain().isWater() && n.majorTerrain() != Terrain.MOUNTAIN) y++;
            }
        }
    }

    private static void placeHistoriesAndAffinities(Region region, Random rng) {
        for (int y = 0; y < region.height(); y++) {
            for (int x = 0; x < region.width(); x++) {
                RegionCell c = region.cellAt(x, y);
                switch (c.majorTerrain()) {
                    case WATER, DEEP_WATER -> c.addSpiritAffinity(SpiritAffinity.WATER);
                    case FOREST -> c.addSpiritAffinity(SpiritAffinity.GROWTH);
                    case MOUNTAIN -> c.addSpiritAffinity(SpiritAffinity.CRAFT);
                    case ROCK -> { c.addSpiritAffinity(SpiritAffinity.CRAFT); c.addSpiritAffinity(SpiritAffinity.WEATHER); }
                    default -> { }
                }
                if (nearWater(region, x, y, 1) && !c.majorTerrain().isWater()) c.addSpiritAffinity(SpiritAffinity.WATER);
            }
        }
        // regenerating forest (growth spirits, §11)
        List<Pos> forests = cellsOf(region, Terrain.FOREST);
        if (!forests.isEmpty()) {
            Pos p = forests.get(rng.nextInt(forests.size()));
            RegionCell c = region.cellAt(p.x(), p.y());
            c.addHistory("a forest regenerating after an old fire");
            c.addSpiritAffinity(SpiritAffinity.GROWTH);
        }
        // old battlefield (hatred spirits gather where relevant history happened, §11)
        List<Pos> meadows = cellsOf(region, Terrain.MEADOW);
        if (meadows.isEmpty()) meadows = cellsOf(region, Terrain.GRASS);
        if (!meadows.isEmpty()) {
            Pos settlement = region.settlementCell();
            Pos best = null;
            int bestDist = -1;
            for (Pos p : meadows) {
                int d = Math.abs(p.x() - settlement.x()) + Math.abs(p.y() - settlement.y());
                if (d > bestDist) { bestDist = d; best = p; }
            }
            RegionCell c = region.cellAt(best.x(), best.y());
            c.addHistory("an old battlefield, older than anyone living");
            c.setDamaged(true);
            c.addSpiritAffinity(SpiritAffinity.HATRED);
        }
    }

    private static List<Pos> cellsOf(Region region, Terrain t) {
        List<Pos> out = new ArrayList<>();
        for (int y = 0; y < region.height(); y++)
            for (int x = 0; x < region.width(); x++)
                if (region.cellAt(x, y).majorTerrain() == t) out.add(new Pos(x, y));
        return out;
    }

    // ------------------------------------------------------------- local maps

    /** Generate (once) and register the detailed map for a region cell. */
    public static LocalMap generateLocalMap(World world, int cx, int cy) {
        String mapId = "cell-" + cx + "-" + cy;
        LocalMap existing = world.map(mapId).orElse(null);
        if (existing != null) return existing;
        RegionCell cell = world.region().cellAt(cx, cy);
        if (cell == null) throw new IllegalArgumentException("cell out of region: " + cx + "," + cy);
        // Per-cell determinism: contents must not depend on visit order (§12 deferred generation).
        world.rng().setSeed(world.seed() ^ ((long) cx << 32) ^ (cy & 0xffffffffL) ^ 0x51abL);
        Random rng = world.rng();

        LocalMap map = new LocalMap(mapId, describeCell(world, cell, cx, cy), LOCAL_W, LOCAL_H, cx, cy);
        world.putMap(map);
        fillTerrain(map, cell, rng);
        if (cell.hasSettlement()) {
            populateSettlement(world, map, cell, rng);
        } else {
            populateWilderness(world, map, cell, rng);
        }
        return map;
    }

    private static String describeCell(World world, RegionCell cell, int cx, int cy) {
        if (cell.hasSettlement()) return cell.settlementName();
        if (cell.history().stream().anyMatch(h -> h.contains("battlefield"))) return "Old battlefield";
        if (cell.history().stream().anyMatch(h -> h.contains("regenerating"))) return "Regenerating forest";
        return switch (cell.majorTerrain()) {
            case FOREST -> "Deep forest";
            case WATER, DEEP_WATER -> "River bend";
            case MOUNTAIN -> "High rocks";
            case ROCK -> "Rocky ground";
            case SAND -> "Sandy shore";
            case ROAD -> "The road";
            case MEADOW -> "Meadow";
            default -> "Open country";
        };
    }

    private static void fillTerrain(LocalMap map, RegionCell cell, Random rng) {
        Terrain base = switch (cell.majorTerrain()) {
            case DEEP_WATER, WATER -> Terrain.WATER;
            case SAND -> Terrain.SAND;
            case FOREST -> Terrain.FOREST;
            case MOUNTAIN -> Terrain.MOUNTAIN;
            case ROCK -> Terrain.ROCK;
            case MEADOW -> Terrain.MEADOW;
            case ROAD -> Terrain.GRASS;
            default -> Terrain.GRASS;
        };
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                Terrain t = base;
                double r = rng.nextDouble();
                if (base == Terrain.GRASS && r < 0.08) t = Terrain.MEADOW;
                else if (base == Terrain.GRASS && r < 0.11) t = Terrain.SAND;
                else if (base == Terrain.MEADOW && r < 0.10) t = Terrain.GRASS;
                else if (base == Terrain.FOREST && r < 0.15) t = Terrain.GRASS;
                else if (base == Terrain.MOUNTAIN && r < 0.45) t = Terrain.ROCK;
                else if (base == Terrain.ROCK && r < 0.25) t = Terrain.GRASS;
                map.setTerrain(new Pos(x, y), t);
            }
        }
        // A pond/river bend inside any land cell that borders water in spirit: if this cell
        // is water-adjacent, carve a small pond so water spirits have somewhere to gather (§11).
        if (cell.spiritAffinities().contains(SpiritAffinity.WATER)
                && (cell.majorTerrain() == Terrain.GRASS || cell.majorTerrain() == Terrain.MEADOW
                    || cell.majorTerrain() == Terrain.SAND || cell.majorTerrain() == Terrain.FOREST)) {
            int px = 6 + rng.nextInt(map.width() - 16);
            int py = 5 + rng.nextInt(map.height() - 12);
            for (int y = py - 2; y <= py + 2; y++)
                for (int x = px - 3; x <= px + 3; x++)
                    if ((x - px) * (x - px) / 9.0 + (y - py) * (y - py) / 4.0 <= 1.0)
                        map.setTerrain(new Pos(x, y), Terrain.WATER);
        }
        if (cell.majorTerrain() == Terrain.ROAD) {
            int row = map.height() / 2;
            for (int x = 0; x < map.width(); x++) map.setTerrain(new Pos(x, row), Terrain.ROAD);
        }
    }

    private static void populateWilderness(World world, LocalMap map, RegionCell cell, Random rng) {
        // trees in forests, rocks in rocky country
        if (cell.majorTerrain() == Terrain.FOREST) {
            for (int i = 0; i < 42; i++) {
                Pos p = randomPos(map, rng);
                if (map.terrainAt(p).isWalkable() && world.entitiesAt(map.id(), p).isEmpty()) {
                    EntityFactory.place(world, EntityFactory.tree(world, rng.nextBoolean()), map.id(), p.x(), p.y());
                }
            }
        }
        if (cell.majorTerrain() == Terrain.MOUNTAIN || cell.majorTerrain() == Terrain.ROCK) {
            for (int i = 0; i < 14; i++) {
                Pos p = randomPos(map, rng);
                if (world.entitiesAt(map.id(), p).isEmpty())
                    EntityFactory.place(world, EntityFactory.rock(world), map.id(), p.x(), p.y());
            }
        }
        for (int i = 0; i < 4; i++) { // scattered ordinary things
            Pos p = randomPos(map, rng);
            if (world.entitiesAt(map.id(), p).isEmpty() && map.terrainAt(p).isWalkable())
                EntityFactory.place(world, EntityFactory.rock(world), map.id(), p.x(), p.y());
        }
        for (int i = 0; i < 3; i++) { // saplings in meadow/forest
            if (cell.majorTerrain() == Terrain.MEADOW || cell.majorTerrain() == Terrain.FOREST) {
                Pos p = randomPos(map, rng);
                if (world.entitiesAt(map.id(), p).isEmpty() && map.terrainAt(p).isWalkable())
                    EntityFactory.place(world, EntityFactory.sapling(world), map.id(), p.x(), p.y());
            }
        }
        if (cell.history().stream().anyMatch(h -> h.contains("battlefield"))) {
            Pos p = new Pos(LOCAL_W / 2, LOCAL_H / 2);
            Entity broken = EntityFactory.sword(world, "old sword", true);
            broken.addHistory(world.now(), null, "left where it fell, long ago");
            EntityFactory.place(world, broken, map.id(), p.x(), p.y());
            EntityFactory.place(world, EntityFactory.rock(world), map.id(), p.x() + 1, p.y());
        }
        // animals avoid settlements (§11): only wilderness gets them
        String[] species = {"deer", "fox", "hare", "boar"};
        char[] glyphs = {'r', 'f', 'h', 'B'};
        int pick = rng.nextInt(species.length);
        for (int i = 0; i < 2; i++) {
            Pos p = randomPos(map, rng);
            if (map.terrainAt(p).isWalkable() && world.entitiesAt(map.id(), p).isEmpty())
                EntityFactory.place(world, EntityFactory.animal(world, species[pick], glyphs[pick]), map.id(), p.x(), p.y());
        }
        spawnSpiritsForCell(world, map, cell, rng, 2);
    }

    private static void populateSettlement(World world, LocalMap map, RegionCell cell, Random rng) {
        int cx = LOCAL_W / 2, cy = LOCAL_H / 2;
        // roads crossing at the plaza
        for (int x = 0; x < map.width(); x++) map.setTerrain(new Pos(x, cy), Terrain.ROAD);
        for (int y = 0; y < map.height(); y++) map.setTerrain(new Pos(cx, y), Terrain.ROAD);
        // well at plaza edge
        EntityFactory.place(world, EntityFactory.well(world), map.id(), cx + 2, cy - 1);
        EntityFactory.place(world, EntityFactory.table(world), map.id(), cx - 3, cy + 2);
        EntityFactory.place(world, EntityFactory.rock(world), map.id(), cx + 4, cy + 3);
        Entity sword = EntityFactory.sword(world, "iron sword", false);
        EntityFactory.place(world, sword, map.id(), cx - 3, cy + 1);
        var bramId = ensureNamedVillager(world, "Bram the Carter");
        Entity bram = world.require(bramId);
        if (!bram.hasComponent(PositionComponent.class)) {
            EntityFactory.place(world, bram, map.id(), cx - 4, cy + 2);
        }
        Foundations.claimSovereignty(world, bramId, sword.id(),
                SovereigntySource.FAMILIARITY, Strength.MODERATE);

        // houses: rectangles with a door into a separate interior map (§8 floors)
        int[][] houseSpots = {{6, 5}, {LOCAL_W - 13, 5}, {6, LOCAL_H - 10}, {LOCAL_W - 13, LOCAL_H - 10}, {LOCAL_W / 2 - 4, 4}};
        boolean twoStoryBuilt = false;
        for (int i = 0; i < houseSpots.length; i++) {
            int hx = houseSpots[i][0], hy = houseSpots[i][1];
            boolean twoStory = i == 0 && !twoStoryBuilt;
            if (twoStory) twoStoryBuilt = true;
            buildHouse(world, map, "house" + cell.settlementName().replace(" ", "") + "-" + i, i, hx, hy, 7, 5, twoStory, rng);
        }

        // villagers on the streets (unique names within a settlement)
        for (int i = 0; i < 3; i++) {
            String name = NPC_NAMES[0];
            for (int guard = 0; guard < 12; guard++) {
                String candidate = NPC_NAMES[rng.nextInt(NPC_NAMES.length)];
                name = candidate;
                boolean taken = world.entities().stream().anyMatch(e -> e.name().equals(candidate));
                if (!taken) break;
            }
            Pos p = new Pos(cx + 1 + rng.nextInt(6), cy + rng.nextInt(3) - 1);
            EntityFactory.place(world, EntityFactory.person(world, name, false), map.id(), p.x(), p.y());
        }
        EntityFactory.place(world, EntityFactory.spirit(world, SpiritAffinity.PROTECTION,
                "well-spirit", "A quiet protective presence around the well."), map.id(), cx + 2, cy - 2);
        spawnSpiritsForCell(world, map, cell, rng, 1);
    }

    private static metamagic.entity.EntityId ensureNamedVillager(World world, String name) {
        // (The sword's familiar is claimed abstractly here: create a villager entity off-map
        // if the street villagers have not been spawned yet. Identity persists in the registry.)
        for (Entity e : world.entities()) if (e.name().equals(name)) return e.id();
        Entity e = EntityFactory.person(world, name, false);
        e.addHistory(world.now(), null, "of " + world.region().settlementCell());
        return e.id();
    }

    private static void buildHouse(World world, LocalMap outdoor, String houseId, int index,
                                   int hx, int hy, int w, int h, boolean twoStory, Random rng) {
        // walls rectangle on the outdoor map
        for (int y = hy; y < hy + h; y++)
            for (int x = hx; x < hx + w; x++) {
                boolean border = x == hx || y == hy || x == hx + w - 1 || y == hy + h - 1;
                if (border) outdoor.setTerrain(new Pos(x, y), Terrain.WALL);
                else outdoor.setTerrain(new Pos(x, y), Terrain.FLOOR_WOOD);
            }
        int doorX = hx + w / 2, doorY = hy + h - 1;
        String interiorId = houseId + "-f1";
        LocalMap interior = new LocalMap(interiorId, "House interior", 9, 7, -1, -1);
        world.putMap(interior);
        for (int y = 0; y < interior.height(); y++)
            for (int x = 0; x < interior.width(); x++)
                interior.setTerrain(new Pos(x, y), (x == 0 || y == 0 || x == interior.width() - 1 || y == interior.height() - 1)
                        ? Terrain.WALL : Terrain.FLOOR_WOOD);

        int entryX = interior.width() / 2, entryY = interior.height() - 2;
        // outdoor door entity -> interior
        Entity door = EntityFactory.objectForGenerator(world, "door", 8, Set.of(Tags.WOOD, Tags.DOOR), '+', false, "A wooden door.");
        door.addComponent(new TransitionComponent(interiorId, entryX, entryY, "enter house"));
        EntityFactory.place(world, door, outdoor.id(), doorX, doorY);
        // interior exit -> outdoors (just outside the door)
        Entity exit = EntityFactory.objectForGenerator(world, "doorway", 2, Set.of(Tags.WOOD, Tags.DOOR), '+', false, "The way out.");
        exit.addComponent(new TransitionComponent(outdoor.id(), doorX, doorY - 1, "step outside"));
        EntityFactory.place(world, exit, interiorId, entryX, entryY);

        // furnishings
        EntityFactory.place(world, EntityFactory.chairForGenerator(world), interiorId, 2, 2);
        EntityFactory.place(world, EntityFactory.table(world), interiorId, 4, 3);
        EntityFactory.place(world, EntityFactory.bed(world), interiorId, interior.width() - 3, 1);
        if (index == 0) {
            Entity book = EntityFactory.book(world, "On Spirits and Offerings",
                    "Spirits watch what actions mean, not only what they move. An offering given in earnest, "
                    + "and a request spoken plainly, may be answered by those whose nature matches the asking. "
                    + "Breaking a thing can mean surrender, sacrifice, or freedom, depending on the moment. "
                    + "No accusation of safety is made for careless words.");
            EntityFactory.place(world, book, interiorId, 4, 2);
            EntityFactory.place(world, EntityFactory.paper(world), interiorId, 5, 3);
            EntityFactory.place(world, EntityFactory.vessel(world), interiorId, 3, 3);
        }
        if (index == 2) {
            Entity book = EntityFactory.book(world, "Weather Signs",
                    "When the wind stops over wet ground, water-spirits are listening. Rain asked for with an "
                    + "offering of something precious is sometimes granted. Measured men do not ask twice in one day.");
            EntityFactory.place(world, book, interiorId, 4, 2);
        }
        if (twoStory) {
            String upperId = houseId + "-f2";
            LocalMap upper = new LocalMap(upperId, "House upper floor", 9, 7, -1, -1);
            world.putMap(upper);
            for (int y = 0; y < upper.height(); y++)
                for (int x = 0; x < upper.width(); x++)
                    upper.setTerrain(new Pos(x, y), (x == 0 || y == 0 || x == upper.width() - 1 || y == upper.height() - 1)
                            ? Terrain.WALL : Terrain.FLOOR_WOOD);
            EntityFactory.place(world, EntityFactory.bed(world), upperId, 2, 2);
            EntityFactory.place(world, EntityFactory.chairForGenerator(world), upperId, 6, 2);
            Entity stairsUp = EntityFactory.objectForGenerator(world, "stairs", 20, Set.of(Tags.WOOD, Tags.STAIRS), '>', false, "Stairs up.");
            stairsUp.addComponent(new TransitionComponent(upperId, 1, upper.height() - 2, "climb up"));
            EntityFactory.place(world, stairsUp, interiorId, 1, interior.height() - 2);
            Entity stairsDown = EntityFactory.objectForGenerator(world, "stairs", 20, Set.of(Tags.WOOD, Tags.STAIRS), '<', false, "Stairs down.");
            stairsDown.addComponent(new TransitionComponent(interiorId, 1, interior.height() - 3, "climb down"));
            EntityFactory.place(world, stairsDown, upperId, 1, upper.height() - 2);
            rng.nextInt(1);
        }
    }

    private static void spawnSpiritsForCell(World world, LocalMap map, RegionCell cell, Random rng, int maxExtra) {
        List<SpiritAffinity> affinities = new ArrayList<>(cell.spiritAffinities());
        int count = Math.min(affinities.size(), maxExtra + (cell.majorTerrain().isWater() ? 1 : 0));
        for (int i = 0; i < count; i++) {
            SpiritAffinity affinity = affinities.get(rng.nextInt(affinities.size()));
            Pos p = findAffinityTile(world, map, affinity, rng);
            if (p == null) continue;
            String name = affinity.label() + " spirit";
            String nature = switch (affinity) {
                case WATER -> "It flickers like light on moving water.";
                case GROWTH -> "It smells of rain on green things.";
                case FIRE -> "It shimmers with contained heat.";
                case WEATHER -> "The air bends around it, restless.";
                case PROTECTION -> "It hovers attentively, guarding the shape of this place.";
                case HATRED -> "It broods, heavy with old grievance.";
                case DECAY -> "It drifts with the patience of rot.";
                case CRAFT -> "It taps out rhythms, as if at an invisible bench.";
            };
            Entity spirit = EntityFactory.spirit(world, affinity, name, nature);
            EntityFactory.place(world, spirit, map.id(), p.x(), p.y());
            spirit.addHistory(world.now(), null, "gathered here, drawn by " + affinity.label());
            world.debug("spawned " + affinity + " spirit at " + map.id() + " " + p);
        }
    }

    private static Pos findAffinityTile(World world, LocalMap map, SpiritAffinity affinity, Random rng) {
        List<Pos> good = new ArrayList<>();
        for (int tries = 0; tries < 300; tries++) {
            Pos p = randomPos(map, rng);
            Terrain t = map.terrainAt(p);
            boolean ok = switch (affinity) {
                case WATER -> t.isWater() || nearTerrain(map, p, Terrain.WATER, 2);
                case GROWTH -> t == Terrain.FOREST || t == Terrain.MEADOW || t == Terrain.GRASS;
                case HATRED -> t == Terrain.MEADOW || t == Terrain.GRASS;
                case CRAFT -> t == Terrain.ROCK || t == Terrain.MOUNTAIN;
                case WEATHER -> true;
                default -> t.isWalkable();
            };
            if (ok && world.entitiesAt(map.id(), p).isEmpty()) good.add(p);
            if (good.size() >= 8) break;
        }
        return good.isEmpty() ? null : good.get(rng.nextInt(good.size()));
    }

    private static boolean nearTerrain(LocalMap map, Pos p, Terrain wanted, int radius) {
        for (int y = p.y() - radius; y <= p.y() + radius; y++)
            for (int x = p.x() - radius; x <= p.x() + radius; x++)
                if (map.terrainAt(new Pos(x, y)) == wanted) return true;
        return false;
    }

    private static Pos randomPos(LocalMap map, Random rng) {
        return new Pos(1 + rng.nextInt(map.width() - 2), 1 + rng.nextInt(map.height() - 2));
    }
}
