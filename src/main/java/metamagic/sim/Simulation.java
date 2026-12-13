package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.Foundations;
import metamagic.magic.*;
import metamagic.world.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The living world (§7, §12): an independent clock ticking regardless of player
 * actions (movement does not advance time); nearby entities simulated in
 * detail, encountered/affected entities simulated lightly wherever they are,
 * and distant regions evolved abstractly until approached.
 *
 * <p>Tick = 1 in-game minute (provisional, see core.Time). Rendering/input
 * live elsewhere; this class has no UI dependencies and is fully testable headless.
 */
public final class Simulation {
    private final World world;
    private final InterpretationService interpretationService;

    public Simulation(World world) {
        this(world, new RuleBasedInterpreter());
    }

    public Simulation(World world, Interpreter interpreter) {
        this.world = world;
        this.interpretationService = new InterpretationService(world, interpreter);
    }

    public World world() { return world; }
    public InterpretationService interpretations() { return interpretationService; }

    public Entity player() {
        EntityId id = world.currentPlayerCharacterId();
        return id == null ? null : world.entity(id).orElse(null);
    }

    public Lod lodOf(Entity entity) {
        Entity player = player();
        if (player == null) return entity.playerTouched() ? Lod.PERSISTENT : Lod.ABSTRACT;
        PositionComponent pp = player.getComponent(PositionComponent.class);
        PositionComponent ep = entity.getComponent(PositionComponent.class);
        if (pp != null && ep != null && pp.mapId().equals(ep.mapId())) return Lod.ACTIVE;
        SpiritComponent sc = entity.getComponent(SpiritComponent.class);
        if (sc != null && sc.isBound()) {
            Entity host = world.entity(sc.boundHostId()).orElse(null);
            PositionComponent hp = host == null ? null : host.getComponent(PositionComponent.class);
            if (hp != null && pp != null && hp.mapId().equals(pp.mapId())) return Lod.ACTIVE;
        }
        return entity.playerTouched() ? Lod.PERSISTENT : Lod.ABSTRACT;
    }

    public void tick() {
        world.advanceTick();
        long now = world.now();

        // Simulation LOD (§12) is behavioral, not just a label:
        //   ACTIVE     — full individual simulation (expiry, growth, autonomous behavior).
        //   PERSISTENT — encountered/affected before: expiry + growth only, no behavior.
        //                (The planted tree keeps growing; the remembered wolf does not wander.)
        //   ABSTRACT   — no per-entity simulation at all. When an entity becomes
        //                active/persistent again, age-based systems (expiry, growth stages
        //                computed from timestamps) catch up in one step; region-level
        //                statistics evolve abstractly below in the meantime.
        for (Entity e : List.copyOf(world.entities())) {
            Lod lod = lodOf(e);
            if (lod == Lod.ABSTRACT) continue;
            Foundations.expireIfDue(world, e.id());
            grow(e, now);
            if (lod == Lod.ACTIVE) actAutonomously(e, now);
        }

        String activeMapId = currentMapId();
        if (activeMapId != null) {
            LocalMap active = world.requireMap(activeMapId);
            advanceWeather(active, now);
            reflectWarDamage(active);
        }

        // Abstract evolution of distant regions (§12 Abstract).
        if (now % 50 == 0) abstractRegionTick();
    }

    private String currentMapId() {
        Entity p = player();
        if (p == null) return null;
        PositionComponent pp = p.getComponent(PositionComponent.class);
        return pp == null ? null : pp.mapId();
    }

    private void grow(Entity e, long now) {
        PlantComponent plant = e.getComponent(PlantComponent.class);
        if (plant == null) return;
        long age = now - plant.plantedTick();
        int stage = age > 1500 ? 2 : age > 150 ? 1 : 0; // provisional thresholds (experiment, §54)
        if (stage == plant.growthStage()) {
            if (stage < 2) {
                MatterComponent m = e.getComponent(MatterComponent.class);
                if (m != null) m.addMassKg(0.002);
            }
            return;
        }
        plant.setGrowthStage(stage);
        MatterComponent m = e.getComponent(MatterComponent.class);
        if (m != null) {
            if (stage == 2) { m.addTag(Tags.TREE); m.setMassKg(Math.max(m.massKg(), 200)); }
            if (stage == 1) m.setMassKg(Math.max(m.massKg(), 15));
        }
        String newName = switch (stage) {
            case 1 -> e.name().contains("sapling") ? "young tree" : e.name();
            case 2 -> e.name().contains("young tree") ? "tree" : e.name().contains("sapling") ? "tree" : e.name();
            default -> e.name();
        };
        e.setName(newName);
        // replace presentation for mature trees
        if (stage == 2 && e.hasComponent(ItemComponent.class)) {
            e.addComponent(new ItemComponent('T', true, "A mature tree."));
        }
        e.addHistory(now, null, stage == 2 ? "grew to maturity" : "grew");
    }

    private void actAutonomously(Entity e, long now) {
        AutonomousComponent auto = e.getComponent(AutonomousComponent.class);
        PositionComponent pos = e.getComponent(PositionComponent.class);
        if (auto == null || pos == null) return;
        Entity player = player();
        if (player != null && player.id().equals(e.id())) return; // the player is not autonomous
        int every = Math.max(1, auto.actEveryTicks());
        if ((now + (e.id().value() % every)) % every != 0) return;

        SpiritComponent spirit = e.getComponent(SpiritComponent.class);
        if (spirit != null && !spirit.isBound()) {
            driftSpirit(e, pos, spirit.affinity());
            return;
        }
        MatterComponent matter = e.getComponent(MatterComponent.class);
        if (matter != null && matter.hasTag(Tags.ANIMOUS)) {
            wanderStep(e, pos); // a spirit-haunted object shifts about on its own (§10 example)
            return;
        }
        ActorComponent actor = e.getComponent(ActorComponent.class);
        if (actor != null && !actor.isPlayerCharacter()) {
            wanderStep(e, pos);
        }
    }

    private void driftSpirit(Entity e, PositionComponent pos, SpiritAffinity affinity) {
        LocalMap map = world.requireMap(pos.mapId());
        Pos target = nearestAffinityTile(map, pos.pos(), affinity);
        if (target == null || target.equals(pos.pos())) return;
        stepToward(e, pos, target);
    }

    private Pos nearestAffinityTile(LocalMap map, Pos from, SpiritAffinity affinity) {
        Pos best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                Terrain t = map.terrainAt(new Pos(x, y));
                boolean matches = switch (affinity) {
                    case WATER -> t.isWater();
                    case GROWTH -> t == Terrain.FOREST || t == Terrain.MEADOW;
                    case FIRE -> t == Terrain.SAND || t == Terrain.ROCK;
                    case WEATHER -> t == Terrain.GRASS || t == Terrain.MEADOW;
                    case PROTECTION -> t == Terrain.ROAD || t == Terrain.FLOOR_WOOD;
                    case HATRED -> t == Terrain.MEADOW || t == Terrain.GRASS;
                    case DECAY -> t == Terrain.FOREST || t == Terrain.ROCK;
                    case CRAFT -> t == Terrain.ROCK || t == Terrain.MOUNTAIN;
                };
                if (!matches) continue;
                int d = Math.abs(x - from.x()) + Math.abs(y - from.y());
                if (d < bestDist) { bestDist = d; best = new Pos(x, y); }
            }
        }
        return best;
    }

    private void wanderStep(Entity e, PositionComponent pos) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int[] d = dirs[world.rng().nextInt(dirs.length)];
        stepToward(e, pos, pos.pos().moved(d[0], d[1]));
    }

    /** Move one step toward target if legal (terrain walkable, no blocking entity). Returns success. */
    private boolean stepToward(Entity e, PositionComponent pos, Pos target) {
        LocalMap map = world.requireMap(pos.mapId());
        Pos dest = null;
        int dx = Integer.signum(target.x() - pos.x());
        int dy = Integer.signum(target.y() - pos.y());
        int[][] candidates = {{dx, dy}, {dx, 0}, {0, dy}, {-dx, 0}, {0, -dy}};
        for (int[] c : candidates) {
            if (c[0] == 0 && c[1] == 0) continue;
            Pos p = pos.pos().moved(c[0], c[1]);
            if (!map.inBounds(p) || !map.terrainAt(p).isWalkable()) continue;
            boolean blocked = false;
            for (Entity other : world.entitiesAt(pos.mapId(), p)) {
                if (other.id().equals(e.id())) continue;
                ItemComponent item = other.getComponent(ItemComponent.class);
                if (item != null && item.blocksMovement()) { blocked = true; break; }
            }
            if (!blocked) { dest = p; break; }
        }
        if (dest == null) return false;
        world.moveEntity(e, pos.mapId(), dest.x(), dest.y());
        return true;
    }

    private void advanceWeather(LocalMap map, long now) {
        if (now % 97 != 0) return;
        Weather current = map.weather();
        Weather next = current;
        int roll = world.rng().nextInt(100);
        switch (current) {
            case CLEAR -> { if (roll < 12) next = Weather.OVERCAST; }
            case OVERCAST -> { if (roll < 20) next = Weather.RAIN; else if (roll < 35) next = Weather.CLEAR; }
            case RAIN -> { if (roll < 12) next = Weather.STORM; else if (roll < 40) next = Weather.OVERCAST; }
            case STORM -> { if (roll < 45) next = Weather.RAIN; }
        }
        if (next != current) {
            map.setWeather(next, now);
            world.debug("weather on " + map.name() + " -> " + next);
        }
    }

    /** §12 example: a war the player didn't witness is still reflected on return. */
    private void reflectWarDamage(LocalMap map) {
        if (map.regionCellX() < 0) return;
        RegionCell cell = world.region().cellAt(map.regionCellX(), map.regionCellY());
        if (cell == null || !cell.hasSettlement()) return;
        String marker = "shows recent war damage";
        if (!cell.atWar() && !cell.damaged()) return;
        if (cell.history().stream().anyMatch(h -> h.contains(marker))) return;
        cell.addHistory(marker);
        int cx = map.width() / 2, cy = map.height() / 2;
        for (int i = 0; i < 4; i++) {
            Pos p = new Pos(cx + world.rng().nextInt(11) - 5, cy + world.rng().nextInt(9) - 4);
            if (map.inBounds(p) && world.entitiesAt(map.id(), p).isEmpty()) {
                Entity rubble = world.rng().nextBoolean()
                        ? EntityFactory.rock(world)
                        : EntityFactory.objectForGenerator(world, "broken chair", 3,
                                Set.of(Tags.WOOD, Tags.FURNITURE, Tags.CHAIR, Tags.BROKEN, Tags.CRAFTED),
                                'h', false, "A chair broken in the fighting.");
                MatterComponent rubbleMatter = rubble.getComponent(MatterComponent.class);
                if (rubbleMatter != null) rubbleMatter.addTag(Tags.BROKEN);
                rubble.addHistory(world.now(), null, "broken during the war");
                EntityFactory.place(world, rubble, map.id(), p.x(), p.y());
            }
        }
        world.addNews("Signs of war are plain in " + cell.settlementName() + ".");
    }

    private void abstractRegionTick() {
        Region region = world.region();
        for (int y = 0; y < region.height(); y++) {
            for (int x = 0; x < region.width(); x++) {
                RegionCell cell = region.cellAt(x, y);
                if (cell == null || !cell.hasSettlement()) continue;
                // slow demographic drift (world simulation, not magic rolls — §9)
                if (world.rng().nextInt(20) == 0) cell.adjustPopulation(world.rng().nextInt(3) - 1);
                if (!cell.atWar() && world.rng().nextInt(2500) == 0) {
                    cell.setAtWar(true);
                    cell.setDamaged(true);
                    cell.adjustPopulation(-Math.max(1, cell.population() / 5));
                    cell.addHistory("war broke out");
                    world.addNews("War has broken out in " + cell.settlementName() + ".");
                    world.debug("abstract event: war in " + cell.settlementName());
                } else if (cell.atWar() && world.rng().nextInt(800) == 0) {
                    cell.setAtWar(false);
                    cell.addHistory("the war ended");
                    world.addNews("The war in " + cell.settlementName() + " has ended.");
                }
            }
        }
    }
}
