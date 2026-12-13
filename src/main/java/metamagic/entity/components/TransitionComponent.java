package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/**
 * Stepping here moves the actor to another map (§8: building floors and local
 * maps are separate interconnected maps; no universal Z-levels).
 */
public final class TransitionComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private final String targetMapId;
    private final int targetX;
    private final int targetY;
    private final String label;

    public TransitionComponent(String targetMapId, int targetX, int targetY, String label) {
        this.targetMapId = targetMapId;
        this.targetX = targetX;
        this.targetY = targetY;
        this.label = label;
    }
    public String targetMapId() { return targetMapId; }
    public int targetX() { return targetX; }
    public int targetY() { return targetY; }
    public String label() { return label; }
}
