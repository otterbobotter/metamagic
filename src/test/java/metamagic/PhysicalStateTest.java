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
}
