package metamagic.magic;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.MatterComponent;
import metamagic.entity.components.SpiritComponent;
import metamagic.world.World;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic, offline interpretation (§9: outcomes from circumstances, not
 * dice; §45: AI only where judgment is genuinely subjective). Keyword/context
 * rules map action meaning to spirit affinities, weigh offerings qualitatively,
 * and propose at most small foundation changes — all subject to the validator.
 *
 * <p>Tradition mechanics are officially undecided in notes.md; the proposals
 * here (weather response, offering consumption, liberation on breaking a
 * spirit vessel) are the smallest experimentable versions, flagged provisional
 * in docs/AI_INTERPRETATION.md. Extend by meaning, not by adding spell effects.
 */
public final class RuleBasedInterpreter implements Interpreter {

    @Override
    public Interpretation interpret(InterpretationRequest request, World world) {
        return switch (request.kind()) {
            case SPEAK -> interpretSpeech(request, world);
            case BREAK -> interpretBreak(request, world);
            case WRITE -> interpretWriting(request, world);
            case OFFER -> interpretOffering(request, world);
            default -> generic(request, world);
        };
    }

    private Interpretation interpretSpeech(InterpretationRequest req, World world) {
        String text = req.verbatimText().toLowerCase(Locale.ROOT);
        SpiritAffinity desired = null;
        String desiredLabel = null;
        String weatherDetail = null;
        if (containsAny(text, "rain", "storm", "wind", "cloud", "thunder")) {
            desired = SpiritAffinity.WEATHER; desiredLabel = "changing the weather";
            weatherDetail = containsAny(text, "storm", "thunder") ? "STORM" : "RAIN";
        } else if (containsAny(text, "grow", "crop", "forest", "harvest", "heal", "blossom", "green")) {
            desired = SpiritAffinity.GROWTH; desiredLabel = "nurturing growth";
        } else if (containsAny(text, "protect", "guard", "safe", "watch over", "shield")) {
            desired = SpiritAffinity.PROTECTION; desiredLabel = "protection";
        } else if (containsAny(text, "burn", "fire", "flame", "kindle")) {
            desired = SpiritAffinity.FIRE; desiredLabel = "fire";
        } else if (containsAny(text, "destroy", "curse", "avenge", "hate", "wither")) {
            desired = SpiritAffinity.HATRED; desiredLabel = "harm to something";
        } else if (containsAny(text, "mend", "fix", "repair", "craft", "make")) {
            desired = SpiritAffinity.CRAFT; desiredLabel = "making or mending";
        }

        Interpretation.Builder b = new Interpretation.Builder();
        if (desired == null) {
            b.meaning("speaking aloud, intent unclear");
            b.summary("Speech interpreted as ordinary words; no spirit nature was addressed.");
            return b.build();
        }
        b.meaning("a spoken request: " + desiredLabel);
        evaluateSpirits(req, world, b, desired, desiredLabel);
        if (weatherDetail != null && b.buildPreviewHasPositive(SpiritAffinity.WEATHER)) {
            // cost first (§14 lossy conversion safeguard): an accepted spirit takes an offering
            EntityId offering = firstOffering(req, world);
            if (offering != null) {
                b.propose(FoundationProposal.of(FoundationProposal.Kind.CONSUME_OFFERING, req.actorId(), offering, "accepted offering"));
            }
            b.propose(FoundationProposal.of(FoundationProposal.Kind.SET_WEATHER, req.actorId(), null, weatherDetail));
            b.summary("A weather-spirit accepts the request and takes the offering; the sky begins to change.");
        } else {
            b.summary(desired == SpiritAffinity.WEATHER
                    ? "Words for weather are spoken, but no weather-spirit is moved to act."
                    : "Resonance recorded; no further effect proposed.");
        }
        return b.build();
    }

    private Interpretation interpretBreak(InterpretationRequest req, World world) {
        Interpretation.Builder b = new Interpretation.Builder();
        EntityId targetId = req.involvedIds().isEmpty() ? null : req.involvedIds().get(0);
        String meaning;
        boolean liberation = false;
        if (targetId != null) {
            Entity target = world.entity(targetId).orElse(null);
            MatterComponent matter = target == null ? null : target.getComponent(MatterComponent.class);
            boolean inhabited = matter != null && matter.hasTag(Tags.SPIRIT_INHABITED);
            String text = req.verbatimText().toLowerCase(Locale.ROOT);
            // Liberation requires the vessel to actually be broken apart, not merely damaged.
            if (req.contextTags().contains("structurally-broken") && (inhabited || req.contextTags().contains("liberation"))) { meaning = "liberation"; liberation = true; }
            else if (req.contextTags().contains("surrender") || containsAny(text, "surrender", "yield", "I give up", "mercy")) meaning = "surrender";
            else if (req.contextTags().contains("sacrifice") || req.contextTags().contains("offering")) meaning = "sacrifice";
            else meaning = "destruction";
        } else {
            meaning = "destruction";
        }
        b.meaning("breaking something, perceived as: " + meaning);
        for (EntityId spiritId : req.presentSpiritIds()) {
            SpiritComponent sc = spiritComponent(world, spiritId);
            if (sc == null) continue;
            Interpretation.Disposition d = switch (meaning) {
                case "liberation" -> sc.affinity() == boundAffinity(world, targetId) ? Interpretation.Disposition.POSITIVE : Interpretation.Disposition.CURIOUS;
                case "surrender" -> sc.affinity() == SpiritAffinity.PROTECTION ? Interpretation.Disposition.POSITIVE : Interpretation.Disposition.CURIOUS;
                case "sacrifice" -> Interpretation.Disposition.CURIOUS;
                default -> sc.affinity() == SpiritAffinity.HATRED ? Interpretation.Disposition.POSITIVE : Interpretation.Disposition.NEUTRAL;
            };
            b.resonate(spiritId, sc.affinity(), d, "perceives " + meaning);
        }
        // Add a resonance-based note for the bound spirit itself if breaking its vessel frees it.
        if (liberation && targetId != null) {
            b.propose(FoundationProposal.of(FoundationProposal.Kind.RELEASE_SPIRIT, req.actorId(), targetId, "vessel broken: spirit freed (provisional)"));
            b.summary("The breaking reads as liberation; the inhabiting spirit slips free.");
        } else {
            b.summary("The breaking is witnessed and remembered, perceived as " + meaning + ".");
        }
        return b.build();
    }

    private Interpretation interpretWriting(InterpretationRequest req, World world) {
        String text = req.verbatimText().toLowerCase(Locale.ROOT);
        Interpretation.Builder b = new Interpretation.Builder();
        if (containsAny(text, "agree", "promise", "swear", "covenant", "contract", "bound", "owe")) {
            b.meaning("words of agreement being put to writing");
            for (EntityId spiritId : req.presentSpiritIds()) {
                SpiritComponent sc = spiritComponent(world, spiritId);
                if (sc != null && (sc.affinity() == SpiritAffinity.PROTECTION || sc.affinity() == SpiritAffinity.HATRED)) {
                    b.resonate(spiritId, sc.affinity(), Interpretation.Disposition.CURIOUS, "watches the agreement being written");
                }
            }
            b.summary("Written agreement recorded (text, signers, witnesses stored).");
        } else {
            b.meaning("ordinary writing");
            b.summary("Writing with no evident commitment in its words.");
        }
        return b.build();
    }

    private Interpretation interpretOffering(InterpretationRequest req, World world) {
        Interpretation.Builder b = new Interpretation.Builder();
        b.meaning("an offering is presented");
        evaluateSpirits(req, world, b, null, "receiving an offering");
        b.summary("Spirits consider the offering's worth against their natures.");
        return b.build();
    }

    private Interpretation generic(InterpretationRequest req, World world) {
        Interpretation.Builder b = new Interpretation.Builder();
        b.meaning("an ordinary action, witnessed");
        for (EntityId spiritId : req.presentSpiritIds()) {
            SpiritComponent sc = spiritComponent(world, spiritId);
            if (sc != null) b.resonate(spiritId, sc.affinity(), Interpretation.Disposition.NEUTRAL, "observes");
        }
        b.summary("No special meaning was perceived.");
        return b.build();
    }

    /**
     * Provisional offering/resonance judgment (§20): a spirit is POSITIVE when its
     * nature matches the request AND the offering fits its nature (by tags) or is
     * substantial (mass). CURIOUS when it matches but the offering is thin.
     * Hostile when the request is against its nature. No dice anywhere (§9).
     */
    private void evaluateSpirits(InterpretationRequest req, World world, Interpretation.Builder b,
                                 SpiritAffinity desired, String desiredLabel) {
        Set<String> offeringTags = new HashSet<>();
        double offeringMass = 0;
        for (EntityId oid : req.offeringIds()) {
            Entity o = world.entity(oid).orElse(null);
            if (o == null) continue;
            MatterComponent m = o.getComponent(MatterComponent.class);
            if (m != null) { offeringTags.addAll(m.tags()); offeringMass += m.massKg(); }
        }
        boolean hostileToGrowth = desired == SpiritAffinity.HATRED;
        for (EntityId spiritId : req.presentSpiritIds()) {
            SpiritComponent sc = spiritComponent(world, spiritId);
            if (sc == null) continue;
            SpiritAffinity aff = sc.affinity();
            Interpretation.Disposition d;
            String note;
            if (hostileToGrowth && aff == SpiritAffinity.GROWTH) {
                d = Interpretation.Disposition.HOSTILE; note = "resents being asked for harm";
            } else if (desired != null && aff == desired || desired == SpiritAffinity.WEATHER && aff == SpiritAffinity.WATER) {
                boolean fitting = !req.offeringIds().isEmpty()
                        && (offeringFitsNature(aff, offeringTags) || offeringMass >= 5);
                if (fitting) { d = Interpretation.Disposition.POSITIVE; note = "the offering suits it; inclined to help"; }
                else if (!req.offeringIds().isEmpty()) { d = Interpretation.Disposition.CURIOUS; note = "interested, but the offering is thin"; }
                else { d = Interpretation.Disposition.NEUTRAL; note = "listens, but expects an offering"; }
            } else {
                d = Interpretation.Disposition.NEUTRAL; note = "observes with alien attention";
            }
            b.resonate(spiritId, aff, d, note);
        }
    }

    private boolean offeringFitsNature(SpiritAffinity aff, Set<String> tags) {
        return switch (aff) {
            case WATER -> tags.contains(Tags.WATER_FILLED) || tags.contains(Tags.LIQUID) || tags.contains(Tags.CONTAINER);
            case GROWTH -> tags.contains(Tags.PLANT) || tags.contains(Tags.FOOD) || tags.contains(Tags.WOOD);
            case FIRE -> tags.contains(Tags.FLAMMABLE) || tags.contains(Tags.WAX);
            case HATRED -> tags.contains(Tags.WEAPON) || tags.contains(Tags.BLADE) || tags.contains(Tags.BROKEN);
            case PROTECTION -> tags.contains(Tags.IRON) || tags.contains(Tags.WEAPON);
            case CRAFT -> tags.contains(Tags.TOOL) || tags.contains(Tags.WOOD) || tags.contains(Tags.STONE) || tags.contains(Tags.METAL);
            case WEATHER -> tags.contains(Tags.CONTAINER);
            case DECAY -> tags.contains(Tags.BROKEN) || tags.contains(Tags.EXPIRED);
        };
    }

    private EntityId firstOffering(InterpretationRequest req, World world) {
        for (EntityId oid : req.offeringIds()) if (world.entity(oid).isPresent()) return oid;
        return null;
    }

    private SpiritComponent spiritComponent(World world, EntityId spiritId) {
        return world.entity(spiritId).map(e -> e.getComponent(SpiritComponent.class)).orElse(null);
    }

    private SpiritAffinity boundAffinity(World world, EntityId hostId) {
        if (hostId == null) return null;
        for (Entity e : world.entities()) {
            SpiritComponent sc = e.getComponent(SpiritComponent.class);
            if (sc != null && hostId.equals(sc.boundHostId())) return sc.affinity();
        }
        return null;
    }

    private boolean containsAny(String text, String... needles) {
        for (String n : needles) if (text.contains(n.toLowerCase(Locale.ROOT))) return true;
        return false;
    }
}
