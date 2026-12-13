package metamagic;

import metamagic.entity.*;
import metamagic.entity.components.*;
import metamagic.foundation.*;
import metamagic.magic.*;
import metamagic.persistence.FileWorldStore;
import metamagic.sim.*;
import metamagic.sim.Durations.Kind;
import metamagic.world.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PhysicalStateTest {
    private final World w = WorldGenerator.generate(42);
    private final Simulation sim = new Simulation(w);
    private final EntityId me = sim.player().id();
    private final PositionComponent here = sim.player().getComponent(PositionComponent.class);
    private final Turns turns = sim.turns();

    private Entity held(Entity e) {
        EntityFactory.place(w, e, here.mapId(), here.x(), here.y());
        assertTrue(turns.use(Kind.TAKE, e.id(), "").success());
        return e;
    }

    private Entity bind(Entity host) {
        var spirit = EntityFactory.spirit(w, SpiritAffinity.CRAFT, "Whisper", "A faint rustle.");
        EntityFactory.place(w, spirit, here.mapId(), here.x(), here.y());
        Foundations.bindSpirit(w, me, spirit.id(), host.id());
        return spirit;
    }

    @Test void heldHostTravelsReloadsAndReleasesExactlyOnce(@TempDir Path dir) throws Exception {
        Entity chair = held(EntityFactory.woodenChair(w));
        Entity spirit = bind(chair);
        w.moveEntity(sim.player(), here.mapId(), 0, 18);
        assertTrue(turns.move(-1,0).success());
        Path path = dir.resolve("travel.dat");
        FileWorldStore.save(w, path);
        World loaded = FileWorldStore.load(path);
        Simulation resumed = new Simulation(loaded, (req, world) -> new Interpretation.Builder().build());
        assertTrue(resumed.interpretations().presentSpirits(me).contains(spirit.id()));
        assertTrue(resumed.turns().use(Kind.BREAK, chair.id(), "").success());
        var host = loaded.require(chair.id());
        var freed = loaded.require(spirit.id());
        assertFalse(freed.getComponent(SpiritComponent.class).isBound());
        assertTrue(loaded.entitiesAt(here.mapId(), here.pos()).contains(freed));
        assertFalse(host.hasComponent(AutonomousComponent.class));
        assertTrue(loaded.connectionsInvolving(spirit.id()).isEmpty());
        assertTrue(loaded.claimsOver(host.id()).isEmpty());
        int records = loaded.interpretations().size(), history = host.history().size();
        assertFalse(resumed.turns().use(Kind.BREAK, host.id(), "").success());
        assertEquals(history, host.history().size());
        assertEquals(records, loaded.interpretations().size());
        assertTrue(resumed.turns().use(Kind.DROP, host.id(), "").success());
        assertFalse(host.getComponent(ItemComponent.class).blocksMovement());
        assertEquals(5.2, host.getComponent(MatterComponent.class).massKg());
    }

    @Test void damageKeepsHostIntactUntilStructuralFailure() {
        var host = held(EntityFactory.objectForGenerator(w, "oak bench", 30, Set.of(Tags.WOOD), 'h', true, "An oak bench."));
        var spirit = bind(host);
        var object = host.getComponent(MatterComponent.class);
        assertTrue(turns.use(Kind.BREAK, host.id(), "").success());
        assertTrue(object.hasTag(Tags.DAMAGED));
        assertTrue(spirit.getComponent(SpiritComponent.class).isBound());
        assertTrue(turns.use(Kind.BREAK, host.id(), "").success());
        assertFalse(object.hasTag(Tags.DAMAGED));
        assertTrue(object.hasTag(Tags.BROKEN));
        assertFalse(spirit.getComponent(SpiritComponent.class).isBound());
    }

    @Test void expiredBookLosesFunctionsAndClaimsButCanBeSetDown() {
        var book = held(EntityFactory.book(w, "Ledger", "A list of names"));
        var id = book.id();
        var spirit = bind(book);
        Foundations.claimSovereignty(w, me, id, SovereigntySource.DIRECT_OWNERSHIP, Strength.STRONG);
        book.addComponent(new LongevityComponent(1));
        sim.advance(58);
        assertTrue(w.claimsOver(id).isEmpty());
        assertFalse(Foundations.hasBasisForSovereignty(w, me, id));
        assertFalse(book.hasComponent(WritingComponent.class));
        assertFalse(Actions.read(w, me, id).success());
        assertFalse(Actions.write(w, sim, me, id, "other").success());
        assertFalse(Actions.breakAction(w, sim, me, id, "", Set.of()).success());
        assertFalse(sim.interpretations().buildRequest(me, ActionKind.SPEAK,"",java.util.List.of(),Set.of(),"").offeringIds().contains(id));
        assertTrue(w.entitiesAt(here.mapId(), here.pos()).contains(spirit));
        assertTrue(turns.use(Kind.DROP, id, "").success());
        assertFalse(Foundations.expireIfDue(w, id));
        assertEquals(1, book.history().stream().filter(h -> h.text().contains("ceased to be")).count());
    }

    @Test void expiringSpiritLeavesNoAutonomyOrStaleBinding() {
        Entity host = held(EntityFactory.vessel(w));
        var spirit = bind(host);
        spirit.addComponent(new LongevityComponent(1));
        sim.advance(60);
        assertFalse(spirit.hasComponent(SpiritComponent.class));
        assertFalse(host.hasComponent(AutonomousComponent.class));
        assertFalse(host.getComponent(MatterComponent.class).hasTag(Tags.SPIRIT_INHABITED));
        assertFalse(sim.interpretations().presentSpirits(me).contains(spirit.id()));
        assertTrue(w.connectionsInvolving(spirit.id()).isEmpty());
        assertTrue(w.entitiesAt(here.mapId(), here.pos()).contains(spirit));
    }

    @Test void carrierDeathDropsEverythingAndEndsActions() {
        Entity a = held(EntityFactory.vessel(w)), b = held(EntityFactory.paper(w));
        sim.player().addComponent(new LongevityComponent(1));
        assertTrue(turns.waitFor(60).success());
        assertEquals(30, turns.remaining());
        assertFalse(turns.resume(true).success());
        assertEquals(60, w.seconds());
        for (var item : java.util.List.of(a,b)) {
            assertTrue(w.entitiesAt(here.mapId(), here.pos()).contains(item));
            assertFalse(w.hasConnection(me,item.id(),ConnectionKind.HELD_BY));
        }
        assertTrue(w.claimsBy(me).isEmpty());
        assertFalse(Actions.move(w,sim,me,1,0).success());
        assertFalse(Actions.speak(w,sim,me,"hello").success());
    }

    @Test void oldReadingAndRepeatedHandlingAreNotLongExperience() {
        Entity book = held(EntityFactory.book(w, "Diary", "A day"));
        var id = book.id();
        w.addKnowledge(new KnowledgeEntry(me,id,KnowledgeKind.READ,"old reference",-1000000));
        Foundations.claimSovereignty(w, me, id, SovereigntySource.DIRECT_OWNERSHIP, Strength.STRONG);
        for (int i = 0; i < 6; i++) {
            turns.use(Kind.LOOK,id,"");
            turns.use(Kind.READ,id,"");
            turns.use(Kind.DROP,id,"");
            assertEquals(1, w.claimsOver(id).size());
            assertTrue(turns.use(Kind.TAKE,id,"").success());
        }
        assertEquals(4, w.knowledgeAbout(me,id).size());
        assertEquals(Familiarity.FAMILIAR, Foundations.familiarityOf(w,me,id));
        assertEquals(2, w.claimsOver(id).size());
        turns.use(Kind.WRITE,id,"A new day");
        turns.use(Kind.READ,id,"");
        assertEquals(6, w.knowledgeAbout(me,id).size());
    }

    @Test void joinedPartsKeepHistoryWithoutLeavingGhostHolders(@TempDir Path dir) throws Exception {
        var a = held(EntityFactory.woodenChair(w));
        var b = held(EntityFactory.woodenChair(w));
        var spirit = bind(a);
        turns.join(a.id(), b.id());
        assertTrue(turns.resume(true).success());
        var path = dir.resolve("join.dat");
        FileWorldStore.save(w,path);
        World copy = FileWorldStore.load(path);
        assertFalse(copy.require(spirit.id()).getComponent(SpiritComponent.class).isBound());
        for (var part : java.util.List.of(a,b)) {
            assertTrue(copy.entity(part.id()).isEmpty());
            assertTrue(copy.connectionsInvolving(part.id()).isEmpty());
            assertTrue(copy.historyOf(part.id()).stream().anyMatch(h -> h.text().contains("incorporated")));
        }
        var held = copy.require(me).getComponent(ActorComponent.class).heldIds();
        assertEquals(1, held.size());
        assertTrue(copy.claimsOver(held.iterator().next()).stream().anyMatch(c -> c.source() == SovereigntySource.CREATION));
    }

    @Test void onlyTimeInSoilCountsAcrossTravelAndReload(@TempDir Path dir) throws Exception {
        w.moveEntity(sim.player(), here.mapId(), 0, 18);
        var ground = w.requireMap(here.mapId());
        var sapling = held(EntityFactory.sapling(w));
        var id = sapling.id();
        var plant = sapling.getComponent(PlantComponent.class);
        var matter = sapling.getComponent(MatterComponent.class);
        var expiry = sapling.getComponent(LongevityComponent.class).expiryTick();
        double initial = matter.massKg();
        assertFalse(turns.use(Kind.PLANT, id, "").success(), "road");
        assertTrue(sim.player().getComponent(ActorComponent.class).holds(id));
        sim.advance(1600 * 60L);
        assertTrue(turns.use(Kind.DROP, id, "").success());
        sim.advance(1600 * 60L);
        assertEquals(initial, matter.massKg());
        assertFalse(plant.rooted());
        assertTrue(Examine.describe(w,me,id).contains("roots are bare"));
        assertTrue(turns.use(Kind.TAKE, id, "").success());
        ground.setTerrain(here.pos(), Terrain.GRASS);
        assertTrue(turns.use(Kind.PLANT, id, "").success());
        assertTrue(plant.rooted());
        sim.advance(100 * 60L);
        assertTrue(turns.use(Kind.TAKE, id, "").success());
        double partial = matter.massKg();
        assertTrue(partial > initial);
        var save = dir.resolve("loose.dat");
        FileWorldStore.save(w, save);
        World copy = FileWorldStore.load(save);
        Simulation resumed = new Simulation(copy);
        resumed.advance(36000);
        var tree = copy.require(id);
        assertEquals(partial, tree.getComponent(MatterComponent.class).massKg());
        assertTrue(resumed.turns().use(Kind.PLANT,id,"").success());
        assertTrue(resumed.turns().move(-1,0).success());
        assertEquals(Lod.PERSISTENT, resumed.lodOf(tree));
        resumed.advance(52 * 60L);
        assertEquals(1, tree.getComponent(PlantComponent.class).growthStage());
        resumed.advance(1400 * 60L);
        assertTrue(resumed.turns().move(1,0).success());
        assertEquals(2, tree.getComponent(PlantComponent.class).growthStage());
        assertEquals(expiry, tree.getComponent(LongevityComponent.class).expiryTick());
        assertTrue(tree.getComponent(ItemComponent.class).blocksMovement());
        assertFalse(resumed.turns().use(Kind.TAKE,id,"").success());
        assertEquals(2, tree.history().stream().filter(h -> h.text().contains("was planted")).count());
    }

    @Test void plantingDoesNotStackAndBrokenPlantsNeverRegrow() {
        w.moveEntity(sim.player(), here.mapId(), 15,18);
        w.requireMap(here.mapId()).setTerrain(here.pos(), Terrain.GRASS);
        var a = held(EntityFactory.sapling(w));
        var b = held(EntityFactory.sapling(w));
        assertTrue(turns.use(Kind.PLANT, a.id(), "").success());
        assertFalse(turns.use(Kind.PLANT, b.id(), "").success());
        assertTrue(sim.player().getComponent(ActorComponent.class).holds(b.id()));
        assertTrue(turns.use(Kind.BREAK, a.id(), "").success());
        assertTrue(turns.use(Kind.PLANT, b.id(), "").success());
        sim.advance(1600 * 60L);
        assertFalse(a.hasComponent(PlantComponent.class));
        assertFalse(a.getComponent(MatterComponent.class).hasTag(Tags.TREE));
        assertTrue(b.getComponent(MatterComponent.class).hasTag(Tags.TREE));
    }

    @Test void releaseDuringWaitActivatesTheFreedSpiritInTheSameAdvance() {
        w.moveEntity(sim.player(), here.mapId(), 15, 18);
        var host = held(EntityFactory.vessel(w));
        var spirit = bind(host);
        var map = w.requireMap(here.mapId());
        map.setTerrain(here.pos(), Terrain.GRASS);
        var destination = here.pos().moved(1, 0);
        map.setTerrain(destination, Terrain.ROCK);
        host.addComponent(new LongevityComponent(1));
        sim.advance(63);
        assertEquals(65, w.seconds());
        assertFalse(spirit.getComponent(SpiritComponent.class).isBound());
        assertTrue(w.entitiesAt(here.mapId(), destination).contains(spirit));
    }

    @Test void unsupportedReleaseCannotFreeSpiritOnDamage() {
        var host = held(EntityFactory.objectForGenerator(w, "wooden bench", 30, Set.of(Tags.WOOD), 'h', true, "A bench."));
        var spirit = bind(host);
        var misleading = new Simulation(w, (request, world) -> new Interpretation.Builder()
                .propose(FoundationProposal.of(FoundationProposal.Kind.RELEASE_SPIRIT, me, host.id(), "mistake")).build());
        assertTrue(Actions.breakAction(w, misleading, me, host.id(), "", Set.of("structurally-broken")).success());
        assertTrue(host.getComponent(MatterComponent.class).hasTag(Tags.DAMAGED));
        assertEquals(host.id(), spirit.getComponent(SpiritComponent.class).boundHostId());
        assertTrue(turns.use(Kind.DROP, host.id(), "").success());
        assertTrue(w.entitiesAt(here.mapId(), here.pos()).contains(host));
        assertTrue(sim.interpretations().presentSpirits(me).contains(spirit.id()));
    }

    @Test void oldBrokenAndExpiredObjectsAreInertOnLoad(@TempDir Path dir) throws Exception {
        var chair = EntityFactory.place(w, EntityFactory.woodenChair(w), here.mapId(), 15, 18);
        var book = held(EntityFactory.book(w, "Old book", "Old writing"));
        chair.getComponent(MatterComponent.class).addTag(Tags.BROKEN);
        book.getComponent(MatterComponent.class).addTag(Tags.EXPIRED);
        var file = dir.resolve("legacy.dat");
        FileWorldStore.save(w, file);
        World copy = FileWorldStore.load(file);
        assertFalse(copy.require(chair.id()).getComponent(ItemComponent.class).blocksMovement());
        assertFalse(copy.require(book.id()).hasComponent(WritingComponent.class));
        assertTrue(copy.claimsOver(book.id()).isEmpty());
        assertFalse(Actions.read(copy, me, book.id()).success());
        assertTrue(Actions.drop(copy, me, book.id()).success());
    }
}
