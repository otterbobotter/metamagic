package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.*;
import metamagic.sim.Actions;
import metamagic.sim.Examine;
import metamagic.sim.Simulation;
import metamagic.world.World;
import metamagic.world.WorldGenerator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FoundationsTest {

    @Test
    void ownershipTransferPreservesConnectionsAndHistory() {
        World world = WorldGenerator.generate(11);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity maker = EntityFactory.person(world, "Old Maker", false);
        Entity king = EntityFactory.person(world, "King Test", false);
        Entity chair = EntityFactory.woodenChair(world);
        EntityId chairId = TestSupport.placeNextTo(world, player, chair);

        Foundations.claimSovereignty(world, maker.id(), chairId, SovereigntySource.CREATION, Strength.STRONG);
        Foundations.claimSovereignty(world, maker.id(), chairId, SovereigntySource.DIRECT_OWNERSHIP, Strength.STRONG);
        Foundations.claimSovereignty(world, king.id(), chairId, SovereigntySource.INSTITUTIONAL, Strength.WEAK);
        Foundations.connect(world, maker.id(), chairId, ConnectionKind.CREATED_BY, Strength.STRONG, "made it");

        int connectionsBefore = world.connectionsInvolving(chairId).size();
        int historyBefore = chair.history().size();

        Foundations.transferOwnership(world, chairId, maker.id(), player.id());

        // maker loses ownership, player gains it (§23)
        assertTrue(world.claimsOver(chairId).stream().noneMatch(
                c -> c.holderId().equals(maker.id()) && c.source() == SovereigntySource.DIRECT_OWNERSHIP));
        assertTrue(world.claimsOver(chairId).stream().anyMatch(
                c -> c.holderId().equals(player.id()) && c.source() == SovereigntySource.DIRECT_OWNERSHIP));
        // institutional claim untouched (§19 example: king still has some sovereignty)
        assertTrue(world.claimsOver(chairId).stream().anyMatch(c -> c.holderId().equals(king.id())));
        // connections untouched, history preserved and appended (§23, §55)
        assertEquals(connectionsBefore, world.connectionsInvolving(chairId).size());
        assertTrue(world.connectionsInvolving(chairId).stream().anyMatch(c -> c.kind() == ConnectionKind.CREATED_BY));
        assertTrue(chair.history().size() > historyBefore);
        assertTrue(chair.history().stream().anyMatch(h -> h.text().contains("ownership passed")));
    }

    @Test
    void longevitySacrificeMovesExpiryProportionallyAndStaysHidden() {
        World world = WorldGenerator.generate(12);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity ball = EntityFactory.rock(world);
        ball.addComponent(new LongevityComponent(world.now() + 100_000));
        EntityId ballId = TestSupport.placeNextTo(world, player, ball);

        long sacrificed = Foundations.sacrificeLongevity(world, ballId, 0.5, "test");
        assertEquals(50_000, sacrificed);
        assertEquals(50_000, ball.getComponent(LongevityComponent.class).remainingTicks(world.now()));

        String description = Examine.describe(world, player.id(), ballId);
        assertFalse(description.contains("years"), "expiry must not leak through ordinary examination (§18/§41): " + description);
        assertFalse(description.contains("50000"));
    }

    @Test
    void expiryTransformsEntityInsteadOfDeletingIt() {
        World world = WorldGenerator.generate(13);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity sapling = EntityFactory.sapling(world);
        sapling.addComponent(new LongevityComponent(world.now() + 2));
        EntityId id = TestSupport.placeNextTo(world, player, sapling);

        sim.tick();
        sim.tick();

        MatterComponent matter = sapling.getComponent(MatterComponent.class);
        assertTrue(matter.hasTag(Tags.EXPIRED));
        assertFalse(matter.hasTag(Tags.LIVING));
        assertTrue(world.entity(id).isPresent(), "expired entity remains as a remnant (§18)");
        assertTrue(sapling.history().stream().anyMatch(h -> h.text().contains("ceased to be")));
    }

    @Test
    void spiritBindingGrantsAutonomyViaComponents() {
        World world = WorldGenerator.generate(14);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        EntityId rockId = TestSupport.placeNextTo(world, player, rock);
        Entity spirit = EntityFactory.spirit(world, metamagic.magic.SpiritAffinity.WATER, "pond spirit", "damp and attentive");
        EntityId spiritId = TestSupport.placeNextTo(world, player, spirit);

        Foundations.bindSpirit(world, player.id(), spiritId, rockId);

        assertTrue(rock.hasComponent(AutonomousComponent.class), "inhabited rock gains autonomy as a component (§10)");
        assertTrue(rock.getComponent(MatterComponent.class).hasTag(Tags.SPIRIT_INHABITED));
        assertEquals(rockId, spirit.getComponent(SpiritComponent.class).boundHostId());
        assertTrue(world.connectionsInvolving(rockId).stream().anyMatch(c -> c.kind() == ConnectionKind.SPIRIT_HOST));

        // ordinary examination must not name the metaphysics (§41), only the phenomenon
        String description = Examine.describe(world, player.id(), rockId);
        assertFalse(description.contains("spirit-inhabited"), description);
        assertTrue(description.contains("moves when nothing is touching it"), description);

        // release restores ordinariness
        PositionComponent rp = rock.getComponent(PositionComponent.class);
        Foundations.releaseSpirit(world, player.id(), spiritId, rp.mapId(), rp.x() + 1, rp.y());
        assertFalse(rock.getComponent(MatterComponent.class).hasTag(Tags.SPIRIT_INHABITED));
        assertNull(spirit.getComponent(SpiritComponent.class).boundHostId());
    }

    @Test
    void pickingUpBuildsFirsthandInformation() {
        World world = WorldGenerator.generate(15);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        EntityId rockId = TestSupport.placeNextTo(world, player, rock);

        assertEquals(Familiarity.NONE, Foundations.familiarityOf(world, player.id(), rockId));
        var result = Actions.pickUp(world, player.id(), rockId);
        assertTrue(result.success());
        assertTrue(world.knowledgeAbout(player.id(), rockId).stream().anyMatch(KnowledgeEntry::isFirsthand),
                "holding something is firsthand experience (§16)");
        // Exactly FAMILIAR: one pickup must never be INTIMATE (§16 requires sustained acquaintance)
        assertEquals(Familiarity.FAMILIAR, Foundations.familiarityOf(world, player.id(), rockId));
    }

    @Test
    void intimateFamiliarityRequiresYearsOfFirsthandKnowledge() {
        World world = WorldGenerator.generate(15);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        EntityId rockId = TestSupport.placeNextTo(world, player, rock);

        // years of secondhand knowledge only: PASSING, not intimate
        world.addKnowledge(new KnowledgeEntry(player.id(), rockId, KnowledgeKind.READ, "read about it",
                world.now() - 2 * metamagic.core.Time.TICKS_PER_YEAR));
        assertEquals(Familiarity.PASSING, Foundations.familiarityOf(world, player.id(), rockId));

        // firsthand knowledge sustained over years, plus a standing relationship: INTIMATE
        world.addKnowledge(new KnowledgeEntry(player.id(), rockId, KnowledgeKind.FIRSTHAND,
                "carried it for years", world.now() - 2 * metamagic.core.Time.TICKS_PER_YEAR));
        Foundations.connect(world, player.id(), rockId, ConnectionKind.FAMILIARITY, Strength.STRONG, "long acquaintance");
        assertEquals(Familiarity.INTIMATE, Foundations.familiarityOf(world, player.id(), rockId));
    }

    @Test
    void bareHandsCannotBreakIronSword() {
        World world = WorldGenerator.generate(17);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity sword = EntityFactory.sword(world, "iron sword", false);
        EntityId swordId = TestSupport.placeNextTo(world, player, sword);

        var result = Actions.breakAction(world, sim, player.id(), swordId, "", Set.of());
        assertFalse(result.success(), "bare hands vs iron must fail: " + result.messages());
        assertTrue(result.messages().stream().anyMatch(m -> m.contains("cannot break")), String.valueOf(result.messages()));
        assertFalse(sword.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
        assertFalse(sword.getComponent(MatterComponent.class).hasTag(Tags.DAMAGED),
                "a failed attempt that cannot even dent it changes nothing");
    }

    @Test
    void heldRockOnlyDamagesIronSword() {
        World world = WorldGenerator.generate(18);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        assertTrue(Actions.pickUp(world, player.id(), TestSupport.placeNextTo(world, player, rock)).success());
        Entity sword = EntityFactory.sword(world, "iron sword", false);
        EntityId swordId = TestSupport.placeNextTo(world, player, sword);

        var result = Actions.breakAction(world, sim, player.id(), swordId, "", Set.of());
        assertTrue(result.success(), () -> String.valueOf(result.messages()));
        assertTrue(result.messages().stream().anyMatch(m -> m.contains("holds together")), String.valueOf(result.messages()));
        assertTrue(sword.getComponent(MatterComponent.class).hasTag(Tags.DAMAGED));
        assertFalse(sword.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
    }

    @Test
    void boundSpiritIsFreedOnlyWhenVesselActuallyBreaks() {
        World world = WorldGenerator.generate(19);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity chair = EntityFactory.woodenChair(world);
        EntityId chairId = TestSupport.placeNextTo(world, player, chair);
        Entity spirit = EntityFactory.spirit(world, metamagic.magic.SpiritAffinity.CRAFT, "bench spirit", "restless");
        EntityId spiritId = TestSupport.placeNextTo(world, player, spirit);
        Foundations.bindSpirit(world, player.id(), spiritId, chairId);

        var result = Actions.breakAction(world, sim, player.id(), chairId, "", Set.of());
        assertTrue(result.success(), () -> String.valueOf(result.messages()));
        assertTrue(chair.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
        assertNull(spirit.getComponent(SpiritComponent.class).boundHostId(), "spirit should be freed by the break");
        assertNotNull(spirit.getComponent(PositionComponent.class), "freed spirit is back in the world");
        assertTrue(result.messages().stream().noneMatch(m -> m.contains("liberation")),
                "the meaning is internal; the player sees splinters, not interpretation: " + result.messages());
    }

    @Test
    void spatialIndexTracksEveryMove() {
        World world = WorldGenerator.generate(20);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        EntityId rockId = TestSupport.placeNextTo(world, player, rock);
        PositionComponent rp = rock.getComponent(PositionComponent.class);
        metamagic.world.Pos at = rp.pos();
        String mapId = rp.mapId();
        assertTrue(world.entitiesAt(mapId, at).stream().anyMatch(e -> e.id().equals(rockId)));

        metamagic.world.Pos elsewhere = at.moved(2, 0);
        world.moveEntity(rock, mapId, elsewhere.x(), elsewhere.y());
        assertTrue(world.entitiesAt(mapId, at).isEmpty(), "old tile must be vacated in the index");
        assertTrue(world.entitiesAt(mapId, elsewhere).stream().anyMatch(e -> e.id().equals(rockId)));

        // pickup/drop also maintain the index (player must be adjacent for pickup: move rock back next to player first)
        world.moveEntity(rock, mapId, at.x(), at.y());
        assertTrue(Actions.pickUp(world, player.id(), rockId).success());
        assertTrue(world.entitiesAt(mapId, at).isEmpty(), "held things are nowhere on the map");

        assertTrue(Actions.drop(world, player.id(), rockId).success());
        PositionComponent pp = player.getComponent(PositionComponent.class);
        assertTrue(world.entitiesAt(mapId, pp.pos()).stream().anyMatch(e -> e.id().equals(rockId)),
                "dropped things land on the actor's tile");

        world.removeEntity(rockId);
        assertTrue(world.entitiesAt(mapId, pp.pos()).stream().noneMatch(e -> e.id().equals(rockId)));
        assertTrue(world.entitiesOnMap(mapId).stream().noneMatch(e -> e.id().equals(rockId)));
    }

    @Test
    void breakingWeakensButDoesNotEraseHistory() {
        World world = WorldGenerator.generate(16);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity chair = EntityFactory.woodenChair(world);
        EntityId chairId = TestSupport.placeNextTo(world, player, chair);
        Foundations.connect(world, player.id(), chairId, ConnectionKind.FAMILIARITY, Strength.STRONG, "old friend");

        var result = Actions.breakAction(world, sim, player.id(), chairId, "", Set.of());
        assertTrue(result.success(), () -> String.valueOf(result.messages()));
        assertTrue(chair.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
        var conn = world.connectionsInvolving(chairId).stream()
                .filter(c -> c.kind() == ConnectionKind.FAMILIARITY).findFirst().orElseThrow();
        assertEquals(Strength.STRONG.ordinal() - 1, conn.strength().ordinal(), "connection weakened, not erased (§22)");
        assertTrue(chair.history().stream().anyMatch(h -> h.text().contains("was broken")));
    }
}
