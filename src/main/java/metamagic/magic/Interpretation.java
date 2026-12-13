package metamagic.magic;

import metamagic.entity.EntityId;

import java.util.ArrayList;
import java.util.List;

/**
 * Output of an Interpreter: how an action was understood, which spirits
 * resonated and how, and what foundation changes are proposed. Nothing here
 * has happened yet — the validator + service decide what becomes real (§20).
 */
public final class Interpretation {
    public enum Disposition { POSITIVE, CURIOUS, NEUTRAL, REFUSING, HOSTILE }

    public record Resonance(EntityId spiritId, SpiritAffinity affinity, Disposition disposition, String note) {}

    private final List<String> perceivedMeanings;
    private final List<Resonance> resonances;
    private final List<FoundationProposal> proposals;
    private final String summary;
    private final String source; // "rules" | "llm" | "llm-fallback-rules" | "llm-unconfigured-fallback-rules"

    public Interpretation(List<String> perceivedMeanings, List<Resonance> resonances,
                          List<FoundationProposal> proposals, String summary, String source) {
        this.perceivedMeanings = List.copyOf(perceivedMeanings);
        this.resonances = List.copyOf(resonances);
        this.proposals = List.copyOf(proposals);
        this.summary = summary == null ? "" : summary;
        this.source = source;
    }

    public static Interpretation withSource(Interpretation base, String source) {
        return new Interpretation(base.perceivedMeanings, base.resonances, base.proposals, base.summary, source);
    }

    public List<String> perceivedMeanings() { return perceivedMeanings; }
    public List<Resonance> resonances() { return resonances; }
    public List<FoundationProposal> proposals() { return proposals; }
    public String summary() { return summary; }
    public String source() { return source; }

    public boolean hasPositiveResonance() {
        return resonances.stream().anyMatch(r -> r.disposition() == Disposition.POSITIVE);
    }
    public boolean hasResonance(SpiritAffinity affinity, Disposition... wanted) {
        return resonances.stream().anyMatch(r -> r.affinity() == affinity
                && java.util.Arrays.asList(wanted).contains(r.disposition()));
    }

    public static final class Builder {
        private final List<String> meanings = new ArrayList<>();
        private final List<Resonance> resonances = new ArrayList<>();
        private final List<FoundationProposal> proposals = new ArrayList<>();
        private String summary = "";
        public Builder meaning(String m) { meanings.add(m); return this; }
        public Builder resonate(EntityId spirit, SpiritAffinity affinity, Disposition d, String note) {
            resonances.add(new Resonance(spirit, affinity, d, note)); return this;
        }
        public Builder propose(FoundationProposal p) { proposals.add(p); return this; }
        public Builder summary(String s) { this.summary = s; return this; }
        /** Peeks at resonances recorded so far (used while a builder is still being composed). */
        public boolean buildPreviewHasPositive(SpiritAffinity affinity) {
            return resonances.stream().anyMatch(r -> r.affinity() == affinity && r.disposition() == Disposition.POSITIVE);
        }
        public Interpretation build() { return new Interpretation(meanings, resonances, proposals, summary, "rules"); }
    }
}
