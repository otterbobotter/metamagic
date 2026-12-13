package metamagic.foundation;

/** Where a Sovereignty claim comes from (§19). Direct sources outweigh indirect ones. */
public enum SovereigntySource {
    DIRECT_OWNERSHIP(true),
    CREATION(true),
    POSSESSION(true),
    FAMILIARITY(true),
    INFORMATION(false),
    CONNECTION(false),
    CONTRACT(false),
    INSTITUTIONAL(false); // e.g. the king over a sword in his kingdom — real, but weaker than its maker/wielder

    private final boolean direct;
    SovereigntySource(boolean direct) { this.direct = direct; }
    public boolean isDirect() { return direct; }
}
