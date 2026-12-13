package metamagic.foundation;

/**
 * How an observer knows something (§16). Firsthand experience generally
 * outweighs theoretical knowledge; false beliefs are Interpretation,
 * not Information.
 */
public enum KnowledgeKind {
    FIRSTHAND(true),
    OBSERVED(true),
    READ(false),
    WAS_TOLD(false),
    MAGICAL_INVESTIGATION(true),
    INHERITED_MEMORY(false);

    private final boolean firsthand;
    KnowledgeKind(boolean firsthand) { this.firsthand = firsthand; }
    public boolean isFirsthand() { return firsthand; }
}
