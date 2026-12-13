package metamagic.sim;

/** Simulation Level of Detail (§12). */
public enum Lod {
    /** On the player's current map: full individual simulation. */
    ACTIVE,
    /** Encountered/affected by a player before: identity + history retained, light simulation (aging/growth). */
    PERSISTENT,
    /** Distant/unexplored: aggregate statistics on RegionCells only; detail generated on approach. */
    ABSTRACT
}
