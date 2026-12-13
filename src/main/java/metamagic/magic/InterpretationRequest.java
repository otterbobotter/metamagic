package metamagic.magic;

import metamagic.entity.EntityId;

import java.util.List;
import java.util.Set;

/**
 * Everything an interpreter needs, packaged as one immutable snapshot:
 * the words/actions, the physical circumstances, the entities involved,
 * the spirits present, the offerings, and a deterministic textual summary
 * of the world (§49: AI inputs must be loggable/debuggable).
 * The same summary is what an LLM receives — see docs/AI_INTERPRETATION.md.
 */
public final class InterpretationRequest {
    private final long tick;
    private final EntityId actorId;
    private final ActionKind kind;
    private final String verbatimText;
    private final String physicalSummary;
    private final Set<String> contextTags;
    private final List<EntityId> involvedIds;
    private final List<EntityId> presentSpiritIds;
    private final List<EntityId> offeringIds;
    private final String worldSummary;

    public InterpretationRequest(long tick, EntityId actorId, ActionKind kind, String verbatimText,
                                 String physicalSummary, Set<String> contextTags,
                                 List<EntityId> involvedIds, List<EntityId> presentSpiritIds,
                                 List<EntityId> offeringIds, String worldSummary) {
        this.tick = tick;
        this.actorId = actorId;
        this.kind = kind;
        this.verbatimText = verbatimText == null ? "" : verbatimText;
        this.physicalSummary = physicalSummary == null ? "" : physicalSummary;
        this.contextTags = Set.copyOf(contextTags);
        this.involvedIds = List.copyOf(involvedIds);
        this.presentSpiritIds = List.copyOf(presentSpiritIds);
        this.offeringIds = List.copyOf(offeringIds);
        this.worldSummary = worldSummary == null ? "" : worldSummary;
    }

    public long tick() { return tick; }
    public EntityId actorId() { return actorId; }
    public ActionKind kind() { return kind; }
    public String verbatimText() { return verbatimText; }
    public String physicalSummary() { return physicalSummary; }
    public Set<String> contextTags() { return contextTags; }
    public List<EntityId> involvedIds() { return involvedIds; }
    public List<EntityId> presentSpiritIds() { return presentSpiritIds; }
    public List<EntityId> offeringIds() { return offeringIds; }
    public String worldSummary() { return worldSummary; }

    /** Prompt handed to a language model (and shown in debug logs). Keep it stable: caches key on it. */
    public String promptText() {
        return """
                You interpret events in the world simulation "Metamagic". Spirits respond to the perceived
                MEANING of actions, not merely their physical effects. You must not invent new fundamental
                laws and you must not roll dice: outcomes follow from the circumstances described.

                Respond with JSON only, exactly this shape:
                {"meanings":["..."],"resonances":[{"affinity":"WATER","disposition":"POSITIVE"}],
                 "proposals":[{"kind":"SET_WEATHER","detail":"RAIN"}]}
                Proposal kinds allowed: SACRIFICE_LONGEVITY (needs "fraction" 0..1), CONSUME_OFFERING,
                ADD_TAG, SET_WEATHER, BIND_SPIRIT, RELEASE_SPIRIT, ADD_CONNECTION, TRANSFER_SOVEREIGNTY.
                Gains without a cost (sacrifice or offering) will be rejected by the world's laws.
                Affinities: WATER GROWTH FIRE WEATHER PROTECTION HATRED DECAY CRAFT.
                Dispositions: POSITIVE CURIOUS NEUTRAL REFUSING HOSTILE.

                Event:
                %s

                World summary:
                %s
                """.formatted(physicalSummary + " (words: \"" + verbatimText + "\", context: " + contextTags + ")", worldSummary);
    }
}
