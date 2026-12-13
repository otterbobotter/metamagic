package metamagic.foundation;

import metamagic.entity.EntityId;

import java.io.Serializable;
import java.util.Objects;

/**
 * Authority of one entity over another (§19). Multiple entities can hold
 * Sovereignty over the same object at once; there is no universal hierarchy
 * independent of circumstances.
 */
public final class SovereigntyClaim implements Serializable {
    private static final long serialVersionUID = 1L;
    private final EntityId holderId;
    private final EntityId targetId;
    private final SovereigntySource source;
    private Strength strength;
    private final long createdTick;

    public SovereigntyClaim(EntityId holderId, EntityId targetId, SovereigntySource source,
                            Strength strength, long createdTick) {
        this.holderId = Objects.requireNonNull(holderId);
        this.targetId = Objects.requireNonNull(targetId);
        this.source = Objects.requireNonNull(source);
        this.strength = Objects.requireNonNull(strength);
        this.createdTick = createdTick;
    }
    public EntityId holderId() { return holderId; }
    public EntityId targetId() { return targetId; }
    public SovereigntySource source() { return source; }
    public Strength strength() { return strength; }
    public void setStrength(Strength strength) { this.strength = strength; }
    public long createdTick() { return createdTick; }
    public boolean isDirect() { return source.isDirect(); }

    @Override public String toString() {
        return holderId + " sovereign over " + targetId + " via " + source + " (" + strength + ")";
    }
}
