package metamagic.world;

import java.io.Serializable;

/** Tile coordinate within a local map. */
public record Pos(int x, int y) implements Serializable {
    public Pos moved(int dx, int dy) { return new Pos(x + dx, y + dy); }
}
