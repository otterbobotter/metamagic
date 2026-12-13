package metamagic.magic;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.components.*;
import metamagic.foundation.ConnectionKind;
import metamagic.foundation.Foundations;
import metamagic.foundation.Strength;
import metamagic.world.LocalMap;
import metamagic.world.World;

import java.util.*;

/**
 * Runs one meaningful action through interpretation → validation → application
 * (§20, §49). Also builds the {@link InterpretationRequest} snapshots (present
 * spirits, offerings, world summary) so interpreters stay pure readers of the
 * world. Debug-logs prompt-facing summaries and every validator rejection.
 */
public final class InterpretationService {
    private final World world;
    private final Interpreter interpreter;
    private final InterpretationValidator validator = new InterpretationValidator();

    public InterpretationService(World world, Interpreter interpreter) {
        this.world = world;
        this.interpreter = interpreter;
    }
    public World world() { return world; }
    public Interpreter interpreter() { return interpreter; }

    public record Outcome(Interpretation interpretation,
                          List<FoundationProposal> applied,
                          List<String> rejectedReasons,
                          List<String> playerMessages) {}

    public Outcome evaluateAndApply(InterpretationRequest request) {
        Interpretation interpretation = interpreter.interpret(request, world);
        world.debug("INTERPRET[" + interpretation.source() + "] " + request.physicalSummary()
                + " | meanings=" + interpretation.perceivedMeanings()
                + " resonances=" + interpretation.resonances());

        // Phase 1: validate and APPLY costs, verifying each payment actually takes effect (§14).
        InterpretationValidator.ValidationResult costValidation = validator.validateCosts(interpretation, request, world);
        for (String reason : costValidation.reasons()) world.debug("REJECTED cost proposal: " + reason);
        List<String> messages = new ArrayList<>();
        List<FoundationProposal> applied = new ArrayList<>();
        boolean actualPaymentMade = false;
        for (FoundationProposal p : costValidation.acceptedProposals()) {
            if (applyCostVerifyingPayment(p, request, messages)) {
                actualPaymentMade = true;
                applied.add(p);
            } else {
                world.debug("COST proposal had no effect, so it pays for nothing: " + p);
            }
        }

        // Phase 2: validate the rest against actual payment, then apply.
        InterpretationValidator.ValidationResult validation =
                validator.validateRest(interpretation, request, world, actualPaymentMade);
        for (String reason : validation.reasons()) world.debug("REJECTED proposal: " + reason);
        List<String> allReasons = new ArrayList<>(costValidation.reasons());
        allReasons.addAll(validation.reasons());
        for (FoundationProposal p : validation.acceptedProposals()) {
            String msg = apply(p, request);
            if (msg != null) { messages.add(msg); applied.add(p); }
        }

        Set<SpiritAffinity> resonating = new LinkedHashSet<>();
        interpretation.resonances().forEach(r -> resonating.add(r.affinity()));
        world.addInterpretation(new InterpretationRecord(world.now(), request.actorId(),
                request.physicalSummary(), interpretation.perceivedMeanings(),
                List.copyOf(resonating), interpretation.source()));
        return new Outcome(interpretation, applied, allReasons, messages);
    }

    /**
     * Apply a cost proposal and verify the payment took effect (§14):
     * a sacrifice must actually shorten a remaining longevity; a consumed
     * offering must actually leave the world. Returns true only then.
     */
    private boolean applyCostVerifyingPayment(FoundationProposal p, InterpretationRequest req, List<String> messages) {
        switch (p.kind()) {
            case SACRIFICE_LONGEVITY -> {
                Entity target = world.entity(p.targetId()).orElse(null);
                LongevityComponent lv = target == null ? null : target.getComponent(LongevityComponent.class);
                long before = lv == null ? 0 : lv.remainingTicks(world.now());
                String msg = apply(p, req);
                long after = lv == null ? 0 : lv.remainingTicks(world.now());
                if (msg != null) messages.add(msg);
                return before > 0 && after < before;
            }
            case CONSUME_OFFERING -> {
                boolean presentBefore = world.entity(p.targetId()).isPresent();
                String msg = apply(p, req);
                if (msg != null) messages.add(msg);
                return presentBefore && world.entity(p.targetId()).isEmpty();
            }
            default -> { return apply(p, req) != null; }
        }
    }

    private String apply(FoundationProposal p, InterpretationRequest req) {
        switch (p.kind()) {
            case NONE -> { return null; }
            case SACRIFICE_LONGEVITY -> {
                long ticks = Foundations.sacrificeLongevity(world, p.targetId(), p.fraction(), p.detail());
                return ticks > 0 ? "Something ages abruptly (" + p.detail() + ")." : null;
            }
            case CONSUME_OFFERING -> {
                Entity offering = world.require(p.targetId());
                // find and clear the holder first, so nothing dangles
                for (Entity actorEnt : world.entities()) {
                    ActorComponent ac = actorEnt.getComponent(ActorComponent.class);
                    if (ac != null && ac.holds(p.targetId())) ac.release(p.targetId());
                }
                world.connectionsInvolving(p.targetId()).stream()
                        .filter(c -> c.kind() == ConnectionKind.HELD_BY).toList().forEach(world::removeConnection);
                offering.addHistory(world.now(), req.actorId(), "was accepted as an offering and taken by the spirits");
                String name = offering.name();
                world.removeEntity(p.targetId());
                world.debug("OFFERING consumed: " + name + " " + p.targetId());
                return "The offering is taken. (" + name + ")";
            }
            case SET_WEATHER -> {
                metamagic.world.Weather weather = metamagic.world.Weather.valueOf(p.detail());
                PositionComponent pos = world.require(req.actorId()).getComponent(PositionComponent.class);
                if (pos == null) return null;
                LocalMap map = world.requireMap(pos.mapId());
                map.setWeather(weather, world.now());
                return "The weather changes: it is now " + weather.label() + ".";
            }
            case ADD_TAG -> {
                Entity target = world.require(p.targetId());
                MatterComponent matter = target.getComponent(MatterComponent.class);
                if (matter != null) matter.addTag(p.detail());
                target.addHistory(world.now(), req.actorId(), "gained a new quality: " + p.detail());
                return target.name() + " is subtly changed.";
            }
            case BIND_SPIRIT -> {
                Foundations.bindSpirit(world, req.actorId(), p.targetId(), p.secondaryId());
                return world.require(p.secondaryId()).name() + " stirs with borrowed life.";
            }
            case RELEASE_SPIRIT -> {
                Entity host = world.require(p.targetId());
                PositionComponent hp = host.getComponent(PositionComponent.class);
                EntityId spiritId = findBoundSpirit(p.targetId());
                if (spiritId != null && hp != null) {
                    Foundations.releaseSpirit(world, req.actorId(), spiritId, hp.mapId(), hp.x() + 1, hp.y());
                }
                return host.name() + " goes quiet.";
            }
            case ADD_CONNECTION -> {
                ConnectionKind kind = ConnectionKind.valueOf(p.detail());
                Foundations.connect(world, req.actorId(), p.targetId(), kind, Strength.MODERATE, "forged through interpretation");
                return null;
            }
            case TRANSFER_SOVEREIGNTY -> {
                Foundations.transferOwnership(world, p.targetId(), req.actorId(), p.secondaryId());
                return world.require(p.targetId()).name() + " changes hands.";
            }
            case BACKLASH_ON -> {
                Entity actor = world.require(req.actorId());
                actor.addHistory(world.now(), null, "suffered backlash: " + p.detail());
                return "The working backfires on you: " + p.detail();
            }
        }
        return null;
    }

    private EntityId findBoundSpirit(EntityId hostId) {
        for (Entity e : world.entities()) {
            SpiritComponent sc = e.getComponent(SpiritComponent.class);
            if (sc != null && hostId.equals(sc.boundHostId())) return e.id();
        }
        return null;
    }

    // ------------------------------------------------------------ request building

    /** Present = on the actor's map within Chebyshev radius 6, plus spirits bound to nearby hosts. */
    public List<EntityId> presentSpirits(EntityId actorId) {
        Entity actor = world.require(actorId);
        PositionComponent pos = actor.getComponent(PositionComponent.class);
        List<EntityId> out = new ArrayList<>();
        if (pos == null) return out;
        for (Entity e : world.entities()) {
            SpiritComponent sc = e.getComponent(SpiritComponent.class);
            if (sc == null) continue;
            PositionComponent sp = e.getComponent(PositionComponent.class);
            if (sp != null && sp.mapId().equals(pos.mapId())
                    && Math.max(Math.abs(sp.x() - pos.x()), Math.abs(sp.y() - pos.y())) <= 6) {
                out.add(e.id());
            } else if (sc.isBound()) {
                Entity host = world.entity(sc.boundHostId()).orElse(null);
                PositionComponent hp = host == null ? null : host.getComponent(PositionComponent.class);
                if (hp != null && hp.mapId().equals(pos.mapId())
                        && Math.max(Math.abs(hp.x() - pos.x()), Math.abs(hp.y() - pos.y())) <= 6) {
                    out.add(e.id());
                }
            }
        }
        out.sort(Comparator.comparingLong(EntityId::value));
        return out;
    }

    public InterpretationRequest buildRequest(EntityId actorId, ActionKind kind, String verbatimText,
                                              List<EntityId> involvedIds, Set<String> contextTags, String physicalSummary) {
        Entity actor = world.require(actorId);
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        List<EntityId> offerings = ac == null ? List.of() : List.copyOf(ac.heldIds());
        List<EntityId> spirits = presentSpirits(actorId);
        String summary = buildWorldSummary(actor, involvedIds, offerings, spirits);
        return new InterpretationRequest(world.now(), actorId, kind, verbatimText, physicalSummary,
                contextTags, involvedIds, spirits, offerings, summary);
    }

    private String buildWorldSummary(Entity actor, List<EntityId> involvedIds,
                                     List<EntityId> offerings, List<EntityId> spirits) {
        StringBuilder sb = new StringBuilder();
        PositionComponent pos = actor.getComponent(PositionComponent.class);
        sb.append(actor.name()).append(" (").append(actor.id()).append(")");
        if (pos != null) {
            LocalMap map = world.map(pos.mapId()).orElse(null);
            sb.append(" is at ").append(map == null ? pos.mapId() : map.name())
              .append(" (").append(pos.x()).append(",").append(pos.y()).append("), weather: ")
              .append(map == null ? "?" : map.weather().label());
        }
        sb.append(". Tick ").append(world.now()).append(".\nInvolved:");
        for (EntityId id : involvedIds) {
            Entity e = world.entity(id).orElse(null);
            if (e == null) { sb.append(" [missing ").append(id).append("]"); continue; }
            sb.append(" ").append(e.name()).append(" ").append(id)
              .append(" familiarity=").append(Foundations.familiarityOf(world, actor.id(), id));
            var tags = e.getComponent(MatterComponent.class);
            if (tags != null) sb.append(" tags=").append(tags.tags());
            var hist = e.history();
            if (!hist.isEmpty()) sb.append(" last=").append(hist.get(hist.size() - 1).text());
            sb.append(";");
        }
        sb.append("\nOfferings held:");
        for (EntityId id : offerings) {
            Entity e = world.entity(id).orElse(null);
            if (e != null) sb.append(" ").append(e.name()).append(" ").append(id).append(";");
        }
        sb.append("\nPresent spirits:");
        for (EntityId id : spirits) {
            Entity e = world.entity(id).orElse(null);
            if (e == null) continue;
            SpiritComponent sc = e.getComponent(SpiritComponent.class);
            sb.append(" ").append(e.name()).append(" affinity=").append(sc.affinity())
              .append(" nature=\"").append(sc.natureDescription()).append("\"");
            sb.append(";");
        }
        return sb.toString();
    }
}
