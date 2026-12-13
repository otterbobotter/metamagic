package metamagic.world;

/**
 * Tile kinds. Terrain is deliberately plain data (§32: terrain/entity distinction
 * is delegated) — things that act, are held, or have histories are entities;
 * the ground itself is terrain. Glyphs/colors are chosen by the UI layer.
 */
public enum Terrain {
    DEEP_WATER('~', "deep water", false),
    WATER('~', "shallow water", true),          // wadeable
    SAND(',', "sand", true),
    GRASS('.', "grass", true),
    MEADOW(':', "meadow", true),
    FOREST('"', "forest underbrush", true),
    ROCK(';', "rocky ground", true),
    MOUNTAIN('^', "mountain", false),
    ROAD('=', "road", true),
    FLOOR_WOOD('_', "wooden floor", true),
    FLOOR_STONE(',', "stone floor", true),
    WALL('#', "wall", false);

    private final char glyph;
    private final String displayName;
    private final boolean walkable;

    Terrain(char glyph, String displayName, boolean walkable) {
        this.glyph = glyph;
        this.displayName = displayName;
        this.walkable = walkable;
    }
    public char glyph() { return glyph; }
    public String displayName() { return displayName; }
    public boolean isWalkable() { return walkable; }
    public boolean isWater() { return this == WATER || this == DEEP_WATER; }
}
