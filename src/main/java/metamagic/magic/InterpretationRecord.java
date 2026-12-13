package metamagic.magic;

import metamagic.entity.EntityId;

import java.io.Serializable;
import java.util.List;

/**
 * Persisted trace of one Interpretation (§20, §49): what an actor did, how it
 * was understood, and which spirits resonated. Interpretations are events in
 * the world (they create history), not ephemeral UI text — an Interpretation
 * exists only with an observer; the actor's own understanding counts as the
 * minimal observer, present spirits as the consequential ones (§22).
 */
public final class InterpretationRecord implements Serializable {
    private static final long serialVersionUID = 1L;
    private final long tick;
    private final EntityId actorId;
    private final String actionSummary;
    private final List<String> perceivedMeanings;
    private final List<SpiritAffinity> resonatingAffinities;
    private final String source; // "rules" | "llm" | "llm-fallback-rules"

    public InterpretationRecord(long tick, EntityId actorId, String actionSummary,
                                List<String> perceivedMeanings, List<SpiritAffinity> resonatingAffinities, String source) {
        this.tick = tick;
        this.actorId = actorId;
        this.actionSummary = actionSummary;
        this.perceivedMeanings = List.copyOf(perceivedMeanings);
        this.resonatingAffinities = List.copyOf(resonatingAffinities);
        this.source = source;
    }
    public long tick() { return tick; }
    public EntityId actorId() { return actorId; }
    public String actionSummary() { return actionSummary; }
    public List<String> perceivedMeanings() { return perceivedMeanings; }
    public List<SpiritAffinity> resonatingAffinities() { return resonatingAffinities; }
    public String source() { return source; }
}
