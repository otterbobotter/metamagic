package metamagic.entity.components;

import metamagic.entity.Component;
import metamagic.world.Pos;

import java.io.Serializable;

/** Where an entity currently is. Absent while held/carried. */
public final class PositionComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private String mapId;
    private int x;
    private int y;

    public PositionComponent(String mapId, int x, int y) {
        this.mapId = mapId; this.x = x; this.y = y;
    }
    public String mapId() { return mapId; }
    public int x() { return x; }
    public int y() { return y; }
    public Pos pos() { return new Pos(x, y); }
    public void moveTo(String mapId, int x, int y) { this.mapId = mapId; this.x = x; this.y = y; }
    public void moveTo(Pos p) { this.x = p.x(); this.y = p.y(); }
}
