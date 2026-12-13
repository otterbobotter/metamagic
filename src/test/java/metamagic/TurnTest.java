package metamagic;

import metamagic.core.Time;
import metamagic.entity.*;
import metamagic.entity.components.*;
import metamagic.magic.*;
import metamagic.persistence.FileWorldStore;
import metamagic.sim.*;
import metamagic.sim.Durations.Kind;
import metamagic.world.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TurnTest {
    private final World world = WorldGenerator.generate(42);
    private final Simulation sim = new Simulation(world);
    private final Entity player = sim.player();
    private final String map = player.getComponent(PositionComponent.class).mapId();

    private Pos pos(Entity entity) { return entity.getComponent(PositionComponent.class).pos(); }

    @Test void sharedClockAndIndividualCapabilities() {
        var npc = EntityFactory.place(world, EntityFactory.person(world, "Visitor", false), map, 15, 17);
        var animal = EntityFactory.place(world, EntityFactory.animal(world, "fox", 'f'), map, 20, 24);
        var spirit = EntityFactory.place(world, EntityFactory.spirit(world, SpiritAffinity.WATER, "Mist", ""), map, 18, 12);
        world.requireMap(map).setTerrain(new Pos(18, 12), Terrain.GRASS);
        world.requireMap(map).setTerrain(new Pos(19, 12), Terrain.WATER);
        npc.getComponent(AutonomousComponent.class).setIntervalSeconds(7);
        var start = pos(npc);
        var fox = pos(animal);
        var mist = pos(spirit);
        assertTrue(sim.turns().move(-1, 0).success());
        assertEquals(2, world.seconds());
        assertEquals(start, pos(npc));
        assertEquals(fox, pos(animal));
        assertEquals(mist, pos(spirit));
        sim.turns().waitFor(2);
        assertNotEquals(fox, pos(animal));
        assertEquals(mist, pos(spirit));
        sim.turns().waitFor(1);
        assertNotEquals(mist, pos(spirit));
        assertEquals(start, pos(npc));
        sim.turns().waitFor(2);
        assertNotEquals(start, pos(npc));
    }

    @Test void longAdvanceMatchesShortStepsAndSaveResume(@TempDir Path directory) throws Exception {
        var plant = EntityFactory.place(world, EntityFactory.sapling(world), map, 21, 17);
        sim.advance(59);
        var save = directory.resolve("turn.dat");
        FileWorldStore.save(world, save);
        World other = FileWorldStore.load(save);
        assertEquals(59, other.seconds());
        Simulation stepped = new Simulation(other);
        sim.advance(10000);
        for (int i = 0; i < 1000; i++) stepped.advance(10);
        assertEquals(world.seconds(), other.seconds());
        assertEquals(world.requireMap(map).weather(), other.requireMap(map).weather());
        assertEquals(world.rng().nextLong(), other.rng().nextLong());
        for (var e : world.entitiesOnMap(map)) assertEquals(pos(e), pos(other.require(e.id())), e.name());
        assertEquals(1, plant.getComponent(PlantComponent.class).growthStage());
        assertEquals(plant.getComponent(MatterComponent.class).massKg(),
                other.require(plant.id()).getComponent(MatterComponent.class).massKg(), 1e-8);
        assertEquals("Year 1, Day 1, 02:47:39", Time.formatClock(world.seconds()));
    }

    @Test void longWorkCannotOutliveActorOrReuseAnExpiredMaterial() {
        var a = EntityFactory.place(world, EntityFactory.rock(world), map, 29, 18);
        var b = EntityFactory.place(world, EntityFactory.rock(world), map, 29, 18);
        var t = sim.turns();
        t.use(Kind.TAKE, a.id(), "");
        t.use(Kind.TAKE, b.id(), "");
        a.addComponent(new LongevityComponent(1));
        t.join(a.id(), b.id());
        assertFalse(t.move(1, 0).success());
        assertEquals(34, world.seconds());
        assertFalse(t.resume(true).success());
        assertTrue(a.getComponent(MatterComponent.class).hasTag(Tags.EXPIRED));
        assertTrue(player.getComponent(ActorComponent.class).holds(b.id()));
        player.addComponent(new LongevityComponent(2));
        assertFalse(t.waitFor(3600).success());
        assertEquals(120, world.seconds());
        assertEquals(0, t.remaining());
        assertFalse(t.move(1, 0).success());
    }

    @Test void configuredDurationsAndInterruptibleCallbacks(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("times.properties");
        Files.writeString(config, "MOVE=3\nRITUAL=180\nCHECKPOINT=45\n");
        var t = new Simulation(world, new RuleBasedInterpreter(), Durations.load(config)).turns();
        t.move(-1, 0);
        assertEquals(3, world.seconds());
        AtomicInteger completed = new AtomicInteger();
        java.util.function.Supplier<Actions.Result> effect = () -> {
            completed.incrementAndGet();
            return Actions.Result.quiet();
        };
        t.start(Kind.ATTACK, "", effect);
        assertEquals(9, world.seconds());
        t.start(Kind.RITUAL, "", effect);
        assertEquals(54, world.seconds());
        t.interrupt();
        assertFalse(t.resume(true).success());
        assertEquals(1, completed.get());
        t.start(Kind.RITUAL, "", effect);
        t.resume(true);
        assertEquals(234, world.seconds());
        assertEquals(2, completed.get());
        for (String invalid : new String[]{"MOVE=0", "WAIT=-1", "SPIRIT=bad", "typo=5"}) {
            Files.writeString(config, invalid);
            assertThrows(IllegalArgumentException.class, () -> Durations.load(config));
        }
    }

    @Test void distantGrowthAndExpiryUseElapsedTimeAndWakeOnEntry() {
        var home = world.requireMap(map);
        var away = WorldGenerator.generateLocalMap(world, home.regionCellX()-1, home.regionCellY());
        var seen = EntityFactory.place(world, EntityFactory.sapling(world), away.id(), 12, 12);
        seen.markPlayerTouched();
        var unseen = EntityFactory.place(world, EntityFactory.sapling(world), away.id(), 16, 12);
        var shortLived = EntityFactory.place(world, EntityFactory.sapling(world), away.id(), 15, 12);
        shortLived.addComponent(new LongevityComponent(1));
        shortLived.markPlayerTouched();
        sim.advance(1600 * 60);
        assertEquals(2, seen.getComponent(PlantComponent.class).growthStage());
        assertEquals(0, unseen.getComponent(PlantComponent.class).growthStage());
        assertTrue(shortLived.getComponent(MatterComponent.class).hasTag(Tags.EXPIRED));
        assertFalse(shortLived.hasComponent(PlantComponent.class));
        assertTrue(shortLived.history().stream().noneMatch(h -> h.text().contains("grew")));
        world.moveEntity(player, map, 0, 18);
        assertTrue(sim.turns().move(-1,0).success());
        assertEquals(2, unseen.getComponent(PlantComponent.class).growthStage());
        assertEquals(1501, unseen.history().getLast().tick());
    }
}
