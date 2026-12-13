package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/**
 * Capability to act on its own over time (§11 autonomous world, §12 LOD).
 * Granted to e.g. a rock inhabited by a spirit (§2 subjugation, §10 example):
 * the rock gains autonomy as a component, not a new Java class.
 */
public final class AutonomousComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private int actEveryTicks;
    private String mode; // descriptive: "wander", "drift to affinity", "grow", ...

    public AutonomousComponent(int actEveryTicks, String mode) {
        this.actEveryTicks = actEveryTicks;
        this.mode = mode;
    }
    public int actEveryTicks() { return actEveryTicks; }
    public void setActEveryTicks(int actEveryTicks) { this.actEveryTicks = actEveryTicks; }
    public String mode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
}
