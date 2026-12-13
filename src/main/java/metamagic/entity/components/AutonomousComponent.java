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
    private int intervalSeconds; // zero uses the configured default for this capability
    private String mode; // descriptive: "wander", "drift to affinity", "grow", ...

    public AutonomousComponent(int intervalSeconds, String mode) {
        this.intervalSeconds = intervalSeconds;
        this.mode = mode;
    }
    public int intervalSeconds() { return intervalSeconds; }
    public void setIntervalSeconds(int intervalSeconds) { this.intervalSeconds = intervalSeconds; }
    public String mode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
}
