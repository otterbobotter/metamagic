package metamagic.foundation;

/**
 * Qualitative strength of a Connection or Sovereignty claim (§17, §19).
 * Deliberately NOT a free-floating number: §13 warns against arbitrarily
 * reducing subjective foundations to statistics. Ordering exists so the
 * simulation can compare circumstances (direct > indirect, strong > weak);
 * nothing more arithmetic than that should be built on it without discussion.
 */
public enum Strength {
    DIMINISHED, WEAK, MODERATE, STRONG, DEFINING;

    public Strength weakened() {
        return switch (this) {
            case DEFINING -> STRONG;
            case STRONG -> MODERATE;
            case MODERATE -> WEAK;
            case WEAK, DIMINISHED -> DIMINISHED;
        };
    }
    public boolean atLeast(Strength other) { return ordinal() >= other.ordinal(); }
}
