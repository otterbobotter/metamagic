package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.Foundations;
import metamagic.foundation.SovereigntySource;
import metamagic.foundation.Strength;
import metamagic.persistence.FileWorldStore;
import metamagic.sim.Actions;
import metamagic.sim.Lod;
import metamagic.sim.Simulation;
import metamagic.world.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SimulationAndPersistenceTest {

    /** Walk west along the road until the player actually leaves the start map. */
    private String travelWestUntilMapChanges(World world, Simulation sim, Entity player) {
        String startMap = player.getComponent(PositionComponent.class).mapId();
        for (int i = 0; i < 80; i++) {
            Actions.move(world, sim, player.id(), -1, 0);
            String now = player.getComponent(PositionComponent.class).mapId();
            if (!now.equals(startMap)) return now;
        }
        throw new AssertionError("player never left the start map walking west");
    }

    @Test
    void plantedTreeKeepsGrowingWhilePlayerElsewhere() {
        World world = WorldGenerator.generate(31);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity sapling = EntityFactory.sapling(world);
        TestSupport.placeNextTo(world, player, sapling);
        sapling.markPlayerTouched(); // player planted/tended it -> Persistent thereafter (§12)
        Pos saplingPos = sapling.getComponent(PositionComponent.class).pos();
        String saplingMap = sapling.getComponent(PositionComponent.class).mapId();

        String elsewhere = travelWestUntilMapChanges(world, sim, player);
        assertNotEquals(saplingMap, elsewhere, "player must genuinely be on another map");
        assertEquals(Lod.PERSISTENT, sim.lodOf(sapling));

        for (int i = 0; i < 1600; i++) sim.tick();

        assertEquals(2, sapling.getComponent(PlantComponent.class).growthStage());
        assertEquals("tree", sapling.name());
        assertTrue(sapling.getComponent(MatterComponent.class).hasTag(Tags.TREE));
        assertEquals(saplingPos, sapling.getComponent(PositionComponent.class).pos(), "trees do not wander");
        assertTrue(sapling.history().stream().anyMatch(h -> h.text().contains("grew to maturity")));
    }

    @Test
    void persistentEntitiesDoNotBehaveWhileAway() {
        // LOD must be behavioral: a remembered NPC on another map does not wander (§12).
        World world = WorldGenerator.generate(31);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity npc = EntityFactory.person(world, "Remembered Villager", false);
        TestSupport.placeNextTo(world, player, npc);
        npc.markPlayerTouched();
        assertTrue(npc.hasComponent(AutonomousComponent.class), "control: this NPC would wander if simulated actively");

        String elsewhere = travelWestUntilMapChanges(world, sim, player);
        assertNotEquals(npc.getComponent(PositionComponent.class).mapId(), elsewhere);
        assertEquals(Lod.PERSISTENT, sim.lodOf(npc));
        Pos before = npc.getComponent(PositionComponent.class).pos();

        for (int i = 0; i < 300; i++) sim.tick();

        assertEquals(before, npc.getComponent(PositionComponent.class).pos(),
                "persistent entities get light simulation (growth/expiry), not behavior");
    }

    @Test
    void abstractEntitiesDoNotGrowUntilVisited() {
        World world = WorldGenerator.generate(31);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        PositionComponent pp = player.getComponent(PositionComponent.class);
        LocalMap startMap = world.requireMap(pp.mapId());

        // a sapling on a neighbouring map the player has never touched: ABSTRACT
        LocalMap neighbour = WorldGenerator.generateLocalMap(world, startMap.regionCellX() - 1, startMap.regionCellY());
        Entity sapling = EntityFactory.sapling(world);
        Pos spot = null;
        outer:
        for (int y = 1; y < neighbour.height(); y++) {
            for (int x = 1; x < neighbour.width(); x++) {
                Pos p = new Pos(x, y);
                if (neighbour.terrainAt(p).isWalkable() && world.entitiesAt(neighbour.id(), p).isEmpty()) { spot = p; break outer; }
            }
        }
        assertNotNull(spot);
        world.placeEntity(sapling, neighbour.id(), spot.x(), spot.y());
        assertEquals(Lod.ABSTRACT, sim.lodOf(sapling));

        for (int i = 0; i < 1600; i++) sim.tick();
        assertEquals(0, sapling.getComponent(PlantComponent.class).growthStage(),
                "abstract entities are not individually simulated (§12)");

        // visit the map: age-based catch-up happens on becoming active
        world.moveEntity(player, neighbour.id(), spot.x(), spot.y());
        assertEquals(Lod.ACTIVE, sim.lodOf(sapling));
        sim.tick();
        assertEquals(2, sapling.getComponent(PlantComponent.class).growthStage(),
                "growth stage is computed from plantedTick, so it catches up on wake");
    }

    @Test
    void lodClassification() {
        World world = WorldGenerator.generate(32);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        assertEquals(Lod.ACTIVE, sim.lodOf(player));

        Entity remembered = EntityFactory.rock(world);
        TestSupport.placeNextTo(world, player, remembered);
        remembered.markPlayerTouched();
        assertEquals(Lod.ACTIVE, sim.lodOf(remembered), "same map as player is active");

        Entity distantForgotten = EntityFactory.rock(world); // no position, never encountered
        assertEquals(Lod.ABSTRACT, sim.lodOf(distantForgotten));

        Entity distantRemembered = EntityFactory.rock(world);
        distantRemembered.markPlayerTouched();
        assertEquals(Lod.PERSISTENT, sim.lodOf(distantRemembered));
    }

    @Test
    void distantWarIsReflectedOnReturn() {
        World world = WorldGenerator.generate(42);
        Simulation sim = new Simulation(world);
        Region region = world.region();
        Pos sc = region.settlementCell();
        // pick another settlement-like cell: force a non-start cell into war abstractly
        Pos warCellPos = null;
        for (int y = 0; y < region.height(); y++)
            for (int x = 0; x < region.width(); x++) {
                var c = region.cellAt(x, y);
                if (!(x == sc.x() && y == sc.y()) && c.majorTerrain() == Terrain.GRASS) { warCellPos = new Pos(x, y); break; }
            }
        assertNotNull(warCellPos);
        RegionCell cell = region.cellAt(warCellPos.x(), warCellPos.y());
        cell.setSettlement("Warfield Test", 80);
        cell.setAtWar(true);
        cell.setDamaged(true);
        cell.addHistory("war broke out");

        LocalMap map = WorldGenerator.generateLocalMap(world, warCellPos.x(), warCellPos.y());
        Entity player = world.require(world.currentPlayerCharacterId());
        world.moveEntity(player, map.id(), map.width() / 2, map.height() / 2);
        sim.tick(); // reflection happens on ticks while present (§12)

        assertTrue(cell.history().stream().anyMatch(h -> h.contains("war damage")),
                "war consequences should be reflected in the detailed map: " + cell.history());
        assertTrue(world.entitiesOnMap(map.id()).stream()
                        .anyMatch(e -> e.getComponent(MatterComponent.class) != null
                                && e.getComponent(MatterComponent.class).hasTag(Tags.BROKEN)),
                "rubble from the war should exist");
    }

    @Test
    void incoherentJoinIsRefusedAndCoherentJoinKeepsMaterials() {
        World world = WorldGenerator.generate(33);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        var rockId = TestSupport.placeNextTo(world, player, rock);
        Entity chair = EntityFactory.woodenChair(world);
        var chairId = TestSupport.placeNextTo(world, player, chair);
        assertTrue(Actions.pickUp(world, player.id(), rockId).success());
        assertTrue(Actions.pickUp(world, player.id(), chairId).success());

        // stone + wood with no tool and no shared material: cannot be joined.
        var refused = Actions.combine(world, player.id(), rockId, chairId);
        assertFalse(refused.success(), "incoherent join must be refused: " + refused.messages());
        assertTrue(world.entity(rockId).isPresent() && world.entity(chairId).isPresent());
        assertTrue(player.getComponent(ActorComponent.class).holds(rockId));
        assertTrue(player.getComponent(ActorComponent.class).holds(chairId));

        // a weapon worked into stone is coherent (tool-work): materials survive, form survives.
        Entity sword = EntityFactory.sword(world, "iron sword", false);
        var swordId = TestSupport.placeNextTo(world, player, sword);
        assertTrue(Actions.pickUp(world, player.id(), swordId).success());
        double expectedMass = (sword.getComponent(MatterComponent.class).massKg()
                + rock.getComponent(MatterComponent.class).massKg()) * 0.95;

        var result = Actions.combine(world, player.id(), swordId, rockId);
        assertTrue(result.success(), () -> String.valueOf(result.messages()));

        assertTrue(world.entity(swordId).isEmpty() && world.entity(rockId).isEmpty());
        Entity combined = world.entities().stream()
                .filter(e -> player.getComponent(ActorComponent.class).holds(e.id()))
                .filter(e -> e.history().stream().anyMatch(h -> h.text().contains("from iron sword")))
                .findFirst().orElseThrow();
        MatterComponent m = combined.getComponent(MatterComponent.class);
        assertEquals(expectedMass, m.massKg(), 0.001);
        assertTrue(m.hasTag(Tags.IRON) && m.hasTag(Tags.STONE), "both materials survive: " + m.tags());
        assertTrue(m.hasTag(Tags.WEAPON), "tool form survives tool-work: " + m.tags());
        assertTrue(combined.history().stream().anyMatch(h -> h.text().contains("from iron sword")));
    }

    /** Place the player on a free neighbour tile of `targetPos`, then step onto it. */
    private void stepOnto(World world, Simulation sim, Entity player, metamagic.world.Pos targetPos) {
        PositionComponent pp = player.getComponent(PositionComponent.class);
        LocalMap map = world.requireMap(pp.mapId());
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                Pos from = targetPos.moved(dx, dy);
                if (!map.inBounds(from) || !map.terrainAt(from).isWalkable()) continue;
                boolean blocked = world.entitiesAt(map.id(), from).stream().anyMatch(e -> {
                    ItemComponent ic = e.getComponent(ItemComponent.class);
                    return ic != null && ic.blocksMovement() && !e.hasComponent(TransitionComponent.class);
                });
                if (blocked) continue;
                world.moveEntity(player, map.id(), from.x(), from.y());
                var r = Actions.move(world, sim, player.id(), -dx, -dy);
                assertTrue(r.success(), "stepping onto transition failed: " + r.messages());
                return;
            }
        }
        fail("no free neighbour tile around " + targetPos);
    }

    @Test
    void doorAndStairsRoundTripsDoNotSoftlock() {
        World world = WorldGenerator.generate(42);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        String outdoorId = player.getComponent(PositionComponent.class).mapId();

        // find a house door on the outdoor map
        Entity door = world.entitiesOnMap(outdoorId).stream()
                .filter(e -> e.hasComponent(TransitionComponent.class))
                .filter(e -> e.getComponent(TransitionComponent.class).targetMapId().endsWith("-f1"))
                .findFirst().orElseThrow();
        String interiorId = door.getComponent(TransitionComponent.class).targetMapId();
        Pos doorPos = door.getComponent(PositionComponent.class).pos();

        stepOnto(world, sim, player, doorPos);
        assertEquals(interiorId, player.getComponent(PositionComponent.class).mapId(), "door leads inside");

        // exit back out through the interior doorway
        Entity exit = world.entitiesOnMap(interiorId).stream()
                .filter(e -> e.hasComponent(TransitionComponent.class))
                .filter(e -> e.getComponent(TransitionComponent.class).targetMapId().equals(outdoorId))
                .findFirst().orElseThrow();
        stepOnto(world, sim, player, exit.getComponent(PositionComponent.class).pos());
        assertEquals(outdoorId, player.getComponent(PositionComponent.class).mapId(), "doorway leads back out");

        // two-storey house: up the stairs and back down
        Entity stairsUp = world.entities().stream()
                .filter(e -> e.hasComponent(TransitionComponent.class))
                .filter(e -> e.getComponent(TransitionComponent.class).targetMapId().endsWith("-f2"))
                .findFirst().orElseThrow();
        String f1Id = stairsUp.getComponent(PositionComponent.class).mapId();
        String f2Id = stairsUp.getComponent(TransitionComponent.class).targetMapId();
        world.moveEntity(player, f1Id, 4, 4);
        stepOnto(world, sim, player, stairsUp.getComponent(PositionComponent.class).pos());
        assertEquals(f2Id, player.getComponent(PositionComponent.class).mapId(), "stairs lead up");

        Entity stairsDown = world.entitiesOnMap(f2Id).stream()
                .filter(e -> e.hasComponent(TransitionComponent.class))
                .filter(e -> e.getComponent(TransitionComponent.class).targetMapId().equals(f1Id))
                .findFirst().orElseThrow();
        stepOnto(world, sim, player, stairsDown.getComponent(PositionComponent.class).pos());
        assertEquals(f1Id, player.getComponent(PositionComponent.class).mapId(), "stairs lead back down");

        // and the player can still walk around freely (not softlocked in a wall/furniture pocket)
        PositionComponent pp = player.getComponent(PositionComponent.class);
        boolean canMove = false;
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            world.moveEntity(player, pp.mapId(), pp.x(), pp.y());
            if (Actions.move(world, sim, player.id(), d[0], d[1]).success()) { canMove = true; break; }
        }
        assertTrue(canMove, "player must be able to move off the arrival tile");
    }

    @Test
    void worldSurvivesSaveLoadWithHistoriesAndClock(@TempDir Path dir) throws Exception {
        World world = WorldGenerator.generate(34);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity chair = EntityFactory.woodenChair(world);
        var chairId = TestSupport.placeNextTo(world, player, chair);
        Foundations.claimSovereignty(world, player.id(), chairId, SovereigntySource.DIRECT_OWNERSHIP, Strength.STRONG);
        for (int i = 0; i < 7; i++) sim.tick();
        int entitiesBefore = world.entityCount();
        long tickBefore = world.now();

        Path save = dir.resolve("save.dat");
        FileWorldStore.save(world, save);
        World loaded = FileWorldStore.load(save);

        assertEquals(entitiesBefore, loaded.entityCount());
        assertEquals(tickBefore, loaded.now());
        assertEquals(world.region().settlementCell(), loaded.region().settlementCell());
        Entity loadedChair = loaded.require(chairId);
        assertEquals(chair.name(), loadedChair.name());
        assertTrue(loadedChair.history().stream().anyMatch(h -> h.text().contains("came into being")));
        assertFalse(loaded.require(loaded.currentPlayerCharacterId()).getComponent(ActorComponent.class) == null);
    }

    @Test
    void worldPersistsAcrossCharacterDeath() {
        // §5/§47: world persistence independent of character persistence.
        World world = WorldGenerator.generate(35);
        Entity first = world.require(world.currentPlayerCharacterId());
        Entity chair = EntityFactory.woodenChair(world);
        var chairId = TestSupport.placeNextTo(world, first, chair);
        Foundations.transferOwnership(world, chairId, first.id(), first.id()); // ensure history exists

        // first character expires (dies as what they were)
        first.addComponent(new LongevityComponent(world.now())); // due immediately
        Foundations.expireIfDue(world, first.id());
        assertFalse(first.getComponent(MatterComponent.class).hasTag(Tags.LIVING));

        // a new character enters the same persistent world
        Entity second = EntityFactory.person(world, "Heir", true);
        var pp = first.getComponent(PositionComponent.class);
        // first no longer has ActorComponent but keeps PositionComponent as a remnant location
        EntityFactory.place(world, second, pp.mapId(), pp.x(), pp.y());
        world.setCurrentPlayerCharacterId(second.id());

        // the chair and its history are still there, in the same world
        assertTrue(world.entity(chairId).isPresent());
        assertTrue(world.require(chairId).history().stream().anyMatch(h -> h.text().contains("ownership passed")));
        assertTrue(world.require(chairId).history().stream().anyMatch(h -> h.text().contains("came into being")));
    }
}
