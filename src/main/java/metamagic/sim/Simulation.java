package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.Foundations;
import metamagic.foundation.ConnectionKind;
import metamagic.magic.*;
import metamagic.world.*;

import java.util.Comparator;
import java.util.PriorityQueue;
import metamagic.sim.Durations.Kind;
import java.util.List;
import java.util.Set;

/** Simulation advances between scheduled events only when an action spends time. */
public final class Simulation {
    private final World world;
    private final Durations durations;
    private final Turns turns;
    public Turns turns() { return turns; }
    public Durations durations() { return durations; }
    private final InterpretationService interpretationService;

    public Simulation(World world) {
        this(world, new RuleBasedInterpreter());
    }

    public Simulation(World world, Interpreter interpreter) {
        this(world, interpreter, new Durations());
    }

    public Simulation(World world, Interpreter interpreter, Durations durations) {
        this.world = world;
        this.durations = durations;
        this.turns = new Turns(this);
        this.interpretationService = new InterpretationService(world, interpreter);
    }

    public World world() { return world; }
    public InterpretationService interpretations() { return interpretationService; }

    public Entity player() {
        EntityId id = world.currentPlayerCharacterId();
        return id == null ? null : world.entity(id).orElse(null);
    }

    /** Provisional entry point for a fresh character. No memories or possessions are copied. */
    public boolean startNextCharacter() {
        Entity former = player();
        if (former == null || former.hasComponent(ActorComponent.class) || turns.remaining() != 0) return false;
        var cell = world.region().settlementCell();
        var map = WorldGenerator.generateLocalMap(world, cell.x(), cell.y());
        catchUpMap(map.id());
        Pos center = new Pos(map.width() / 2 + 1, map.height() / 2);
        for (int offset = 0; offset < map.width(); offset++) {
            Pos candidate = new Pos((center.x() + offset) % map.width(), center.y());
            if (Actions.Blocks.isBlocking(world, map, candidate, former.id())) continue;
            var newcomer = EntityFactory.person(world, "You", true);
            world.placeEntity(newcomer, map.id(), candidate.x(), candidate.y());
            newcomer.markPlayerTouched();
            newcomer.addHistory(world.now(), null, "arrived in " + map.name());
            world.setCurrentPlayerCharacterId(newcomer.id());
            return true;
        }
        return false;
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
            PositionComponent hp = host == null ? null : world.location(host);
            if (hp != null && pp != null && hp.mapId().equals(pp.mapId())) return Lod.ACTIVE;
        }
        return entity.playerTouched() ? Lod.PERSISTENT : Lod.ABSTRACT;
    }

    /** Minute-sized advance for older scenarios. */
    public void tick() { advance(60); }

    // Equal timestamps resolve expiry, growth, actors in ID order, weather, then region events.
    private enum Phase { EXPIRY, GROWTH, ACTOR, WEATHER, REGION }
    private record Event(long at, Phase priority, long order, int repeat, java.util.function.BooleanSupplier run) {}

    private static long next(long now, int interval) {
        return now + interval - now % interval;
    }

    /** Schedule actual work, never a loop over elapsed seconds or minutes. */
    public void advance(long seconds) {
        if (seconds <= 0) throw new IllegalArgumentException("Duration must be positive");
        long start = world.seconds();
        long end = Math.addExact(start, seconds);
        Entity player = player();
        if (player != null) {
            var life = player.getComponent(LongevityComponent.class);
            if (life != null && life.expiryTick() <= end / 60 && life.expiryTick() > world.now())
                end = life.expiryTick() * 60;
        }
        var queue = new PriorityQueue<Event>(Comparator.comparingLong(Event::at)
                .thenComparing(Event::priority).thenComparingLong(Event::order));
        String mapId = currentMapId();
        LocalMap map = mapId == null ? null : world.requireMap(mapId);

        // Distant dates only need a pass when a minute boundary is crossed.
        var candidates = end / 60 != world.now() ? world.entities()
                : map == null ? List.<Entity>of() : world.entitiesOnMap(mapId);
        for (Entity e : candidates) {
            Lod lod = lodOf(e);
            if (lod == Lod.ABSTRACT) continue;
            var matter = e.getComponent(MatterComponent.class);
            if (matter != null && matter.hasTag(Tags.EXPIRED)) continue;
            long id = e.id().value();
            var life = e.getComponent(LongevityComponent.class);
            long until = end / 60;
            if (life != null && life.expiryTick() <= until) {
                until = life.expiryTick() - 1;
                queue.add(new Event(Math.max(start, life.expiryTick() * 60), Phase.EXPIRY, id, 0,
                        () -> {
                            var released = world.connectionsInvolving(e.id()).stream()
                                    .filter(c -> c.kind() == ConnectionKind.INHABITS)
                                    .map(c -> world.require(c.toId())).toList();
                            if (Foundations.expireIfDue(world, e.id())) {
                                for (Entity spirit : released) {
                                    if (lodOf(spirit) == Lod.ACTIVE) scheduleActor(queue, spirit, world.seconds());
                                }
                            }
                            return false;
                        }));
            }
            var plant = e.getComponent(PlantComponent.class);
            if (plant != null && plant.rooted() && plant.growthStage() < 2 && until > plant.lastGrowthMinute()) {
                long through = until;
                long maturity = plant.growthOrigin() + 1501;
                queue.add(new Event(Math.max(start, Math.min(through, maturity) * 60), Phase.GROWTH, id, 0,
                        () -> { grow(e, through); return false; }));
            }
            if (lod != Lod.ACTIVE || !e.hasComponent(PositionComponent.class)) continue;
            scheduleActor(queue, e, start);
        }
        if (map != null) {
            reflectWarDamage(map);
            int weather = 97 * 60;
            queue.add(new Event(next(start, weather), Phase.WEATHER, 0, weather, () -> { advanceWeather(map, world.now()); return true; }));
        }
        int region = 50 * 60;
        queue.add(new Event(next(start, region), Phase.REGION, 0, region, () -> { abstractRegionTick(); return true; }));
        while (!queue.isEmpty() && queue.peek().at <= end) {
            Event event = queue.remove();
            world.advanceTo(event.at);
            if (!event.run.getAsBoolean()) continue;
            if (event.repeat > 0 && event.repeat <= end - event.at)
                queue.add(new Event(event.at + event.repeat, event.priority, event.order, event.repeat, event.run));
        }
        world.advanceTo(end);
    }

    private void scheduleActor(PriorityQueue<Event> queue, Entity e, long after) {
        int every = interval(e);
        if (every > 0)
            queue.add(new Event(next(after, every), Phase.ACTOR, e.id().value(), every, () -> actAutonomously(e)));
    }

    private int interval(Entity e) {
        var auto = e.getComponent(AutonomousComponent.class);
        if (auto == null || e == player() || !Foundations.usable(world, e)) return 0;
        if (auto.intervalSeconds() > 0) return auto.intervalSeconds();
        if (e.hasComponent(SpiritComponent.class)) return durations.get(Kind.SPIRIT);
        var matter = e.getComponent(MatterComponent.class);
        if (matter != null && matter.hasTag(Tags.ANIMOUS)) return durations.get(Kind.HOST);
        var actor = e.getComponent(ActorComponent.class);
        if (actor == null) return 0;
        return durations.get(actor.isAnimal() ? Kind.ANIMAL : Kind.WANDER);
    }

    void catchUpMap(String id) {
        for (Entity e : world.entitiesOnMap(id)) {
            var life = e.getComponent(LongevityComponent.class);
            var plant = e.getComponent(PlantComponent.class);
            long through = life == null ? world.now() : Math.min(world.now(), life.expiryTick() - 1);
            if (plant != null && plant.rooted() && plant.lastGrowthMinute() < through) grow(e, through);
            Foundations.expireIfDue(world, e.id());
        }
        reflectWarDamage(world.requireMap(id));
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
        long from = plant.lastGrowthMinute();
        long young = plant.growthOrigin() + 151, mature = plant.growthOrigin() + 1501;
        MatterComponent matter = e.getComponent(MatterComponent.class);
        if (plant.growthStage() == 0) {
            if (matter != null) matter.addMassKg(0.002 * Math.max(0, Math.min(now, young - 1) - from));
            if (now >= young) {
                plant.setGrowthStage(1);
                if (matter != null) matter.setMassKg(Math.max(15, matter.massKg()));
                if (e.name().contains("sapling")) e.setName("young tree");
                if (e.hasComponent(ItemComponent.class)) e.addComponent(new ItemComponent('t', true, "A young tree."));
                e.addHistory(young, null, "grew");
            }
        }
        if (plant.growthStage() == 1) {
            if (matter != null) matter.addMassKg(0.002 * Math.max(0, Math.min(now, mature - 1) - Math.max(from, young)));
            if (now >= mature) {
                plant.setGrowthStage(2);
                if (matter != null) {
                    matter.addTag(Tags.TREE);
                    matter.setMassKg(Math.max(200, matter.massKg()));
                }
                if (e.name().contains("young tree")) e.setName("tree");
                if (e.hasComponent(ItemComponent.class)) e.addComponent(new ItemComponent('T', true, "A mature tree."));
                e.addHistory(mature, null, "grew to maturity");
            }
        }
        plant.grownThrough(now);
    }

    /** Return false when no more work is needed during this advance. */
    private boolean actAutonomously(Entity e) {
        if (interval(e) == 0) return false;
        PositionComponent pos = e.getComponent(PositionComponent.class);
        var life = e.getComponent(LongevityComponent.class);
        if (pos == null || (life != null && life.expiredAt(world.now()))) return false;
        SpiritComponent spirit = e.getComponent(SpiritComponent.class);
        if (spirit != null && !spirit.isBound()) {
            var target = nearestAffinityTile(world.requireMap(pos.mapId()), pos.pos(), spirit.affinity());
            // Terrain is static during one advance.
            if (target == null || target.equals(pos.pos())) return false;
            stepToward(e, pos, target);
            return !target.equals(pos.pos());
        }
        wanderStep(e, pos);
        return true;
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
                if (d == 0) return from;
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
                Foundations.retire(world, rubble, null);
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
                    if (currentMapId() != null) reflectWarDamage(world.requireMap(currentMapId()));
                } else if (cell.atWar() && world.rng().nextInt(800) == 0) {
                    cell.setAtWar(false);
                    cell.addHistory("the war ended");
                    world.addNews("The war in " + cell.settlementName() + " has ended.");
                }
            }
        }
    }
}
