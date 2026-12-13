package metamagic.magic;

/**
 * What a spirit is drawn to / resonates with (§11, §20). Affinity is a nature,
 * not a spell school: water spirits gather by water, growth spirits in
 * regenerating forests, hatred spirits where relevant history happened.
 */
public enum SpiritAffinity {
    WATER('w', "water"),
    GROWTH('g', "growth"),
    FIRE('f', "fire"),
    WEATHER('v', "weather"),
    PROTECTION('p', "protection"),
    HATRED('h', "hatred"),
    DECAY('d', "decay"),
    CRAFT('c', "craft");

    private final char glyph;
    private final String label;

    SpiritAffinity(char glyph, String label) { this.glyph = glyph; this.label = label; }
    public char glyph() { return glyph; }
    public String label() { return label; }
}
