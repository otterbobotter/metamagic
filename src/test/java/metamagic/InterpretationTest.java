package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.Tags;
import metamagic.entity.components.MatterComponent;
import metamagic.entity.components.SpiritComponent;
import metamagic.magic.*;
import metamagic.sim.Actions;
import metamagic.sim.Simulation;
import metamagic.world.World;
import metamagic.world.WorldGenerator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InterpretationTest {

    @Test
    void samePhysicalBreakingDifferentMeaningByCircumstances() {
        // Meaning is an internal evaluation (§20/§43): it lives in the interpretation
        // record and debug log, NOT in player-facing messages. The physical act is
        // identical; only the circumstances (words spoken / context) differ.
        // (A held implement is needed to break iron at all — see Breaking.)
        assertMeaning("I surrender!", Set.of(), "surrender");
        assertMeaning("", Set.of("sacrifice"), "sacrifice");
        assertMeaning("", Set.of(), "destruction");
    }

    private void assertMeaning(String words, Set<String> context, String expectedMeaning) {
        World world = WorldGenerator.generate(21);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        // give the player a rock so breaking iron is physically possible (damage tier+)
        Entity rock = EntityFactory.rock(world);
        assertTrue(Actions.pickUp(world, player.id(), TestSupport.placeNextTo(world, player, rock)).success());
        Entity sword = EntityFactory.sword(world, "iron sword", false);
        var result = Actions.breakAction(world, sim, player.id(), TestSupport.placeNextTo(world, player, sword), words, context);
        assertTrue(result.success(), () -> String.valueOf(result.messages()));
        // player sees only the physical outcome
        assertTrue(result.messages().stream().noneMatch(m -> m.contains("perceived") || m.contains("meaning of")),
                "internal meaning must not leak into player text: " + result.messages());
        // the interpretation record carries the meaning
        var record = world.interpretations().get(world.interpretations().size() - 1);
        assertTrue(record.perceivedMeanings().stream().anyMatch(m -> m.contains(expectedMeaning)),
                "expected meaning '" + expectedMeaning + "' in " + record.perceivedMeanings());
    }

    @Test
    void validatorRejectsRedirectedBacklash() {
        World world = WorldGenerator.generate(22);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity victim = EntityFactory.person(world, "Unlucky Bystander", false);
        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "restless");
        TestSupport.placeNextTo(world, player, spirit);

        InterpretationRequest req = sim.interpretations().buildRequest(player.id(), ActionKind.SPEAK,
                "test", List.of(), Set.of(), "test event");
        Interpretation bad = new Interpretation.Builder()
                .meaning("test meaning")
                .propose(new FoundationProposal(FoundationProposal.Kind.BACKLASH_ON, player.id(), victim.id(), null, 0, "redirected"))
                .build();

        var validation = new InterpretationValidator().validateRest(bad, req, world, true);
        assertTrue(validation.acceptedProposals().isEmpty(), "redirected backlash must be rejected: " + validation.reasons());
        assertTrue(validation.reasons().stream().anyMatch(r -> r.contains("backlash cannot be redirected")));
    }

    @Test
    void proposedButUnpaidCostDoesNotQualifyAGain() {
        // Regression for the §14 defect: a cost PROPOSAL used to qualify gains
        // even when no payment was ever made. Phase 2 must key on actual payment.
        World world = WorldGenerator.generate(22);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity rock = EntityFactory.rock(world);
        var rockId = TestSupport.placeNextTo(world, player, rock);
        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "restless");
        TestSupport.placeNextTo(world, player, spirit);

        InterpretationRequest req = sim.interpretations().buildRequest(player.id(), ActionKind.SPEAK,
                "test", List.of(rockId), Set.of(), "test event");
        Interpretation withProposedSacrifice = new Interpretation.Builder()
                .meaning("test meaning")
                .propose(FoundationProposal.sacrifice(player.id(), rockId, 0.5))
                .propose(FoundationProposal.of(FoundationProposal.Kind.ADD_TAG, player.id(), rockId, "lively"))
                .build();

        var unpaid = new InterpretationValidator().validateRest(withProposedSacrifice, req, world, false);
        assertTrue(unpaid.acceptedProposals().isEmpty(),
                "gain must be rejected when payment was not actually made: " + unpaid.reasons());
        assertTrue(unpaid.reasons().stream().anyMatch(r -> r.contains("actual payment")));

        var paid = new InterpretationValidator().validateRest(withProposedSacrifice, req, world, true);
        assertEquals(1, paid.acceptedProposals().size(), "same gain is lawful once payment actually happened");
    }

    @Test
    void unpaidOfferingCannotBuyWeatherThroughTheService() {
        // End-to-end: an interpreter that proposes consuming an offering the
        // actor is NOT holding, plus rain, must achieve neither.
        World world = WorldGenerator.generate(26);
        Entity player = world.require(world.currentPlayerCharacterId());
        var map = world.requireMap(player.getComponent(metamagic.entity.components.PositionComponent.class).mapId());
        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "restless");
        var spiritId = TestSupport.placeNextTo(world, player, spirit);
        Entity rock = EntityFactory.rock(world); // on the ground, never picked up
        var rockId = TestSupport.placeNextTo(world, player, rock);

        Simulation sim = new Simulation(world, (request, w) -> new Interpretation.Builder()
                .meaning("a test")
                .resonate(spiritId, SpiritAffinity.WEATHER, Interpretation.Disposition.POSITIVE, "test")
                .propose(FoundationProposal.of(FoundationProposal.Kind.CONSUME_OFFERING, request.actorId(), rockId, "test offering"))
                .propose(FoundationProposal.of(FoundationProposal.Kind.SET_WEATHER, request.actorId(), null, "RAIN"))
                .summary("test")
                .build());
        var req = sim.interpretations().buildRequest(player.id(), ActionKind.SPEAK, "bring rain", List.of(), Set.of(), "test");
        var outcome = sim.interpretations().evaluateAndApply(req);

        assertEquals(metamagic.world.Weather.CLEAR, map.weather(), "rain must not come without an actual offering");
        assertTrue(world.entity(rockId).isPresent(), "the unheld rock must not be consumed");
        assertTrue(outcome.rejectedReasons().stream().anyMatch(r -> r.contains("holdings")), String.valueOf(outcome.rejectedReasons()));
        assertTrue(outcome.rejectedReasons().stream().anyMatch(r -> r.contains("actual payment")), String.valueOf(outcome.rejectedReasons()));
    }

    @Test
    void shamanRequestWithOfferingAndWeatherSpiritChangesWeather() {
        World world = WorldGenerator.generate(23);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        var mapBefore = world.requireMap(player.getComponent(metamagic.entity.components.PositionComponent.class).mapId());
        assertEquals(metamagic.world.Weather.CLEAR, mapBefore.weather());

        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "the air bends around it");
        TestSupport.placeNextTo(world, player, spirit);
        Entity vessel = EntityFactory.vessel(world); // container: fits a weather spirit (§20 provisional offering rules)
        var vesselId = TestSupport.placeNextTo(world, player, vessel);
        assertTrue(Actions.pickUp(world, player.id(), vesselId).success());

        var result = Actions.speak(world, sim, player.id(), "spirits, bring rain to the fields");
        assertTrue(result.success());
        assertTrue(result.messages().stream().anyMatch(m -> m.contains("weather changes")),
                "expected weather change, got: " + result.messages());
        assertEquals(metamagic.world.Weather.RAIN, mapBefore.weather());
        assertTrue(world.entity(vesselId).isEmpty(), "accepted offering is consumed");
        assertFalse(world.interpretations().isEmpty(), "interpretation recorded (§20/§49)");
        assertTrue(world.debugLog().stream().anyMatch(l -> l.contains("INTERPRET")));
    }

    @Test
    void speechWithoutOfferingDoesNothingMagical() {
        // Constructed-condition version of the old seed-luck test: with nothing
        // held, no offering exists, so no spirit can be POSITIVE (§20) and no
        // weather proposal can be paid for (§14) — on any seed.
        World world = WorldGenerator.generate(24);
        Simulation sim = new Simulation(world);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "restless");
        TestSupport.placeNextTo(world, player, spirit);

        var result = Actions.speak(world, sim, player.id(), "spirits, bring rain");
        assertTrue(result.success());
        var map = world.requireMap(player.getComponent(metamagic.entity.components.PositionComponent.class).mapId());
        assertEquals(metamagic.world.Weather.CLEAR, map.weather());
        assertTrue(result.messages().stream().noneMatch(m -> m.contains("weather changes")));
    }

    @Test
    void llmInterpreterFallsBackToRulesWhenUnconfigured() {
        World world = WorldGenerator.generate(25);
        var llm = new LlmInterpreter(null, null, null, new RuleBasedInterpreter());
        assertFalse(llm.isConfigured());
        Simulation sim = new Simulation(world, llm);
        Entity player = world.require(world.currentPlayerCharacterId());
        Entity spirit = EntityFactory.spirit(world, SpiritAffinity.WEATHER, "storm spirit", "restless");
        TestSupport.placeNextTo(world, player, spirit);
        Entity vessel = EntityFactory.vessel(world);
        assertTrue(Actions.pickUp(world, player.id(), TestSupport.placeNextTo(world, player, vessel)).success());

        var result = Actions.speak(world, sim, player.id(), "bring rain");
        assertTrue(result.messages().stream().anyMatch(m -> m.contains("weather")), String.valueOf(result.messages()));
        assertTrue(world.interpretations().stream().anyMatch(r -> r.source().contains("fallback")));
    }
}
