package metamagic.magic;

import metamagic.entity.EntityId;
import metamagic.entity.components.SpiritComponent;
import metamagic.foundation.Foundations;
import metamagic.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The fundamental laws, enforced between interpretation and effect (§14, §21,
 * §22, §48). Interpreters — rule-based or AI — propose; this validator
 * disposes. Rejections are reported (and debug-logged by the service), never
 * silently applied.
 *
 * <p>Two phases, because §14 is about payment, not paperwork:
 * <ol>
 *   <li>{@link #validateCosts} — checks payment proposals themselves
 *       (a sacrifice must target something the actor actually has involved;
 *       a consumed offering must be among the actor's holdings and wanted
 *       by a positive spirit).</li>
 *   <li>{@link #validateRest} — checks everything else, where gains require
 *       {@code actualPaymentMade}: the service applies costs first and only
 *       sets this when a sacrifice measurably shortened a longevity or an
 *       offering was actually consumed. A gain accompanied by a cost
 *       <em>proposal</em> that never took effect is rejected.</li>
 * </ol>
 */
public final class InterpretationValidator {

    public record ValidationResult(boolean ok, List<String> reasons, List<FoundationProposal> acceptedProposals) {}

    private static boolean isCost(FoundationProposal p) {
        return p.kind() == FoundationProposal.Kind.SACRIFICE_LONGEVITY
                || p.kind() == FoundationProposal.Kind.CONSUME_OFFERING;
    }

    /** Phase 1: are the proposed payments themselves lawful? */
    public ValidationResult validateCosts(Interpretation interpretation, InterpretationRequest request, World world) {
        List<String> reasons = new ArrayList<>();
        List<FoundationProposal> accepted = new ArrayList<>();
        for (FoundationProposal p : interpretation.proposals()) {
            if (!isCost(p)) continue;
            String rejection = checkCost(p, request, world, interpretation);
            if (rejection == null) accepted.add(p);
            else reasons.add(rejection + " [" + p + "]");
        }
        return new ValidationResult(reasons.isEmpty(), List.copyOf(reasons), List.copyOf(accepted));
    }

    /** Phase 2: are the remaining proposals lawful — given whether payment was ACTUALLY made? */
    public ValidationResult validateRest(Interpretation interpretation, InterpretationRequest request, World world,
                                         boolean actualPaymentMade) {
        List<String> reasons = new ArrayList<>();
        List<FoundationProposal> accepted = new ArrayList<>();
        for (FoundationProposal p : interpretation.proposals()) {
            if (isCost(p)) continue;
            String rejection = checkRest(p, request, world, actualPaymentMade, interpretation);
            if (rejection == null) accepted.add(p);
            else reasons.add(rejection + " [" + p + "]");
        }
        return new ValidationResult(reasons.isEmpty(), List.copyOf(reasons), List.copyOf(accepted));
    }

    private String checkCost(FoundationProposal p, InterpretationRequest req, World world, Interpretation interpretation) {
        switch (p.kind()) {
            case SACRIFICE_LONGEVITY -> {
                if (p.fraction() <= 0 || p.fraction() >= 1) return "longevity sacrifice fraction must be in (0,1) (§18)";
                if (p.targetId() == null || world.entity(p.targetId()).isEmpty()) return "sacrifice target does not exist";
                if (!involvesActorSphere(p.targetId(), req)) {
                    return "sacrifice must be of the actor, their offering, or an entity involved in the act";
                }
                return null;
            }
            case CONSUME_OFFERING -> {
                if (p.targetId() == null || world.entity(p.targetId()).isEmpty()) return "offering does not exist";
                if (!req.offeringIds().contains(p.targetId())) return "offering is not among the actor's holdings";
                if (!interpretation.hasPositiveResonance()) return "no spirit is willing to accept the offering (§20)";
                return null;
            }
            default -> { return null; }
        }
    }

    private boolean involvesActorSphere(EntityId targetId, InterpretationRequest req) {
        if (targetId.equals(req.actorId())) return true;
        if (req.offeringIds().contains(targetId)) return true;
        return req.involvedIds().contains(targetId);
    }

    private String checkRest(FoundationProposal p, InterpretationRequest req, World world,
                             boolean actualPaymentMade, Interpretation interpretation) {
        boolean observerPresent = !req.presentSpiritIds().isEmpty();
        switch (p.kind()) {
            case NONE -> { return null; }
            case BACKLASH_ON -> {
                if (p.targetId() != null && !p.targetId().equals(req.actorId())) {
                    return "backlash cannot be redirected away from the practitioner (§21)";
                }
                return null;
            }
            case ADD_TAG, SET_WEATHER -> {
                if (!observerPresent) return "no observer spirit is present to interpret the act (§22)";
                if (!actualPaymentMade) {
                    return "gain without an actual payment: a cost must be paid, not merely proposed (§14)";
                }
                if (p.kind() == FoundationProposal.Kind.SET_WEATHER) {
                    try { metamagic.world.Weather.valueOf(p.detail()); }
                    catch (Exception e) { return "unknown weather: " + p.detail(); }
                    if (!interpretation.hasResonance(SpiritAffinity.WEATHER, Interpretation.Disposition.POSITIVE, Interpretation.Disposition.CURIOUS)
                            && !interpretation.hasResonance(SpiritAffinity.WATER, Interpretation.Disposition.POSITIVE, Interpretation.Disposition.CURIOUS)) {
                        return "no weather or water spirit resonates with the request (§20)";
                    }
                }
                return null;
            }
            case BIND_SPIRIT -> {
                if (p.targetId() == null || p.secondaryId() == null) return "binding needs a spirit and a host";
                var spirit = world.entity(p.targetId()).orElse(null);
                var host = world.entity(p.secondaryId()).orElse(null);
                if (spirit == null || host == null) return "spirit or host does not exist";
                SpiritComponent sc = spirit.getComponent(SpiritComponent.class);
                if (sc == null) return "target is not a spirit";
                if (!Foundations.canHost(world, host) || !Foundations.usable(world, spirit)) return "invalid host or spirit";
                if (sc.isBound()) return "contradiction: spirit already inhabits " + sc.boundHostId() + " (§22)";
                if (!observerPresent && !req.presentSpiritIds().contains(p.targetId())) return "no observer spirit present (§22)";
                return null;
            }
            case RELEASE_SPIRIT -> {
                if (req.kind() == ActionKind.BREAK) return "structural failure handles release";
                if (p.targetId() == null || world.entity(p.targetId()).isEmpty()) return "host does not exist";
                return null;
            }
            case ADD_CONNECTION -> {
                try { metamagic.foundation.ConnectionKind.valueOf(p.detail()); }
                catch (Exception e) { return "unknown connection kind: " + p.detail(); }
                if (p.targetId() == null || world.entity(p.targetId()).isEmpty()) return "connection target does not exist";
                return null;
            }
            case TRANSFER_SOVEREIGNTY -> {
                if (p.targetId() == null || p.secondaryId() == null) return "transfer needs an item and a new holder";
                if (world.entity(p.targetId()).isEmpty() || world.entity(p.secondaryId()).isEmpty()) return "item or new holder does not exist";
                boolean actorHasClaim = Foundations.hasBasisForSovereignty(world, req.actorId(), p.targetId());
                boolean holderHasBasis = Foundations.hasBasisForSovereignty(world, p.secondaryId(), p.targetId());
                if (!actorHasClaim && !holderHasBasis) return "no basis for this sovereignty transfer (§19)";
                return null;
            }
            default -> { return null; }
        }
    }
}
